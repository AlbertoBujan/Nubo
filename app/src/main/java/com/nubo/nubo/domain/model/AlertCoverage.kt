package com.nubo.nubo.domain.model

/**
 * Países de los que MeteoAlarm publica avisos, además de España.
 *
 * España también está en MeteoAlarm, pero los suyos se piden a AEMET, que es
 * quien los emite. Israel no es europeo y publica ahí igualmente.
 */
val METEOALARM_COUNTRIES: Set<String> = setOf(
    "AD", "AT", "BA", "BE", "BG", "CH", "CY", "CZ", "DE", "DK", "EE", "FI", "FR",
    "GB", "GR", "HR", "HU", "IE", "IL", "IS", "IT", "LT", "LU", "LV", "MD", "ME",
    "MK", "MT", "NL", "NO", "PL", "PT", "RO", "RS", "SE", "SI", "SK", "UA",
)

/** Si le corresponden avisos de MeteoAlarm. */
val SavedLocation.isInMeteoAlarm: Boolean get() = countryCode in METEOALARM_COUNTRIES

/** Si hay alguna fuente de avisos para esta ciudad. */
val SavedLocation.hasAlertSource: Boolean get() = isInSpain || isInMeteoAlarm
