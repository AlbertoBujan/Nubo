package com.nubo.nubo.ui.components

import androidx.annotation.StringRes
import com.nubo.nubo.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nubo.nubo.domain.model.AlertType
import com.nubo.nubo.domain.model.WeatherAlert
import com.nubo.nubo.domain.weather.AlertGroup
import com.nubo.nubo.domain.weather.AlertKey
import com.nubo.nubo.domain.weather.AlertTiming
import com.nubo.nubo.domain.weather.alertGroups
import com.nubo.nubo.domain.weather.alertTiming
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/**
 * Los avisos de AEMET: **un cuadro por fenómeno y nivel** —ver [alertGroups]—
 * y el detalle del que esté abierto.
 *
 * Iban apilados, una tarjeta de ancho completo cada uno, y eso es media
 * pantalla de alto en cuanto hay tres: el aviso empujaba hacia abajo todo lo
 * demás —la hora a hora, los días— justo el día en que más se mira. En
 * cuadros caben cuatro en lo que antes ocupaba uno.
 *
 * Al abrir uno, los demás **se quedan donde estaban**, arriba, y el abierto
 * sale de la fila: su tarjeta lo sustituye, encabezada por el mismo símbolo y
 * por su nombre y su nivel seguidos.
 *
 * El cuadro no desaparece: **se convierte en la tarjeta**. Su superficie es una
 * sola en los dos sitios ([AlertSurface]) y se redimensiona de uno a otro.
 *
 * Y lo de dentro **va volando**. El símbolo y el nombre son los mismos dos
 * trozos de pantalla en los dos sitios —un `sharedElement` y un
 * `sharedBounds` con la misma clave—, así que el `SharedTransitionLayout` los
 * lleva desde el cuadro hasta la cabecera creciendo por el camino, en vez de
 * desvanecer unos y encender otros. El cuadro que deja de estar se encoge
 * mientras tanto, de modo que la fila se va cerrando a la vez y los que
 * quedan se corren a su sitio nuevo sin dar un salto.
 *
 * Mientras vuelan, los dos trozos se dibujan **por encima de todo**, que es
 * lo que hace el `SharedTransitionLayout` por defecto: si no, el recorte del
 * cuadro —que es una `NuboCard` con las esquinas redondeadas— les cortaría
 * el viaje en cuanto asomaran fuera de él.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AlertBox(
    alerts: List<WeatherAlert>,
    /** El momento actual, en la zona de la ciudad. */
    now: ZonedDateTime,
    modifier: Modifier = Modifier,
    /** Aviso que hay que abrir sin que nadie lo toque: el de la notificación pulsada. */
    openRequest: AlertKey? = null,
    onOpened: () -> Unit = {},
) {
    if (alerts.isEmpty()) return

    val groups = remember(alerts) { alertGroups(alerts) }
    val haptics = LocalHapticFeedback.current

    // Lo abierto se recuerda por **fenómeno y nivel**, no por su sitio en la
    // lista: al llegar un aviso más grave que se pone delante, con la
    // posición se quedaría abierto otro. Y si el que estaba abierto deja de
    // existir en un refresco, no queda nada abierto en vez de quedar el que
    // ocupe su hueco.
    var open by remember { mutableStateOf<AlertKey?>(null) }
    var showAll by remember { mutableStateOf(false) }
    val opened = groups.firstOrNull { it.key == open }

    // Si aún no ha llegado, la petición espera a la siguiente descarga.
    LaunchedEffect(openRequest, groups) {
        if (openRequest != null && groups.any { it.key == openRequest }) {
            open = openRequest
            onOpened()
        }
    }

    fun toggle(group: AlertGroup) {
        val abriendo = group.key != open
        open = if (abriendo) group.key else null
        haptics.performHapticFeedback(
            if (abriendo) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
        )
    }

    SharedTransitionLayout(modifier.fillMaxWidth()) {
        BoxWithConstraints {
        // Los sitios de la fila se reparten sobre **todos** los avisos,
        // contando el que esté abierto. Repartiéndolos sobre los que quedan,
        // al abrir uno entraba otro de los ocultos para mantener los cuatro y
        // la fila pasaba a tener cinco cuadros mientras el que se va encoge:
        // 452 dp contra los 402 que hay, así que saltaba a dos líneas y
        // volvía a una. Eso es lo que se veía temblar al final de la fila.
        val fit = visibleAlertSquares(maxWidth)
        val slots = if (showAll) groups else groups.take(fit)
        // El abierto no cuenta como escondido aunque se haya quedado fuera
        // de los sitios: no está en la fila, pero se está viendo entero
        // debajo. Contándolo, el `+5` prometía cinco y al tocarlo aparecían
        // cuatro.
        val fueraDeSitio = if (opened != null && opened !in slots) 1 else 0
        val hidden = groups.size - slots.size - fueraDeSitio
        // El abierto se sigue componiendo aunque se haya quedado fuera de los
        // sitios: es de donde sale volando su símbolo, y sin él en la fila no
        // hay desde dónde. Va invisible, así que no ocupa.
        val inRow = if (opened != null && opened !in slots) slots + opened else slots

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // En fila mientras quepan y a la de abajo cuando no: cuántos
            // entran depende del ancho y del tamaño de interfaz, así que no
            // se fija el número de columnas.
            //
            // El aire va como **separación de la fila** y no de relleno
            // dentro de cada cuadro: de relleno, cada uno ocupa 92 dp en vez
            // de 84 con 8 entre medias, y esos 8 dp de más tiran una columna
            // entera con el tamaño de interfaz al máximo —tres cuadros pasan
            // a dos—. El precio es que el que se abre deja su separación
            // ocupando sitio mientras está fuera, y la fila queda 4 dp a la
            // izquierda de su centro: no se ve, y una columna sí.
            // El alto se anima en una caja **de ancho completo**: al
            // desplegar el `+N` crecen filas y conviene que no salten. En la
            // propia fila no puede ir, porque entonces lo que se anima es
            // también su ancho, el contenido se coloca pegado al borde de ese
            // hueco que va por detrás y los cuadros se deslizan a la
            // izquierda y vuelven a la derecha mientras se recentran. Con el
            // ancho fijo no hay nada horizontal que animar.
            Box(
                modifier = Modifier.fillMaxWidth().animateContentSize(
                    tween(ALERT_FLIGHT_MILLIS, easing = FastOutSlowInEasing),
                ),
                contentAlignment = Alignment.TopCenter,
            ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(
                    ALERT_SQUARE_GAP,
                    Alignment.CenterHorizontally,
                ),
                verticalArrangement = Arrangement.spacedBy(ALERT_SQUARE_GAP),
            ) {
                inRow.forEach { group ->
                    // La clave es lo que hace que Compose siga al mismo
                    // cuadro cuando la lista cambia.
                    key(group.type, group.level) {
                        // El hueco lo lleva una caja que **no se va**, y es
                        // su ancho lo que se anima. Encogiendo con el propio
                        // `AnimatedVisibility`, al terminar el cuadro deja de
                        // estar en la fila y se lleva con él su separación de
                        // 8 dp: la fila se recentraba de golpe y los otros
                        // cuadros daban un tirón de 4 dp en el último
                        // fotograma, justo lo que se veía deslizarse. Con la
                        // caja puesta, esa separación está siempre y lo único
                        // que cambia es el ancho, que sí va animado.
                        //
                        // A la pasada de *lookahead* se le da ya el tamaño
                        // final: de ahí sale el destino del vuelo, y si se
                        // moviera con la animación, el vuelo volvería a
                        // empezar en cada fotograma.
                        val abierto = group === opened
                        val hueco by animateFloatAsState(
                            if (abierto) 0f else 1f,
                            tween(ALERT_FLIGHT_MILLIS, easing = FastOutSlowInEasing),
                            label = "hueco",
                        )
                        Box(
                            Modifier.clipToBounds().layout { measurable, constraints ->
                                val placeable = measurable.measure(
                                    constraints.copy(minWidth = 0, minHeight = 0),
                                )
                                val parte = when {
                                    !isLookingAhead -> hueco
                                    abierto -> 0f
                                    else -> 1f
                                }
                                val lado = (ALERT_SQUARE_SIZE.toPx() * parte).roundToInt()
                                layout(lado, lado) { placeable.place(0, 0) }
                            },
                        ) {
                            // Con nombre completo: dentro de una caja, el
                            // compilador se va al `AnimatedVisibility` de
                            // `RowScope` y no encuentra receptor.
                            androidx.compose.animation.AnimatedVisibility(
                                visible = group !== opened,
                                enter = fadeIn(tween(ALERT_FADE_MILLIS)),
                                exit = fadeOut(tween(ALERT_FADE_MILLIS)),
                            ) {
                                AlertSquare(
                                    group = group,
                                    onClick = { toggle(group) },
                                    shared = this@SharedTransitionLayout,
                                    visibility = this@AnimatedVisibility,
                                )
                            }
                        }
                    }
                }
            }
            }

            if (hidden > 0 || showAll) {
                Spacer(Modifier.height(ALERT_SQUARE_GAP))
                MoreAlertsChip(
                    hidden = hidden,
                    expanded = showAll,
                    onClick = {
                        showAll = !showAll
                        haptics.performHapticFeedback(
                            if (showAll) {
                                HapticFeedbackType.ToggleOn
                            } else {
                                HapticFeedbackType.ToggleOff
                            },
                        )
                    },
                )
            }

            AnimatedContent(
                targetState = opened,
                transitionSpec = {
                    // La tarjeta aparece **mientras** crece, sin esperar a
                    // tener su tamaño: con el desvanecido retrasado, lo que
                    // se ve primero es un hueco vacío abriéndose y la tarjeta
                    // llegando después, que son dos movimientos donde hay uno.
                    fadeIn(tween(ALERT_FADE_MILLIS)) togetherWith
                        fadeOut(tween(ALERT_FADE_MILLIS)) using
                        SizeTransform { _, _ ->
                            // El mismo tiempo y la misma curva que la
                            // superficie: así lo de debajo baja pegado a su
                            // borde, sin solaparse ni dejar hueco.
                            tween(ALERT_FLIGHT_MILLIS, easing = FastOutSlowInEasing)
                        }
                },
                label = "aviso",
            ) { group ->
                if (group == null) {
                    Spacer(Modifier.fillMaxWidth())
                } else {
                    Column(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(ALERT_SQUARE_GAP))
                        AlertPanel(
                            group = group,
                            now = now,
                            onClose = { toggle(group) },
                            shared = this@SharedTransitionLayout,
                            visibility = this@AnimatedContent,
                        )
                    }
                }
            }
        }
        }
    }
}

