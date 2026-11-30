package ca.uottawa.seg3102.carhms.infrastructure.scheduled

import ca.uottawa.seg3102.carhms.application.queries.HikeScheduling
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class BackgroundJobs(private val jobs:HikeScheduling,private val db:JdbcTemplate) {
    private val log=LoggerFactory.getLogger(javaClass)
    @Scheduled(cron="0 * * * * *",zone="America/Toronto")
    fun closeHikes() { try { jobs.closeEligible() } catch(e:Exception) { log.warn("Fermeture planifiée : {}",e.message) } }

    @Scheduled(cron="0 0 7 * * *",zone="America/Toronto")
    fun dailyReminders() {
        jobs.upcomingTomorrow().forEach { id ->
            try {
                if(db.update("INSERT INTO reminder_runs(hike_id) VALUES (?) ON CONFLICT DO NOTHING",id)==1) {
                    try { jobs.sendOne(id) }
                    catch(e:Exception) {
                        db.update("DELETE FROM reminder_runs WHERE hike_id=?",id)
                        throw e
                    }
                }
            } catch(e:Exception) { log.warn("Rappel planifié {} : {}",id,e.message) }
        }
    }
}
