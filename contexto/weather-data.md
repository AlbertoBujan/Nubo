# Datos de previsión: Open-Meteo, geocodificación y red

**Aplica a:** `…/data/remote/OpenMeteoApi.kt`, `…/data/remote/AirQualityApi.kt`, `…/data/remote/GeocodingApi.kt`, `…/data/remote/ReverseGeocodingApi.kt`, `…/data/remote/ApiLanguage.kt`, `…/data/remote/HttpClient.kt`, `…/data/repository/**`, `…/domain/model/HourlyForecast.kt`, `…/domain/model/DailyForecast.kt`, `…/domain/model/AirQualityForecast.kt`, `…/domain/weather/DailyCodeAggregator.kt`  (`…/` = `app/src/main/java/com/nubo/nubo/`)

- `data/remote/OpenMeteoApi.kt` — one call returns hourly + daily. The request asks for the full seven days; the **hourly list is capped at `HourlyForecast.MAX_HOURS` (24)** when parsed, because past the day the hour-by-hour detail says nothing the daily summary does not. `DailyForecast` keeps all seven days: it aggregates the raw `hourly` block of the JSON itself, not that capped list, so trimming does not weaken the daily icons. `apparent_temperature` and `uv_index` ride along in this same request — they feed the conditions card at no network cost. Returns the **raw JSON**, which is what gets cached: **the cache never stores parsed models**, so it survives model changes.
- `data/remote/AirQualityApi.kt` — European AQI from Open-Meteo's **separate** air-quality endpoint, so it is a second request per location. It is fired in parallel with the forecast inside `WeatherRepositoryImpl` (chaining them would double every refresh for a secondary figure) and its failure is swallowed: the forecast still lands and the tile shows a dash, the same contract as alerts outside Spain. Seven days of hourly index are asked for, because the daily rows aggregate it; the model runs out around the fifth.
- `data/remote/GeocodingApi.kt` — Open-Meteo geocoding, free and keyless. The source of every new location: name, country, region, coordinates and IANA time zone. Ids are prefixed `om:` so they can never be confused with a legacy INE code.
- `data/remote/ReverseGeocodingApi.kt` — BigDataCloud, for the "my location" button. Open-Meteo geocodes forward only. Ids are `geo:lat,lon` rounded to 4 decimals so tapping twice does not create duplicates.
- `data/remote/MarineApi.kt` — Open-Meteo's marine endpoint, asked once per location and only to know whether there is sea nearby: inland it answers with a null wave height. See `landscape.md`.
- `domain/weather/DailyCodeAggregator.kt` — recomputes the daily icon from the hourly codes. Open-Meteo's `daily.weather_code` is the *most significant* phenomenon of the day, not the most durable, which made the icon systematically pessimistic.
- The air-quality series is stored and re-read like the forecast, **as an hourly series and not as a single "current" value**: the cache keeps the raw JSON, so hours later the current hour has to be picked again. One stored "now" value would be served stale while the temperature beside it stayed correct.
- The language asked of the geocoding APIs comes from `apiLanguage()`, capped at the languages the app declares. It is not `Locale.getDefault()` verbatim because the admin-name trimming in `GeocodingApi` is hand-written for Spanish and English forms only; asking for a language nobody has pruned would show the long official names in full.

## Red y errores

- `data/remote/HttpClient.kt` centraliza los reintentos (3, con espera creciente desde 500 ms). Distingue el 429 de AEMET de un error de red y no reintenta los 4xx que no van a cambiar: úsalo antes de escribir otro reintento.
- Los errores se tipan en la capa de datos (`OpenMeteoException`, `LocationException`) y llegan a la UI como `ErrorReason`, nunca como frase; el ViewModel solo decide cómo mostrarlos.
- Los servicios devuelven datos o lanzan errores tipados; no tocan la UI ni navegan.
- La caché guarda el JSON crudo por ubicación en DataStore y hoy no tiene caducidad. Si se añade una, el plazo va en una constante con nombre, no como número suelto.
- AEMET limita el ritmo de peticiones: no vuelvas a pedir los avisos de un área en cada recomposición o refresco encadenado.
- Para simular red degradada en tests está `okhttp-mockwebserver`.
