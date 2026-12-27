# Contexto de Nubo

Detalle del proyecto por tema. Al empezar una tarea, lee solo los ficheros de los temas que toca la tarea, no todos. Si una tarea toca un tema que no está en la tabla, añádelo aquí con su fichero.

| Tema | Fichero | Léelo cuando... |
|---|---|---|
| Previsión, geocodificación y red | [weather-data.md](weather-data.md) | toques la descarga o el parseo de Open-Meteo, la calidad del aire, la búsqueda o el "mi ubicación", la caché o los reintentos de `HttpClient` |
| AEMET | [aemet.md](aemet.md) | toques avisos de AEMET (CAP, zonas de aviso, costeros), el maestro de municipios o la clave que caduca (`AemetKeyring`, `aemet-key.json`), o los avisos dejen de salir |
| Datos locales | [local-data.md](local-data.md) | toques DataStore, las ciudades guardadas (ids, orden), la migración desde Flutter o una preferencia guardada |
| Zonas horarias | [time-zones.md](time-zones.md) | compares una hora con «ahora», o toques la fase del sol, «Hoy» o la caducidad de un aviso |
| Idiomas y textos | [i18n.md](i18n.md) | añadas o cambies un texto visible, un formato de fecha, un error o un enum de `domain/` que se muestre |
| Sol y luna | [astro.md](astro.md) | toques `domain/astro/`, la tarjeta de sol y luna, la fase lunar o su icono |
| Hora a hora y días | [hourly-daily.md](hourly-daily.md) | toques el carrusel horario, su gesto o su gráfica, o las filas de días |
| Animación de datos | [data-animation.md](data-animation.md) | toques el conteo de cifras (`CountUp`), el trazado de la curva o el relleno de las barras |
| Pantalla principal | [weather-screen.md](weather-screen.md) | toques la cabecera que se pliega, el paso entre ciudades, el reinicio de una página |
| Paisaje del fondo | [landscape.md](landscape.md) | toques el fondo ilustrado o el clásico, la luna, la lluvia o la nieve, el alto de la cabecera, o cómo se detecta y se elige el paisaje de una ciudad |
| Avisos en la cabecera | [alerts-header.md](alerts-header.md) | toques los cuadros de aviso de la cabecera, cómo se agrupan o su animación al abrirse |
| Avisos en los días | [alerts-days.md](alerts-days.md) | toques la franja de color o los discos de aviso de las filas de días |
| Notificaciones | [alerts-notifications.md](alerts-notifications.md) | toques las notificaciones de avisos o su permiso |
| Resto de la interfaz | [ui.md](ui.md) | toques tarjetas, efectos de lluvia y nieve del fondo clásico, iconos, tamaño de la interfaz, vibración, el cajón de ciudades o las unidades |
| Ajustes y segundo plano | [settings-background.md](settings-background.md) | toques el panel de ajustes, la comprobación de actualizaciones o el refresco periódico (`BackgroundUpdateWorker`) |
| Tests | [tests.md](tests.md) | escribas o arregles tests |
| Release | [release.md](release.md) | prepares una versión, toques `deploy.sh`, la versión o el workflow de GitHub Actions |
| Seguridad | [security.md](security.md) | audites antes de una release o toques permisos, claves, firma o el manifest |