/**
 * El `+N` que cuenta los avisos que no caben en la fila, y que los enseña al
 * tocarlo.
 *
 * Va **debajo** de la fila y no como un cuadro más: no es un aviso, es lo que
 * falta por ver, y de cuadro se leería como uno.
 */
@Composable
private fun MoreAlertsChip(hidden: Int, expanded: Boolean, onClick: () -> Unit) {
    NuboCard(
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick),
        cornerRadius = 14.dp,
        tint = Color.White.copy(alpha = 0.10f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (expanded) {
                NuboIcon(
                    Glyph.COLLAPSE,
                    contentDescription = stringResource(R.string.alerts_show_less),
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Text(
                    "+$hidden",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.W600,
                )
            }
        }
    }
}

/** 84 dp de lado: cuatro caben de sobra en una pantalla normal, y tres con el tamaño de interfaz al máximo. */
private val ALERT_SQUARE_SIZE = 84.dp
private val ALERT_SQUARE_GAP = 8.dp

/**
 * Cuántos cuadros se enseñan de entrada: **una fila y nunca más de cuatro**.
 *
 * Sin tope, nueve avisos son tres filas de cuadros —268 dp medidos— y vuelve
 * el problema que los cuadros venían a quitar: el aviso empujando hacia abajo
 * la hora a hora y los días. Con el tope, el bloque mide siempre lo mismo haya
 * tres avisos o doce, y los que no caben se cuentan en un `+N` que los
 * despliega al tocarlo.
 *
 * Cuatro es el tope, pero manda lo que **quepa en una fila**: con el tamaño de
 * interfaz al máximo los dp crecen y la pantalla no, así que ahí entran tres,
 * y poner cuatro sería partir la fila en dos que es justo lo que se evita.
 */
