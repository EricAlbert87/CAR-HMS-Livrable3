package ca.uottawa.seg3102.carhms.infrastructure.persistence

import ca.uottawa.seg3102.carhms.application.services.AdministrationPort
import ca.uottawa.seg3102.carhms.application.services.OutboxStatus
import ca.uottawa.seg3102.carhms.infrastructure.external.NccCatalogSync
import ca.uottawa.seg3102.carhms.infrastructure.external.OpenMeteoWeather
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class JdbcAdministration(private val db:JdbcTemplate,private val ncc:NccCatalogSync,
    private val weather:OpenMeteoWeather):AdministrationPort {
    override fun memberIds() = db.query("SELECT id FROM members ORDER BY full_name", {rs,_ -> rs.getObject(1,UUID::class.java)})
    override fun createInvitation(code:String) { db.update("INSERT INTO invitation_codes(code) VALUES (?)",code) }
    override fun outbox():List<OutboxStatus> = db.query("""SELECT id,recipient,subject,sent_at,attempts,last_error
      FROM notification_outbox ORDER BY id DESC LIMIT 70""".trimIndent(), {rs,_ ->
        OutboxStatus(rs.getLong("id"),rs.getString("recipient"),rs.getString("subject"),rs.getInt("attempts"),
            rs.getString("sent_at"),rs.getString("last_error"))
    })
    override fun syncTrails():Int = ncc.sync()
    override fun simulateWeatherOutage(enabled:Boolean) { weather.demoOutage=enabled }
}
