<p align="center">
  <img src="assets/icon/nubo_icon.png" width="100" alt="Nubo Logo"/>
</p>

# Nubo ⛅

Nubo es una aplicación meteorológica minimalista y moderna para Android, escrita en **Kotlin con Jetpack Compose**. La predicción la proporciona [Open-Meteo](https://open-meteo.com/) y los avisos meteorológicos la [AEMET](https://opendata.aemet.es/).

## Un paisaje para cada sitio 🏔️🌊

El fondo es una ilustración que cambia con el lugar, la hora y el tiempo que hace allí. Estas capturas son de ciudades reales, tomadas el mismo día con pocos minutos de diferencia:

<table>
  <tr>
    <td align="center"><img src="assets/capturas/costa-sol.webp" width="200" alt="Valparaíso, ciudad de costa con sol"/><br/>Costa, de día</td>
    <td align="center"><img src="assets/capturas/costa-amanecer.webp" width="200" alt="Tokio, ciudad de costa al amanecer"/><br/>Costa, al amanecer</td>
    <td align="center"><img src="assets/capturas/montana-dia.webp" width="200" alt="Banff, pueblo de montaña de día"/><br/>Montaña, de día</td>
    <td align="center"><img src="assets/capturas/montana-noche.webp" width="200" alt="Zermatt, pueblo de montaña de noche con la luna"/><br/>Montaña, de noche</td>
  </tr>
  <tr>
    <td align="center"><img src="assets/capturas/lluvia.webp" width="200" alt="Quito con lluvia"/><br/>Lluvia</td>
    <td align="center"><img src="assets/capturas/llovizna.webp" width="200" alt="Cuzco con llovizna y arcoíris"/><br/>Llovizna</td>
    <td align="center"><img src="assets/capturas/nieve.webp" width="200" alt="Juneau con nieve"/><br/>Nieve</td>
    <td align="center"><img src="assets/capturas/niebla.webp" width="200" alt="Anchorage con niebla"/><br/>Niebla</td>
  </tr>
</table>

- **Quince paisajes:** costa, montaña o interior, con metrópolis, ciudad, ciudad pequeña, pueblo o lugar aislado. Nubo elige el que le toca a cada sitio.
- **La hora de allí:** amanecer, día, atardecer y noche, con el sol y la luna donde les toca y su fase.
- **La vida de allí:** ventanas que se van apagando de madrugada, chimeneas que humean a la hora de comer o con frío, coches, paseantes con paraguas y las cuatro estaciones.
- **El tiempo de allí:** varias intensidades de lluvia y de nieve, niebla, tormenta, granizo, hielo, viento fuerte, calima, calor y escarcha.

<p align="center">
  <img src="assets/capturas/selector.webp" width="240" alt="Selector de paisaje con sus opciones"/>
</p>

¿No te cuadra el paisaje? En **Ajustes → Aspecto** puedes elegir otro para cada ciudad o volver al fondo clásico, un degradado del cielo.

## Características ✨
- **Multilocalización:** Guarda y desliza entre tus ciudades favoritas de todo el mundo para ver el tiempo al instante.
- **Predicción a corto y largo plazo:** El tiempo actual, su evolución por horas con gráfico de temperatura y punto de rocío, y el pronóstico de los próximos días.
- **Avisos de AEMET:** Los avisos vigentes de tu zona, en España, con su nivel, zona y vigencia, señalados también en las horas y los días a los que afectan.
- **Ciclo solar y lunar:** Orto y ocaso del sol y de la luna, con la fase lunar del día.
- **Actualizaciones in-app:** Nubo descarga e instala las nuevas versiones directamente desde GitHub Releases.

## Desarrollo 🛠️

Requiere JDK 17 y el SDK de Android (`sdk.dir` en `local.properties`).

```bash
./gradlew testDebugUnitTest   # tests unitarios
./gradlew assembleDebug       # APK de depuración
./gradlew assembleRelease     # APK de publicación
```

Para publicar una versión: sube `versionName` y `versionCode` en `app/build.gradle.kts` y ejecuta `./deploy.sh`, que etiqueta y dispara el workflow de release.

## Créditos 🏆
- Predicción meteorológica de [Open-Meteo](https://open-meteo.com/).
- Avisos del servicio público de la [AEMET (Agencia Estatal de Meteorología)](https://opendata.aemet.es/).
- El estilo de los paisajes se inspira en el videojuego [Cairn](https://www.thegamebakers.com/).
- Animación Lottie (Loading Sun) creada originalmente por [Michelle Hardi](https://lottiefiles.com/hardi).
- La lluvia y los relámpagos del fondo clásico siguen el planteamiento de [Breezy Weather](https://github.com/breezy-weather/breezy-weather).
