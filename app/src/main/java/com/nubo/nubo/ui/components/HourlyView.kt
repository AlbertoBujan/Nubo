package com.nubo.nubo.ui.components

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.border
import com.nubo.nubo.ui.theme.LocalNuboStyle
import com.nubo.nubo.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nubo.nubo.domain.model.HourlyForecast
import com.nubo.nubo.domain.model.TemperatureSpread
import com.nubo.nubo.domain.model.WeatherAlert
import com.nubo.nubo.domain.weather.RainOutlook
import com.nubo.nubo.domain.weather.WeatherCode
import com.nubo.nubo.domain.weather.hourAlerts
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.atanh
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.math.tanh
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import com.nubo.nubo.domain.model.Units

/**
 * Horas que caben a la vez, y tamaño del bloque que avanza cada deslizamiento.
 *
 * El ancho de cada columna se **calcula** a partir del de la tarjeta en vez de
 * ser fijo: con una anchura fija de 65 dp la sexta hora se cortaba por la mitad
 * en la posición inicial, porque no había ninguna relación entre ese número y
 * el ancho real de la pantalla.
 */
/** Cuántas horas se enseñan de una vez cuando hay sitio de sobra. */
private const val MAX_VISIBLE_HOURS = 6

/** Y el mínimo por debajo del cual el bloque deja de tener sentido. */
private const val MIN_VISIBLE_HOURS = 3

/**
 * Lo que necesita una columna para que no se aprieten "12 km/h" ni la hora.
 *
 * Es la medida que decide cuántas caben: al agrandar la interfaz los dp crecen
 * pero la pantalla no, así que el ancho de la tarjeta en dp **encoge** y las
 * seis de siempre dejarían de caber. También sirve para pantallas estrechas,
 * donde el problema es el mismo sin haber tocado ningún ajuste.
 */
internal val MIN_COLUMN_WIDTH = 54.dp

/** Cuántas columnas caben en [cardWidth] sin apretarlas. */
internal fun visibleHoursIn(cardWidth: Dp, minColumn: Dp = MIN_COLUMN_WIDTH): Int =
    (cardWidth.value / minColumn.value).toInt().coerceIn(MIN_VISIBLE_HOURS, MAX_VISIBLE_HOURS)

private val CHART_HEIGHT = 118.dp

/** Lo que mide la barra de la lluvia más fuerte. */
private val RAIN_BAR_MAX_HEIGHT = 58.dp

/** Lluvia en una hora con la que la barra llega arriba: donde AEMET empieza a llamarla fuerte. */
private const val RAIN_BAR_FULL_MM = 15.0

/** Lo que tarda la curva en trazarse de lado a lado. */
private const val CHART_DRAW_MILLIS = 1100

/** Lo que cada columna espera respecto a la anterior. */
private const val COLUMN_STAGGER_MILLIS = 55

private val DEW_COLOR = Color(0xFF80DEEA)

/**
 * Formatos de fecha **en el idioma del teléfono**.
 *
 * Antes forzaban `es-ES`, y con razón: sin eso los días salían en el idioma
 * del sistema dentro de una interfaz que solo hablaba español, y quedaba peor.
 * Ahora que la app se traduce, ese arreglo sería el fallo — pondría "lunes"
 * dentro de una pantalla en inglés.
 */
