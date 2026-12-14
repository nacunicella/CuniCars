package com.cunicella.cunicars.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cunicella.cunicars.core.COMMANDS
import com.cunicella.cunicars.core.CommandSpec
import com.cunicella.cunicars.core.Fmt
import com.cunicella.cunicars.core.Vehicle
import com.cunicella.cunicars.core.lowerTitle
import com.cunicella.cunicars.data.AppViewModel
import java.time.Instant

/** Abre Google Maps (o la app de mapas que haya) con indicaciones hasta el auto. */
internal fun openDirections(ctx: android.content.Context, lat: Double, lon: Double) {
    val nav = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$lat,$lon"))
    val any = Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon"))
    runCatching { ctx.startActivity(nav) }.onFailure { runCatching { ctx.startActivity(any) } }
}

/** Ficha del auto. En modo simple solo lo esencial, con letra grande. */
@Composable
fun VehicleSheet(
    v: Vehicle,
    vm: AppViewModel,
    now: Instant,
    simple: Boolean,
    canCommand: Boolean,
    onHistory: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val sc = LocalStateColors.current
    val p = v.position
    Sheet(v.name.lowerTitle(), onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pill(stateLine(v), v.state.tone.fg(), v.state.tone.bg())
            Spacer(Modifier.width(8.dp))
            v.device.plate?.let { Tag(it, sc.muted, MaterialTheme.colorScheme.surfaceVariant) }
        }
        Text(freshLine(v, now, vm.zone), color = sc.muted, fontSize = if (simple) 16.sp else 13.sp)
        if (p != null && v.hasLocation) {
            Button(
                { openDirections(ctx, p.latitude, p.longitude) }, Modifier.fillMaxWidth().height(if (simple) 58.dp else 50.dp),
                shape = RoundedCornerShape(12.dp),
            ) { Text("Cómo llegar", fontSize = if (simple) 18.sp else 16.sp, fontWeight = FontWeight.SemiBold) }
        }
        OutlinedButton(onHistory, Modifier.fillMaxWidth().height(if (simple) 56.dp else 48.dp), shape = RoundedCornerShape(12.dp)) {
            Text(if (simple) "Qué hizo hoy" else "Ver recorrido", fontSize = if (simple) 18.sp else 15.sp)
        }
        if (!simple && p != null) {
            SectionTitle("Datos del equipo")
            StatRow(
                "Velocidad" to "${v.speedKmh} km/h",
                "Motor" to when (p.ignition) { true -> "encendido"; false -> "apagado"; null -> "–" },
            )
            StatRow(
                "Satélites" to (p.satellites?.let { "$it · ${Fmt.satellites(it)}" } ?: "–"),
                "Batería auto" to (p.power?.let { Fmt.volts(it) } ?: "–"),
            )
            StatRow(
                "Kilómetros" to (p.odometerKm?.let { Fmt.thousands(it.toInt()) } ?: "–"),
                "Rumbo" to if (v.state == com.cunicella.cunicars.core.VehicleState.MOVING) Fmt.heading(p.course) else "–",
            )
            Text(
                String.format(java.util.Locale.US, "%.5f, %.5f", p.latitude, p.longitude),
                color = sc.muted, fontSize = 12.sp, fontFamily = Mono,
            )
        }
        if (!simple && canCommand) Commands(v, vm)
        Spacer(Modifier.height(4.dp))
        OutlinedButton(onDismiss, Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(12.dp)) { Text("Volver") }
    }
}

@Composable
private fun Commands(v: Vehicle, vm: AppViewModel) {
    var supported by remember(v.id) { mutableStateOf<Set<String>?>(null) }
    var pending by remember { mutableStateOf<CommandSpec?>(null) }
    LaunchedEffect(v.id) { supported = vm.commandTypes(v.id) }
    val list = supported?.let { s -> if (s.isEmpty()) COMMANDS else COMMANDS.filter { it.type in s } } ?: emptyList()
    SectionTitle("Comandos")
    if (supported == null) Text("Consultando qué entiende el equipo…", color = LocalStateColors.current.muted, fontSize = 13.sp)
    ListCard(list.size, "Este equipo no acepta comandos.") { i ->
        val c = list[i]
        Row(Modifier.fillMaxWidth().clickable { pending = c }.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(c.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (c.dangerous) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                Text(c.detail, color = LocalStateColors.current.muted, fontSize = 12.sp)
            }
        }
    }
    pending?.let { c ->
        if (c.dangerous) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("${c.label} en ${v.name.lowerTitle()}", fontWeight = FontWeight.Bold)
                Text("Solo con el auto detenido. Deslizá para confirmar.", color = LocalStateColors.current.muted, fontSize = 13.sp)
                SlideToConfirm("Deslizá para cortar", Modifier.fillMaxWidth()) { vm.sendCommand(v.id, c.type, c.label); pending = null }
                OutlinedButton({ pending = null }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("Cancelar") }
            }
        } else {
            Confirm(c.label, "${c.detail}. ¿Mandar a ${v.name.lowerTitle()}?", "Mandar", danger = false,
                onConfirm = { vm.sendCommand(v.id, c.type, c.label); pending = null }, onDismiss = { pending = null })
        }
    }
}
