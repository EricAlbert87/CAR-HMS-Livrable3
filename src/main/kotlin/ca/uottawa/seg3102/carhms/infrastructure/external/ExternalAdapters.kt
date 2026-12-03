package ca.uottawa.seg3102.carhms.infrastructure.external

import ca.uottawa.seg3102.carhms.application.services.*
import ca.uottawa.seg3102.carhms.domain.notifications.*
import ca.uottawa.seg3102.carhms.domain.trails.*
import ca.uottawa.seg3102.carhms.infrastructure.persistence.JdbcTrailRepository
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mail.SimpleMailMessage
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

@Component
class BcryptCredentials(private val db: JdbcTemplate, private val encoder: PasswordEncoder) : CredentialService {
    override fun register(memberId: UUID, rawPassword: String) {
        require(rawPassword.length >= 8) { "Mot de passe trop court" }
        db.update("INSERT INTO user_credentials(member_id,password_hash) VALUES (?,?)",memberId,encoder.encode(rawPassword))
    }
}

@Component
class PostgresEmailOutbox(private val db: JdbcTemplate) : EmailService {
    override fun enqueue(message: EmailMessage) {
        db.update("INSERT INTO notification_outbox(recipient,subject,body) VALUES (?,?,?)",message.recipient,message.subject,message.body)
    }
}

@Component
class MailDispatcher(private val db: JdbcTemplate,private val sender: JavaMailSender) {
    private val log = LoggerFactory.getLogger(javaClass)
    @Scheduled(fixedDelay = 12000, initialDelay = 8000)
    fun dispatch() {
        val queued = db.query("SELECT id,recipient,subject,body FROM notification_outbox WHERE sent_at IS NULL AND attempts<10 ORDER BY id LIMIT 25",
            {rs,_ -> listOf(rs.getString("id"),rs.getString("recipient"),rs.getString("subject"),rs.getString("body"))})
        queued.forEach { row ->
            try {
                val email = SimpleMailMessage().apply { setFrom("no-reply@cairn.local"); setTo(row[1]); subject=row[2]; text=row[3] }
                sender.send(email)
                db.update("UPDATE notification_outbox SET sent_at=now(),attempts=attempts+1,last_error=NULL WHERE id=?",row[0].toLong())
            } catch (e: Exception) {
                log.warn("Courriel en attente : {}",e.message)
                db.update("UPDATE notification_outbox SET attempts=attempts+1,last_error=? WHERE id=?",e.message?.take(400),row[0].toLong())
            }
        }
    }
}

@Component
class OpenMeteoWeather(private val trails: TrailRepository,
                       private val mapper: ObjectMapper,
                       @Value("\${carhms.weather-url}") private val baseUrl: String) : WeatherService {
    @Volatile var demoOutage: Boolean = false
    private val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build()
    override fun forecast(trailId: String, hikeDate: LocalDate, meetingLat: Double?, meetingLon: Double?): Forecast? {
        if (demoOutage) return null
        val trail = trails.findById(trailId) ?: return null
        val lat = meetingLat ?: trail.lat ?: return null
        val lon = meetingLon ?: trail.lon ?: return null
        return try {
            val query = "$baseUrl?latitude=$lat&longitude=$lon&daily=rain_sum,snowfall_sum&forecast_days=3&timezone=America%2FToronto"
            val request = HttpRequest.newBuilder(URI.create(query)).timeout(Duration.ofSeconds(5)).GET().build()
            val response = client.send(request,HttpResponse.BodyHandlers.ofString())
            if (response.statusCode()!=200) return null
            val daily = mapper.readTree(response.body()).path("daily")
            val dates = daily.path("time")
            val index = (0 until dates.size()).firstOrNull { dates.path(it).asText() == hikeDate.toString() }
                ?: return null
            val rain = daily.path("rain_sum").path(index)
            val snow = daily.path("snowfall_sum").path(index)
            if (!rain.isNumber || !snow.isNumber) return null
            Forecast(rain.asDouble() > 0.1, snow.asDouble() > 0.1)
        } catch (_:Exception) { null }
    }
}

