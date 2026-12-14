package com.cunicella.cunicars.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cunicella.cunicars.core.LinkState
import com.cunicella.cunicars.core.User
import com.cunicella.cunicars.core.Vehicle
import com.cunicella.cunicars.core.fleetSummary
import com.cunicella.cunicars.core.lowerTitle
import com.cunicella.cunicars.data.AppViewModel
import com.cunicella.cunicars.data.ModePref
import com.cunicella.cunicars.data.Phase

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent { CuniTheme { Root() } }
    }
}

@Composable
private fun Root(vm: AppViewModel = viewModel()) {
    val phase by vm.phase.collectAsStateWithLifecycle()
    when (val p = phase) {
        Phase.Starting -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is Phase.Login -> LoginScreen(p) { url, email, pass -> vm.login(url, email, pass) }
        is Phase.Ready -> {
            val mode by vm.mode.collectAsStateWithLifecycle()
            val simple = when (mode) { ModePref.SIMPLE -> true; ModePref.FULL -> false; ModePref.AUTO -> p.user.simpleMode }
            if (simple) SimpleApp(vm, p.user, mode) else FullApp(vm, p.user, mode)
        }
    }
}

private data class Tab(val label: String, val icon: ImageVector)

@Composable
private fun BottomBar(tabs: List<Tab>, selected: Int, big: Boolean, onSelect: (Int) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
        tabs.forEachIndexed { i, t ->
            NavigationBarItem(
                selected = i == selected, onClick = { onSelect(i) },
                icon = { Icon(t.icon, null, modifier = Modifier.size(if (big) 28.dp else 24.dp)) },
                label = { Text(t.label, fontSize = if (big) 14.sp else 12.sp, fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary, selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = LocalStateColors.current.muted, unselectedTextColor = LocalStateColors.current.muted,
                ),
            )
        }
    }
}

/** Barra de arriba de 52dp: título a la izquierda, acciones a la derecha. */
@Composable
private fun AppBar(title: String, big: Boolean = false, actions: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().height(if (big) 60.dp else 52.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontSize = if (big) 24.sp else 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        actions()
    }
}

@Composable
private fun Toasts(vm: AppViewModel, host: SnackbarHostState) {
    val toast by vm.toast.collectAsStateWithLifecycle()
    LaunchedEffect(toast) { toast?.let { host.showSnackbar(it); vm.toastShown() } }
}

@Composable
private fun LinkBanner(link: LinkState) {
    if (link == LinkState.RETRYING) OfflineBar("Sin conexión en vivo · reintentando")
}

// ------------------------------------------------------------------------------------------
// MODO COMPLETO: Mapa · Autos · Historial · Avisos · Ajustes
// ------------------------------------------------------------------------------------------

@Composable
private fun FullApp(vm: AppViewModel, user: User, mode: ModePref) {
    val vehicles by vm.vehicles.collectAsStateWithLifecycle()
    val events by vm.events.collectAsStateWithLifecycle()
    val link by vm.link.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val host = remember { SnackbarHostState() }
    Toasts(vm, host)
    var tab by rememberSaveable { mutableStateOf(0) }
    var sheetId by remember { mutableStateOf<Long?>(null) }
    var historyId by remember { mutableStateOf<Long?>(null) }
    var focusId by remember { mutableStateOf<Long?>(null) }
    var fitKey by remember { mutableStateOf(0) }
    val tabs = listOf(Tab("Mapa", Icons.Filled.Map), Tab("Autos", Icons.Filled.DirectionsCar), Tab("Recorridos", Icons.Filled.History), Tab("Avisos", Icons.Filled.Notifications), Tab("Ajustes", Icons.Filled.Settings))
    BackHandler(tab != 0) { tab = 0 }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(host) },
        bottomBar = { BottomBar(tabs, tab, big = false) { tab = it } },
        topBar = {
            Column {
                AppBar(tabs[tab].label) {
                    if (tab == 0 || tab == 1) linkPill(link)
                    IconButton({ vm.refresh() }) {
                        if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Icon(Icons.Filled.Refresh, "Actualizar")
                    }
                }
                LinkBanner(link)
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> Box(Modifier.fillMaxSize()) {
                    CarMap(vehicles, Modifier.fillMaxSize(), MapExtras(fitKey = fitKey to vehicles.isNotEmpty(), focusId = focusId)) { sheetId = it.id; focusId = it.id }
                    val s = fleetSummary(vehicles)
                    SummaryBanner(s.title, s.detail, s.tone, modifier = Modifier.padding(12.dp))
                    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
                        Box(Modifier.align(Alignment.End).padding(12.dp).size(44.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface)
                            .clickable { focusId = null; fitKey++ }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.MyLocation, "Ver todos", tint = MaterialTheme.colorScheme.onSurface)
                        }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            vehicles.forEach { v -> MiniCar(v, v.id == focusId) { focusId = v.id; sheetId = v.id } }
                        }
                    }
                }
                1 -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val s = fleetSummary(vehicles)
                    item { SummaryBanner(s.title, s.detail, s.tone) }
                    item {
                        ListCard(vehicles.size, "Todavía no hay autos en tu cuenta.") { i ->
                            VehicleRow(vehicles[i], now, vm.zone) { sheetId = vehicles[i].id }
                        }
                    }
                }
                2 -> HistoryScreen(vm, vehicles, simple = false, initialId = historyId)
                3 -> AlertsScreen(vm, events, simple = false)
                4 -> SettingsScreen(vm, user, mode, link)
            }
        }
    }
    sheetId?.let { id ->
        vehicles.firstOrNull { it.id == id }?.let { v ->
            VehicleSheet(v, vm, now, simple = false, canCommand = user.canCommand,
                onHistory = { historyId = v.id; sheetId = null; tab = 2 }, onDismiss = { sheetId = null })
        }
    }
}