internal fun visibleAlertSquares(
    width: Dp,
    size: Dp = ALERT_SQUARE_SIZE,
    gap: Dp = ALERT_SQUARE_GAP,
    max: Int = ALERT_MAX_SQUARES,
): Int {
    if (width < size) return 1
    val caben = ((width.value + gap.value) / (size.value + gap.value)).toInt()
    return caben.coerceIn(1, max)
}

private const val ALERT_MAX_SQUARES = 4
private const val ALERT_FADE_MILLIS = 140

/** Lo que tarda el símbolo y el nombre en llegar del cuadro a la cabecera. */
private const val ALERT_FLIGHT_MILLIS = 300

/**
 * El vuelo del símbolo y del nombre, con **duración conocida**.
 *
 * El nombre viaja con `sharedBounds` y no con `sharedElement`: el segundo
 * vuelve a medir el texto con el ancho que tiene la animación en cada
 * fotograma, y como el ancho de salida es el del cuadro —más estrecho que el
 * de la cabecera— a media llegada "Costeros" se quedaba en "Costero", con
 * la última letra recortada justo donde iba a aparecer el nivel. `sharedBounds`
 * lo mide una vez y **escala** lo medido, que es lo que hace falta cuando los
 * dos extremos son el mismo texto a dos tamaños.
 *
 * El viaje por defecto es un muelle, y un muelle no termina cuando parece:
 * llega enseguida y se queda rematando unos fotogramas más. Con un tiempo fijo,
 * la superficie, el símbolo, el nombre y el nivel llegan a la vez, y el nivel
 * sabe cuándo es la mitad del camino, que es cuando empieza a encenderse.
 */
