# Superficie de seguridad de Nubo

**Aplica a:** `app/src/main/AndroidManifest.xml`, `app/build.gradle.kts`, `.github/workflows/**`, `deploy.sh`, `.gitignore`, `aemet-key.json`, `…/data/remote/AemetApi.kt`, `…/data/remote/AemetKeyring.kt`, `…/data/remote/UpdateService.kt`  (`…/` = `app/src/main/java/com/nubo/nubo/`)

La checklist general está en la skill `android-security`. Lo propio de Nubo:

- **Clave de AEMET**: embebida en `AemetApi.kt` (heredado de Flutter, donde el `.env` nunca llegó a conectarse) y publicada en `aemet-key.json` en la raíz del repo, que la app baja de `raw.githubusercontent.com` solo cuando AEMET falla (ver `aemet.md`). Es una clave pública gratuita de OpenData, de solo lectura y que caduca; ya está en APKs anteriores y en el historial de git, así que es pública por diseño e impacto bajo. Si alguna vez pasara a importar: **rotarla primero** en https://opendata.aemet.es y solo después moverla; moverla sin rotar no arregla nada. Nunca se acepta una clave sin forma de JWT.
- **Permisos** (`AndroidManifest.xml`): `INTERNET`, `POST_NOTIFICATIONS` (avisos, desactivados por defecto, se pide al activar), `ACCESS_FINE_LOCATION`/`ACCESS_COARSE_LOCATION` (botón "mi ubicación"), `REQUEST_INSTALL_PACKAGES` (auto-actualización desde GitHub Releases). Cada uno debe pedirse en tiempo de ejecución en el punto de uso, no al arrancar.
- **Red**: Open-Meteo, BigDataCloud y la API de releases de GitHub van sin autenticación; AEMET con la clave anterior.
- **DataStore**: ciudades guardadas y JSON de previsión, datos no sensibles, sin cifrado necesario.
- **Keystore de firma**: el activo más crítico; perderla o cambiarla impide actualizar las instalaciones existentes (ver `release.md`). `key.properties` y `*.jks` fuera de git (`git check-ignore -v key.properties app/*.jks`).
- No tocar nada que altere la clave de firma ni el `applicationId`.
