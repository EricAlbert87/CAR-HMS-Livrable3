package ca.uottawa.seg3102.carhms.application.services

import ca.uottawa.seg3102.carhms.application.dtos.queries.*
import ca.uottawa.seg3102.carhms.application.queries.ApplicationQueries
import ca.uottawa.seg3102.carhms.application.queries.HikeScheduling
import ca.uottawa.seg3102.carhms.application.queries.MemberView
import ca.uottawa.seg3102.carhms.application.usecases.UpdateHiker
import ca.uottawa.seg3102.carhms.domain.members.MembershipStatus
import ca.uottawa.seg3102.carhms.domain.trails.TrailDifficulty
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.util.UUID

data class OutboxStatus(val id:Long,val recipient:String,val subject:String,val attempts:Int,
    val sentAt:String?,val lastError:String?)
interface AdministrationPort {
    fun memberIds():List<UUID>
    fun createInvitation(code:String)
    fun outbox():List<OutboxStatus>
    fun syncTrails():Int
    fun simulateWeatherOutage(enabled:Boolean)
}

@Service
class AdministrationService(private val queries:ApplicationQueries,private val update:UpdateHiker,
    private val jobs:HikeScheduling,private val infrastructure:AdministrationPort) {
    fun members():List<MemberView> = infrastructure.memberIds().map { queries.profile(it) }
    @Transactional
    fun membership(actorId:UUID,id:UUID,status:MembershipStatus) =
        update.updateMembershipStatus(UpdateMembershipStatusQuery(actorId,id,status))
    @Transactional
    fun approve(actorId:UUID,id:UUID,number:String,issued:LocalDate,expires:LocalDate,difficulty:TrailDifficulty) =
        update.approveOrganizer(ApproveOrganizerQuery(actorId,id,number,issued,expires,difficulty))
    @Transactional
    fun invite(code:String):String {
        require(code.matches(Regex("[A-Z0-9-]{8,80}"))) { "Code d'invitation invalide" }
        infrastructure.createInvitation(code); return code
    }
    fun report(trailId:String,from:LocalDate,to:LocalDate) = queries.report(trailId,from,to)
    fun hikes(actorId:UUID) = queries.browse(actorId,true)
    fun close() = jobs.closeEligible()
    fun reminders():List<Map<String,String>> = jobs.upcomingTomorrow().map { id ->
        try { mapOf("id" to id.toString(),"rappels" to jobs.sendOne(id).toString()) }
        catch(e:Exception) { mapOf("id" to id.toString(),"erreur" to (e.message?:"échec")) }
    }
    fun sync():Int = infrastructure.syncTrails()
    fun weatherOutage(enabled:Boolean) = infrastructure.simulateWeatherOutage(enabled)
    fun outbox() = infrastructure.outbox()
}
