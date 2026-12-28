package com.nubo.nubo.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import com.nubo.nubo.domain.model.AlertLevel
import com.nubo.nubo.ui.theme.LocalNuboStyle

/** Color de cada nivel de aviso en el estilo que esté puesto. */
@Composable
@ReadOnlyComposable
fun AlertLevel.toColor(): Color = LocalNuboStyle.current.alertColor(this)
