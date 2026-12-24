# Avisos en las filas de días

**Aplica a:** `…/domain/weather/DayAlerts.kt`, `…/ui/components/DailyView.kt`  (`…/` = `app/src/main/java/com/nubo/nubo/`)

El nivel lo lleva una **franja de 5 dp en el borde izquierdo** de la fila, con un tramo por aviso; el fenómeno, un disco con su símbolo que aparece al desplegar. La franja va encima del contenido, en el margen que ya había, para no quitar ancho a la fila, y la recorta la `GlassCard`.

## Qué se enseña (`dayAlerts`)

- Un aviso por familia, con su peor nivel. Se ordenan por gravedad y los empates por orden de declaración de `AlertType`, no por el de llegada, que los haría bailar entre refrescos.
- No hay tope: cuatro, el peor caso real, caben también con el tamaño de interfaz al máximo.

## Los discos

- **Ocupan una columna propia que se reserva siempre, haya avisos o no, y a los dos lados.** Son dos promesas a la vez: que la rejilla no se mueva de un día a otro y que siga centrada en la tarjeta. Reservando solo la izquierda quedaba 15,5 dp corrida.
- Empiezan arriba, a la altura de la primera casilla; centrados caían a una altura distinta cada día.
- No llevan texto: el color dice el nivel y el símbolo el fenómeno. El `contentDescription` lleva los dos.
- Disco de 17 dp y símbolo de 11 dp: más pequeño, el icono de viento es un borrón.

## Dónde parte cada color (`alertBarCuts`)

- **Con la fila abierta se mide, no se calcula:** cada frontera va al punto medio entre dos discos, el primer tramo empieza arriba del todo y el último acaba abajo. Depende del tamaño de interfaz, la pantalla y el idioma; con tramos iguales, un disco rojo caía sobre el naranja.
- Las posiciones se toman respecto a la raíz y se restan contra el borde de la tarjeta, para que no se descuadren al desplazar la lista.
- **Con la fila cerrada, a partes iguales.** Los discos avisan de que se han ido con un `DisposableEffect`; sin él, quedarían las alturas de la última vez.
- **Mientras se abre se interpola** entre los dos repartos (`alertBarProgress`, `alertBarCutsAt`) según el alto de la tarjeta, no con un reloj aparte. Se mide contra la tarjeta abierta del todo: Compose mete el contenido desplazado hacia arriba y, contra el borde de ese instante, toda la franja se pintaba del último color.
- El alto de la cabecera se toma antes del relleno: un `onGloballyPositioned` detrás de un `padding` devuelve el del nodo interior, 24 dp menos.