private val SHORT_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE")
private val HOUR: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** Carrusel horario con el gráfico de temperaturas debajo. */
@Composable
fun HourlyView(
    forecasts: List<HourlyForecast>,
    alerts: List<WeatherAlert>,
    /** El momento actual y el día que es allí. */
    now: java.time.Instant,
    today: LocalDate,
    modifier: Modifier = Modifier,
    /** Cuándo empieza o para de llover; va junto al título. */
    rain: RainOutlook? = null,
    /**
     * Dato que se estrena, o nulo si no hay nada que estrenar.
     *
     * Cuando cambia, la gráfica se traza de izquierda a derecha en vez de
     * aparecer hecha. Es el dato y no un sí/no porque al refrescar hay que
     * poder distinguir una actualización de la siguiente.
     */
    animateFrom: Any? = null,
) {
    if (forecasts.isEmpty()) return

    // La lista se recorta a un múltiplo de [VISIBLE_HOURS] para que el último
    // bloque no se quede a medias, con media columna cortada a cada lado.
    // `HourlyForecast.MAX_HOURS` ya es múltiplo de seis, así que normalmente
    // esto no quita nada; hace falta cuando llegan menos horas de las
    // esperadas, por ejemplo al leer una caché ya muy consumida.
    // Se recorta más abajo, cuando ya se sabe cuántas columnas caben.

    val hasAnyRain = remember(forecasts) {
        forecasts.any { (it.precipitationProbability ?: 0) > 0 }
    }
    val scrollState = rememberScrollState()

    // De 0 a 1, lo que lleva trazado la curva. Sin nada que estrenar nace en 1
    // y el dibujo es el de siempre, sin recorte ni fotograma de más.
    val reveal = remember(animateFrom) { Animatable(if (animateFrom == null) 1f else 0f) }
    LaunchedEffect(animateFrom) {
        if (animateFrom != null) {
            reveal.animateTo(1f, tween(CHART_DRAW_MILLIS, easing = LinearEasing))
        }
    }

    // Índice de la hora más cercana al momento actual. Se calcula una sola vez
    // aquí y no dentro de cada columna: comparando por separado, dos horas
    // contiguas podían cumplir el criterio y ambas se rotulaban "Ahora".
    val nowIndex = remember(forecasts, now) {
        forecasts.indices.minByOrNull {
            java.time.Duration.between(forecasts[it].dateTime.toInstant(), now).abs().toMillis()
        } ?: -1
    }

    // El título va **fuera** de la tarjeta, como el de los próximos días.
    // `SectionTitle` solo se usa en esos dos sitios y son lo mismo —el
    // encabezado de una sección de la página—, así que tenerlo dentro en uno y
    // fuera en el otro los hacía parecer cosas distintas. Los rótulos de Sol y
    // Luna sí van dentro, pero no son encabezados: son la etiqueta de una
    // tarjetita, y de hecho ni siquiera usan este componente.
    Column(modifier.fillMaxWidth()) {
        // Con la interfaz o la letra grandes no caben juntos: el aviso baja de línea.
        FlowRow(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SectionTitle(Glyph.CLOCK, stringResource(R.string.next_hours))
            if (rain != null) RainNotice(rain, Modifier.align(Alignment.CenterVertically))
        }

        NuboCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 24.dp,
        ) {
            // Sin margen abajo: las barras de lluvia salen del borde de la tarjeta.
            Column(Modifier.padding(top = 14.dp)) {
            BoxWithConstraints {
                // El ancho de columna se redondea a **píxeles enteros**, que es
                // lo que hace el layout al medirla, y de ahí sale el bloque.
                // Calculándolo en `Dp` el bloque salía 1160 px mientras las seis
                // columnas medían 1158: dos píxeles de desfase por bloque que
                // desalineaban el carrusel a los pocos gestos.
                val density = LocalDensity.current
                val visibleHours = visibleHoursIn(maxWidth)
                val itemPx = columnWidthPx(with(density) { maxWidth.toPx() }, visibleHours)
                val itemWidth = with(density) { itemPx.toDp() }
                val blockPx = itemPx * visibleHours
                val blockWidth = itemWidth * visibleHours

                // La lista se recorta a un múltiplo de las columnas visibles
                // para que el último bloque no se quede a medias, con media
                // columna cortada a cada lado.
                val hours = remember(forecasts, visibleHours) {
                    val whole = forecasts.size - forecasts.size % visibleHours
                    if (whole == 0) forecasts else forecasts.take(whole)
                }

                // El gesto vive en toda la tarjeta y no solo en la fila de
                // columnas: el gráfico ocupa la mitad de abajo y está fuera
                // del área desplazable, así que arrastrando sobre él no
                // pasaba nada.
                // Resistencia en los topes: sin ella el gesto se quedaba
                // completamente muerto al llegar al principio o al final.
                val edge = remember { EdgeResistance() }
                edge.limit = with(density) { MAX_EDGE_PULL.toPx() }

                Column(
                    Modifier
                        // Justo un bloque de ancho. Con la holgura sobrante de
                        // la tarjeta, el tope del scroll caía a media columna
                        // del último bloque y no se llegaba a encajar.
                        .width(blockWidth)
                        .nestedScroll(remember(edge) { stayInsideCard(edge) })
                        .scrollable(
                            state = scrollState,
                            orientation = Orientation.Horizontal,
                            flingBehavior = rememberBlockFling(scrollState, blockPx),
                            // Arrastrar hacia la izquierda avanza en el tiempo,
                            // igual que hace `horizontalScroll` por dentro.
                            reverseDirection = true,
                        ),
                ) {
                    // Desplaza el contenido pero **no** captura el gesto: de
                    // eso se encarga la columna entera. Con las dos activas,
                    // arrastrar sobre las horas y arrastrar sobre el gráfico
                    // serían dos gestos distintos sobre el mismo estado.
                    //
                    // El empuje del tope mueve la fila, pero no el lienzo de
                    // la gráfica: ese se queda quieto y desplaza lo que
                    // dibuja. Moviéndolo entero se despegaba del borde y
                    // dejaba una franja vacía con un corte vertical.
                    Row(
                        Modifier
                            .graphicsLayer { translationX = edge.pull }
                            .horizontalScroll(scrollState, enabled = false),
                    ) {
                        hours.forEachIndexed { index, forecast ->
                            HourColumn(
                                forecast = forecast,
                                alerts = alerts,
                                hasAnyRain = hasAnyRain,
                                isNow = index == nowIndex,
                                today = today,
                                animateFrom = animateFrom,
                                // Escalonado: la fila se enciende al ritmo al
                                // que la curva de debajo la va alcanzando.
                                animationDelay = index * COLUMN_STAGGER_MILLIS,
                                modifier = Modifier.width(itemWidth),
                            )
                        }
                    }

                    // El gráfico no va dentro del scroll: ocupa el ancho de la
                    // tarjeta y se dibuja desplazado a mano. Así la curva no
                    // arrastra consigo el trabajo de medir todas las columnas.
                    TemperatureChart(
                        forecasts = hours,
                        units = LocalUnits.current,
                        itemWidth = itemWidth,
                        scroll = { scrollState.value },
                        pull = { edge.pull },
                        reveal = reveal.value,
                        modifier = Modifier
                            .width(blockWidth)
                            .height(CHART_HEIGHT),
                    )
                }
            }
            }
        }
    }
}

/**
 * Se queda con todo el desplazamiento horizontal que sobra dentro de la
 * tarjeta, sin dejarlo subir al carrusel de ciudades.
 *
 * Sin esto, al llegar al principio o al final de las horas el resto del gesto
 * pasaba al `HorizontalPager` y **cambiaba de ciudad**: los dos deslizamientos
 * son el mismo movimiento del dedo y colisionan justo en los extremos, que es
 * donde uno esperaría que simplemente no pasara nada.
 *
 * Solo se consume la componente horizontal. La vertical se deja pasar entera
 * porque es la que hace correr la página.
 */
private fun stayInsideCard(edge: EdgeResistance) = object : NestedScrollConnection {

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        // Volver sin soltar el dedo primero recoge el empuje y solo lo que
        // sobre mueve las horas. Si el carrusel se llevaba el movimiento
        // —que ya podía, porque se aleja del tope—, el empuje no recibía nada
        // con lo que deshacerse y la franja vacía del borde viajaba con el
        // contenido hasta soltar.
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        return Offset(edge.retract(available.x), 0f)
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        // Lo que sobra es justo lo que el carrusel no ha podido recorrer: se
        // aprovecha para empujar la tarjeta antes de quedárselo.
        if (available.x != 0f) edge.push(available.x)
        return Offset(available.x, 0f)
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        // Se llama al soltar, haya habido inercia o no, así que sirve de aviso
        // de que el dedo ya no está.
        edge.release()
        return Velocity(available.x, 0f)
    }
}

