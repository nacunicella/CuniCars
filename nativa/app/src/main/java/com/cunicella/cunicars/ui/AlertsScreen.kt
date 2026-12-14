package com.cunicella.cunicars.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cunicella.cunicars.core.Event
import com.cunicella.cunicars.core.Fmt
import com.cunicella.cunicars.core.describeEvent
import com.cunicella.cunicars.core.lowerTitle
import com.cunicella.cunicars.core.parseTime
import com.cunicella.cunicars.data.AppViewModel
import java.time.Instant
import java.time.LocalDate

private fun iconFor(name: String): ImageVector = when (name) {
    "power" -> Icons.Filled.PowerSettingsNew
    "car" -> Icons.Filled.DirectionsCar
    "home" -> Icons.Filled.Home
    "alert" -> Icons.Filled.Warning
    "check" -> Icons.Filled.CheckCircle
    "battery" -> Icons.Filled.BatteryAlert
    "lock" -> Icons.Filled.Lock
    "wrench" -> Icons.Filled.Build
    else -> Icons.Filled.Notifications
}

/**
 * Avisos. Modo simple: solo lo importante de hoy, con letra grande.
 * Modo completo: todo, con chips Hoy / 7 días / Importantes.
 */
@Composable
fun AlertsScreen(vm: AppViewModel, todayEvents: List<Event>, simple: Boolean) {
    var range by remember { mutableStateOf("Hoy") }
    var onlyUrgent by remember { mutableStateOf(simple) }
    var week by remember { mutableStateOf<List<Event>?>(null) }
    val now = Instant.now()
    LaunchedEffect(range) {
        if (range == "7 días" && week == null) {
            val from = LocalDate.now(vm.zone).minusDays(6).atStartOfDay(vm.zone).toInstant()
            week = runCatching { vm.eventsBetween(from, now.plusSeconds(60)) }.getOrNull() ?: emptyList()
        }
    }
    val src = if (range == "7 días") week ?: emptyList() else todayEvents
    val shown = src.map { it to describeEvent(it, vm.vehicleName(it.deviceId).lowerTitle(), vm.geofenceName(it.geofenceId)) }
        .filter { (e, t) -> !onlyUrgent || t.urgent || e.type.startsWith("geofence") }
        .filter { (e, _) -> !simple || e.type !in setOf("deviceOnline", "deviceUnknown", "commandResult", "deviceMoving", "deviceStopped") }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!simple) item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Hoy", range == "Hoy") { range = "Hoy" }
                Chip("7 días", range == "7 días") { range = "7 días" }
                Chip("Solo importantes", onlyUrgent) { onlyUrgent = !onlyUrgent }
            }
        }
        if (shown.isEmpty()) item {
            if (simple) SummaryBanner("Nada para avisar", "Hoy no pasó nada raro con los autos", com.cunicella.cunicars.core.Tone.ON, big = true)
            else EmptyCard(if (range == "7 días" && week == null) "Cargando…" else "Sin avisos.")
        }
        var lastDay: String? = null
        shown.forEach { (e, t) ->
            val at = parseTime(e.eventTime)
            val dayLabel = at?.let { Fmt.dayLabel(it, now, vm.zone) } ?: ""
            if (range == "7 días" && dayLabel != lastDay) {
                lastDay = dayLabel
                item(key = "h$dayLabel") { DayHeader(dayLabel.replaceFirstChar { it.uppercase() }, "") }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(androidx.compose.material3.MaterialTheme.colorScheme.surface).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(if (simple) 44.dp else 36.dp).clip(RoundedCornerShape(11.dp)).background(t.tone.bg()), contentAlignment = Alignment.Center) {
                        Icon(iconFor(t.icon), null, tint = t.tone.fg(), modifier = Modifier.size(if (simple) 24.dp else 20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.title, fontSize = if (simple) 17.sp else 15.sp, fontWeight = FontWeight.SemiBold)
                        t.detail?.let { Text(it, color = t.tone.fg(), fontSize = if (simple) 15.sp else 12.5.sp) }
                        Text(at?.let { Fmt.ago(it, now, vm.zone) } ?: "", color = LocalStateColors.current.muted, fontSize = if (simple) 14.sp else 12.sp)
                    }
                }
            }
        }
    }
}
