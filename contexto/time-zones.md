# Zonas horarias

**Aplica a:** `…/domain/model/Zones.kt`, `…/domain/model/SavedLocation.kt`, `…/domain/weather/SunPhases.kt`, `…/domain/astro/**`, `…/ui/weather/WeatherUiState.kt` y cualquier comparación con «ahora»  (`…/` = `app/src/main/java/com/nubo/nubo/`)

Open-Meteo devuelve las horas ya en la zona de la ciudad (`timezone=auto`) y se leen como `LocalDateTime`. **Toda hora de la previsión, del sol o de un aviso se compara con el reloj de la ciudad.** Comparar una hora de la previsión con `LocalDateTime.now()` funciona solo si el móvil está en la misma zona: rompe «Ahora», «Hoy», el arco del sol y la caducidad de los avisos, también en Canarias.

- La UI compara con `CityWeather.nowThere`. La zona está en `SavedLocation.timeZone` y `CityWeather.timeZone`; `zoneOf()` cae a la del móvil en lugar de lanzar.
- **Manda el campo `timezone` de la respuesta de previsión**, no el de geocodificación: es la zona en que vienen las horas de esa misma respuesta. Se guarda en la ubicación en cada descarga.
- **`SunCalculator` y `MoonCalculator` reciben un `ZoneId` que por defecto es el del móvil.** Olvidarlo no da error, solo horas falsas: el amanecer de Tokio salía a las 22:08.
- **La fase del sol es de cada ciudad** (`CityWeather.sunPhase`, con `sunPhaseAt`) y no debe haber una global: al pasar de A Coruña a Toronto pintaba allí el azul de mediodía con las estrellas de Toronto encima.
- **Excepción: `lastUpdated`** se guarda con el reloj del móvil y `dataAge` lo compara con `LocalDateTime.now()`. Es correcto: mide cuánto hace de la descarga.
- Las horas de los avisos CAP también llevan la zona, para leerlos bien desde el extranjero.

`java.time` funciona con `minSdk 24` por el desugaring activado en `app/build.gradle.kts`.
