package ug.bweranyangi.server.common

import java.time.LocalDate
import java.time.ZoneId

/**
 * The school's own clock. The server may run in UTC (Cloud Run does), three hours behind Uganda: between
 * 9 pm and midnight UTC it is already the next day at school, so every "today" comes from here.
 */
object SchoolTime {
    val ZONE: ZoneId = ZoneId.of("Africa/Kampala")

    fun today(): LocalDate = LocalDate.now(ZONE)
}
