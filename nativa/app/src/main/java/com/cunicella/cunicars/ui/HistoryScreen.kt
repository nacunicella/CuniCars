package com.cunicella.cunicars.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cunicella.cunicars.core.Fmt
import com.cunicella.cunicars.core.Vehicle
import com.cunicella.cunicars.core.knotsToKmh
import com.cunicella.cunicars.core.lowerTitle
import com.cunicella.cunicars.core.parseTime
import com.cunicella.cunicars.data.AppViewModel
import com.cunicella.cunicars.data.DayData
import java.time.LocalDate
import kotlin.math.roundToInt

/** Un momento del día: un viaje o una parada, en orden. */
private sealed interface Moment { val start: String?
    data class Trip(val t: com.cunicella.cunicars.core.TripReport) : Moment { override val start get() = t.startTime }
    data class Stop(val s: com.cunicella.cunicars.core.StopReport, val n: Int) : Moment { override val start get() = s.startTime }
}

/**
 * Qué hizo un auto en un día: mapa con el recorrido arriba y la lista de viajes y paradas abajo.
 * En modo simple: letra grande, solo hoy y ayer, frases en vez de números.
 */
@Composable
fun HistoryScreen(vm: AppViewModel, vehicles: List<Vehicle>, simple: Boolean, initialId: Long?) {
    val sc = LocalStateColors.current
    var selId by remember(initialId) { mutableStateOf(initialId ?: vehicles.firstOrNull()?.id) }
    val today = remember { LocalDate.now(vm.zone) }
    var day by remember { mutableStateOf(today) }
    var data by remember { mutableStateOf<DayData?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val id = selId ?: vehicles.firstOrNull()?.id

    LaunchedEffect(id, day) {
        if (id == null) return@LaunchedEffect
        loading = true; error = null; data = null
        try { data = vm.day(id, day) } catch (e: Exception) { error = e.message ?: "No se pudo traer el recorrido." }
        loading = false
    }

    val d = data
    val stopsOnMap = d?.stops?.map { it.latitude to it.longitude } ?: emptyList()
    val moments: List<Moment> = d?.let { dd ->
        (dd.trips.map { Moment.Trip(it) } + dd.stops.mapIndexed { i, s -> Moment.Stop(s, i + 1) }).sortedBy { it.start }
    } ?: emptyList()

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            vehicles.forEach { v -> Chip(v.name.lowerTitle(), v.id == id) { selId = v.id } }
        }
        val days = if (simple) listOf(today, today.minusDays(1)) else (0L..6L).map { today.minusDays(it) }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            days.forEach { dd ->
                val label = when (dd) { today -> "Hoy"; today.minusDays(1) -> "Ayer"; else -> Fmt.shortDate(dd, today) }
                Chip(label, dd == day) { day = dd }
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(if (simple) 280.dp else 240.dp).padding(horizontal = 16.dp).clip(RoundedCornerShape(16.dp))) {
            CarMap(
                vehicles.filter { it.id == id && d?.route.isNullOrEmpty() },
                Modifier.fillMaxSize(),
                MapExtras(route = d?.route ?: emptyList(), stops = stopsOnMap, fitKey = Triple(id, day, d?.route?.size)),
                bigLabels = simple,
            )
            if (loading) CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            error?.let { e -> item { Text(e, color = MaterialTheme.colorScheme.error, fontSize = 14.sp) } }
            if (d != null) {
                val km = d.trips.sumOf { it.distance }
                val driving = d.trips.sumOf { it.duration }
                val max = d.trips.maxOfOrNull { it.maxSpeed } ?: 0.0
                item {
                    if (simple) {
                        val v = vehicles.firstOrNull { it.id == id }
                        val who = v?.name?.lowerTitle() ?: "El auto"
                        val title = when {
                            d.trips.isEmpty() -> "$who no salió ${if (day == today) "hoy" else "ese día"}"
                            d.trips.size == 1 -> "$who hizo 1 viaje"
                            else -> "$who hizo ${d.trips.size} viajes"
                        }
                        val detail = if (d.trips.isEmpty()) "Quedó estacionado todo el día" else "Anduvo ${Fmt.durationLong(driving)} y recorrió ${Fmt.distance(km)}"
                        SummaryBanner(title, detail, if (d.trips.isEmpty()) com.cunicella.cunicars.core.Tone.MUTED else com.cunicella.cunicars.core.Tone.ON, big = true)
                    } else {
                        StatRow("Recorrido" to Fmt.distance(km), "Manejando" to Fmt.duration(driving), "Máxima" to "${knotsToKmh(max).roundToInt()} km/h")
                    }
                }
                if (moments.isEmpty()) item { EmptyCard(if (d.route.isEmpty()) "Sin datos de este día." else "Sin viajes registrados.") }
                moments.forEach { m -> item { MomentRow(m, vm, simple) } }
            }
        }
    }
}

@Composable
private fun MomentRow(m: Moment, vm: AppViewModel, simple: Boolean) {
    val sc = LocalStateColors.current
    val z = vm.zone
    fun t(s: String?) = parseTime(s)?.let { Fmt.time(it, z) } ?: "–"
    val big = if (simple) 17.sp else 15.sp
    val small = if (simple) 15.sp else 12.5.sp
    androidx.compose.material3.Card(
        shape = RoundedCornerShape(14.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when (m) { is Moment.Trip -> t(m.t.startTime); is Moment.Stop -> t(m.s.startTime) },
                fontFamily = Mono, fontSize = big, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(if (simple) 64.dp else 54.dp),
            )
            Column(Modifier.weight(1f)) {
                when (m) {
                    is Moment.Trip -> {
                        Text(if (simple) "Viajó ${Fmt.durationLong(m.t.duration)}" else "Viaje · ${Fmt.duration(m.t.duration)}", fontSize = big, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${Fmt.distance(m.t.distance)} · hasta las ${t(m.t.endTime)}" + if (!simple) " · máx ${Fmt.kmh(m.t.maxSpeed)}" else "",
                            color = sc.on, fontSize = small,
                        )
                    }
                    is Moment.Stop -> {
                        Text(if (simple) "Paró ${Fmt.durationLong(m.s.duration)}" else "Parada ${m.n} · ${Fmt.duration(m.s.duration)}", fontSize = big, fontWeight = FontWeight.SemiBold)
                        Text(m.s.address ?: "hasta las ${t(m.s.endTime)}", color = sc.warn, fontSize = small)
                    }
                }
            }
        }
    }
}