/**
 * Empuje elástico de la tarjeta contra sus topes.
 *
 * El efecto de rebote de Android no sirve aquí, y no por capricho: el sobrante
 * se despacha a los padres —donde [stayInsideCard] tiene que quedárselo para
 * que no cambie de ciudad— **antes** de que el efecto llegue a verlo. Dejarlo
 * pasar para que el efecto funcione es exactamente devolverle el gesto al
 * carrusel de ciudades.
 *
 * Así que el empuje se lleva desde el mismo sitio donde ya se intercepta ese
 * sobrante. El desplazamiento crece con **rendimiento decreciente**: un
 * arrastre grande apenas mueve más que uno mediano, que es lo que se siente
 * como un tope elástico y no como algo roto.
 */
@Stable
private class EdgeResistance {

    /** Cuánto se puede llegar a mover, en píxeles. */
    var limit: Float = 0f

    /** Desplazamiento a pintar. */
    var pull by mutableFloatStateOf(0f)
        private set

    /** Arrastre acumulado sin amortiguar, del que sale [pull]. */
    private var raw = 0f

    fun push(delta: Float) {
        if (limit <= 0f) return
        raw += delta
        pull = edgePull(raw, limit)
    }

    /**
     * Deshace el empuje con un movimiento en sentido contrario y devuelve lo
     * que se ha gastado en ello, que es lo que el carrusel ya no debe recorrer.
     *
     * Se deshace en píxeles **visibles**, no en arrastre acumulado: de vuelta
     * el contenido sigue al dedo uno a uno. Descontándolo de [raw], tras un
     * tirón largo —donde la tangente ya está plana— el dedo volvía un buen
     * trecho sin que el borde se moviera.
     */
    fun retract(delta: Float): Float {
        val back = retraction(pull, delta)
        if (back == 0f) return 0f
        pull += back
        raw = rawForPull(pull, limit)
        return back
    }

    suspend fun release() {
        if (pull == 0f) {
            raw = 0f
            return
        }
        animate(
            initialValue = pull,
            targetValue = 0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
        ) { value, _ -> pull = value }
        raw = 0f
    }
}

/** Lo que llega a moverse la tarjeta cuando ya no hay más horas. */
internal val MAX_EDGE_PULL = 27.dp

/**
 * Desplazamiento visible para un arrastre acumulado de [raw] contra el tope.
 *
 * La tangente hiperbólica da el rendimiento decreciente: los primeros píxeles
 * se notan casi enteros y a partir de ahí cuesta cada vez más, sin llegar
 * nunca a [limit]. Es lo que se siente como un tope elástico en vez de como
 * algo que se ha soltado.
 */
internal fun edgePull(raw: Float, limit: Float): Float =
    if (limit <= 0f) 0f else limit * tanh(raw / limit)

/**
 * Inverso de [edgePull]: el arrastre acumulado que da ese [pull].
 *
 * La proporción se acota por debajo de uno porque, tras un tirón largo, la
 * tangente redondea justo al tope en `Float` y su inversa sería infinita.
 */
internal fun rawForPull(pull: Float, limit: Float): Float =
    if (limit <= 0f) 0f else limit * atanh((pull / limit).coerceIn(-MAX_PULL_RATIO, MAX_PULL_RATIO))

private const val MAX_PULL_RATIO = 0.999f

/**
 * Parte de [delta] que se lleva deshacer un empuje de [pull].
 *
 * Solo cuenta lo que va en sentido contrario al empuje, y nunca más de lo que
 * hay que deshacer: lo que sobre es avance de verdad y es del carrusel.
 */
internal fun retraction(pull: Float, delta: Float): Float = when {
    pull == 0f || delta == 0f || (pull > 0f) == (delta > 0f) -> 0f
    abs(delta) >= abs(pull) -> -pull
    else -> delta
}

/**
 * Inercia que asienta el carrusel en bloques de tantas horas como quepan.
 *
 * El destino se limita a los dos bloques contiguos, así que **un gesto avanza
 * un bloque** por rápido que sea: dejar que la inercia decidiera haría que un
 * mismo movimiento saltara dos o tres según la fuerza, y la predicción por
 * horas se lee de seis en seis, no a ojo.
 *
 * Al soltar sin apenas velocidad el destino es el bloque más cercano, que es
 * lo que devuelve la columna a su sitio si el arrastre se queda a medias.
 */
@Composable
private fun rememberBlockFling(scrollState: ScrollState, blockWidth: Float): FlingBehavior {
    val decay = remember { exponentialDecay<Float>() }
    return remember(scrollState, blockWidth, decay) {
        BlockFlingBehavior(scrollState, blockWidth, decay)
    }
}

private class BlockFlingBehavior(
    private val scrollState: ScrollState,
    private val blockWidth: Float,
    private val decay: DecayAnimationSpec<Float>,
) : FlingBehavior {

    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        if (blockWidth <= 0f) return initialVelocity

        val current = scrollState.value.toFloat()
        val target = blockTarget(
            current = current,
            projected = decay.calculateTargetValue(current, initialVelocity),
            blockWidth = blockWidth,
            maxScroll = scrollState.maxValue.toFloat(),
        )

        // Ya está donde tiene que estar: no hay nada que animar. Y sobre todo,
        // no se le puede pasar la velocidad del dedo a un muelle que no tiene
        // recorrido. En los extremos, ese muelle se lanzaba más allá del tope,
        // el `scrollBy` se comía el tramo imposible, y al volver sí movía: un
        // gesto contra el principio de la lista dejaba el carrusel casi una
        // columna adentro.
        if (target == current) return 0f

        var last = current
        AnimationState(initialValue = current, initialVelocity = initialVelocity).animateTo(
            targetValue = target,
            // Muelle sin rebote: recoge la velocidad del dedo, así que el
            // frenado no da un tirón al empezar la animación.
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        ) {
            val delta = value - last
            last = value
            // Si el muelle se pasa de largo y el scroll no puede seguirle, se
            // corta aquí en vez de dejar que la vuelta arrastre el contenido.
            if (abs(scrollBy(delta) - delta) > 0.5f) cancelAnimation()
        }
        return 0f
    }
}

