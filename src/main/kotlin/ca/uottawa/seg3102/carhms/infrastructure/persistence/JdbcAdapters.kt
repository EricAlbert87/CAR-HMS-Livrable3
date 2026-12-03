package ca.uottawa.seg3102.carhms.infrastructure.persistence

import ca.uottawa.seg3102.carhms.domain.common.*
import ca.uottawa.seg3102.carhms.domain.hikes.*
import ca.uottawa.seg3102.carhms.domain.identity.*
import ca.uottawa.seg3102.carhms.domain.members.*
import ca.uottawa.seg3102.carhms.domain.registrations.*
import ca.uottawa.seg3102.carhms.domain.trails.*
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import org.springframework.stereotype.Repository
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.sql.ResultSet
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.UUID

private val cairnZone = ZoneId.of("America/Toronto")

private fun ResultSet.oid(key: String): UUID = getObject(key, UUID::class.java)
private fun ResultSet.date(key: String): LocalDate = getDate(key).toLocalDate()
private fun ResultSet.odt(key: String): OffsetDateTime =
    getObject(key, OffsetDateTime::class.java).atZoneSameInstant(cairnZone).toOffsetDateTime()

@Repository
class JdbcMemberRepository(private val db: JdbcTemplate) : MemberRepository {
    private fun map(rs: ResultSet) = Member(
        rs.oid("id"), rs.getString("email"), rs.getString("full_name"),
        rs.getString("telephone"), rs.getString("address"), rs.date("birth_date"),
        rs.getString("emergency_name"), rs.getString("emergency_phone"),
        SkillLevel.valueOf(rs.getString("skill_level")), MembershipStatus.valueOf(rs.getString("membership")),
        rs.getString("certificate_number")?.let {
            OrganizerCertificate(it, rs.date("certificate_issued"), rs.date("certificate_expires"), TrailDifficulty.valueOf(rs.getString("certificate_difficulty")))
        },
        rs.getString("guardian_name")?.let { GuardianConsent(it, rs.odt("guardian_accepted_at")) }
    )
    override fun byId(id: UUID): Member? = db.query("SELECT * FROM members WHERE id=?", {rs,_ -> map(rs)}, id).firstOrNull()
    override fun byEmail(email: String): Member? = db.query("SELECT * FROM members WHERE lower(email)=lower(?)", {rs,_ -> map(rs)}, email).firstOrNull()
    override fun save(member: Member) {
        db.update("""INSERT INTO members(id,email,full_name,telephone,address,birth_date,emergency_name,emergency_phone,skill_level,membership,certificate_number,certificate_issued,certificate_expires,certificate_difficulty,guardian_name,guardian_accepted_at)
          VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET
          full_name=excluded.full_name,telephone=excluded.telephone,address=excluded.address,
          emergency_name=excluded.emergency_name,emergency_phone=excluded.emergency_phone,
          skill_level=excluded.skill_level,membership=excluded.membership,
          certificate_number=excluded.certificate_number,certificate_issued=excluded.certificate_issued,
          certificate_expires=excluded.certificate_expires,certificate_difficulty=excluded.certificate_difficulty""".trimIndent(),
            member.id, member.email.lowercase(), member.fullName, member.telephone, member.address, member.birthDate,
            member.emergencyName, member.emergencyPhone, member.skillLevel.name, member.membership.name,
            member.certificate?.number, member.certificate?.issuedAt, member.certificate?.expiresAt,
            member.certificate?.maximumDifficulty?.name, member.guardianConsent?.name, member.guardianConsent?.acceptedAt)
    }
}

@Component
class UuidMemberFactory : MemberFactory {
    override fun create(data: NewMember) = Member(UUID.randomUUID(), data.email.lowercase(), data.fullName, data.telephone, data.address, data.birthDate, data.emergencyName, data.emergencyPhone, data.skill, guardianConsent = data.guardianConsent)
}

@Repository
class JdbcInvitationCodes(private val db: JdbcTemplate) : InvitationCodes {
    override fun consume(code: String): Boolean = db.update("UPDATE invitation_codes SET used_at=now() WHERE code=? AND used_at IS NULL", code) == 1
}

@Repository
class JdbcIdentityDirectory(private val db: JdbcTemplate) : IdentityDirectory {
    override fun findActor(id: UUID): UserPermissions? {
        val exists = db.queryForObject("SELECT EXISTS(SELECT 1 FROM members WHERE id=?)", Boolean::class.java, id) ?: false
        if (!exists) return null
        val roles = db.query("SELECT role FROM member_roles WHERE member_id=?", {rs,_ -> Role.valueOf(rs.getString(1))}, id).toSet()
        return UserPermissions(id, roles)
    }
    override fun grant(id: UUID, role: Role) {
        db.update("INSERT INTO member_roles(member_id,role) VALUES (?,?) ON CONFLICT DO NOTHING", id, role.name)
    }
}