/** Importation d'une copie locale de SEGMENTS officiels de la CCN (source ArcGIS REST).
 * L'absence de connexion conserve les dernières données locales, sans faux résultats. */
@Service
class NccCatalogSync(
    private val mapper: ObjectMapper,
    private val repo: JdbcTrailRepository,
    @Value("\${carhms.ncc-url}") private val baseUrl: String
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build()
    fun sync(limit: Int = 400): Int {
        var saved=0
        var offset=0
        while (offset < limit) {
            val pageSize = minOf(100,limit-offset)
            val params = linkedMapOf("where" to "HIKING='Y' AND TRAIL_NAME IS NOT NULL",
                "outFields" to "OBJECTID,TRAIL_NAME,TRAIL_NAME_FR,DIFFICULTY,SEASON,HIKING",
                "returnGeometry" to "true", "outSR" to "4326", "resultOffset" to "$offset",
                "resultRecordCount" to "$pageSize", "f" to "geojson")
            val uri = "$baseUrl?"+params.entries.joinToString("&") {
                "${URLEncoder.encode(it.key,"UTF-8")}=${URLEncoder.encode(it.value,"UTF-8")}" }
            val json = try {
                val req=HttpRequest.newBuilder(URI.create(uri)).timeout(Duration.ofSeconds(8)).GET().build()
                val response=client.send(req,HttpResponse.BodyHandlers.ofString())
                if (response.statusCode()!=200) throw IllegalStateException("CCN HTTP ${response.statusCode()}")
                mapper.readTree(response.body())
            } catch (e:Exception) {
                log.warn("CCN indisponible : conservation du catalogue local. {}",e.message)
                break
            }
            val features=json.path("features")
            if (!features.isArray || features.size()==0) break
            features.forEach { feature ->
                try {
                    val props=feature.path("properties")
                    if (props.path("HIKING").asText()!="Y") return@forEach
                    val rawDifficulty=props.path("DIFFICULTY").asText("")
                    val difficulty = when {
                        rawDifficulty.contains("Most Difficult",true) -> TrailDifficulty.VERY_DIFFICULT
                        rawDifficulty.contains("Difficult",true) -> TrailDifficulty.DIFFICULT
                        rawDifficulty.contains("Moderate",true) -> TrailDifficulty.MODERATE
                        rawDifficulty.contains("Easy",true) -> TrailDifficulty.EASY
                        else -> return@forEach // pas de classification inventée
                    }
                    val maintenance=props.path("SEASON").asText("")
                    val season=when {
                        maintenance.contains("Year-Round",true) -> TrailSeason.YEAR_ROUND
                        maintenance.contains("Summer",true) -> TrailSeason.SUMMER
                        maintenance.contains("Winter",true) -> TrailSeason.WINTER
                        else -> return@forEach // saison inconnue : ne pas autoriser la planification
                    }
                    val nameFr=props.path("TRAIL_NAME_FR").asText("")
                    val nameEn=props.path("TRAIL_NAME").asText("")
                    val name=if (nameFr.isNotBlank() && nameFr!="N/A") nameFr else nameEn
                    if (name.isBlank()||name=="N/A") return@forEach
                    val geometry=feature.path("geometry")
                    val coords=geometry.path("coordinates")
                    val first=when (geometry.path("type").asText()) {
                        "MultiLineString" -> coords.path(0).path(0)
                        "LineString" -> coords.path(0)
                        else -> return@forEach
                    }
                    if (!first.isArray || first.size()<2) return@forEach
                    val lon=first.path(0).asDouble(); val lat=first.path(1).asDouble()
                    if (lat !in 44.5..46.5 || lon !in -77.0..-74.0) return@forEach
                    val id="NCC-"+props.path("OBJECTID").asText()
                    repo.save(Trail(id,name,difficulty,true,season,"Début du segment CCN ($lat, $lon)",lat,lon,mapper.writeValueAsString(geometry)))
                    saved++
                } catch (e:Exception) { log.debug("Segment ignoré : {}",e.message) }
            }
            offset += features.size()
            if (features.size()<pageSize) break
        }
        log.info("Segments CCN importés ou actualisés : {}",saved)
        return saved
    }
}
