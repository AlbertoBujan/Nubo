# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project overview

Nubo is an Android-only weather app, written in Kotlin with Jetpack Compose. Forecast data (current/hourly/daily) comes from Open-Meteo and works **worldwide**; location search comes from Open-Meteo's geocoding API, reverse geocoding (the "my location" button) from BigDataCloud. Weather warnings (avisos) are **Spain-only**, from AEMET's CAP/XML endpoint. State is a single `WeatherViewModel` exposing a `StateFlow`; persistence is DataStore Preferences.

The app was migrated from Flutter; v1.0.0 was the first native Kotlin release, succeeding v0.1.36. `main` is the Kotlin code and the only deployable branch.

## Commands

```bash
./gradlew testDebugUnitTest        # unit tests
./gradlew assembleDebug            # debug APK
./gradlew assembleRelease          # release APK (signed if key.properties exists)
./gradlew lintDebug                # Android lint
./gradlew :app:testDebugUnitTest --tests "*DailyCodeAggregatorTest*"   # single test class
```

Test results are XML under `app/build/test-results/`; the Gradle console output does not list individual tests.

Requires JDK 17+ (`local.properties` must point `sdk.dir` at the Android SDK).

### Release / deploy

`deploy.sh` does not bump anything — it reads `versionName` from `app/build.gradle.kts`, runs the tests, commits, tags `vX.Y.Z` and pushes the tag. That triggers `.github/workflows/release.yml`, which builds, signs with the keystore from the `SIGNING_KEY` secret, verifies the signature and publishes a GitHub Release, keeping only the latest 3.

So: bump `versionName` **and `versionCode`** in `app/build.gradle.kts` first, then run `./deploy.sh`. The script aborts if the tag already exists.

**`versionCode` must increase on every release.** The Flutter app shipped every version with `versionCode = 1` because `pubspec.yaml` never had a build number; Android needs it to go up to accept an update.

**Always test on an emulator/device before deploying.**

## Architecture

Layered under `app/src/main/java/com/nubo/nubo/`:

`data/remote` + `data/local` + `data/location` (raw HTTP, DataStore, GPS) → `data/repository` (interfaces + one `Impl`) → `ui/weather/WeatherViewModel` → `ui/weather` screens + `ui/components`.

Pure logic lives in `domain/` and has no Android dependencies, which is what makes it unit-testable without instrumentation.

Dependencies are resolved by hand in `di/ServiceLocator.kt` — no Hilt. One ViewModel and a handful of services do not justify an annotation processor.

### Time zones

Open-Meteo returns timestamps already in the location's time zone (`timezone=auto`), so they are parsed as `LocalDateTime`. Until v1.1.0 they were then compared against the **device** clock, which only works while the device and the location share a zone. That made "Ahora", "Hoy", the sun arc and alert expiry wrong for any foreign city — and it was already subtly wrong inside Spain, where the Canaries run an hour behind the mainland.

Every one of those comparisons now uses the **location's** zone:

- `CityWeather.sunPhase` is **per city**, computed with that city's clock through `sunPhaseAt`. There is no application-wide sun phase and there must not be one: when there was, sliding from A Coruña to Toronto painted Toronto with the midday blue and Toronto's stars on top of it — the gradient came from the global phase while the stars came from the location's own hourly code.

- `SavedLocation.timeZone` / `CityWeather.timeZone` carry it, and `CityWeather.nowThere` is what the UI compares against. `zoneOf()` in `domain/model/Zones.kt` falls back to the device zone rather than throwing.
- The authoritative value is the `timezone` field of the forecast response, not the one from geocoding: it is the zone the timestamps in *that* payload are expressed in. It is written back to the saved location on every fetch.
- `SunCalculator` and `MoonCalculator` take a `ZoneId` that **defaults to the device zone**. Forgetting to pass it is silent and wrong — it put Tokyo's sunrise at 22:08.
- CAP alert times get the zone too, so a Spanish warning reads correctly from abroad.

Adding a new place that compares a forecast timestamp to `LocalDateTime.now()` reintroduces the bug.

`java.time` works on `minSdk 24` thanks to core library desugaring, enabled in `app/build.gradle.kts`.

## Gotchas

- **The UI is translated.** `values/` is English — it is the fallback for every locale without its own folder, so it is the base — and `values-es/` is Spanish, the language the app was written in. `res/xml/locales_config.xml` declares both so Android offers the per-app language picker.
- Date formatters take **no explicit locale**, and that is deliberate. They used to pin `es-ES`, correctly, because otherwise day names came out in the device's language inside a UI that only spoke Spanish. The moment the UI became translatable that fix turned into the bug — it would put "lunes" inside an English screen — so `Locale.getDefault()` is now the right answer everywhere.
- **The domain layer must never hold display text.** It has no Android dependency, which is what makes it unit-testable without instrumentation, so it cannot reach resources. Sky conditions, moon phases, air-quality bands, UV bands, alert levels and alert families are all enums; `ui/components/WeatherLabels.kt` maps each to a `@StringRes`, the same split `WeatherIcons.kt` already used for icons. Errors follow the same rule: the data layer throws an `ErrorReason`, never a sentence, and `CityError.describe()` turns it into words.
- Robolectric is needed for tests touching `org.json`, pinned to `@Config(sdk = [34])` since it does not simulate API 36 yet.

## Invariants

- `domain/` never depends on Android: that is what keeps it unit-testable without instrumentation.
- The cache stores Open-Meteo's **raw JSON**, not parsed models, so it survives model changes.
- City data lives per location (`cities`), never in a global state: a global one rebuilds every page while swiping, the stutter fixed in the migration.
- `applicationId` and the signing key never change: either one breaks updates for every existing install.
- A new library needs a reason the existing code cannot cover (Hilt was ruled out: one ViewModel does not justify an annotation processor).

## Forma de trabajar

- Al empezar una tarea, abre `contexto/README.md` y lee solo los temas que toque la tarea: el detalle de cada componente está ahí, no en este fichero.
- Carga la skill global `android-workflow` y síguela; las skills Android globales (`kotlin-architecture`, `android-feature-dev`, `android-data`, `android-testing`, `android-release`, `android-security`, `android-performance`) dan el conocimiento general, y lo propio de Nubo está en este fichero y en `contexto/`.
- Subagentes, solo de lectura: `kotlin-code-reviewer` al cerrar un cambio no trivial y `android-security-auditor` antes de cada release.
- Prueba en emulador o dispositivo antes de desplegar; `./deploy.sh` solo con confirmación explícita del usuario.
