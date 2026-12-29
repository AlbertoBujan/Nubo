package com.nubo.nubo.ui.weather

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import com.nubo.nubo.R
import com.nubo.nubo.domain.model.CityError
import com.nubo.nubo.domain.model.ErrorReason
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchSheetTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun `girar conserva lo escrito y lo vuelve a buscar si se ha perdido`() {
        val queries = mutableListOf<String>()
        val tester = StateRestorationTester(compose)
        tester.setContent { Sheet(SearchState.Idle) { queries += it } }
        compose.onNode(hasSetTextAction()).performTextInput("coru")

        tester.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("coru").assertIsDisplayed()
        assertEquals(listOf("coru", "coru"), queries)
    }

    @Test
    fun `sin conexion no dice que no hay resultados`() {
        compose.setContent { Sheet(SearchState.Error(CityError(ErrorReason.NETWORK))) {} }
        compose.onNode(hasSetTextAction()).performTextInput("coru")

        compose.onNodeWithText(context.getString(R.string.error_network)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.no_results_for, "coru")).assertDoesNotExist()
    }

    @androidx.compose.runtime.Composable
    private fun Sheet(search: SearchState, onQueryChange: (String) -> Unit) = SearchLocationSheet(
        search = search,
        isLocating = false,
        nearby = false,
        onQueryChange = onQueryChange,
        onNearbyChange = {},
        onSelect = {},
        onUseCurrentLocation = {},
        onDismiss = {},
    )
}
