# Pantalla principal: cabecera y paginador de ciudades

**Aplica a:** `…/ui/weather/WeatherScreen.kt`  (`…/` = `app/src/main/java/com/nubo/nubo/`)

## El nombre que viaja a la barra

Al desplazar la página, **un único** nombre de ciudad sube de su sitio a la barra superior, encogiéndose. Acaba centrado en la página, no en el hueco que deja el menú, así que sube en línea recta.

- **Se dibuja por encima de todo.** El contenedor con scroll recorta en su borde superior y el nombre desaparecería al cruzarlo. La página visible conserva una copia invisible que solo guarda el sitio. **Solo ella cede su nombre**: las vecinas dibujan el suyo, que es el que se ve entrar al cambiar de ciudad.
- **La posición de salida se calcula, no se mide:** el desplazamiento del paginador y el scroll se leen dentro de `graphicsLayer`, con los valores de ese fotograma. Medirla llega un fotograma tarde y el nombre baila.
- **Se mide solo lo que no se mueve:** su ancho y su sitio con la página en reposo. Lo comunican **todas** las páginas, no solo la visible, y con el id de la ciudad que midió: una página cargando o con error no mide, y sin el id se usaría la posición de otra ciudad. Hasta que se mide una vez, la página dibuja su propio nombre.
- `unclippedBounds()` existe porque `boundsInWindow()` devuelve solo lo visible, que queda vacío justo cuando el nombre sale.
- **El nombre sale de `pagerState.currentPage`, no de `state.currentLocation`.** Son dos relojes: el paginador cambia a mitad del gesto y el estado al asentarse. Con el segundo hay un tramo sin nombre.
- El pin aparece en el último cuarto del viaje. Va en la misma capa que el nombre, dibujado a su tamaño final dividido por la escala de llegada, y su ancho cuenta desde el principio para no empujar el nombre.
- **Los puntos de paginación se apagan en la primera mitad del viaje**, antes de que el nombre llegue a su franja; con varias ciudades lo cruzarían. Un test lo comprueba.

## Pasar de una ciudad a otra

- El fondo se funde según la posición **absoluta** (`currentPage + currentPageOffsetFraction`): las dos partes saltan a la vez a mitad del gesto y solo sumadas son continuas.
- En el fondo clásico el degradado se interpola, pero las animaciones no se pueden mezclar: `sceneAlpha` las lleva a cero en el punto medio, las cambia ahí y las devuelve. Si las dos páginas comparten animación, no se apaga nada.
- En el ilustrado, cada ciudad a la vista tiene su propio fondo (`landscape.md`), con `key` por ciudad. Solo la de encima cambia de opacidad (`sceneWeight`); la de abajo sigue opaca, para que a medio gesto no se vea negro.
- Cada página tiene su `ScrollState` en un mapa por encima del paginador, porque la barra necesita el de la página visible. Se crean a mano: el número de páginas varía y `remember` no admite un número variable de llamadas.
- **Al dejar una ciudad vuelve a su estado inicial** (arriba, carrusel en «Ahora», ningún día abierto): se incrementa su entrada en `pageGenerations`, que es una `key()` alrededor de la página y descarta todos sus `remember`, también los que se añadan en el futuro. Ocurre en `settledPage`, con la página ya fuera de pantalla. El scroll vertical se reinicia aparte porque vive fuera de esa `key`.

## Bordes de la página

El contenedor con scroll recorta en seco. `fadeEdges` desvanece lo que pasa por arriba y por abajo, solo por el lado hacia el que quede algo por desplazar.
