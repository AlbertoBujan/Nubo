# Nubo — el tiempo para Android

App meteorológica en Kotlin y Jetpack Compose. La previsión viene de Open-Meteo y funciona en todo el mundo; la búsqueda, de su API de geocodificación, y el botón «mi ubicación», de BigDataCloud. Los avisos son solo de España, de AEMET.

Sustituye a una app Flutter con el mismo paquete: quedan usuarios que actualizan desde ella, y su migración sigue viva (`contexto/local-data.md`).

## Contexto

Al empezar una tarea, abre `contexto/README.md` y lee solo los temas que toque.

## Comandos

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
./deploy.sh                      # publica una release: antes, contexto/release.md
```

Requiere JDK 17 y `sdk.dir` en `local.properties` (sin versionar).

## Arquitectura

`app/src/main/java/com/nubo/nubo/`: `data/remote`, `data/local` y `data/location` → `data/repository` (interfaces y su implementación) → `ui/weather/WeatherViewModel` → `ui/`. Un solo ViewModel expone un `StateFlow`; la persistencia es DataStore.

- **`domain/` no depende de Android.** Es lo que permite probarlo sin instrumentación, y por eso tampoco guarda textos (`contexto/i18n.md`).
- **Los datos de una ciudad viven en su entrada de `cities`**, nunca en un estado global: uno global recompone todas las páginas al deslizar y da tirones.
- **Las horas se comparan en la zona de la ciudad**, no en la del móvil (`contexto/time-zones.md`).
- Las dependencias se resuelven a mano en `di/ServiceLocator.kt`. Con un ViewModel y unos pocos servicios, Hilt no compensa; una librería nueva necesita un motivo que el código actual no cubra.