@Composable
private fun HourColumn(
    forecast: HourlyForecast,
    alerts: List<WeatherAlert>,
    hasAnyRain: Boolean,
    isNow: Boolean,
    today: LocalDate,
    /** Dato que se estrena, o nulo; ver `countUpTo`. */
    animateFrom: Any?,
    /** Retardo de esta columna, para que la fila se anime de izquierda a derecha. */
    animationDelay: Int,
    modifier: Modifier = Modifier,
) {

    val dayLabel = when (forecast.dateTime.toLocalDate()) {
        today -> stringResource(R.string.today)
        today.plusDays(1) -> stringResource(R.string.tomorrow)
        // El locale va explícito: sin él se usa el del dispositivo y los días
        // salían en inglés ("Wed") en un teléfono configurado en otro idioma.
        else -> forecast.dateTime.format(SHORT_DAY)
            .replaceFirstChar { it.uppercase() }
            .removeSuffix(".")
    }

    // Todos los fenómenos de esa hora, sin tope. Enseñaba **dos**, así que una
    // hora con lluvia, tormenta, costeros y viento —el peor caso real, y el
    // que de verdad hay que mirar— se quedaba en dos iconos sin decir en
    // ninguna parte que faltaban. Lo que había que acotar no era cuántos se
    // enseñan sino cómo caben, y de eso se encarga el `FlowRow`.
    val activeAlerts = remember(forecast, alerts) { hourAlerts(alerts, forecast.dateTime.toLocalDateTime()) }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(dayLabel, color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
        Text(
            if (isNow) stringResource(R.string.now) else forecast.dateTime.format(HOUR),
            color = if (isNow) Color.White else Color.White.copy(alpha = 0.85f),
            fontSize = 13.sp,
            fontWeight = if (isNow) FontWeight.W600 else FontWeight.Normal,
        )

        Spacer(Modifier.height(6.dp))

        SkyIcon(
            icon = WeatherCode.fromCode(forecast.skyStateCode).icon,
            contentDescription = stringResource(
                WeatherCode.fromCode(forecast.skyStateCode).description.labelRes,
            ),
            size = 26.dp,
        )

        // La fila de probabilidad solo ocupa sitio si alguna hora tiene lluvia,
        // para que el carrusel no quede con un hueco vacío en días secos.
        if (hasAnyRain) {
            Spacer(Modifier.height(4.dp))
            // La casilla se ocupa según el dato **final**: si dependiese del
            // que va contando, el texto aparecería a media animación en vez de
            // contar desde cero.
            val chance = forecast.precipitationProbability ?: 0
            val counted = countUpTo(chance, animateFrom, animationDelay) ?: 0
            Text(
                if (chance > 0) "$counted%" else "",
                color = LocalNuboStyle.current.rain,
                fontSize = 11.sp,
            )
        }

        Spacer(Modifier.height(4.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            forecast.windDirectionDegrees?.let { degrees ->
                WindArrow(
                    // El dato dice de dónde viene el viento; la punta enseña
                    // hacia dónde va, así que la media vuelta va aquí y lo que
                    // se anima es ya el rumbo de la punta.
                    tipDegrees = sweepTo(
                        (degrees + 180).toFloat(),
                        animateFrom,
                        animationDelay,
                    ),
                    color = LocalNuboStyle.current.onCard(windColor(forecast.windSpeed)),
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(3.dp))
            }
            val units = LocalUnits.current
            val wind = countUpTo(
                forecast.windSpeed?.let(units::speed),
                animateFrom,
                animationDelay,
            )
            Text(
                wind?.let { stringResource(units.speed.labelRes, it) }.orEmpty(),
                color = LocalNuboStyle.current.onCard(windColor(forecast.windSpeed)),
                fontSize = 10.sp,
            )
        }

        if (activeAlerts.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            // En fila mientras quepan, y a la de abajo cuando no: la columna
            // mide lo que mide —menos aún con el tamaño de interfaz al
            // máximo— y cuatro iconos en una sola fila se saldrían por el
            // lado. Partirlos es lo que permite quitar el tope.
            FlowRow(horizontalArrangement = Arrangement.Center) {
                activeAlerts.forEach { aviso ->
                    NuboIcon(
                        // El icono del fenómeno concreto (viento, costeros,
                        // nieve…) dice mucho más que un triángulo genérico.
                        glyph = glyphForType(aviso.type),
                        contentDescription = stringResource(
                            R.string.alert_badge,
                            stringResource(aviso.type.labelRes),
                            stringResource(aviso.level.labelRes),
                        ),
                        fill = aviso.level.toColor(),
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
    }
}

private fun windColor(speed: Int?): Color = when {
    speed == null -> Color.White.copy(alpha = 0.7f)
    speed >= 70 -> Color(0xFFEF5350)
    speed >= 40 -> Color(0xFFFFB74D)
    else -> Color.White.copy(alpha = 0.7f)
}

/**
 * Gráfico de temperatura y punto de rocío.
 *
 * La línea de temperatura va con un degradado según el valor de cada hora, y
 * las etiquetas se alternan —temperatura en índices pares, rocío en impares—
 * para que no se solapen cuando ambas curvas se juntan.
 */
@Composable
private fun TemperatureChart(
    forecasts: List<HourlyForecast>,
    /**
     * Solo afecta a los **rótulos**. La curva, su escala y sus colores se
     * calculan en grados Celsius: la forma de la curva es la misma en cualquier
     * escala, y los colores están calibrados a temperaturas reales, no a
     * números.
     */
    units: Units,
    itemWidth: Dp,
    /**
     * Desplazamiento del carrusel y empuje contra el tope, en píxeles. Van en
     * lambdas para leerlos al dibujar: así el gesto solo redibuja, sin recomponer.
     */
    scroll: () -> Int,
    pull: () -> Float,
    /**
     * Cuánto se enseña, de 0 a 1, medido **en el ancho de la tarjeta**.
     *
     * No es un porcentaje del recorrido de la curva: la curva son 24 horas y
     * solo seis están a la vista, así que trazarla por su longitud llenaría lo
     * que se ve en el primer cuarto del tiempo y el resto pasaría fuera de la
     * pantalla, sin que se viera nada.
     */
    reveal: Float,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val style = LocalNuboStyle.current
    // Lo que se mide a mano no hereda la letra del tema.
    val font = MaterialTheme.typography.bodyLarge.fontFamily

    // Se dibujan las 48 horas y el recorte se encarga del resto: decidir por
    // dónde cortar la curva sale más caro que dejar que la GPU la recorte.
    Canvas(modifier.clipToBounds()) {
        val temps = forecasts.mapNotNull { it.temperature?.toFloat() }
        if (temps.isEmpty()) return@Canvas

        // Hasta dónde ha llegado el trazo. Los puntos y las etiquetas se
        // comparan contra esto para asomar cuando la línea los alcanza, en vez
        // de quedar cortados por la mitad como los cortaría un recorte.
        val revealX = if (reveal >= 1f) Float.MAX_VALUE else size.width * reveal

        val dewPoints = forecasts.map { it.dewPoint?.toFloat() }
        val hasDew = dewPoints.any { it != null }

        var maxT = temps.max()
        var minT = temps.min()
        dewPoints.filterNotNull().forEach {
            if (it > maxT) maxT = it
            if (it < minT) minT = it
        }
        if (maxT == minT) {
            maxT += 1f
            minT -= 1f
        }
        // Margen para que las curvas no se peguen a los bordes.
        val span = maxT - minT
        maxT += span * 0.05f
        minT -= span * 0.05f

        val paddingTop = 10.dp.toPx()
        val paddingBottom = 33.dp.toPx()
        val chartHeight = size.height - paddingTop - paddingBottom
        val itemPx = itemWidth.toPx()

        fun yFor(value: Float) = paddingTop + chartHeight * (1f - (value - minT) / (maxT - minT))

        // Cada punto va bajo el centro de su columna, y se le restan los
        // píxeles desplazados para que siga al carrusel. El empuje del tope se
        // suma aquí, y el hueco que abre lo tapa el tramo de `extendToEdges`.
        val shift = pull() - scroll()
        val points = forecasts.mapIndexed { i, forecast ->
            Offset(
                (i + 0.5f) * itemPx + shift,
                yFor(forecast.temperature?.toFloat() ?: minT),
            )
        }

        val guide = Color.White.copy(alpha = 0.1f)
        drawLine(guide, Offset(0f, paddingTop), Offset(size.width, paddingTop), 1f)
        drawLine(
            guide,
            Offset(0f, size.height - paddingBottom),
            Offset(size.width, size.height - paddingBottom),
            1f,
        )

        // Separadores verticales por hora.
        points.forEach { point ->
            drawLine(
                Color.White.copy(alpha = 0.03f),
                Offset(point.x, 0f),
                Offset(point.x, size.height),
                1f,
            )
        }

        // Antes que las curvas, para que las líneas y sus cifras queden encima.
        drawRainBars(forecasts, points, itemPx, revealX)

        if (hasDew) {
            drawDewCurve(measurer, forecasts, dewPoints, points, ::yFor, minT, revealX, units, font)
        }

        drawTemperatureCurve(measurer, forecasts, points, paddingTop, revealX, units, font, style.ink)
    }
}

/**
 * Cuánto sube la barra de una hora con [mm] de lluvia, de 0 a 1.
 *
 * La escala es fija, no relativa a la hora más lluviosa: así una llovizna se ve
 * baja aunque no llueva más en todo el día. Va por la raíz porque la mayoría de
 * las horas no llegan a un milímetro, y en proporción no se verían.
 */
internal fun rainBarFraction(mm: Double?): Float =
    sqrt(((mm ?: 0.0) / RAIN_BAR_FULL_MM).coerceIn(0.0, 1.0)).toFloat()

/** Una barra por hora con lluvia, desde el borde de abajo. */
private fun DrawScope.drawRainBars(
    forecasts: List<HourlyForecast>,
    points: List<Offset>,
    itemPx: Float,
    revealX: Float,
) {
    val width = itemPx * 0.56f
    val corner = CornerRadius(4.dp.toPx())
    forecasts.forEachIndexed { i, forecast ->
        val fraction = rainBarFraction(forecast.precipitation)
        if (fraction == 0f) return@forEachIndexed
        val left = points[i].x - width / 2
        // Completa cuando el trazo llega a su borde derecho, que siempre queda a la vista.
        val grown = ((revealX - left) / width).coerceIn(0f, 1f)
        val top = size.height - RAIN_BAR_MAX_HEIGHT.toPx() * fraction * grown
        if (top >= size.height) return@forEachIndexed
        val bar = Path().apply {
            addRoundRect(
                RoundRect(
                    Rect(left, top, left + width, size.height),
                    topLeft = corner,
                    topRight = corner,
                ),
            )
        }
        drawPath(bar, RAIN_BAR_COLOR)
    }
}

/** Más oscuro que el azul de la probabilidad: el rocío, celeste, cae encima y se tiene que leer. */
private val RAIN_BAR_COLOR = Color(0xD92B7CB3)

/**
 * Dibuja [block] recortado a lo que la animación lleve trazado.
 *
 * Con el trazo terminado no se recorta nada: `clipRect` es una capa de más en
 * cada fotograma del desplazamiento, que es cuando el gráfico se redibuja sin
 * parar y no hay ninguna animación en curso.
 */
private fun DrawScope.revealed(revealX: Float, block: DrawScope.() -> Unit) {
    if (revealX >= size.width) block() else clipRect(right = revealX) { block() }
}

/**
 * Si el punto cae dentro de lo que se ve, con un margen holgado.
 *
 * Solo se consulta antes de medir y pintar texto: con 48 horas cargadas y seis
 * a la vista, rotularlas todas en cada fotograma del desplazamiento es trabajo
 * tirado. Los trazos sí se dibujan enteros y los recorta el lienzo.
 */
private fun DrawScope.isLabelVisible(x: Float): Boolean {
    val margin = 40.dp.toPx()
    return x > -margin && x < size.width + margin
}

/**
 * Prolonga una serie una columna por cada lado, siguiendo su propia pendiente.
 *
 * El primer punto cae a media columna del borde, así que sin esto la curva
 * empieza en seco con un hueco delante, y lo mismo por detrás en el último
 * bloque. Los puntos añadidos solo alimentan el trazo: no llevan círculo ni
 * etiqueta, porque no son horas, son la continuación de la línea hasta el
 * borde de la tarjeta.
 *
 * Ese tramo es también lo que se ve al tirar contra el tope: llega media
 * columna más allá del borde, así que [MAX_EDGE_PULL] no puede pasar de ahí.
 *
 * Se extrapola en línea recta en vez de prolongar en horizontal para que no
 * aparezca un codo justo en la primera hora. Es una sola columna, así que el
 * desvío está acotado a lo que sube o baja esa primera hora.
 */
internal fun extendToEdges(points: List<Offset>): List<Offset> {
    if (points.size < 2) return points
    val head = points[0] * 2f - points[1]
    val tail = points[points.lastIndex] * 2f - points[points.lastIndex - 1]
    return buildList(points.size + 2) {
        add(head)
        addAll(points)
        add(tail)
    }
}

/**
 * Los dos tiradores de cada tramo de la curva, para que **fluya** en vez de
 * escalonarse.
 *
 * La temperatura llega redondeada a grados, así que la serie real es una
 * escalera: cuatro horas a 16° y de golpe 17°. Antes cada tramo se dibujaba
 * con los tiradores a la altura de sus extremos —una cúbica con la tangente
 * **horizontal** en cada hora—, y eso convierte la escalera en una escalera
 * dibujada: un rellano en cada punto y un escalón entre dos. Con dos horas
 * iguales seguidas salía un tramo completamente plano, y la mitad de la curva
 * era eso.
 *
 * Ahora la pendiente en cada hora es la de sus **vecinas** —un Catmull-Rom,
 * con el tirador a un tercio del camino—, así que la línea empieza a subir
 * antes de llegar al escalón y sigue subiendo después: pasa por los mismos
 * puntos, que es obligatorio porque cada uno lleva su círculo y su etiqueta
 * encima, pero los une con una sola curva continua.
 *
 * Los extremos repiten su propio punto como vecino, que deja el primer y el
 * último tramo con la pendiente de su única vecina. Ahí no hace falta más:
 * `extendToEdges` ya ha puesto fuera de la tarjeta los puntos que prolongan
 * la línea hasta el borde.
 */
internal fun curveHandles(points: List<Offset>): List<Pair<Offset, Offset>> {
    if (points.size < 2) return emptyList()
    return (0 until points.size - 1).map { i ->
        val before = points[(i - 1).coerceAtLeast(0)]
        val from = points[i]
        val to = points[i + 1]
        val after = points[(i + 2).coerceAtMost(points.lastIndex)]
        (from + (to - before) / 6f) to (to - (after - from) / 6f)
    }
}

/**
 * La misma curva, troceada en una polilínea.
 *
 * La línea del rocío va **a guiones**, y un guión se reparte recorriendo
 * tramos rectos: medir sobre una cúbica para saber dónde cae cada uno es
 * mucho más caro que trocearla y medir sobre los trozos. Con doce por hora,
 * cada trozo mide menos que un guión, así que la curvatura que se pierde
 * dentro de uno no se ve.
 *
 * La sigue teniendo que atravesar los mismos puntos: cada hora lleva su punto
 * dibujado encima, y la línea pasa exactamente por ahí porque los extremos de
 * cada tramo son los propios puntos.
 */
internal fun smoothPolyline(points: List<Offset>, perHour: Int = 12): List<Offset> {
    if (points.size < 2) return points
    val handles = curveHandles(points)
    return buildList((points.size - 1) * perHour + 1) {
        add(points.first())
        handles.forEachIndexed { i, (first, second) ->
            val from = points[i]
            val to = points[i + 1]
            for (step in 1..perHour) {
                val t = step / perHour.toFloat()
                val u = 1f - t
                add(
                    from * (u * u * u) +
                        first * (3f * u * u * t) +
                        second * (3f * u * t * t) +
                        to * (t * t * t),
                )
            }
        }
    }
}

private fun DrawScope.drawDewCurve(
    measurer: TextMeasurer,
    forecasts: List<HourlyForecast>,
    dewValues: List<Float?>,
    tempPoints: List<Offset>,
    yFor: (Float) -> Float,
    minT: Float,
    revealX: Float,
    units: Units,
    font: FontFamily?,
) {
    val dewPoints = dewValues.mapIndexed { i, value ->
        Offset(tempPoints[i].x, yFor(value ?: minT))
    }

    // Línea discontinua trazada a mano: recorre cada segmento alternando
    // tramo pintado y hueco, que es más barato que extraer sub-paths.
    val dash = 6.dp.toPx()
    val gap = 4.dp.toPx()
    val color = DEW_COLOR.copy(alpha = 0.7f)

    // Curva igual que la de temperatura —ver `curveHandles`—, troceada para
    // poder repartir los guiones sobre tramos rectos. Iba de punto a punto en
    // línea recta, y al lado de una curva que fluye los codos de cada hora se
    // notaban el doble.
    val stroked = smoothPolyline(extendToEdges(dewPoints))
    fun strokeDashes() {
        // La fase se **arrastra** de un trozo al siguiente. Reiniciándola en
        // cada uno saldría un guión por trozo, que con doce por hora es una
        // línea casi continua; y antes, con un trozo por hora, era un guión
        // empezando en cada punto.
        var drawing = true
        var pending = dash
        for (i in 0 until stroked.size - 1) {
            val from = stroked[i]
            val to = stroked[i + 1]
            val delta = to - from
            val length = kotlin.math.hypot(delta.x, delta.y)
            if (length == 0f) continue

            val unit = Offset(delta.x / length, delta.y / length)
            var walked = 0f
            while (walked < length) {
                val step = minOf(pending, length - walked)
                if (drawing) {
                    drawLine(
                        color,
                        from + unit * walked,
                        from + unit * (walked + step),
                        1.5f,
                        cap = StrokeCap.Round,
                    )
                }
                walked += step
                pending -= step
                if (pending <= 0.01f) {
                    drawing = !drawing
                    pending = if (drawing) dash else gap
                }
            }
        }
    }

    revealed(revealX) { strokeDashes() }

    dewPoints.forEachIndexed { i, point ->
        if (point.x > revealX) return@forEachIndexed
        if (dewValues[i] != null) drawCircle(DEW_COLOR, 1.5.dp.toPx(), point)
    }

    // Etiquetas en índices impares, intercaladas con las de temperatura.
    val style = TextStyle(color = DEW_COLOR, fontSize = 10.sp, fontWeight = FontWeight.W500, fontFamily = font)
    for (i in 1 until dewPoints.size step 2) {
        if (dewPoints[i].x > revealX) continue
        if (!isLabelVisible(dewPoints[i].x)) continue
        val value = forecasts[i].dewPoint ?: continue
        val text = measurer.measure("${units.temperature(value)}°", style)
        drawText(
            text,
            topLeft = Offset(
                dewPoints[i].x - text.size.width / 2,
                dewPoints[i].y + 6.dp.toPx(),
            ),
        )
    }
}

private fun DrawScope.drawTemperatureCurve(
    measurer: TextMeasurer,
    forecasts: List<HourlyForecast>,
    points: List<Offset>,
    paddingTop: Float,
    revealX: Float,
    units: Units,
    font: FontFamily?,
    /** Contorno de la curva. */
    ink: Color,
) {
    val stroked = extendToEdges(points)
    val path = Path().apply {
        moveTo(stroked.first().x, stroked.first().y)
        curveHandles(stroked).forEachIndexed { i, (first, second) ->
            val end = stroked[i + 1]
            cubicTo(first.x, first.y, second.x, second.y, end.x, end.y)
        }
    }

    // El degradado se ancla a las horas reales; los tramos prolongados quedan
    // fuera del rango y `horizontalGradient` los pinta con el color del
    // extremo, que es justo lo que se quiere.
    val colors = forecasts.map {
        TemperatureColors.forTemperature(it.temperature?.toFloat() ?: 0f)
    }
    val brush = if (colors.size >= 2) {
        Brush.horizontalGradient(colors, startX = points.first().x, endX = points.last().x)
    } else {
        Brush.horizontalGradient(listOf(colors.first(), colors.first()))
    }

    // Relleno tenue bajo la curva.
    val fill = Path().apply {
        addPath(path)
        lineTo(stroked.last().x, size.height)
        lineTo(stroked.first().x, size.height)
        close()
    }
    revealed(revealX) {
        drawPath(
            fill,
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.15f), Color.Transparent),
                startY = paddingTop,
                endY = size.height,
            ),
        )

        drawPath(path, ink, style = Stroke(2.5.dp.toPx() + LINE_INK.toPx() * 2))
        drawPath(path, brush, style = Stroke(width = 2.5.dp.toPx()))
    }

    val style = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = font)
    points.forEachIndexed { i, point ->
        if (point.x > revealX) return@forEachIndexed
        val temp = forecasts[i].temperature ?: return@forEachIndexed
        if (i % 2 == 0 && isLabelVisible(point.x)) {
            val text = measurer.measure("${units.temperature(temp)}°", style)
            drawText(
                text,
                topLeft = Offset(point.x - text.size.width / 2, point.y + 8.dp.toPx()),
            )
        }
        drawCircle(ink, 2.5.dp.toPx() + LINE_INK.toPx(), point)
        drawCircle(Color.White, 2.5.dp.toPx(), point)
    }
}

/** Flecha que apunta en la dirección desde la que sopla el viento. */
@Composable
fun WindArrow(tipDegrees: Float, color: Color, modifier: Modifier = Modifier) {
    val ink = LocalNuboStyle.current.ink
    Canvas(modifier) {
        val radius = size.minDimension / 2
        val center = Offset(size.width / 2, size.height / 2)
        // Rumbo **de la punta**, no la dirección meteorológica: la media vuelta
        // que las separa se aplica en quien llama, porque es lo que hay que
        // animar cuando la flecha sale del norte.
        val radians = Math.toRadians(tipDegrees.toDouble())
        val forward = Offset(
            kotlin.math.sin(radians).toFloat(),
            -kotlin.math.cos(radians).toFloat(),
        )
        // Perpendicular, para separar las alas del eje.
        val side = Offset(-forward.y, forward.x)

        // Aguja maciza con la base ahuecada, como la de una brújula: a 12 dp
        // los tres trazos de antes se leían como una mancha, y el hueco de la
        // cola es lo que dice hacia dónde apunta sin necesidad de resolver la
        // punta. Al ser un relleno y no tres líneas, el giro no la emborrona.
        val tip = center + forward * radius
        val wing = radius * 0.62f
        val notch = center - forward * (radius * 0.35f)
        val path = Path().apply {
            moveTo(tip.x, tip.y)
            val left = center - forward * radius + side * wing
            val right = center - forward * radius - side * wing
            lineTo(left.x, left.y)
            lineTo(notch.x, notch.y)
            lineTo(right.x, right.y)
            close()
        }

        drawPath(path, ink, style = Stroke(2.2.dp.toPx(), join = StrokeJoin.Round))
        drawPath(path, color)
    }
}

@Composable
private fun RainNotice(rain: RainOutlook, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        NuboIcon(if (rain.snow) Glyph.SNOWFLAKE else Glyph.DROP, null, Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(rain.label(), color = Color.White, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
private fun RainOutlook.label(): String {
    val what = stringResource(if (snow) R.string.outlook_snow else R.string.outlook_rain)
    return when (this) {
        is RainOutlook.StartsIn ->
            if (minutes == 0) stringResource(R.string.rain_starts_now, what)
            else stringResource(R.string.rain_starts_in, what, aboutMinutes(minutes))
        is RainOutlook.StopsIn -> stringResource(R.string.rain_stops_in, aboutMinutes(minutes))
        is RainOutlook.StartsAt -> stringResource(R.string.rain_starts_at, what, HOUR.format(at))
        is RainOutlook.StartsBefore -> stringResource(R.string.rain_starts_before, what, HOUR.format(at))
        is RainOutlook.StopsAt -> stringResource(R.string.rain_stops_at, HOUR.format(at))
    }
}

@Composable
private fun aboutMinutes(minutes: Int): String = when {
    minutes < 60 -> stringResource(R.string.about_minutes, minutes)
    minutes < 90 -> stringResource(R.string.about_one_hour)
    minutes < 120 -> stringResource(R.string.about_hour_and_half)
    else -> stringResource(R.string.about_two_hours)
}

@Composable
fun SectionTitle(
    icon: Glyph,
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        NuboIcon(
            icon,
            null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.W600)
    }
}

/** Barra de rango de temperaturas al estilo iOS. */
@Composable
fun TemperatureRangeBar(
    min: Int,
    max: Int,
    globalMin: Int,
    globalMax: Int,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    /** Cuánto del tramo se ha llenado, de 0 a 1. */
    reveal: Float = 1f,
    /** Qué parte del tramo se difumina en cada extremo, de 0 a 0,5; ver [rangeFade]. */
    fadeMin: Float = 0f,
    fadeMax: Float = 0f,
) {
    val style = LocalNuboStyle.current
    val span = (globalMax - globalMin).coerceAtLeast(1).toFloat()
    val startFraction = ((min - globalMin) / span).coerceIn(0f, 1f)
    val endFraction = ((max - globalMin) / span).coerceIn(0f, 1f)

    Canvas(
        modifier
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(style.ink.copy(alpha = 0.55f))
            .border(1.5.dp, style.ink, RoundedCornerShape(height / 2)),
    ) {
        val left = size.width * startFraction
        // El tramo se llena desde su principio; el color no se estira con él,
        // porque el degradado va de la mínima a la máxima del día y moverlo
        // haría que la barra cambiase de color mientras crece.
        val right = left + (size.width * endFraction - left) * reveal.coerceIn(0f, 1f)
        if (right <= left) return@Canvas

        val cold = TemperatureColors.forTemperature(min.toFloat())
        val warm = TemperatureColors.forTemperature(max.toFloat())
        drawRoundRect(
            brush = Brush.horizontalGradient(
                0f to if (fadeMin > 0f) cold.copy(alpha = FADED_ALPHA) else cold,
                fadeMin to lerp(cold, warm, fadeMin),
                1f - fadeMax to lerp(cold, warm, 1f - fadeMax),
                1f to if (fadeMax > 0f) warm.copy(alpha = FADED_ALPHA) else warm,
                startX = left,
                endX = size.width * endFraction,
            ),
            topLeft = Offset(left, 0f),
            size = androidx.compose.ui.geometry.Size(right - left, size.height),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2),
        )
    }
}

/** Lo que queda de color en la punta de un extremo incierto. */
private const val FADED_ALPHA = 0.08f

/**
 * Qué parte de la barra se difumina en un extremo que puede variar [spread]
 * grados, en un día que va de mínima a máxima en [range].
 *
 * Es proporcional, con un suelo para que se note en un día de mucha oscilación
 * y un tope en la mitad para que los dos extremos no se pisen.
 */
internal fun rangeFade(spread: TemperatureSpread?, range: Int): Float {
    if (spread == null || !spread.isUncertain) return 0f
    return (spread.width / range.coerceAtLeast(1)).toFloat().coerceIn(0.3f, 0.5f)
}

/**
 * Dónde debe asentarse el carrusel tras un gesto.
 *
 * [projected] es donde pararía la inercia por sí sola. El destino se limita a
 * los dos bloques que rodean la posición actual, y ahí está el fondo del
 * asunto: sin ese recorte un gesto fuerte salta tres bloques y uno flojo
 * ninguno, cuando lo que se espera es que cada gesto pase de bloque.
 *
 * Como durante el arrastre la posición ya es fraccionaria, el bloque de salida
 * y el de llegada nunca coinciden y el gesto siempre avanza. Al soltar sin
 * velocidad el proyectado es la posición actual y gana el bloque más cercano,
 * que es lo que recoloca un arrastre a medias.
 */
internal fun blockTarget(
    current: Float,
    projected: Float,
    blockWidth: Float,
    maxScroll: Float,
): Float {
    if (blockWidth <= 0f) return current
    val block = (projected / blockWidth)
        .roundToInt()
        .coerceIn(
            floor(current / blockWidth).toInt(),
            ceil(current / blockWidth).toInt(),
        )
    return (block * blockWidth).coerceIn(0f, maxScroll)
}

/**
 * Ancho de una columna, en píxeles enteros, para una tarjeta de [viewportPx].
 *
 * Se trunca a propósito. El layout mide cada columna redondeando su `Dp` a
 * píxeles, así que si el bloque se calcula aparte en `Dp` los dos números no
 * coinciden: con una tarjeta de 1160 px salían columnas de 193 y un bloque de
 * 1160, cuando seis columnas miden 1158. Dos píxeles por bloque que a los
 * pocos gestos dejaban el carrusel a media columna.
 *
 * La ventana visible se fija después a seis de estas columnas, no al ancho de
 * la tarjeta, para que el recorrido total sea un número entero de bloques y el
 * último se pueda alcanzar.
 */
internal fun columnWidthPx(viewportPx: Float, visibleHours: Int = MAX_VISIBLE_HOURS): Float =
    floor(viewportPx / visibleHours).coerceAtLeast(1f)
