package com.nubo.nubo

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nubo.nubo.di.ServiceLocator
import com.nubo.nubo.ui.theme.NuboTheme
import com.nubo.nubo.ui.weather.AppDrawer
import com.nubo.nubo.ui.weather.LandscapeSheet
import com.nubo.nubo.ui.weather.SearchLocationSheet
import com.nubo.nubo.ui.weather.UpdateDialog
import com.nubo.nubo.ui.weather.UpdateViewModel
import com.nubo.nubo.ui.weather.text
import com.nubo.nubo.ui.components.LocalUnits
import com.nubo.nubo.ui.weather.AboutDialog
import com.nubo.nubo.ui.weather.CheckingUpdatesDialog
import com.nubo.nubo.ui.weather.NotificationsBlockedDialog
import com.nubo.nubo.ui.weather.UpdateCheckDialog
import com.nubo.nubo.ui.weather.WeatherScreen
import com.nubo.nubo.ui.weather.WeatherViewModel
import com.nubo.nubo.data.notification.AlertNotifier
import com.nubo.nubo.work.BackgroundSchedule
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    /** El mismo que usa [NuboApp]: los dos salen de esta actividad. */
    private val viewModel: WeatherViewModel by viewModels {
        ServiceLocator.weatherViewModelFactory(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Al girar el móvil el `Intent` es el de antes, y su aviso ya se abrió.
        if (savedInstanceState == null) openAlertFrom(intent)
        setContent { NuboApp() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openAlertFrom(intent)
    }

    private fun openAlertFrom(intent: Intent) {
        // Reabierta desde las recientes repite el último `Intent`.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        AlertNotifier.targetOf(intent)?.let { (city, alert) -> viewModel.openAlert(city, alert) }
    }
}

@Composable
private fun NuboApp() {
    val context = LocalContext.current
    val viewModel: WeatherViewModel = viewModel(
        factory = ServiceLocator.weatherViewModelFactory(context),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    // Con `rememberSaveable`, para que girar el móvil no cierre lo que esté abierto.
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    var landscapeCityId by rememberSaveable { mutableStateOf<String?>(null) }
    var drawerSettings by rememberSaveable { mutableStateOf(false) }
    var notificationsBlocked by rememberSaveable { mutableStateOf(false) }

    val updates: UpdateViewModel = viewModel(factory = ServiceLocator.updateViewModelFactory(context))
    val updateState by updates.uiState.collectAsStateWithLifecycle()

    // Los permisos se piden solo cuando hacen falta. La respuesta llega aunque el
    // móvil se gire con el diálogo del sistema abierto.
    val locationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) viewModel.addCurrentLocation() else viewModel.onLocationDenied()
    }
    // El interruptor no se enciende hasta que el sistema concede el permiso:
    // quedaría encendido sin que llegase nunca una notificación.
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) viewModel.setAlertNotifications(true) else notificationsBlocked = true
    }

    val snackbar = remember { SnackbarHostState() }

    // En el primer arranque aún no hay ciudades y no hace nada: de esa carga se
    // ocupa el ViewModel. Sirve para cuando se vuelve con el proceso vivo.
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onAppVisible() }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                viewModel.refreshLiveAlerts()
                delay(60_000)
            }
        }
    }

    val resources = LocalResources.current
    LaunchedEffect(lifecycleOwner, resources) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // El último mensaje sustituye al que hubiera, en vez de hacer cola.
            viewModel.message.filterNotNull().collectLatest {
                snackbar.showSnackbar(it.text(resources))
                viewModel.onMessageShown(it)
            }
        }
    }

    // Las tareas periódicas se reprograman con la preferencia guardada: WorkManager
    // pierde su registro tras reinstalar la app.
    LaunchedEffect(state.backgroundInterval, state.alertNotifications, state.isInitialized) {
        if (state.isInitialized) {
            BackgroundSchedule.apply(
                context,
                state.backgroundInterval,
                state.alertNotifications,
            )
        }
    }

    // Los ajustes son el otro contenido del cajón, no un destino: al cerrarlo
    // vuelve a lo que se abre por defecto, la lista de ubicaciones.
    LaunchedEffect(drawerState.isOpen) {
        if (!drawerState.isOpen) drawerSettings = false
    }

    // Una notificación pulsada con la app abierta: se quita lo que tape el aviso.
    // Se recuerda cuál, para no cerrar al girar el móvil lo que se haya abierto después.
    val openAlert = state.currentCity?.openAlert?.let { "${state.currentCity?.locationId} $it" }
    var uncovered by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(openAlert) {
        if (openAlert == uncovered) return@LaunchedEffect
        uncovered = openAlert
        if (openAlert == null) return@LaunchedEffect
        showSearch = false
        showAbout = false
        landscapeCityId = null
        // Fuera del efecto, que se cancela en cuanto el aviso se abre.
        scope.launch { drawerState.close() }
    }

    // Estando en los ajustes, atrás vuelve a la lista en vez de cerrar el menú.
    BackHandler(enabled = drawerState.isOpen && drawerSettings) { drawerSettings = false }

    // Agrandar la interfaz es multiplicar la densidad: crecen los dp y los sp a
    // la vez, así que las cajas acompañan a su texto en vez de quedarse
    // pequeñas. El `fontScale` del sistema se respeta tal cual y se acumula.
    val density = LocalDensity.current
    val scaled = remember(density, state.uiScale) {
        Density(density.density * state.uiScale.factor, density.fontScale)
    }

    NuboTheme {
    CompositionLocalProvider(
        LocalUnits provides state.units,
        LocalDensity provides scaled,
    ) {
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            AppDrawer(
                state = state,
                uiScale = state.uiScale,
                onUiScaleChange = viewModel::setUiScale,
                onChooseLandscape = {
                    landscapeCityId = state.currentCity?.locationId
                    scope.launch { drawerState.close() }
                },
                units = state.units,
                onUnitsChange = viewModel::setUnits,
                interval = state.backgroundInterval,
                showSettings = drawerSettings,
                onToggleSettings = { drawerSettings = it },
                onSelectCity = { index ->
                    viewModel.onPageSettled(index)
                    scope.launch { drawerState.close() }
                },
                onRemoveCity = viewModel::removeLocation,
                onUndoRemove = viewModel::undoRemove,
                onMoveCity = viewModel::moveLocation,
                onAddLocation = {
                    showSearch = true
                    scope.launch { drawerState.close() }
                },
                onIntervalChange = viewModel::setBackgroundInterval,
                alertNotifications = state.alertNotifications,
                onAlertNotificationsChange = { enabled ->
                    // Antes de Android 13 no existe el permiso: pedirlo no
                    // abriría ningún diálogo.
                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        viewModel.setAlertNotifications(enabled)
                    }
                },
                onCheckUpdates = {
                    updates.checkNow()
                    scope.launch { drawerState.close() }
                },
                onShowAbout = { showAbout = true },
            )
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            WeatherScreen(
                state = state,
                onRefreshAll = viewModel::refreshAll,
                onRetry = viewModel::refreshWeather,
                onPageSettled = viewModel::onPageSettled,
                onOpenMenu = { scope.launch { drawerState.open() } },
                onRemoveLocation = viewModel::removeLocation,
                onAddLocation = { showSearch = true },
                onAlertOpened = viewModel::onAlertOpened,
            )
            SnackbarHost(
                snackbar,
                Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(12.dp),
            )
        }
    }

    if (showSearch) {
        SearchLocationSheet(
            search = state.search,
            isLocating = state.isLocating,
            nearby = state.searchNearby,
            onQueryChange = viewModel::search,
            onNearbyChange = viewModel::setSearchNearby,
            onSelect = { location ->
                viewModel.addLocation(location)
                viewModel.clearSearch()
                showSearch = false
            },
            onUseCurrentLocation = {
                locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                showSearch = false
            },
            onDismiss = {
                viewModel.clearSearch()
                showSearch = false
            },
        )
    }

    landscapeCityId?.let { state.cities[it] }?.let { city ->
        LandscapeSheet(
            city = city,
            onChoose = { viewModel.setLandscape(city.locationId, it) },
            onDismiss = { landscapeCityId = null },
        )
    }

    updateState.available?.let { available ->
        UpdateDialog(
            update = available,
            progress = updateState.progress,
            onDismiss = updates::postpone,
            onInstall = updates::install,
        )
    }

    if (updateState.checking) {
        CheckingUpdatesDialog()
    }

    updateState.manualResult?.let { result ->
        UpdateCheckDialog(result = result, onDismiss = updates::dismissResult)
    }

    if (notificationsBlocked) {
        NotificationsBlockedDialog(
            onOpenSettings = {
                notificationsBlocked = false
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    },
                )
            },
            onDismiss = { notificationsBlocked = false },
        )
    }

    if (showAbout) {
        AboutDialog(onDismiss = { showAbout = false })
    }
    }
    }
}
