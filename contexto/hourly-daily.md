# Carrusel horario y filas de días

**Aplica a:** `…/ui/components/HourlyView.kt`, `…/ui/components/DailyView.kt`  (`…/` = `app/src/main/java/com/nubo/nubo/`). Las animaciones de datos al llegar están en `data-animation.md`.

## Columnas y bloques del carrusel

- El ancho de columna se calcula para que quepan exactamente las horas visibles, que decide `visibleHoursIn` según el ancho de la tarjeta: entre tres y seis (`ui.md`). El scroll avanza de bloque en bloque: `blockTarget` limita la proyección del gesto a los dos bloques vecinos.
- **`columnWidthPx` trunca a píxeles enteros y el bloque es un múltiplo de esa columna.** Calcularlo aparte en `Dp` da dos píxeles de más por bloque, que se acumulan.
- **La ventana de scroll mide un bloque, no el ancho de la tarjeta**, para que el recorrido sea un número entero de bloques y se llegue al último.
- **`performFling` termina enseguida si ya está en el destino.** Dar la velocidad del dedo a un muelle sin recorrido lo hacía pasarse y empujaba el carrusel hacia dentro.
- La lista se recorta a un múltiplo del bloque, para que el último no quede a medias si llegan pocas horas.

## El gesto y los bordes

- El gesto es de la tarjeta entera, porque la gráfica está fuera de la zona con scroll: la fila usa `horizontalScroll(enabled = false)` solo por su desplazamiento.
- **`stayInsideCard` se queda con el scroll y el impulso sobrantes**, para que no pasen al paginador de ciudades. Ese sobrante alimenta `EdgeResistance`, que empuja un poco las horas y las devuelve.
- **El empuje no mueve el lienzo de la gráfica**, solo lo que dibuja: moviéndolo entero se despegaba del borde y dejaba una franja vacía. El hueco lo tapa el tramo de `extendToEdges`, que llega media columna más allá; `MAX_EDGE_PULL` no puede pasar de ahí.
- El efecto de overscroll de Android no sirve aquí: el sobrante llega antes a los padres, y dejarlo pasar es devolver el gesto al paginador.
- `edgePull` amortigua con una tangente hiperbólica. Al volver sin levantar el dedo, **primero se deshace el empuje** (`onPreScroll` → `retraction`) y solo el resto mueve las horas. Se deshace en píxeles visibles (`rawForPull`, la inversa de `edgePull`); restando el arrastre bruto queda un tramo muerto.

## La gráfica

- No está dentro de la zona con scroll: ocupa la tarjeta y se dibuja desplazada por `scrollState.value`, sin volver a medir las columnas. Mínimo y máximo se calculan sobre todas las horas, para que la escala no salte entre bloques.
- No hay eje vertical, a propósito: cada punto lleva su temperatura.
- `extendToEdges` añade un punto extrapolado en cada extremo para llegar al borde. No llevan punto ni etiqueta, porque no son horas.
- **La temperatura es una spline Catmull-Rom** (`curveHandles`). Open-Meteo redondea a grados enteros, y con tangentes horizontales la línea parece una escalera. Cuesta una desviación de un 7 % del escalón, fijada por un test, igual que el que varias horas iguales queden planas.
- **El punto de rocío es discontinuo** y sigue la misma curva (`smoothPolyline`), cortada en doce tramos por hora. La fase del trazo **se arrastra** de un tramo a otro; reiniciarla da una línea continua.

## Avisos por hora e iconos

- Cada columna enseña un icono por familia con su peor nivel (`hourAlerts`), el mismo resumen que `dayAlerts`. Sin tope: van en un `FlowRow` y el que no quepa baja de línea en lugar de perderse.
- `SectionTitle` va fuera de la tarjeta, alineado con el de los días: los dos son títulos de sección. Las etiquetas Sol y Luna no lo son y no usan ese componente.
- La flecha del viento es una aguja rellena: a 12 dp, tres trazos finos son un borrón. Recibe el rumbo de la punta; la media vuelta desde la dirección meteorológica la da quien la llama.

## Filas de días (`DailyView`)

- Cada columna fija se ajusta a su contenido más ancho, porque lo que se ahorra va a la barra de rango, lo único que se compara entre días. El nombre del día tiene ancho fijo para alinear los iconos.
- Al desplegar, las cifras son del **día completo, también hoy**: la misma tarjeta no puede significar dos cosas.
- Solo hay una fila abierta, garantizado al guardar una única fecha (`toggledExpansion`).
- El galón apunta a la derecha cerrado y abajo abierto.
- UV, sensación térmica y humedad vienen en la misma petición. La calidad del aire no tiene bloque diario: se agrega de la serie horaria en `CityWeather.airQualityByDay`, y hacia el quinto día se acaba. La casilla se queda con un guion para que la rejilla no cambie de forma.
- Los avisos de la fila están en `alerts-days.md`.