@Repository
class JdbcHikeRepository(private val db: JdbcTemplate) : HikeRepository {
    private fun map(rs: ResultSet) = Hike(
        rs.oid("id"), rs.oid("organizer_id"), rs.getString("title"), rs.getString("description"),
        rs.getString("trail_id"), rs.odt("starts_at"), rs.getInt("duration_minutes"),
        rs.odt("deadline"), rs.getInt("capacity"), HikeStatus.valueOf(rs.getString("status")),
        rs.getString("cancellation_reason"), rs.getObject("meeting_lat") as Double?, rs.getObject("meeting_lon") as Double?
    )
    override fun byId(id: UUID): Hike? {
        val lock = if (TransactionSynchronizationManager.isActualTransactionActive()) " FOR UPDATE" else ""
        return db.query("SELECT * FROM hikes WHERE id=?$lock", {rs,_ -> map(rs)}, id).firstOrNull()
    }
    override fun all(): List<Hike> = db.query("SELECT * FROM hikes ORDER BY starts_at", {rs,_ -> map(rs)})
    override fun save(hike: Hike) {
        db.update("""INSERT INTO hikes(id,organizer_id,title,description,trail_id,starts_at,duration_minutes,deadline,capacity,status,cancellation_reason,meeting_lat,meeting_lon)
           VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET
           status=excluded.status,cancellation_reason=excluded.cancellation_reason,
           title=excluded.title,description=excluded.description,meeting_lat=excluded.meeting_lat,meeting_lon=excluded.meeting_lon""".trimIndent(),
            hike.id, hike.organizerId, hike.title, hike.description, hike.trailId, hike.startAt,
            hike.durationMinutes, hike.deadline, hike.capacity, hike.status.name, hike.cancellationReason,
            hike.meetingLat, hike.meetingLon)
    }
}

@Component
class UuidHikeFactory : HikeFactory {
    override fun create(data: NewHike) = Hike(UUID.randomUUID(), data.organizerId, data.title, data.description,
        data.trailId, data.startAt, data.durationMinutes, data.deadline, data.capacity,
        meetingLat = data.meetingLat, meetingLon = data.meetingLon)
}

@Repository
class JdbcRegistrationRepository(private val db: JdbcTemplate) : RegistrationRepository {
    private fun map(rs: ResultSet) = Registration(rs.oid("id"), rs.oid("hiker_id"), rs.oid("hike_id"), rs.odt("registered_at"), RegistrationStatus.valueOf(rs.getString("status")))
    override fun byId(id: UUID): Registration? = db.query("SELECT * FROM registrations WHERE id=?", {rs,_ -> map(rs)}, id).firstOrNull()
    override fun forHike(hikeId: UUID): List<Registration> = db.query("SELECT * FROM registrations WHERE hike_id=? ORDER BY registered_at,id", {rs,_ -> map(rs)}, hikeId)
    override fun save(registration: Registration) {
        db.update("""INSERT INTO registrations(id,hiker_id,hike_id,registered_at,status) VALUES (?,?,?,?,?)
           ON CONFLICT(id) DO UPDATE SET status=excluded.status""".trimIndent(),
            registration.id, registration.hikerId, registration.hikeId, registration.registeredAt, registration.status.name)
    }
}

@Component
class UuidRegistrationFactory : RegistrationFactory {
    override fun create(hikerId: UUID, hikeId: UUID, at: OffsetDateTime, status: RegistrationStatus) =
        Registration(UUID.randomUUID(), hikerId, hikeId, at, status)
}

@Repository
class JdbcTrailRepository(private val db: JdbcTemplate) : TrailRepository {
    private fun map(rs: ResultSet) = Trail(rs.getString("id"), rs.getString("name"), TrailDifficulty.valueOf(rs.getString("difficulty")),
        rs.getBoolean("hiking_allowed"), TrailSeason.valueOf(rs.getString("season")), rs.getString("meeting_point"),
        rs.getObject("lat") as Double?, rs.getObject("lon") as Double?, rs.getString("geojson"))
    override fun findById(id: String): Trail? = db.query("SELECT * FROM trails WHERE id=?", {rs,_ -> map(rs)}, id).firstOrNull()
    override fun findAll(): List<Trail> = db.query("SELECT * FROM trails ORDER BY name LIMIT 500", {rs,_ -> map(rs)})
    fun save(trail: Trail, source: String = "NCC") {
        db.update("""INSERT INTO trails(id,name,difficulty,hiking_allowed,season,meeting_point,lat,lon,geojson,source,synced_at)
          VALUES (?,?,?,?,?,?,?,?,?,?,now()) ON CONFLICT(id) DO UPDATE SET
          name=excluded.name,difficulty=excluded.difficulty,hiking_allowed=excluded.hiking_allowed,
          season=excluded.season,meeting_point=excluded.meeting_point,lat=excluded.lat,lon=excluded.lon,
          geojson=excluded.geojson,synced_at=now()""".trimIndent(), trail.id, trail.name,
            trail.difficulty.name, trail.hikingAllowed, trail.season.name, trail.meetingPoint, trail.lat, trail.lon, trail.geojson, source)
    }
}

@Component
class JdbcDomainEventPublisher(private val db: JdbcTemplate, private val mapper: ObjectMapper) : DomainEventPublisher {
    override fun publish(event: DomainEvent) {
        db.update("INSERT INTO event_log(aggregate_id,event_type,actor_id,occurred_at,payload) VALUES (?,?,?,?,?)",
            event.aggregateId, event.javaClass.simpleName, event.actorId, event.occurredAt, mapper.writeValueAsString(event))
    }
}

@Component
class SystemTimeProvider : TimeProvider {
    override fun now(): OffsetDateTime = OffsetDateTime.now(cairnZone)
}
