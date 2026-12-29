package com.nubo.nubo.ui.weather

import android.content.res.Resources
import com.nubo.nubo.R
import com.nubo.nubo.domain.model.CityError
import com.nubo.nubo.ui.components.describe

/** Un fallo puntual que se cuenta una vez, sin quitar de la pantalla lo que haya. */
sealed interface UserMessage {

    /** [cities] son las que han fallado; vacía si han sido todas. */
    data class RefreshFailed(val error: CityError, val cities: List<String> = emptyList()) : UserMessage

    data class LocationFailed(val error: CityError) : UserMessage
}

fun UserMessage.text(resources: Resources): String = when (this) {
    is UserMessage.LocationFailed -> error.describe(resources)
    is UserMessage.RefreshFailed ->
        if (cities.isEmpty()) {
            resources.getString(R.string.refresh_failed, error.describe(resources))
        } else {
            resources.getString(R.string.refresh_failed_some, cities.joinToString(), error.describe(resources))
        }
}
