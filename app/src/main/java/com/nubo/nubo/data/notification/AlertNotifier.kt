package com.nubo.nubo.data.notification

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.nubo.nubo.MainActivity
import com.nubo.nubo.R
import com.nubo.nubo.domain.model.AlertLevel
import com.nubo.nubo.domain.geo.coarseGeoIds
import com.nubo.nubo.domain.model.AlertType
import com.nubo.nubo.domain.model.WeatherAlert
import com.nubo.nubo.domain.weather.AlertKey
import com.nubo.nubo.ui.components.labelRes

/**
 * Anuncia un aviso meteorológico en la barra de notificaciones.
 *
 * Vive fuera de la interfaz porque quien lo usa es la tarea de fondo, que corre
 * con la app cerrada. Sí lee los textos de recursos: la regla de que el dominio
 * no guarda texto sigue en pie —el aviso llega aquí como enums— pero traducirlo
 * hay que hacerlo en algún sitio, y este ya tiene un `Context`.
 */
class AlertNotifier(private val context: Context) {

    /**
     * El sistema puede bloquearlas aunque el ajuste esté encendido: por el
     * permiso, por las notificaciones de la app o por el canal. Publicar así no
     * lanza, simplemente no aparece nada, así que se comprueba antes para no dar
     * por anunciado lo que nadie ha visto.
     */
    fun canNotify(): Boolean {
        val permitted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        val manager = NotificationManagerCompat.from(context)
        if (!permitted || !manager.areNotificationsEnabled()) return false

        // Sin canal todavía no hay nada silenciado: se crea al publicar.
        val channel = manager.getNotificationChannelCompat(CHANNEL_ID) ?: return true
        return channel.importance != NotificationManagerCompat.IMPORTANCE_NONE
    }

    // El permiso se comprueba en `canNotify()`, justo debajo; lint no sigue la
    // llamada a través del método y pide verlo en la misma función.
    @SuppressLint("MissingPermission")
    fun notify(locationId: String, cityName: String, alert: WeatherAlert, key: String) {
        if (!canNotify()) return

        ensureChannel()

        val level = context.getString(alert.level.labelRes)
        val family = context.getString(alert.type.labelRes)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CITY, locationId)
            putExtra(EXTRA_TYPE, alert.type.name)
            putExtra(EXTRA_LEVEL, alert.level.name)
        }
        val pending = PendingIntent.getActivity(
            context,
            key.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_alert)
            .setColor(accentOf(alert.level))
            .setContentTitle(context.getString(R.string.alert_notification_title, family, cityName))
            .setContentText(context.getString(R.string.alert_notification_text, level))
            // El titular de AEMET es una frase larga; plegado se corta, pero
            // desplegando la notificación se lee entero sin abrir la app.
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.headline.ifBlank { alert.event }))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setGroup(locationId)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)

        // Un grupo por ciudad, con su resumen. Sin él, Android junta las que haya a
        // su manera, y tocar ese grupo abre la app sin decir qué aviso era.
        NotificationManagerCompat.from(context).run {
            notify(key.hashCode(), builder.build())
            notify(locationId, SUMMARY_ID, builder.setGroupSummary(true).build())
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.alert_notifications),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.alert_notifications_channel)
        }
        context.getSystemService(NotificationManager::class.java)
            ?.createNotificationChannel(channel)
    }

    private fun accentOf(level: AlertLevel): Int = when (level) {
        AlertLevel.YELLOW -> 0xFFFFC107.toInt()
        AlertLevel.ORANGE -> 0xFFFF9800.toInt()
        AlertLevel.RED -> 0xFFE53935.toInt()
    }

    companion object {
        private const val CHANNEL_ID = "weather_alerts"
        private const val SUMMARY_ID = 0
        private const val EXTRA_CITY = "com.nubo.nubo.CITY"
        private const val EXTRA_TYPE = "com.nubo.nubo.ALERT_TYPE"
        private const val EXTRA_LEVEL = "com.nubo.nubo.ALERT_LEVEL"

        /**
         * La ciudad y el aviso de la notificación que ha abierto la app, o nulo.
         *
         * La actividad es pública y cualquiera puede mandarle un `Intent`: lo que
         * no se reconozca se ignora.
         */
        fun targetOf(intent: Intent): Pair<String, AlertKey>? {
            val city = intent.getStringExtra(EXTRA_CITY) ?: return null
            val type = AlertType.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_TYPE) }
            val level = AlertLevel.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_LEVEL) }
            if (type == null || level == null) return null
            // La pudo publicar la tarea de fondo antes de que la app renombrara la ciudad.
            return coarseGeoIds(city) to AlertKey(type, level)
        }
    }
}
