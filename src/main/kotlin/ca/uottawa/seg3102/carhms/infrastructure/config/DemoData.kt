package ca.uottawa.seg3102.carhms.infrastructure.config

import ca.uottawa.seg3102.carhms.domain.hikes.*
import ca.uottawa.seg3102.carhms.domain.identity.*
import ca.uottawa.seg3102.carhms.domain.members.*
import ca.uottawa.seg3102.carhms.domain.registrations.*
import ca.uottawa.seg3102.carhms.domain.trails.*
import ca.uottawa.seg3102.carhms.infrastructure.external.NccCatalogSync
import ca.uottawa.seg3102.carhms.infrastructure.persistence.JdbcTrailRepository
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.UUID

/** Les comptes et parcours DEMO sont uniquement prévus pour la démonstration pédagogique. */
@Component
class DemoData(
    private val db:JdbcTemplate, private val encoder:PasswordEncoder, private val trails:JdbcTrailRepository,
    private val ncc:NccCatalogSync,
    @Value("\${carhms.demo-seed}") private val demo:Boolean,
    @Value("\${carhms.demo-password}") private val password:String,
    @Value("\${carhms.seed-code}") private val code:String,
    @Value("\${carhms.catalog-sync-on-start}") private val syncOnStart:Boolean,
    @Value("\${DEMO_FALLBACK_TRAILS:true}") private val fallback:Boolean
) {
    private fun id(value:String) = UUID.nameUUIDFromBytes(value.toByteArray(StandardCharsets.UTF_8))
    @EventListener(ApplicationReadyEvent::class)
    fun load() {
        if (syncOnStart) ncc.sync(300)
        if (!demo) return
        require(password.length>=12 && password!="password") { "DEMO_PASSWORD doit contenir au moins 12 caractères" }
        db.update("INSERT INTO invitation_codes(code) VALUES (?) ON CONFLICT DO NOTHING",code)
        seedMember("admin","admin@cairn.local","Administrateur Démo",setOf(Role.ADMINISTRATOR,Role.ORGANIZER,Role.HIKER),SkillLevel.EXPERT)
        seedMember("organizer","organisateur@cairn.local","Guide Démo",setOf(Role.ORGANIZER,Role.HIKER),SkillLevel.EXPERT)
        seedMember("hiker","randonneur@cairn.local","Randonneur Démo",setOf(Role.HIKER),SkillLevel.INTERMEDIATE)
        seedMember("waiter","attente@cairn.local","Membre Attente",setOf(Role.HIKER),SkillLevel.BEGINNER)
        if(fallback) seedFallbackTrails()
        seedHikes()
        seedHikesPourCorrecteur()
    }
    private fun seedMember(key:String,email:String,name:String,roles:Set<Role>,skill:SkillLevel) {
        val userId=id(key)
        db.update("""INSERT INTO members(id,email,full_name,telephone,address,birth_date,emergency_name,emergency_phone,skill_level,membership,
            certificate_number,certificate_issued,certificate_expires,certificate_difficulty)
            VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(id) DO NOTHING""".trimIndent(),
            userId,email,name,"613-555-0100","Adresse fictive",LocalDate.of(1990,1,1),
            "Contact fictif","613-555-0101",skill.name,MembershipStatus.ACTIVE.name,
            if(Role.ORGANIZER in roles) "DEMO-$key" else null,
            if(Role.ORGANIZER in roles) LocalDate.of(2020,1,1) else null,
            if(Role.ORGANIZER in roles) LocalDate.of(2035,12,31) else null,
            if(Role.ORGANIZER in roles) TrailDifficulty.VERY_DIFFICULT.name else null)
        db.update("INSERT INTO user_credentials(member_id,password_hash) VALUES (?,?) ON CONFLICT DO NOTHING",userId,encoder.encode(password))
        roles.forEach { db.update("INSERT INTO member_roles(member_id,role) VALUES (?,?) ON CONFLICT DO NOTHING",userId,it.name) }
    }
    private fun seedFallbackTrails() {
        trails.save(Trail("DEMO-01","PARCOURS D'ESSAI (non CCN)",TrailDifficulty.EASY,true,TrailSeason.YEAR_ROUND,
            "Point fictif pour tests",45.468,-75.767,"""{"type":"LineString","coordinates":[[-75.767,45.468],[-75.763,45.470],[-75.760,45.472]]}"""),"DEMO")
        trails.save(Trail("DEMO-02","SENTIER TEST (non CCN)",TrailDifficulty.MODERATE,true,TrailSeason.YEAR_ROUND,
            "Point fictif pour tests",45.482,-75.774,"""{"type":"LineString","coordinates":[[-75.774,45.482],[-75.770,45.485],[-75.768,45.487]]}"""),"DEMO")
    }
    private fun seedHikes() {
        val trail=trails.findAll().firstOrNull { it.hikingAllowed && it.season==TrailSeason.YEAR_ROUND }
            ?: trails.findAll().firstOrNull() ?: return
        val tomorrow=LocalDate.now(ZoneId.of("America/Toronto")).plusDays(1)
        val start=tomorrow.atTime(15,0).atZone(ZoneId.of("America/Toronto")).toOffsetDateTime()
        val now=OffsetDateTime.now(ZoneId.of("America/Toronto"))
        val organizer=id("organizer")
        fun saveHike(key:String,title:String,capacity:Int,deadline:OffsetDateTime,status:HikeStatus,startTime:OffsetDateTime) {
            db.update("""INSERT INTO hikes(id,organizer_id,title,description,trail_id,starts_at,duration_minutes,deadline,capacity,status,meeting_lat,meeting_lon)
                VALUES(?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(id) DO NOTHING""".trimIndent(),
                id(key),organizer,title,"Randonnée créée pour la démonstration du Livrable 3.",trail.id,startTime,120,deadline,capacity,status.name,trail.lat,trail.lon)
        }
        saveHike("open-hike","Randonnée découverte",2,now.plusHours(2),HikeStatus.OPEN,start)
        saveHike("full-hike","Randonnée avec liste d'attente",1,now.plusHours(2),HikeStatus.FULL,start.plusHours(1))
        saveHike("closable-hike","Randonnée à fermer (simulation)",4,now.minusMinutes(15),HikeStatus.OPEN,start.plusHours(2))
        db.update("""INSERT INTO registrations(id,hiker_id,hike_id,registered_at,status) VALUES(?,?,?,?,?)
                ON CONFLICT DO NOTHING""".trimIndent(),id("confirmed-demo"),organizer,id("full-hike"),now.minusMinutes(25),RegistrationStatus.CONFIRMED.name)
    }

    private fun seedHikesPourCorrecteur() {
        val trail = trails.findById("DEMO-01")
            ?: trails.findAll().firstOrNull {
                it.hikingAllowed && it.season == TrailSeason.YEAR_ROUND
            }
            ?: return

        val organizer = id("organizer")
        val zone = ZoneId.of("America/Toronto")

        fun ajouter(
            cle: String,
            titre: String,
            date: LocalDate,
            capacite: Int
        ) {
            val depart = date.atTime(14, 0)
                .atZone(zone).toOffsetDateTime()

            val limite = date.minusDays(7).atTime(18, 0)
                .atZone(zone).toOffsetDateTime()

            if (!limite.isAfter(OffsetDateTime.now(zone))) return

            db.update(
                """
                INSERT INTO hikes(
                    id, organizer_id, title, description,
                    trail_id, starts_at, duration_minutes,
                    deadline, capacity, status,
                    meeting_lat, meeting_lon
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(id) DO NOTHING
                """.trimIndent(),
                id(cle),
                organizer,
                titre,
                "Randonnée de démonstration pour le correcteur SEG 3502.",
                trail.id,
                depart,
                120,
                limite,
                capacite,
                HikeStatus.OPEN.name,
                trail.lat,
                trail.lon
            )
        }

        ajouter(
            "ta-mai-2027",
            "Démonstration TA - Printemps",
            LocalDate.of(2027, 5, 15),
            12
        )

        ajouter(
            "ta-juin-2027",
            "Démonstration TA - Été",
            LocalDate.of(2027, 6, 15),
            15
        )

        ajouter(
            "ta-septembre-2027",
            "Démonstration TA - Automne",
            LocalDate.of(2027, 9, 15),
            20
        )
    }
}