private val ALERT_FLIGHT = BoundsTransform { _, _ ->
    tween<Rect>(ALERT_FLIGHT_MILLIS, easing = FastOutSlowInEasing)
}

private fun iconKey(group: AlertGroup) = "aviso-icono-${group.type}-${group.level}"

private fun nameKey(group: AlertGroup) = "aviso-nombre-${group.type}-${group.level}"

private fun levelKey(group: AlertGroup) = "aviso-nivel-${group.type}-${group.level}"

private fun surfaceKey(group: AlertGroup) = "aviso-fondo-${group.type}-${group.level}"

private fun contentKey(group: AlertGroup) = "aviso-contenido-${group.type}-${group.level}"

private val ALERT_SHAPE = RoundedCornerShape(16.dp)

/**
 * La superficie de un aviso, **la misma** para el cuadro y para la tarjeta: al
 * abrir y cerrar se redimensiona de un sitio al otro.
 *
 * El fondo va aparte del contenido. Es un `sharedElement` vacío que se vuelve a
 * medir en cada fotograma, así que ni se deforman las esquinas ni se funden dos
 * fondos translúcidos, que a medio camino se verían más claros. El contenido
 * se mide una sola vez, a su tamaño final, y el recorte lo va descubriendo: sin
 * [SharedTransitionScope.skipToLookaheadSize] el texto de AEMET cambiaría de
 * renglones mientras la tarjeta crece.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun AlertSurface(
    group: AlertGroup,
    shared: SharedTransitionScope,
    visibility: AnimatedVisibilityScope,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val color = group.level.toColor()
    with(shared) {
        Box(modifier) {
            NuboCard(
                modifier = Modifier
                    .matchParentSize()
                    .sharedElement(
                        rememberSharedContentState(surfaceKey(group)),
                        visibility,
                        boundsTransform = ALERT_FLIGHT,
                    ),
                cornerRadius = 16.dp,
                tint = color.copy(alpha = 0.12f),
                accent = color,
            ) {}
            Box(
                modifier = Modifier
                    .sharedBounds(
                        rememberSharedContentState(contentKey(group)),
                        visibility,
                        enter = fadeIn(tween(ALERT_FLIGHT_MILLIS)),
                        exit = fadeOut(tween(ALERT_FADE_MILLIS)),
                        boundsTransform = ALERT_FLIGHT,
                        resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
                        clipInOverlayDuringTransition = OverlayClip(ALERT_SHAPE),
                        zIndexInOverlay = 1f,
                    )
                    .clip(ALERT_SHAPE)
                    .skipToLookaheadSize(),
                content = content,
            )
        }
    }
}

/**
 * El cuadro de un aviso: el símbolo del fenómeno, su nombre y el color del
 * nivel.
 *
 * El nivel **no va escrito** aquí: lo dice el color, como en la franja de las
 * filas de días, y en 84 dp una palabra más sobra. Lo recoge el
 * `contentDescription`, con fenómeno y nivel, porque un lector de pantalla no
 * ve colores, y la palabra sale escrita en la cabecera del detalle al abrirlo.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun AlertSquare(
    group: AlertGroup,
    onClick: () -> Unit,
    shared: SharedTransitionScope,
    visibility: AnimatedVisibilityScope,
) {
    val color = group.level.toColor()

    AlertSurface(
        group = group,
        shared = shared,
        visibility = visibility,
        modifier = Modifier.size(ALERT_SQUARE_SIZE),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = onClick)
                .padding(horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            with(shared) {
                NuboIcon(
                    glyphForType(group.type),
                    contentDescription = stringResource(
                        R.string.alert_badge,
                        stringResource(group.type.labelRes),
                        stringResource(group.level.labelRes),
                    ),
                    fill = color,
                    modifier = Modifier
                        .sharedElement(
                            rememberSharedContentState(iconKey(group)),
                            visibility,
                            boundsTransform = ALERT_FLIGHT,
                            zIndexInOverlay = 2f,
                        )
                        .size(26.dp),
                )
                Spacer(Modifier.height(6.dp))
                Box {
                    Text(
                        stringResource(group.type.labelRes),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.W600,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        lineHeight = 13.sp,
                        modifier = Modifier.sharedBounds(
                            rememberSharedContentState(nameKey(group)),
                            visibility,
                            boundsTransform = ALERT_FLIGHT,
                            zIndexInOverlay = 2f,
                        ),
                    )
                    // El nivel no se ve en el cuadro: está aquí, invisible y
                    // sin ocupar, para que el de la cabecera salga justo del
                    // final del nombre y viaje pegado a él.
                    Text(
                        " " + stringResource(group.level.labelRes),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.W600,
                        maxLines = 1,
                        lineHeight = 13.sp,
                        modifier = Modifier
                            .clearAndSetSemantics {}
                            .align(Alignment.CenterEnd)
                            .layout { measurable, _ ->
                                val placeable = measurable.measure(Constraints())
                                layout(0, 0) { placeable.place(0, -placeable.height / 2) }
                            }
                            .sharedBounds(
                                rememberSharedContentState(levelKey(group)),
                                visibility,
                                enter = EnterTransition.None,
                                exit = ExitTransition.None,
                                boundsTransform = ALERT_FLIGHT,
                                zIndexInOverlay = 2f,
                            )
                            .alpha(0f),
                    )
                }
            }
        }
    }
}

/**
 * El aviso abierto: una línea con el símbolo, el fenómeno y el nivel, y debajo
 * lo que publica AEMET de cada tramo.
 *
 * La cabecera dice lo mismo que decía el cuadro más el nivel en palabras, que
 * es lo único que allí solo estaba en el color. Va **toda seguida** —"Costeros
 * Rojo"— en vez de repartida entre un cuadro y una píldora: es un renglón que
 * se lee de una pasada, y deja el alto de la tarjeta para lo que importa, que
 * es el texto de AEMET. Tocarla, en cualquier parte, la cierra.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun AlertPanel(
    group: AlertGroup,
    now: ZonedDateTime,
    onClose: () -> Unit,
    shared: SharedTransitionScope,
    visibility: AnimatedVisibilityScope,
) {
    val color = group.level.toColor()
    val levelAlpha by visibility.transition.animateFloat(
        transitionSpec = {
            if (targetState == EnterExitState.Visible) {
                tween(ALERT_FLIGHT_MILLIS / 2, delayMillis = ALERT_FLIGHT_MILLIS / 2)
            } else {
                tween(ALERT_FLIGHT_MILLIS / 2)
            }
        },
        label = "nivel",
    ) { if (it == EnterExitState.Visible) 1f else 0f }

    AlertSurface(
        group = group,
        shared = shared,
        visibility = visibility,
        modifier = Modifier.fillMaxWidth(),
    ) {
        // Se cierra tocando en cualquier parte, no solo en la cabecera: con
        // una mano, el renglón de arriba queda lejos.
        Column(modifier = Modifier.fillMaxWidth().clickable(onClick = onClose)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                with(shared) {
                    NuboIcon(
                        glyphForType(group.type),
                        contentDescription = null,
                        fill = color,
                        modifier = Modifier
                            .sharedElement(
                                rememberSharedContentState(iconKey(group)),
                                visibility,
                                boundsTransform = ALERT_FLIGHT,
                                zIndexInOverlay = 2f,
                            )
                            .size(22.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    // El fenómeno va **aparte** del nivel y no en un solo
                    // texto, aunque se lean seguidos: es el mismo trozo que
                    // viene volando del cuadro, y para que vuele sin más que
                    // crecer tiene que decir exactamente lo mismo en los dos
                    // sitios. Con el nivel pegado dentro, lo que se ve a
                    // medio camino son dos textos distintos cruzándose.
                    Text(
                        stringResource(group.type.labelRes),
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.W600,
                        maxLines = 1,
                        modifier = Modifier.sharedBounds(
                            rememberSharedContentState(nameKey(group)),
                            visibility,
                            boundsTransform = ALERT_FLIGHT,
                            zIndexInOverlay = 2f,
                        ),
                    )
                    // El nivel viaja **pegado al final del nombre** y se
                    // enciende en la segunda mitad del vuelo, así que llegan
                    // juntos. Encendido al aterrizar, aparecía de golpe con
                    // todo lo demás ya quieto; y encendido antes pero fijo en
                    // su sitio, el nombre le pasaba por encima al entrar desde
                    // la derecha. Al cerrar se apaga en la primera mitad.
                    Text(
                        " " + stringResource(group.level.labelRes),
                        color = color,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.W600,
                        maxLines = 1,
                        modifier = Modifier
                            .sharedBounds(
                                rememberSharedContentState(levelKey(group)),
                                visibility,
                                enter = EnterTransition.None,
                                exit = ExitTransition.None,
                                boundsTransform = ALERT_FLIGHT,
                                zIndexInOverlay = 2f,
                            )
                            .alpha(levelAlpha),
                    )
                }
            }

            Column(
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                group.alerts.forEach { AlertDetail(it, now) }
            }
        }
    }
}

@Composable
private fun AlertDetail(alert: WeatherAlert, now: ZonedDateTime) {
    val formatter = remember {
        DateTimeFormatter.ofPattern("EEE d, HH:mm")
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.18f))
            .padding(12.dp),
    ) {
        Text(
            alert.areaDescription,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.W600,
        )

        alertTiming(alert, now)?.let { timing ->
            Spacer(Modifier.height(4.dp))
            Text(timing.label(formatter), color = Color.White, fontSize = 13.sp)
        }

        // Cada país pone su titular, y las condiciones piden no cambiar lo que dice.
        if (alert.isFromMeteoAlarm) {
            val event = alert.event.takeUnless { alert.headline.contains(it, ignoreCase = true) }
            listOfNotNull(event, alert.headline.takeUnless { it.isBlank() || it == alert.description })
                .forEach {
                    Spacer(Modifier.height(4.dp))
                    Text(it, color = Color.White, fontSize = 13.sp)
                }
        }

        if (alert.onset != null || alert.expires != null) {
            Spacer(Modifier.height(4.dp))
            val from = alert.onset?.format(formatter).orEmpty()
            val to = alert.expires?.format(formatter).orEmpty()
            Text(
                listOf(from, to).filter { it.isNotBlank() }.joinToString(" → "),
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.sp,
            )
        }

        if (alert.probability.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.alert_probability, alert.probability),
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.sp,
            )
        }

        if (alert.description.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(alert.description, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
        }

        if (alert.instruction.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(alert.instruction, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
        }

        val origin = listOfNotNull(alert.sender, alert.issued?.format(formatter))
        if (origin.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.alert_issued, origin.joinToString(" · ")),
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun AlertTiming.label(day: DateTimeFormatter): String = when (this) {
    is AlertTiming.StartsIn -> when (unit) {
        ChronoUnit.MINUTES -> stringResource(R.string.alert_starts_minutes, amount)
        ChronoUnit.HOURS -> stringResource(R.string.alert_starts_hours, amount)
        else -> pluralStringResource(R.plurals.alert_starts_days, amount, amount)
    }
    is AlertTiming.EndsAt -> when (daysAhead) {
        0L -> stringResource(R.string.alert_until, at.format(ALERT_HOUR))
        1L -> stringResource(R.string.alert_until_tomorrow, at.format(ALERT_HOUR))
        else -> stringResource(R.string.alert_until_day, at.format(day))
    }
}

private val ALERT_HOUR: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** Dice que no se sabe si hay avisos: sin esto, la ciudad parecería a salvo. */
@Composable
fun AlertsUnchecked(modifier: Modifier = Modifier) {
    NuboCard(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NuboIcon(
                Glyph.CLOUD_OFF,
                null,
                modifier = Modifier.size(18.dp),
            )
            Text(
                stringResource(R.string.alerts_unchecked),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp,
            )
        }
    }
}

