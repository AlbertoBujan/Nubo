package com.nubo.nubo.domain.weather

import com.nubo.nubo.domain.model.HourlyForecast
import com.nubo.nubo.domain.model.RainStep
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime

/** Cuándo empieza o para de llover en las próximas dos horas, con la precisión que dé el dato. */
sealed interface RainOutlook {
    /** Si lo que cae es nieve. */
    val snow: Boolean

    /** Con dato de 15 minutos. [minutes] va redondeado; 0 es que está al caer. */
    data class StartsIn(val minutes: Int, override val snow: Boolean) : RainOutlook
    data class StopsIn(val minutes: Int, override val snow: Boolean) : RainOutlook

    /** Con dato horario. */
    data class StartsAt(val at: ZonedDateTime, override val snow: Boolean) : RainOutlook

    /** Con dato horario, y la hora con lluvia es la que está en curso: acaba en [at]. */
    data class StartsBefore(val at: ZonedDateTime, override val snow: Boolean) : RainOutlook
    data class StopsAt(val at: ZonedDateTime, override val snow: Boolean) : RainOutlook
}

/**
 * Lo que hay que decir de la lluvia, o nulo si nada.
 *
 * Mandan los cuartos de hora de [steps], también cuando dicen que no llueve; las
 * horas de [hourly] solo cuentan si aquellos no cubren las dos horas. [wetNow] es
 * lo que dice la cabecera, que sale de otro modelo: si no concuerdan se calla,
 * para no anunciar que para lo que no se ve caer, ni que empieza lo que ya cae.
 */
fun rainOutlook(
    steps: List<RainStep>,
    hourly: List<HourlyForecast>,
    now: Instant,
    wetNow: Boolean,
): RainOutlook? {
    val ahead = steps.filter { it.end > now }.sortedBy { it.end }
    return if (ahead.covers(now)) fromSteps(ahead, now, wetNow) else fromHours(hourly, now, wetNow)
}

private fun List<RainStep>.covers(now: Instant): Boolean {
    val needed = takeWhile { it.start < now.plus(HORIZON) }
    return needed.isNotEmpty() &&
        needed.first().start <= now &&
        needed.last().end >= now.plus(HORIZON) &&
        needed.zipWithNext().all { (a, b) -> a.end == b.start }
}

private fun fromSteps(ahead: List<RainStep>, now: Instant, wetNow: Boolean): RainOutlook? {
    val current = ahead.first()
    if (wetNow) {
        if (!current.isWet) return null
        // Un solo cuarto de hora seco es una pausa: para eso no compensa esperar.
        val stop = ahead.zipWithNext().firstOrNull { (a, b) -> a.end == b.start && !a.isWet && !b.isWet }?.first
            ?.takeIf { it.start < now.plus(HORIZON) }
            ?: return null
        return RainOutlook.StopsIn(roundedMinutes(now, stop.start).coerceAtLeast(STEP_MINUTES), current.snow)
    }
    if (current.isWet) return null
    val start = ahead.firstOrNull { it.isWet }?.takeIf { it.start < now.plus(HORIZON) } ?: return null
    return RainOutlook.StartsIn(roundedMinutes(now, start.start), start.snow)
}

private fun fromHours(hourly: List<HourlyForecast>, now: Instant, wetNow: Boolean): RainOutlook? {
    // La lluvia de una hora es la caída en los sesenta minutos anteriores.
    val ahead = hourly.filter {
        val end = it.dateTime.toInstant()
        end > now && end.minus(HOUR) < now.plus(HORIZON)
    }
    val current = ahead.firstOrNull()?.takeIf { it.dateTime.toInstant() <= now.plus(HOUR) } ?: return null
    if (wetNow) {
        if (!current.isWet) return null
        val stop = ahead.firstOrNull { (it.precipitation ?: return null) < WET_MM } ?: return null
        return RainOutlook.StopsAt(stop.dateTime.minus(HOUR), current.isSnow)
    }
    if (current.isWet) return RainOutlook.StartsBefore(current.dateTime, current.isSnow)
    val start = ahead.firstOrNull { it.isWet } ?: return null
    return RainOutlook.StartsAt(start.dateTime.minus(HOUR), start.isSnow)
}

/** De cuarto en cuarto de hora, y desde la hora, de media en media: más lejos se afina menos. */
private fun roundedMinutes(now: Instant, moment: Instant): Int {
    val minutes = Duration.between(now, moment).seconds.coerceAtLeast(0) / 60.0
    fun nearest(step: Int) = ((minutes / step) + 0.5).toInt() * step
    return nearest(STEP_MINUTES).takeIf { it < 60 } ?: nearest(30)
}

private val RainStep.isWet get() = precipitation >= WET_MM

/** Una hora es menos fina: además de agua se le pide que sea probable. */
private val HourlyForecast.isWet
    get() = (precipitation ?: 0.0) >= WET_MM && (precipitationProbability ?: 0) >= LIKELY_PERCENT

private val HourlyForecast.isSnow get() = WeatherCodeGroup.fromCode(skyStateCode).hasSnow

private val HORIZON: Duration = Duration.ofHours(2)
private val HOUR: Duration = Duration.ofHours(1)
private const val STEP_MINUTES = 15
private const val WET_MM = 0.1
private const val LIKELY_PERCENT = 50
