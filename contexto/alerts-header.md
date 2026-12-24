# Avisos en la cabecera

**Aplica a:** `…/domain/weather/AlertGroups.kt`, `…/ui/components/AlertBox.kt`, `…/ui/components/AlertColors.kt`  (`…/` = `app/src/main/java/com/nubo/nubo/`)

## Qué se agrupa (`alertGroups`)

- **Un cuadro por fenómeno y nivel.** AEMET parte un fenómeno en varios avisos cuando cambia de nivel; agrupando solo por fenómeno, los naranjas quedaban escondidos en una tarjeta roja. Dos avisos del mismo fenómeno y nivel comparten tarjeta, ordenados por hora de comienzo.
- **Orden:** los fenómenos por el peor nivel que alcanzan, con empates por orden de declaración de `AlertType`; dentro de cada uno, sus niveles de mayor a menor. Ordenar solo por gravedad separa dos tarjetas con el mismo título y parece un fallo.
- La etiqueta del nivel sale de `AlertLevel.labelRes`, no del campo `nivel` del CAP, que viene en español.

## La fila de cuadros

- Son cuadros de 84 dp en fila, no tarjetas apiladas: tres apiladas ocupan 160 dp y empujan hacia abajo las horas y los días justo cuando más se miran.
- **Una sola fila, con cuatro como máximo o los que quepan** (`visibleAlertSquares`, medido con `BoxWithConstraints`; con el tamaño de interfaz al máximo entran tres). El resto se cuenta en un `+N` debajo, que los despliega.
- **Los sitios se reparten sobre todos los avisos, incluido el abierto.** Si se reparten sobre los que quedan, al abrir uno entra otro mientras el primero se encoge, y la fila salta a dos líneas y vuelve. El abierto no cuenta en el `+N`, porque ya se está viendo.
- El nivel lo dice el color; el `contentDescription` lleva fenómeno y nivel, porque un lector de pantalla no ve colores.
- El aviso abierto se recuerda **por fenómeno y nivel, no por posición**: un refresco puede insertar otro delante o quitarlo.

## Abrir y cerrar

El cuadro abierto sale de la fila y su tarjeta lo sustituye, con el símbolo, el fenómeno y el nivel en la cabecera; tocarla en cualquier parte la cierra. Los demás se quedan en su fila.

- **El cuadro se convierte en la tarjeta**: comparten superficie (`AlertSurface`), que se redimensiona de uno a otro. El fondo es un `sharedElement` vacío, para que no se deformen las esquinas ni se fundan dos fondos translúcidos; el contenido va en un `sharedBounds` medido a su tamaño final, que el recorte va descubriendo.
- **El símbolo y el nombre vuelan** del cuadro a la cabecera dentro del mismo `SharedTransitionLayout`, que los dibuja por encima de todo.
- El símbolo usa `sharedElement`. **El nombre usa `sharedBounds`**: `sharedElement` vuelve a medir el texto con el ancho de cada fotograma y se comía la última letra.
- El nombre viaja sin el nivel, porque el texto debe ser idéntico en los dos extremos. El nivel es otro texto que **viaja pegado al final del nombre** y se enciende en la segunda mitad del vuelo; sale de una copia invisible que hay en el cuadro. Fijo en su sitio, o aparece de golpe al final o el nombre le pasa por encima.
- El vuelo tiene **duración fija** (`BoundsTransform`), no un muelle: con un muelle las piezas no llegan a la vez ni hay una mitad del camino en la que encender el nivel.
- **El cuadro se encoge animando el tamaño de una caja que permanece en la fila**, no con `AnimatedVisibility`: al desaparecer se llevaría su separación de 8 dp y los demás darían un tirón al final.
- Esa caja da **el tamaño final en la pasada de lookahead**: de ahí sale el destino del vuelo, y si cambia por el camino el vuelo vuelve a empezar.
- **El alto se anima en una caja de ancho completo, nunca en la fila**: `animateContentSize` sobre la fila anima también su ancho y los cuadros se deslizan de lado a lado.
- El hueco de la tarjeta (`AnimatedContent`) y el alto de la fila usan **la misma duración y curva que la superficie**: así lo de debajo se mueve pegado a su borde.

Para comprobar un cambio aquí, mide la x de los cuadros fotograma a fotograma con `animator_duration_scale 10`: debe avanzar en un solo sentido, sin tirón final.
