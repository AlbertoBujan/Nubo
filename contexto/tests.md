# Tests de Nubo

**Aplica a:** `app/src/test/**`, `gradle/libs.versions.toml`

Estado: tests unitarios JVM en `app/src/test` (37 clases). Sin tests instrumentados ni de Compose todavía: es el hueco principal. Las pautas generales están en la skill `android-testing`; aquí solo lo propio de Nubo.

**Dependencias de test** (`gradle/libs.versions.toml`):
- `junit`, `kotlinx-coroutines-test`.
- `robolectric` — **necesario** para cualquier test que toque `org.json` o `XmlPullParser`, que en la JVM pura son stubs que lanzan. Fijar `@Config(sdk = [34])`: Robolectric aún no simula la API 36 del `targetSdk`.
- `okhttp-mockwebserver` — para simular respuestas HTTP reales.
- `androidx-ui-test-junit4` — Compose testing (aún sin usar).

**Los resultados no salen en la consola de Gradle**: leer `app/build/test-results/testDebugUnitTest/*.xml`.

## Qué sustituir en cada capa

| Clase a testear | Dependencia a sustituir |
|---|---|
| `WeatherViewModel` | `WeatherRepository`, `AlertRepository`, `LocationRepository`, `WeatherStorage` |
| `WeatherRepositoryImpl` | `OpenMeteoApi`, `LocationRepository` |
| `OpenMeteoApi` / `AemetApi` | `HttpClient` (o MockWebServer) |
| `AlertService` | `AemetApi` |

Las funciones de parseo (`parseCapAlerts`, `parseMaestro`) son `internal` justo para poder probarlas con una cadena literal, sin red.

## Casos límite propios

- Aviso CAP truncado seguido de otro válido: el segundo no debe perderse.
- Varios `<alert>` concatenados en un mismo cuerpo, y en varios idiomas.
- Aviso de nivel "verde", que en el CAP significa *no hay aviso*.
- Avisos costeros: zona + sufijo `C` (las fixtures deben usar códigos reales, no inventados; ver `aemet.md`).
- Municipio sin cobertura de avisos → lista vacía, nunca excepción; fallo de AEMET → se conserva lo guardado (`AlertsResult`).
- Open-Meteo devuelve 429 (se reintenta con espera creciente).
- Día sin horas restantes: el icono diario debe caer al código de la API.
- Noche polar y sol de medianoche: `SunCalculator` devuelve `null`.
- Ciudades en otra zona horaria y el día del cambio de hora.
- Migración desde Flutter: formato `<prefijo base64>!<json>` y variantes.

## Criterio

- Probar contra hechos, no contra la implementación: los tests de astronomía comprueban la duración del día en los solsticios y el mes sinódico, las unidades contra equivalencias conocidas (congelación, ebullición, -40), no valores copiados de la propia función.
- Prioridad pendiente: Compose tests de `HourlyView`, `DailyView`, `SunMoonCard`, `AlertBox`; después un instrumentado de arranque → añadir ciudad → deslizar.
