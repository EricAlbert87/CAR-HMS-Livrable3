package ca.uottawa.seg3102.carhms.application.queries

import ca.uottawa.seg3102.carhms.application.dtos.queries.BrowseHikesQuery
import ca.uottawa.seg3102.carhms.application.usecases.BrowseHikes
import ca.uottawa.seg3102.carhms.application.usecases.CloseHike
import ca.uottawa.seg3102.carhms.application.usecases.SendHikeReminder
import ca.uottawa.seg3102.carhms.application.dtos.queries.CloseHikeQuery
import ca.uottawa.seg3102.carhms.application.dtos.queries.SendHikeReminderQuery
import ca.uottawa.seg3102.carhms.domain.hikes.*
import ca.uottawa.seg3102.carhms.domain.members.*
import ca.uottawa.seg3102.carhms.domain.registrations.*
import ca.uottawa.seg3102.carhms.domain.reporting.*
import ca.uottawa.seg3102.carhms.domain.trails.*
import ca.uottawa.seg3102.carhms.domain.common.TimeProvider
import org.springframework.stereotype.Service
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

data class HikeView(val id:UUID,val title:String,val description:String,val organizerId:UUID,
    val organizerName:String,val trailId:String,val trailName:String,val difficulty:String,
    val startsAt:OffsetDateTime,val deadline:OffsetDateTime,val durationMinutes:Int,
    val capacity:Int,val places:Int,val status:String,val meetingLat:Double?,val meetingLon:Double?,
    val cancellationReason:String?,val eligible:Boolean?)
data class RegistrationView(val id:UUID,val hikeId:UUID,val hikeTitle:String,val startsAt:OffsetDateTime,
    val status:String,val registeredAt:OffsetDateTime,val waitPosition:Int?)
data class MemberView(val id:UUID,val email:String,val fullName:String,val telephone:String,
    val address:String,val birthDate:LocalDate,val emergencyContactName:String,val emergencyContactPhone:String,
    val skillLevel:String,val membership:String,val certificateNumber:String?,val certificateExpires:LocalDate?)
data class TrailView(val id:String,val name:String,val difficulty:String,val season:String,
    val lat:Double?,val lon:Double?,val geometry:String?,val meetingPoint:String)

@Service
class ApplicationQueries(private val hikes:HikeFacade,private val registrations:RegistrationFacade,
    private val members:MemberFacade,private val trails:TrailRepository,
    private val reports:ReportingFacade,private val clock:TimeProvider) {
    fun trailList():List<TrailView> = trails.findAll().filter { it.hikingAllowed }.map { trail ->
        TrailView(trail.id,trail.name,trail.difficulty.name,trail.season.name,trail.lat,trail.lon,trail.geojson,trail.meetingPoint)
    }
    private fun view(hike:Hike,viewer:UUID?):HikeView {
        val trail = trails.findById(hike.trailId) ?: throw IllegalArgumentException("Sentier manquant")
        val organizer=members.get(hike.organizerId)
        val eligible=viewer?.let { id ->
            val m=members.get(id)
            m.membership==MembershipStatus.ACTIVE && trail.difficulty.ordinal<=m.skillLevel.ordinal+1
        }
        return HikeView(hike.id,hike.title,hike.description,hike.organizerId,organizer.fullName,
            hike.trailId,trail.name,trail.difficulty.name,hike.startAt,hike.deadline,hike.durationMinutes,
            hike.capacity,registrations.freePlaces(hike),hike.status.name,hike.meetingLat?:trail.lat,
            hike.meetingLon?:trail.lon,hike.cancellationReason,eligible)
    }
    fun browse(viewer:UUID?,includeAll:Boolean=false):List<HikeView> = hikes.all().filter { h ->
        includeAll || ((h.status==HikeStatus.OPEN||h.status==HikeStatus.FULL) && h.startAt.isAfter(clock.now()))
    }.map { view(it,viewer) }
    fun one(id:UUID, viewer:UUID?, includeAll:Boolean=false):HikeView {
        val hike=hikes.get(id)
        if (!includeAll && hike.status!=HikeStatus.OPEN && hike.status!=HikeStatus.FULL)
            throw IllegalArgumentException("Randonnée non publique")
        return view(hike,viewer)
    }
    fun ownHikes(id:UUID):List<HikeView> = hikes.all().filter { it.organizerId==id }.map { view(it,id) }
    fun ownRegistrations(id:UUID):List<RegistrationView> = hikes.all().flatMap { hike ->
        val waiting=registrations.waiting(hike.id)
        registrations.forHike(hike.id).filter { it.hikerId==id }.map { reg ->
            RegistrationView(reg.id,hike.id,hike.title,hike.startAt,reg.status.name,reg.registeredAt,
                if(reg.status==RegistrationStatus.WAITLISTED) waiting.indexOfFirst { it.id==reg.id }+1 else null)
        }
    }
    fun profile(id:UUID):MemberView {
        val m=members.get(id)
        return MemberView(m.id,m.email,m.fullName,m.telephone,m.address,m.birthDate,
            m.emergencyName,m.emergencyPhone,m.skillLevel.name,m.membership.name,
            m.certificate?.number,m.certificate?.expiresAt)
    }
    fun report(trailId:String,from:LocalDate,to:LocalDate):TrailUsage = reports.usage(trailId,from,to)
}

@Service
class HikeScheduling(private val hikes:HikeFacade,private val clock:TimeProvider,
    private val closer:CloseHike,private val reminder:SendHikeReminder) {
    fun closeEligible():Int {
        var count=0
        hikes.all().filter { (it.status==HikeStatus.OPEN||it.status==HikeStatus.FULL) && !it.deadline.isAfter(clock.now()) }
            .forEach { try { closer.close(CloseHikeQuery(it.id));count++ } catch (_:Exception) {} }
        hikes.all().filter { it.status!=HikeStatus.CANCELLED && it.status!=HikeStatus.COMPLETED && it.startAt.isBefore(clock.now()) }
            .forEach { try { hikes.markCompleted(it.id) } catch (_:Exception) {} }
        return count
    }
    fun upcomingTomorrow():List<UUID> = hikes.all().filter {
        it.status!=HikeStatus.CANCELLED && it.startAt.toLocalDate()==clock.now().toLocalDate().plusDays(1)
    }.map { it.id }
    fun sendOne(hikeId:UUID):Int = reminder.send(SendHikeReminderQuery(hikeId))
}
