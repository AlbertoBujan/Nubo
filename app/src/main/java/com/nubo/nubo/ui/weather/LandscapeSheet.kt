package com.nubo.nubo.ui.weather

import com.nubo.nubo.ui.components.CARD_INK_WIDTH
import com.nubo.nubo.ui.theme.LocalNuboStyle
import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nubo.nubo.R
import com.nubo.nubo.domain.landscape.Landscape
import com.nubo.nubo.domain.landscape.Settlement
import com.nubo.nubo.domain.landscape.Terrain
import com.nubo.nubo.ui.scene.LandscapeThumbnail

@get:StringRes
private val Terrain.labelRes: Int
    get() = when (this) {
        Terrain.COAST -> R.string.terrain_coast
        Terrain.MOUNTAIN -> R.string.terrain_mountain
        Terrain.INLAND -> R.string.terrain_inland
    }

@get:StringRes
private val Settlement.labelRes: Int
    get() = when (this) {
        Settlement.METROPOLIS -> R.string.settlement_metropolis
        Settlement.CITY -> R.string.settlement_city
        Settlement.TOWN -> R.string.settlement_town
        Settlement.VILLAGE -> R.string.settlement_village
        Settlement.WILD -> R.string.settlement_wild
    }

/** «Costa · Ciudad». */
@Composable
internal fun Landscape.label(): String = stringResource(
    R.string.landscape_name, stringResource(terrain.labelRes), stringResource(settlement.labelRes),
)

/**
 * Elección del paisaje de una ciudad.
 *
 * Las miniaturas son la escena de verdad con la hora y el tiempo que hace ahora
 * allí, para que se elija viendo lo que va a salir.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LandscapeSheet(
    city: CityWeather,
    /** Nulo es volver al automático. */
    onChoose: (Landscape?) -> Unit,
    onDismiss: () -> Unit,
) {
    val manual = city.landscape.manual

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LocalNuboStyle.current.sheet,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding(),
        ) {
            Text(
                stringResource(R.string.landscape_title),
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(city.name, color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp)

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .selectable(manual == null, role = Role.RadioButton) { onChoose(null) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = manual == null, onClick = null, Modifier.padding(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.landscape_auto), color = Color.White, fontSize = 15.sp)
                    Text(
                        stringResource(R.string.landscape_auto_hint),
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 12.sp,
                    )
                }
            }

            Terrain.entries.forEach { terrain ->
                Text(
                    stringResource(terrain.labelRes),
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.W600,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                Settlement.entries.chunked(COLUMNS).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { settlement ->
                            val option = Landscape(terrain, settlement)
                            Option(
                                label = stringResource(settlement.labelRes),
                                selected = option == city.landscape.shown,
                                onClick = { onChoose(option) },
                                modifier = Modifier.weight(1f),
                            ) {
                                LandscapeThumbnail(city.sceneFor(option), it)
                            }
                        }
                        // La última fila no se estira: sus miniaturas miden como las demás.
                        repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

private const val COLUMNS = 3

@Composable
private fun Option(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    picture: @Composable (Modifier) -> Unit,
) {
    val style = LocalNuboStyle.current
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier.clip(shape).selectable(selected, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        picture(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.9f)
                .clip(shape)
                .border(
                    if (selected) 3.dp else if (style.illustrated) CARD_INK_WIDTH else 1.dp,
                    if (selected) style.accent else if (style.illustrated) style.ink else Color.White.copy(alpha = 0.15f),
                    shape,
                ),
        )
        Text(
            label,
            color = Color.White.copy(alpha = if (selected) 1f else 0.7f),
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 4.dp),
        )
    }
}
