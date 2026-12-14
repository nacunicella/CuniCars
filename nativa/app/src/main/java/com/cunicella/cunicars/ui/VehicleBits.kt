package com.cunicella.cunicars.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cunicella.cunicars.core.Fmt
import com.cunicella.cunicars.core.Tone
import com.cunicella.cunicars.core.Vehicle
import com.cunicella.cunicars.core.VehicleState
import com.cunicella.cunicars.core.lowerTitle
import java.time.Instant
import java.time.ZoneId

/** Ícono del auto en un cuadrado del color del estado. */
@Composable
internal fun CarBadge(v: Vehicle, size: Int = 40) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.3f).dp)).background(v.state.tone.bg()),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Filled.DirectionsCar, null, tint = v.state.tone.fg(), modifier = Modifier.size((size * 0.55f).dp)) }
}

/** "En movimiento · 54 km/h" o "Estacionado". */
internal fun stateLine(v: Vehicle): String = when (v.state) {
    VehicleState.MOVING -> "En movimiento · ${v.speedKmh} km/h"
    else -> v.state.label
}

/** "Ubicación de hace 5 min" o "Último dato hoy a las 9:10". */
internal fun freshLine(v: Vehicle, now: Instant, zone: ZoneId): String = when (v.state) {
    VehicleState.OFFLINE -> "Último contacto " + Fmt.ago(v.lastContactAt, now, zone)
    VehicleState.NO_GPS -> "Responde, pero la ubicación es de " + Fmt.ago(v.fixAt, now, zone)
    VehicleState.NO_DATA -> "Todavía no mandó ninguna ubicación"
    else -> "Actualizado " + Fmt.ago(v.fixAt, now, zone)
}

/** Fila de la lista de autos: título 15 / estado 12,5 en color / detalle 12 gris. */
@Composable
internal fun VehicleRow(v: Vehicle, now: Instant, zone: ZoneId, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        CarBadge(v)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(v.name.lowerTitle(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stateLine(v), color = v.state.tone.fg(), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(freshLine(v, now, zone), color = LocalStateColors.current.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        v.device.plate?.let { Tag(it, LocalStateColors.current.muted, MaterialTheme.colorScheme.surfaceVariant) }
    }
}

/** Dato chico: etiqueta gris arriba, valor en mono abajo. */
@Composable
internal fun Stat(label: String, value: String, modifier: Modifier = Modifier, tone: Tone? = null) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 9.dp)) {
        Text(label, color = LocalStateColors.current.muted, fontSize = 12.sp, maxLines = 1)
        Text(value, fontFamily = Mono, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, color = tone?.fg() ?: MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
internal fun StatRow(vararg items: Pair<String, String>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (l, v) -> Stat(l, v, Modifier.weight(1f)) }
    }
}

/** Banner de resumen: "Los 3 autos están bien". */
@Composable
internal fun SummaryBanner(title: String, detail: String, tone: Tone, big: Boolean = false, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface).padding(horizontal = 14.dp, vertical = if (big) 14.dp else 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(if (big) 12.dp else 10.dp).clip(CircleShape).background(tone.fg()))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = if (big) 19.sp else 15.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = LocalStateColors.current.muted, fontSize = if (big) 15.sp else 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
