# Animación de los datos al llegar

**Aplica a:** `…/ui/components/CountUp.kt`, el `reveal` de `…/ui/components/HourlyView.kt` y el `fillProgress` de `…/ui/components/DailyView.kt`  (`…/` = `app/src/main/java/com/nubo/nubo/`)

Cuando llegan datos nuevos, las cifras cuentan desde cero, la curva se traza de izquierda a derecha y las barras de rango se rellenan.

- **La dispara `lastUpdated`, no un booleano** (`animationTrigger()`, con test): con una bandera, el segundo refresco la encuentra ya activada y no anima. El registro de lo ya animado vive **por encima del paginador**: dentro, la `key()` que reinicia la página lo borraría y volver a una ciudad repetiría el conteo.
- **La curva se descubre por el ancho de la tarjeta, no por la longitud del camino**: solo se ven seis de las 24 horas, y por longitud la parte visible acabaría en el primer cuarto del tiempo. Los puntos y etiquetas esperan a que llegue la línea.
- **El color de la barra no se estira con el relleno**: el degradado va del mínimo al máximo del día; anclado al borde que crece, cambiaría de color.
- **Una cifra que solo sale por encima de cero** (la probabilidad) lo decide con su valor **final**, no con el que se está contando.
- El conteo dura 2,2 s con `SETTLE`: sale rápido y frena, pero **sigue contando pasados tres cuartos del tiempo**. Si frena demasiado parece que se corta. El test fija las dos cosas en dígitos, no en valores de la curva.
- Horas y días van escalonados por índice, en el sentido en que se dibuja la curva.
- La flecha del viento gira desde el norte **por el lado corto** (`shortestSweep`, con test).
- **Las casillas de un día desplegado no cuentan.** Abrir la fila ya es una animación; el conteo es de datos que llegan, no de un panel que se abre.
