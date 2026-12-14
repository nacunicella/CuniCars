package com.cunicella.cunicars.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/** Lo que devuelve Traccar 6. Solo los campos que usa la app; el resto se ignora. */

@Serializable
data class User(
    val id: Long,
    val name: String = "",
    val email: String = "",
    val administrator: Boolean = false,
    val readonly: Boolean = false,
    val deviceReadonly: Boolean = false,
    val limitCommands: Boolean = false,
    val attributes: JsonObject = JsonObject(emptyMap()),
) {
    /** Modo simple: quien no administra, o quien lo pidió con el atributo cunicars.simple. */
    val simpleMode: Boolean
        get() = attributes.bool("cunicars.simple") ?: !administrator
    val canCommand: Boolean get() = administrator || (!readonly && !limitCommands)
    val shortName: String get() = name.ifBlank { email.substringBefore('@') }
    val initials: String
        get() = shortName.split(' ', '.', '_').filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.first().uppercase() }.ifBlank { "?" }
}

@Serializable
data class Device(
    val id: Long,
    val name: String = "",
    val uniqueId: String = "",
    val status: String = "unknown",
    /** Última COMUNICACIÓN, no la última posición (trampa n.º 4). */
    val lastUpdate: String? = null,
    val positionId: Long = 0,
    val model: String? = null,
    val contact: String? = null,
    val category: String? = null,
    val disabled: Boolean = false,
    val attributes: JsonObject = JsonObject(emptyMap()),
) {
    val plate: String? get() = attributes.str("plate") ?: contact?.takeIf { it.isNotBlank() }
}

@Serializable
data class Position(
    val id: Long = 0,
    val deviceId: Long,
    val protocol: String? = null,
    val deviceTime: String? = null,
    /** Cuándo el GPS tomó la posición: es la que se muestra (trampa n.º 2). */
    val fixTime: String? = null,
    val serverTime: String? = null,
    val valid: Boolean = true,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val altitude: Double = 0.0,
    /** En NUDOS (trampa n.º 1). */
    val speed: Double = 0.0,
    val course: Double = 0.0,
    val accuracy: Double = 0.0,
    val address: String? = null,
    val attributes: JsonObject = JsonObject(emptyMap()),
) {
    val speedKmh: Double get() = knotsToKmh(speed)
    val ignition: Boolean? get() = attributes.bool("ignition")
    val motion: Boolean? get() = attributes.bool("motion")
    val satellites: Int? get() = attributes.int("sat")
    val batteryLevel: Double? get() = attributes.num("batteryLevel")
    /** Tensión de la batería del auto, en volts. */
    val power: Double? get() = attributes.num("power")
    val rssi: Int? get() = attributes.int("rssi")
    val odometerKm: Double? get() = (attributes.num("totalDistance") ?: attributes.num("odometer"))?.div(1000.0)
    val alarm: String? get() = attributes.str("alarm")
    val blocked: Boolean? get() = attributes.bool("blocked")
}

@Serializable
data class Event(
    val id: Long = 0,
    val type: String,
    val eventTime: String? = null,
    val deviceId: Long = 0,
    val positionId: Long = 0,
    val geofenceId: Long = 0,
    val attributes: JsonObject = JsonObject(emptyMap()),
) {
    val alarm: String? get() = attributes.str("alarm")
    val speedKnots: Double? get() = attributes.num("speed")
}

@Serializable
data class Geofence(
    val id: Long = 0,
    val name: String = "",
    val description: String? = null,
    val area: String = "",
    val calendarId: Long = 0,
    val attributes: JsonObject = JsonObject(emptyMap()),
)

@Serializable
data class StopReport(
    val deviceId: Long = 0,
    val deviceName: String? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    /** milisegundos */
    val duration: Long = 0,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val address: String? = null,
    val engineHours: Long = 0,
)

@Serializable
data class TripReport(
    val deviceId: Long = 0,
    val deviceName: String? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    /** metros */
    val distance: Double = 0.0,
    /** nudos */
    val averageSpeed: Double = 0.0,
    /** nudos */
    val maxSpeed: Double = 0.0,
    /** milisegundos */
    val duration: Long = 0,
    val startAddress: String? = null,
    val endAddress: String? = null,
    val startLat: Double = 0.0,
    val startLon: Double = 0.0,
    val endLat: Double = 0.0,
    val endLon: Double = 0.0,
)

@Serializable
data class SummaryReport(
    val deviceId: Long = 0,
    val deviceName: String? = null,
    /** metros */
    val distance: Double = 0.0,
    /** nudos */
    val averageSpeed: Double = 0.0,
    /** nudos */
    val maxSpeed: Double = 0.0,
    val engineHours: Long = 0,
    val startTime: String? = null,
    val endTime: String? = null,
)

@Serializable
data class CommandType(val type: String)

@Serializable
data class Command(
    val deviceId: Long,
    val type: String,
    val textChannel: Boolean = false,
    val description: String? = null,
    val attributes: JsonObject = JsonObject(emptyMap()),
)

/** Lo que empuja /api/socket: solo vienen las claves que cambiaron. */
@Serializable
data class SocketMessage(
    val devices: List<Device>? = null,
    val positions: List<Position>? = null,
    val events: List<Event>? = null,
)

@Serializable
data class ServerInfo(
    val id: Long = 0,
    val registration: Boolean = false,
    val version: String? = null,
    @SerialName("emailEnabled") val emailEnabled: Boolean = false,
)

const val KNOTS_TO_KMH = 1.852
fun knotsToKmh(knots: Double): Double = knots * KNOTS_TO_KMH

internal fun JsonObject.prim(key: String): JsonPrimitive? = (this[key] as? JsonPrimitive)
internal fun JsonObject.bool(key: String): Boolean? = prim(key)?.let { it.booleanOrNull ?: it.content.toBooleanStrictOrNull() }
internal fun JsonObject.num(key: String): Double? = prim(key)?.let { it.doubleOrNull ?: it.content.toDoubleOrNull() }
internal fun JsonObject.int(key: String): Int? = prim(key)?.let { it.intOrNull ?: it.content.toDoubleOrNull()?.toInt() }
internal fun JsonObject.str(key: String): String? = prim(key)?.takeIf { it.isString || it.content != "null" }?.content?.takeIf { it.isNotBlank() }

@Suppress("unused")
internal fun JsonElement?.asObj(): JsonObject = (this as? JsonObject) ?: JsonObject(emptyMap())
