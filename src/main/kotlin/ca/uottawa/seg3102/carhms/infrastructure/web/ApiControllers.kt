package ca.uottawa.seg3102.carhms.infrastructure.web

import ca.uottawa.seg3102.carhms.application.dtos.queries.*
import ca.uottawa.seg3102.carhms.application.queries.ApplicationQueries
import ca.uottawa.seg3102.carhms.application.queries.HikeScheduling
import ca.uottawa.seg3102.carhms.application.usecases.*
import ca.uottawa.seg3102.carhms.domain.members.MembershipStatus
import ca.uottawa.seg3102.carhms.domain.members.SkillLevel
import ca.uottawa.seg3102.carhms.domain.trails.TrailDifficulty
import ca.uottawa.seg3102.carhms.infrastructure.auth.CurrentActor
import ca.uottawa.seg3102.carhms.infrastructure.external.NccCatalogSync
import ca.uottawa.seg3102.carhms.infrastructure.external.OpenMeteoWeather
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException
import org.springframework.dao.DataIntegrityViolationException
import java.time.LocalDate
import java.util.UUID

@RestController
@RequestMapping("/api")
class PublicAndMemberController(
    private val queries: ApplicationQueries, private val actor: CurrentActor,
    private val register: RegisterHiker,private val signup: SignUpForHike,
    private val cancelSignup: CancelSignUp,private val update: UpdateHiker,
    private val create: CreateHike,private val cancelHike: CancelHike
) {
    @GetMapping("/trails") fun trails() = queries.trailList()
    @GetMapping("/hikes") fun hikes() = queries.browse(null)
    @GetMapping("/hikes/{id}") fun hike(@PathVariable id:UUID) = queries.one(id,null)
    @PostMapping("/hikers/register") fun register(@RequestBody data:RegisterHikerQuery) = mapOf("id" to register.register(data))
    @GetMapping("/hikers/me") fun myProfile() = queries.profile(actor.id())
    @PutMapping("/hikers/me") fun editProfile(@RequestBody body:UpdateOwnProfile) {
        val id=actor.id()
        update.updateProfile(UpdateHikerProfileQuery(id,id,body.fullName,body.telephone,body.address,
            body.emergencyContactName,body.emergencyContactPhone,body.skillLevel))
    }
    @PostMapping("/hikes/{id}/signups") fun signUp(@PathVariable id:UUID) = signup.signUp(SignUpForHikeQuery(actor.id(),id))
    @GetMapping("/my/registrations") fun myRegistrations() = queries.ownRegistrations(actor.id())
    @DeleteMapping("/my/registrations/{id}") fun cancelRegistration(@PathVariable id:UUID) = cancelSignup.cancel(CancelSignUpQuery(actor.id(),id))
    @PreAuthorize("hasAnyAuthority('ORGANIZER','ADMINISTRATOR')")
    @GetMapping("/my/hikes") fun myHikes() = queries.ownHikes(actor.id())
    @PreAuthorize("hasAnyAuthority('ORGANIZER','ADMINISTRATOR')")
    @PostMapping("/hikes") fun createHike(@RequestBody body:CreateHikeRequest): Map<String,UUID> =
        mapOf("id" to create.create(CreateHikeQuery(actor.id(),body.title,body.description,body.trailId,body.startAt,
            body.durationMinutes,body.deadline,body.capacity,body.meetingLat,body.meetingLon)))
    @PreAuthorize("hasAnyAuthority('ORGANIZER','ADMINISTRATOR')")
    @PostMapping("/hikes/{id}/cancel") fun cancelHike(@PathVariable id:UUID,@RequestBody request:CancelHikeRequest) =
        cancelHike.cancel(CancelHikeQuery(id,actor.id(),request.reason))
}

data class UpdateOwnProfile(val fullName:String,val telephone:String,val address:String,
    val emergencyContactName:String,val emergencyContactPhone:String,val skillLevel:SkillLevel)
data class CreateHikeRequest(val title:String,val description:String,val trailId:String,
    val startAt:java.time.OffsetDateTime,val durationMinutes:Int,
    val deadline:java.time.OffsetDateTime,val capacity:Int,
    val meetingLat:Double?=null,val meetingLon:Double?=null)
data class CancelHikeRequest(val reason:String)
data class MembershipChange(val status:MembershipStatus)
data class OrganizerApproval(val certificateNumber:String,val issueDate:LocalDate,
    val expirationDate:LocalDate,val maximumDifficulty:TrailDifficulty)
data class InvitationRequest(val code:String)

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasAuthority('ADMINISTRATOR')")
class AdminController(private val admin:ca.uottawa.seg3102.carhms.application.services.AdministrationService,
    private val actor:CurrentActor) {
    @GetMapping("/members") fun members() = admin.members()
    @PutMapping("/members/{id}/membership") fun membership(@PathVariable id:UUID,@RequestBody req:MembershipChange) =
        admin.membership(actor.id(),id,req.status)
    @PostMapping("/members/{id}/organizer") fun approve(@PathVariable id:UUID,@RequestBody req:OrganizerApproval) =
        admin.approve(actor.id(),id,req.certificateNumber,req.issueDate,req.expirationDate,req.maximumDifficulty)
    @PostMapping("/invitations") fun invitation(@RequestBody req:InvitationRequest):Map<String,String> =
        mapOf("code" to admin.invite(req.code))
    @GetMapping("/hikes") fun allHikes() = admin.hikes(actor.id())
    @GetMapping("/report") fun report(@RequestParam trailId:String,@RequestParam from:LocalDate,@RequestParam to:LocalDate) = admin.report(trailId,from,to)
    @PostMapping("/jobs/close") fun close() = mapOf("fermees" to admin.close())
    @PostMapping("/jobs/remind") fun remind():Map<String,Any> = mapOf("randonnées" to admin.reminders())
    @PostMapping("/trails/sync") fun syncTrails() = mapOf("segmentsImportes" to admin.sync())
    @PostMapping("/weather/outage") fun weatherOutage(@RequestParam enabled:Boolean):Map<String,Boolean> {
        admin.weatherOutage(enabled); return mapOf("simulationIndisponibilite" to enabled)
    }
    @GetMapping("/outbox") fun outbox() = admin.outbox()
}

@RestControllerAdvice
class ApiErrors {
    @ExceptionHandler(IllegalArgumentException::class,IllegalStateException::class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    fun invalid(e:Exception) = mapOf("erreur" to (e.message?:"Données invalides"))
    @ExceptionHandler(DataIntegrityViolationException::class)
    @ResponseStatus(HttpStatus.CONFLICT)
    fun conflict(e:Exception) = mapOf("erreur" to "Opération conflictuelle ou déjà effectuée")
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException::class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    fun forbidden(e:Exception) = mapOf("erreur" to "Accès non autorisé")
}
