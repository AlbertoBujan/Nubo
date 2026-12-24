# Release de Nubo

**Aplica a:** `app/build.gradle.kts`, `deploy.sh`, `.github/workflows/**`

1. Prueba en emulador o dispositivo los cambios que se van a publicar.
2. Sube `versionName` **y `versionCode`** en `app/build.gradle.kts`: el script no los toca.
3. Lanza `./deploy.sh` solo con la confirmación explícita del usuario para esta publicación. El script lee la versión, se detiene si el tag ya existe, ejecuta los tests, hace commit `Deploy - <fecha>` de **todo lo que haya en el árbol** (`git add .`), sube la **rama activa** (no comprueba que sea `main`) y empuja el tag.
4. El tag dispara `release.yml`, que publica el APK firmado en las releases del repo, que es público.

Reglas:

- `app/build.gradle.kts` es la fuente de verdad de la versión: `versionName` `MAJOR.MINOR.PATCH` (PATCH para arreglos, MINOR para features, MAJOR para cambios incompatibles; preguntar si no está claro) y `versionCode` entero que **sube en cada release**. Tag `vMAJOR.MINOR.PATCH`.
- `.github/workflows/release.yml` (trigger: tag `v*`): decodifica la keystore del secret `SIGNING_KEY`, escribe `key.properties` y compila con Gradle, así que el APK sale ya firmado sin acciones de terceros; verifica la firma con `apksigner` antes de publicar y conserva solo las 3 últimas releases con el CLI de `gh`.
- **Ni la firma ni el `applicationId` pueden cambiar.** Todas las publicaciones van con la misma clave (huella SHA-256 `292229be…5ab4`) o las instalaciones existentes rechazarán la actualización y el usuario tendría que desinstalar, perdiendo sus ciudades. `key.properties` y la keystore están fuera de git.
- Si un tag ya existe, se sube la versión en vez de reescribirlo; nunca `git push --force`.

Pre-flight y seguimiento:

```bash
./gradlew testDebugUnitTest && ./gradlew lintDebug   # sin fallos ni errores de lint
git status                                            # limpio
git describe --tags --abbrev=0                        # último tag
git log --oneline <tag>..HEAD --no-merges             # commits incluidos (changelog por tipo)
gh run list --workflow=release.yml --limit 3          # tras ./deploy.sh
gh release list --limit 3
```
