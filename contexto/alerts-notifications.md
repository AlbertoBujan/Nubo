# Notificaciones de avisos

**Aplica a:** `…/domain/weather/AlertNotifications.kt`, `…/data/notification/**`  (`…/` = `app/src/main/java/com/nubo/nubo/`)

Avisan de alertas nuevas de AEMET y vienen apagadas. El único sitio que descubre un aviso nuevo es `BackgroundUpdateWorker` (`settings-background.md`).

- **Identidad de un aviso:** AEMET no publica un id estable, así que se compone de dónde, qué, nivel y para cuándo. Incluir el vencimiento hace que un aviso prolongado cuente como nuevo y volver a descargar el mismo no.
- Las claves ya anunciadas se guardan en DataStore y se podan a las que siguen activas. **Solo se escriben si la notificación pudo publicarse**: registrar una que el sistema descartó la silenciaría para siempre.
- El vencimiento se juzga en la zona de la ciudad (`time-zones.md`).
- El interruptor no se enciende hasta que Android concede `POST_NOTIFICATIONS`. Tras un rechazo permanente el sistema deja de preguntar y devuelve un «no» silencioso; por eso hay un diálogo que lleva a los ajustes del sistema.