/** La fuente y el enlace que MeteoAlarm exige junto a sus avisos. Al tocarlo abre su web. */
@Composable
fun MeteoAlarmLink(modifier: Modifier = Modifier, textAlign: TextAlign = TextAlign.Start) =
    AlertsSource(R.string.meteoalarm_source, R.string.meteoalarm_site, METEOALARM_URL, modifier, textAlign)

/** La cita que AEMET pide en su nota legal a quien reutiliza sus avisos. */
@Composable
fun AemetLink(modifier: Modifier = Modifier, textAlign: TextAlign = TextAlign.Start) =
    AlertsSource(R.string.aemet_source, R.string.aemet_site, AEMET_URL, modifier, textAlign)

@Composable
private fun AlertsSource(
    @StringRes source: Int,
    @StringRes site: Int,
    url: String,
    modifier: Modifier,
    textAlign: TextAlign,
) {
    val uriHandler = LocalUriHandler.current
    Text(
        stringResource(R.string.alerts_source, stringResource(source), stringResource(site)),
        color = Color.White.copy(alpha = 0.55f),
        fontSize = 12.sp,
        textAlign = textAlign,
        modifier = modifier
            // Sin navegador instalado no hay nada que abrir.
            .clickable { runCatching { uriHandler.openUri(url) } }
            .padding(vertical = 6.dp),
    )
}

private const val METEOALARM_URL = "https://www.meteoalarm.org"
private const val AEMET_URL = "https://www.aemet.es"


/**
 * Icono del fenómeno.
 *
 * Se comparte con el carrusel horario para que un aviso de viento se vea igual
 * en la tarjeta desplegable y en la hora concreta a la que afecta.
 */
internal fun glyphForType(type: AlertType): Glyph = when (type) {
    AlertType.WIND -> Glyph.WIND
    AlertType.COASTAL -> Glyph.WAVE
    AlertType.RAIN -> Glyph.DROP
    AlertType.SNOW -> Glyph.SNOWFLAKE
    AlertType.THUNDERSTORM -> Glyph.BOLT
    AlertType.TEMPERATURE -> Glyph.THERMOMETER
    AlertType.FOG -> Glyph.FOG
    AlertType.FLOOD -> Glyph.FLOOD
    AlertType.FIRE -> Glyph.FIRE
    else -> Glyph.WARNING
}
