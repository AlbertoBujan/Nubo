# Paisaje del fondo

**Aplica a:** `…/ui/scene/**`, `…/domain/landscape/**`, `…/data/repository/LandscapeRepository.kt`, `…/data/remote/MarineApi.kt`, `…/ui/weather/LandscapeSheet.kt`, `…/ui/weather/LandscapeBackground.kt`, `…/ui/weather/ClassicBackground.kt`  (`…/` = `app/src/main/java/com/nubo/nubo/`)

El fondo es una ilustración de estilo acogedor, con tinta y colores planos, inspirada en el juego Cairn. Debe seguir siendo alegre aunque llueva: ventanas encendidas, arcoíris con la llovizna, gotas gordas.

## Ilustrado o clásico

`illustratedBackground` (Ajustes → Aspecto, encendido por defecto) elige entre `LandscapeBackground` y `ClassicBackground`. El clásico es el degradado de `SkyGradients` con `SkyEffects` y `WeatherEffects`, y no usa nada de `ui/scene/`. Hasta leer los ajustes se pinta el clásico, que es neutro. El ritmo de los relámpagos es común y vive en `WeatherEffects.kt`.

## Qué se dibuja

`SceneSpec` = paisaje (entorno × lugar, nueve combinaciones) + fase del sol + tiempo + luna. Dos iguales son la misma imagen. Al cambiar, la nueva aparece en 1,5 s sobre la vieja, que sigue opaca; con un `Crossfade` se transparenta el negro de detrás.

- **Los dibujos llevan los colores de mediodía** y `SceneLight.tint` los pasa a la hora y al tiempo. No pintes una variante nocturna a mano.
- **El texto de la cabecera es blanco y manda.** Lo claro va a los lados; en el centro, tonos oscuros y sin tinta. `SceneContrastTest` dibuja todas las combinaciones, también con letra grande y pantalla estrecha, y exige un contraste medio de 3.
- **La luna sale en cuatro fases** (`SceneMoon`), agrupando las ocho de `MoonPhase`, y espejada en el hemisferio sur.
- Las alturas van en dp desde el horizonte (`HeaderText.horizonDp`), que cae donde empieza el título «Próximas horas» y baja si crece la letra del sistema. Si cambia el alto de la cabecera, cambia `SCENE_HORIZON_DP`.
- Las construcciones se colocan en dp desde cada borde, para que no se separen en pantallas anchas. En las estrechas `fits` quita las que quedarían bajo el texto.
- El paisaje sube con la página hasta esconderse tras la barra. Quieto, las tarjetas pasaban por encima del sol y las casas y no se leían.
- **Dos relojes:** el paisaje va a 15 fps y lo que cae, a los de la pantalla; el rápido solo corre si llueve o nieva. El terreno y las casas tienen su propia capa y no se repintan.
- Los movimientos dan vueltas enteras por ciclo (`cycleAngle`), para que no salten cuando el reloj vuelve a cero.
- **Los relámpagos son contenidos a propósito:** uno cada 9-20 s y con un velo máximo de `MAX_FLASH_ALPHA`, por quien es sensible a los destellos. Lo fijan los tests.

- **Cada código WMO de intensidad tiene su escena** (`SceneWeather.fromSkyCode`): llovizna, lluvia débil, normal y fuerte; nieve débil, normal y fuerte, que además cubre más o menos el suelo; tormenta sin y con granizo.
- **La niebla no es un cielo nublado:** no lleva nubes ni degradado, el sol es un disco pálido, lo lejano se funde con el cielo y los bancos entran a ras de suelo por los lados.
- **Bajo el horizonte solo hay un prado liso con degradado.** Tenía más perfiles, y el que caía tras «Próximas horas» parecía otra curva de su gráfica.

## Cómo se sabe el paisaje de una ciudad

Se averigua una vez y se guarda en claves propias de DataStore (`landscape_<id>`), aparte de la ubicación guardada, cuyo formato no cambia. Lo elegido a mano va en `landscape_manual_<id>` y manda.

- **Mar:** Open-Meteo Marine da altura de ola si hay mar cerca y nulo si no. Cero es mar en calma, no tierra.
- **Montaña:** 1.000 m o más. Una ciudad en una meseta alta también sale con picos.
- **Lugar:** habitantes y `feature_code` del buscador. Un aeropuerto o un monte quedan como aislados; sin datos, pueblo.
- Las ubicaciones `geo:` y las de código INE no tienen id del buscador: se busca su nombre y vale el homónimo a menos de 15 km. La altitud, en cambio, es la del punto (`MarineFacts.elevation`), no la del homónimo.
- Si falla una de las dos consultas no se guarda nada y se reintenta en el siguiente arranque: guardar a medias dejaría sin mar a una ciudad de costa para siempre.
