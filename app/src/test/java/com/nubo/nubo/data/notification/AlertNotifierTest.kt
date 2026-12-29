package com.nubo.nubo.data.notification

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import com.nubo.nubo.domain.model.AlertLevel
import com.nubo.nubo.domain.model.AlertType
import com.nubo.nubo.domain.model.WeatherAlert
import com.nubo.nubo.domain.weather.AlertKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** La notificación lleva a su ciudad y a su aviso. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlertNotifierTest {

    private val app: Application = RuntimeEnvironment.getApplication()

    @Test
    fun `cada notificacion lleva lo suyo`() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val alert = WeatherAlert(
            "naranja", "", "", "", "", "", null, null, "", publishedType = AlertType.WIND,
        )
        AlertNotifier(app).notify("om:1", "A Coruña", alert, "a")
        AlertNotifier(app).notify("geo:43.3671,-8.4199", "Casa", alert, "b")

        val targets = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
            .map { AlertNotifier.targetOf(shadowOf(it.contentIntent).savedIntent) }

        val key = AlertKey(AlertType.WIND, AlertLevel.ORANGE)
        assertEquals(setOf("om:1" to key, "geo:43.37,-8.42" to key), targets.toSet())
    }

    @Test
    fun `el grupo de la ciudad lleva al ultimo aviso`() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        fun alert(level: String) =
            WeatherAlert(level, "", "", "", "", "", null, null, "", publishedType = AlertType.WIND)
        AlertNotifier(app).notify("om:1", "A Coruña", alert("amarillo"), "a")
        AlertNotifier(app).notify("om:1", "A Coruña", alert("rojo"), "b")

        val shown = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
        val summary = shown.single { it.flags and Notification.FLAG_GROUP_SUMMARY != 0 }
        assertEquals(3, shown.size)
        assertEquals(setOf("om:1"), shown.map { it.group }.toSet())
        assertEquals(
            "om:1" to AlertKey(AlertType.WIND, AlertLevel.RED),
            AlertNotifier.targetOf(shadowOf(summary.contentIntent).savedIntent),
        )
    }

    @Test
    fun `un intent ajeno no abre nada`() {
        assertNull(AlertNotifier.targetOf(Intent()))
        assertNull(
            AlertNotifier.targetOf(
                Intent().putExtra("com.nubo.nubo.CITY", "om:1").putExtra("com.nubo.nubo.ALERT_TYPE", "OTRO"),
            ),
        )
    }
}