/** Tarjetita flotante sobre el mapa: nombre y estado. */
@Composable
private fun MiniCar(v: Vehicle, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(14.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp).widthIn(max = 220.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CarBadge(v, 32)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(v.name.lowerTitle(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(stateLine(v), color = v.state.tone.fg(), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ------------------------------------------------------------------------------------------
// MODO SIMPLE (mamá y papá): Dónde está · Qué hizo hoy · Avisos. Letra grande, mapa grande.
// ------------------------------------------------------------------------------------------

@Composable
private fun SimpleApp(vm: AppViewModel, user: User, mode: ModePref) {
    val vehicles by vm.vehicles.collectAsStateWithLifecycle()
    val events by vm.events.collectAsStateWithLifecycle()
    val link by vm.link.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val host = remember { SnackbarHostState() }
    Toasts(vm, host)
    var tab by rememberSaveable { mutableStateOf(0) }
    var sheetId by remember { mutableStateOf<Long?>(null) }
    var focusId by remember { mutableStateOf<Long?>(null) }
    var historyId by remember { mutableStateOf<Long?>(null) }
    var fitKey by remember { mutableStateOf(0) }
    var settings by remember { mutableStateOf(false) }
    val tabs = listOf(Tab("Dónde está", Icons.Filled.Map), Tab("Qué hizo hoy", Icons.Filled.Today), Tab("Avisos", Icons.Filled.Notifications))
    BackHandler(tab != 0) { tab = 0 }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(host) },
        bottomBar = { BottomBar(tabs, tab, big = true) { tab = it } },
        topBar = {
            Column {
                AppBar(tabs[tab].label, big = true) {
                    IconButton({ settings = true }) { Icon(Icons.Filled.Settings, "Ajustes", modifier = Modifier.size(28.dp)) }
                }
                LinkBanner(link)
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> Box(Modifier.fillMaxSize()) {
                    // Mapa grande: ocupa toda la pantalla, con el resumen arriba y los autos abajo
                    CarMap(vehicles, Modifier.fillMaxSize(), MapExtras(fitKey = fitKey to vehicles.isNotEmpty(), focusId = focusId), bigLabels = true) {
                        focusId = it.id; sheetId = it.id
                    }
                    val s = fleetSummary(vehicles)
                    SummaryBanner(s.title, s.detail, s.tone, big = true, modifier = Modifier.padding(12.dp))
                    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (focusId != null) {
                            Text("Ver todos", Modifier.align(Alignment.End).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surface)
                                .clickable { focusId = null; fitKey++ }.padding(horizontal = 16.dp, vertical = 10.dp),
                                fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        }
                        vehicles.forEach { v -> BigCarCard(v, vm, now, v.id == focusId) { focusId = v.id; sheetId = v.id } }
                    }
                }
                1 -> HistoryScreen(vm, vehicles, simple = true, initialId = historyId)
                2 -> AlertsScreen(vm, events, simple = true)
            }
        }
    }
    sheetId?.let { id ->
        vehicles.firstOrNull { it.id == id }?.let { v ->
            VehicleSheet(v, vm, now, simple = true, canCommand = false,
                onHistory = { historyId = v.id; sheetId = null; tab = 1 }, onDismiss = { sheetId = null })
        }
    }
    if (settings) Sheet("Ajustes", { settings = false }) {
        SettingsContent(vm, user, mode, link, simple = true)
        androidx.compose.material3.OutlinedButton({ settings = false }, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(12.dp)) { Text("Volver", fontSize = 17.sp) }
    }
}

/** Tarjeta grande de un auto sobre el mapa: nombre, estado y hace cuánto. */
@Composable
private fun BigCarCard(v: Vehicle, vm: AppViewModel, now: java.time.Instant, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CarBadge(v, 48)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(v.name.lowerTitle(), fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(stateLine(v), color = v.state.tone.fg(), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(freshLine(v, now, vm.zone), color = LocalStateColors.current.muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
