package com.nubo.nubo.domain.weather

import com.nubo.nubo.domain.model.WeatherAlert
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** Lo que más importa de un aviso ahora mismo: cuánto falta para que empiece o cuándo acaba. */
sealed interface AlertTiming {
    /** [unit] es minutos, horas o días. */
    data class StartsIn(val amount: Int, val unit: ChronoUnit) : AlertTiming

    /** [daysAhead] es 0 si acaba hoy y 1 si acaba mañana. */
    data class EndsAt(val at: LocalDateTime, val daysAhead: Long) : AlertTiming
}

/**
 * Cuándo empieza o acaba [alert], o nulo si no lo dice o ya acabó.
 *
 * [now] va en la zona de la ciudad, que es la de las horas del aviso. Lo que
 * falta se mide entre instantes, para que un cambio de hora no lo descuadre.
 */
fun alertTiming(alert: WeatherAlert, now: ZonedDateTime): AlertTiming? {
    val seconds = alert.onset?.let { Duration.between(now, it.atZone(now.zone)).seconds } ?: 0
    if (seconds > 0) {
        // Hacia arriba: a treinta segundos de empezar, «en 0 min» sería raro.
        val minutes = ((seconds + 59) / 60).toInt()
        val days = daysUntil(alert.onset!!, now).toInt()
        return when {
            minutes < 60 -> AlertTiming.StartsIn(minutes, ChronoUnit.MINUTES)
            // El día que se atrasa la hora tiene 25: pueden faltar 24 sin cambiar de fecha.
            minutes < 24 * 60 || days == 0 -> AlertTiming.StartsIn((minutes / 60.0).roundToInt(), ChronoUnit.HOURS)
            else -> AlertTiming.StartsIn(days, ChronoUnit.DAYS)
        }
    }
    val expires = alert.expires?.takeIf { alert.isActiveAt(now.toLocalDateTime()) } ?: return null
    return AlertTiming.EndsAt(expires, daysUntil(expires, now))
}

private fun daysUntil(moment: LocalDateTime, now: ZonedDateTime): Long =
    ChronoUnit.DAYS.between(now.toLocalDate(), moment.toLocalDate())
