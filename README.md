<p align="center">
  <img src="assets/icon/nubo_icon.png" width="100" alt="Nubo Logo"/>
</p>

# Nubo ⛅

Nubo es una aplicación del tiempo para Android, sin cuenta, sin publicidad y sin analítica. Enseña la previsión de cualquier lugar del mundo, con datos de [Open-Meteo](https://open-meteo.com/), y los avisos oficiales de la [AEMET](https://opendata.aemet.es/) en España y de [MeteoAlarm](https://meteoalarm.org/) en casi toda Europa. Está escrita en **Kotlin con Jetpack Compose**.

<table>
  <tr>
    <td align="center"><img src="assets/capturas/costa-sol.webp" width="200" alt="Previsión de Valparaíso, despejado, con la gráfica por horas y los próximos días"/></td>
    <td align="center"><img src="assets/capturas/lluvia.webp" width="200" alt="Previsión de Boston con lluvia fuerte y su probabilidad por horas y por días"/></td>
    <td align="center"><img src="assets/capturas/montana-noche.webp" width="200" alt="Previsión de Srinagar de noche, despejado y bajo cero"/></td>
    <td align="center"><img src="assets/capturas/nieve.webp" width="200" alt="Previsión de Tasiilaq con nieve"/></td>
  </tr>
</table>

## Qué ofrece ✨

### Previsión
- **Próximas 24 horas:** estado del cielo, probabilidad de precipitación y viento con su dirección, sobre una gráfica de temperatura y punto de rocío.
- **Siete días:** mínimas y máximas en una barra que permite compararlos de un vistazo. Al desplegar un día salen la sensación térmica, la humedad, el índice UV y la calidad del aire.
- **Sol y luna:** salida y puesta, duración del día y su diferencia con ayer, fase lunar y próximas lunas llena y nueva. Se calculan en el teléfono, sin red.

### Avisos oficiales
- Los avisos vigentes de tu zona, con su nivel y su vigencia: viento, costeros, lluvia, nieve, tormentas, temperaturas, niebla y más.
- Señalados también en las horas y los días a los que afectan.
- **Notificaciones** opcionales cuando se emite un aviso nuevo para alguna de tus ciudades de España.

### Tus ciudades
- Búsqueda en todo el mundo o por tu ubicación actual.
- Desliza para pasar de una a otra. En el menú se reordenan y se eliminan.
- Cada una va en su hora local.

### A tu manera
- **Unidades:** °C o °F, km/h o mph, kilómetros o millas.
- **Tamaño de la interfaz** en cuatro pasos, para leerla con comodidad.
- **Actualización en segundo plano** cada 6, 12 o 24 horas, o desactivada.
- En español y en inglés.

### Un paisaje para cada sitio
El fondo es una ilustración que acompaña a la previsión: costa, montaña o interior, de la metrópolis al lugar aislado, con la hora, la estación y el tiempo que hace allí. En **Ajustes → Aspecto** puedes elegir otro paisaje para cada ciudad o volver al estilo clásico, con tarjetas de cristal sobre un degradado del cielo.

<details>
<summary>Ver más paisajes</summary>

<table>
  <tr>
    <td align="center"><img src="assets/capturas/costa-amanecer.webp" width="160" alt="Cabo San Lucas, en la costa al amanecer"/><br/>Amanecer</td>
    <td align="center"><img src="assets/capturas/montana-dia.webp" width="160" alt="Zermatt, pueblo de montaña de día"/><br/>Montaña</td>
    <td align="center"><img src="assets/capturas/llovizna.webp" width="160" alt="Cuzco con llovizna y arcoíris"/><br/>Llovizna</td>
    <td align="center"><img src="assets/capturas/niebla.webp" width="160" alt="Nuuk con niebla"/><br/>Niebla</td>
    <td align="center"><img src="assets/capturas/selector.webp" width="160" alt="Selector de paisaje con sus opciones"/><br/>Selector</td>
  </tr>
</table>

</details>

## Instalación 📲

Nubo se distribuye fuera de Google Play. Descarga el APK de la [última versión](https://github.com/AlbertoBujan/Nubo/releases/latest) e instálalo; hace falta Android 7.0 o posterior. A partir de ahí, la propia app avisa de las versiones nuevas y las instala.

## Privacidad 🔒

Tus ciudades se guardan en el teléfono. Solo salen de él sus coordenadas, su nombre y lo que escribes en el buscador, hacia los servicios que dan los datos.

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
- Nombre de la ubicación actual de [BigDataCloud](https://www.bigdatacloud.com/).
- Avisos del servicio público de la [AEMET (Agencia Estatal de Meteorología)](https://opendata.aemet.es/).
- Avisos y zonas del resto de Europa de [MeteoAlarm](https://meteoalarm.org/), de los miembros de EUMETNET, con licencia [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Los contornos de las zonas están simplificados.
- El estilo de los paisajes se inspira en el videojuego [Cairn](https://www.thegamebakers.com/).
- Letra [Nunito](https://github.com/googlefonts/nunito), con licencia [OFL](app/src/main/assets/licenses/Nunito-OFL.txt).
- Animación Lottie (Loading Sun) creada originalmente por [Michelle Hardi](https://lottiefiles.com/hardi).
- La lluvia y los relámpagos del fondo clásico siguen el planteamiento de [Breezy Weather](https://github.com/breezy-weather/breezy-weather).
