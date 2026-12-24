# Sol y luna

**Aplica a:** `…/domain/astro/**`, `…/ui/components/SunMoonCard.kt`, `…/ui/components/MoonPhaseIcon.kt`  (`…/` = `app/src/main/java/com/nubo/nubo/`)

## Cálculos

`SunCalc.kt` es un port propio de los algoritmos SunCalc. Todo el paquete se valida contra hechos físicos e independientes (duración del día en los solsticios, noche polar, mes sinódico), no contra valores copiados de la propia función.

- **Duración del día (`DayLength`):** la diferencia con ayer se resta **como instantes, no como fechas locales**; el domingo del cambio de hora saldría una hora de más.
- **Arco de la luna (`MoonCalculator`):** es **el trayecto en curso**, no el del día natural. La luna sale unos cincuenta minutos más tarde cada día, así que de madrugada suele estar arriba desde la víspera. Se decide por su altura ahora mismo.
- **Próxima llena y nueva (`MoonPhases`):** no hay fórmula cerrada; se avanza en pasos de seis horas y se afina por bisección. La diferencia con la fase buscada se envuelve en (-0,5, 0,5], o habría un salto justo en la luna nueva.
- **Nombre de la fase:** nueva, cuartos y llena se enseñan solo el día en que cae ese instante; los otros cuatro nombres llenan el resto. Con bandas, la tarjeta decía «llena» por un lado y «próxima llena: mañana» por el otro.

## La tarjeta de la luna

- Al tocarla **se da la vuelta** y enseña las próximas fases. Las dos caras tienen el mismo alto fijo, porque la tarjeta del sol iguala el suyo con esta. El título, la fase, se queda en ambas.
- La pulsación va con `indication = null`: el realce del tema lo dibuja el sistema fuera del recorte de Compose y tapa las esquinas redondeadas; recortar antes del `clickable` no lo arregla. La respuesta la dan el giro y un reflejo que sí se recorta, y que nace terminado para no barrer al aparecer la tarjeta.

## El icono de la luna (`MoonPhaseIcon`)

- **Se dibuja del dato, según la iluminación**, no según el nombre: la víspera de la llena es un disco casi lleno mientras el nombre dice convexa.
- La parte iluminada es **un solo camino**: media luna, menos la elipse del terminador si es hoz, más si es convexa. Pintar la elipse encima con el color apagado no recorta, porque ese color es translúcido.
- Al sur del ecuador se espeja.
- En el carrusel y en las filas de días, el creciente genérico es correcto: ahí significa «de noche», no la fase.
