package com.cunicella.cunicars.core

import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime

/** Los estados que se ven en toda la app. El color sale de acá: verde, ámbar, rojo o gris. */
enum class VehicleState(val label: String, val tone: Tone) {
    MOVING("En movimiento", Tone.ON),
    IDLE("Detenido con motor encendido", Tone.PRI),
    PARKED("Estacionado", Tone.MUTED),
    NO_GPS("Sin señal GPS", Tone.WARN),
    OFFLINE("Sin conexión", Tone.ERR),
    NO_DATA("Esperando la primera posición", Tone.MUTED),
}

enum class Tone { ON, PRI, WARN, ERR, MUTED }

/** Un auto listo para mostrar: dispositivo + última posición + estado ya calculado. */
data class Vehicle(
    val device: Device,
    val position: Position?,
    val state: VehicleState,
    /** Cuándo es la ubicación que se muestra (fixTime), no la última comunicación. */
    val fixAt: Instant?,
    val lastContactAt: Instant?,
) {
    val id: Long get() = device.id
    val name: String get() = device.name.ifBlank { device.uniqueId }
    val speedKmh: Int get() = if (state == VehicleState.MOVING) (position?.speedKmh ?: 0.0).toInt() else 0
    val hasLocation: Boolean get() = position != null && (position.latitude != 0.0 || position.longitude != 0.0)
    val needsAttention: Boolean get() = state == VehicleState.NO_GPS || state == VehicleState.OFFLINE
}

object Rules {
    /** Más que esto sin hablar con el servidor = sin conexión. */
    val OFFLINE_AFTER: Duration = Duration.ofMinutes(30)
    /** El equipo habla, pero la posición es más vieja que esto = no ve satélites. */
    val STALE_FIX_AFTER: Duration = Duration.ofMinutes(10)
    /** Por debajo de esto se considera quieto (los GPS baratos "caminan" parados). */
    const val MOVING_KMH = 3.0
}

fun parseTime(s: String?): Instant? = s?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() ?: runCatching { Instant.parse(it) }.getOrNull() }

fun vehicleState(device: Device, position: Position?, now: Instant): VehicleState {
    val contact = parseTime(device.lastUpdate)
    val fix = parseTime(position?.fixTime)
    if (position == null || fix == null) {
        return if (contact == null || Duration.between(contact, now) > Rules.OFFLINE_AFTER) VehicleState.NO_DATA else VehicleState.NO_GPS
    }
    val offline = device.status == "offline" || contact == null || Duration.between(contact, now) > Rules.OFFLINE_AFTER
    if (offline) return VehicleState.OFFLINE
    // Equipo vivo pero la posición está vieja o es inválida: el estado intermedio que casi nadie muestra bien
    val staleFix = Duration.between(fix, contact.coerceAtLeast(fix)) > Rules.STALE_FIX_AFTER
    if (!position.valid || staleFix || fix.atOffset(java.time.ZoneOffset.UTC).year < 2015) return VehicleState.NO_GPS
    val kmh = position.speedKmh
    val ignition = position.ignition
    return when {
        kmh >= Rules.MOVING_KMH || position.motion == true && kmh > 0.5 -> VehicleState.MOVING
        ignition == true -> VehicleState.IDLE
        else -> VehicleState.PARKED
    }
}

private fun Instant.coerceAtLeast(other: Instant): Instant = if (isBefore(other)) other else this

fun buildVehicles(devices: Collection<Device>, positions: Map<Long, Position>, now: Instant): List<Vehicle> =
    devices.filter { !it.disabled }.map { d ->
        val p = positions[d.id]
        Vehicle(d, p, vehicleState(d, p, now), parseTime(p?.fixTime), parseTime(d.lastUpdate))
    }.sortedWith(compareBy<Vehicle>({ order(it.state) }, { it.name.lowercase() }))

/** Los que se mueven primero; después los que tienen problemas; al final los estacionados. */
private fun order(s: VehicleState) = when (s) {
    VehicleState.MOVING -> 0
    VehicleState.IDLE -> 1
    VehicleState.NO_GPS, VehicleState.OFFLINE -> 2
    VehicleState.PARKED -> 3
    VehicleState.NO_DATA -> 4
}

/** El cartel de arriba del modo simple. */
data class FleetSummary(val title: String, val detail: String, val tone: Tone)

fun fleetSummary(vehicles: List<Vehicle>): FleetSummary {
    if (vehicles.isEmpty()) return FleetSummary("Todavía no hay autos", "Pedile a quien administra que te sume uno", Tone.MUTED)
    val bad = vehicles.filter { it.needsAttention }
    val good = vehicles - bad.toSet()
    if (bad.isEmpty()) return FleetSummary(
        if (vehicles.size == 1) "Está todo bien" else "Los ${vehicles.size} autos están bien",
        vehicles.joinToString(" · ") { "${it.name.lowerTitle()} ${shortState(it.state)}" },
        Tone.ON,
    )
    val title = if (bad.size == 1) "Hay 1 cosa para mirar" else "Hay ${bad.size} cosas para mirar"
    val detail = when {
        good.isEmpty() -> bad.joinToString(" · ") { "${it.name.lowerTitle()}: ${it.state.label.lowercase()}" }
        good.size == 1 -> "${good[0].name.lowerTitle()} está bien"
        else -> joinY(good.map { it.name.lowerTitle() }) + " están bien"
    }
    return FleetSummary(title, detail, if (bad.any { it.state == VehicleState.OFFLINE }) Tone.ERR else Tone.WARN)
}

private fun shortState(s: VehicleState) = when (s) {
    VehicleState.MOVING -> "andando"
    VehicleState.IDLE -> "con motor encendido"
    VehicleState.PARKED -> "estacionado"
    else -> s.label.lowercase()
}

/** "DUCATO" -> "Ducato"; deja igual lo que ya viene con mayúsculas y minúsculas. */
fun String.lowerTitle(): String = if (this == uppercase() && length > 1) lowercase().replaceFirstChar { it.titlecase() } else this

fun joinY(items: List<String>): String = when (items.size) {
    0 -> ""
    1 -> items[0]
    else -> items.dropLast(1).joinToString(", ") + " y " + items.last()
}
