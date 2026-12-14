package com.cunicella.cunicars.core

/** Un evento de Traccar traducido: nada de "deviceOverspeed" ni "ignitionOn" en pantalla. */
data class EventText(val title: String, val detail: String?, val tone: Tone, val icon: String, val urgent: Boolean)

fun describeEvent(e: Event, vehicleName: String, geofenceName: String? = null, speedLimitKmh: Int? = null): EventText {
    val n = vehicleName
    return when (e.type) {
        "ignitionOn" -> EventText("$n: motor encendido", null, Tone.PRI, "power", false)
        "ignitionOff" -> EventText("$n: motor apagado", null, Tone.MUTED, "power", false)
        "deviceMoving" -> EventText("$n empezó a moverse", null, Tone.PRI, "car", false)
        "deviceStopped" -> EventText("$n se detuvo", null, Tone.MUTED, "car", false)
        "geofenceEnter" -> EventText("$n llegó a ${geofenceName ?: "una zona"}", null, Tone.ON, "home", false)
        "geofenceExit" -> EventText("$n salió de ${geofenceName ?: "una zona"}", null, Tone.PRI, "home", false)
        "deviceOverspeed" -> {
            val v = e.speedKnots?.let { " a ${Fmt.kmh(it)}" } ?: ""
            EventText("$n iba$v", speedLimitKmh?.let { "Pasó el límite de $it km/h" } ?: "Pasó el límite de velocidad", Tone.WARN, "alert", false)
        }
        "deviceOffline" -> EventText("$n dejó de reportar", "Puede ser el equipo, la SIM o el servidor", Tone.ERR, "alert", true)
        "deviceOnline" -> EventText("$n volvió a reportar", null, Tone.ON, "check", false)
        "deviceUnknown" -> EventText("$n: estado desconocido", null, Tone.MUTED, "alert", false)
        "deviceInactive" -> EventText("$n lleva mucho sin reportar", null, Tone.WARN, "alert", true)
        "commandResult" -> EventText("$n respondió un comando", e.attributes.str("result"), Tone.MUTED, "check", false)
        "alarm" -> alarm(e.alarm, n)
        "maintenance" -> EventText("$n: toca mantenimiento", e.attributes.str("name"), Tone.WARN, "wrench", false)
        else -> EventText("$n: ${e.type}", null, Tone.MUTED, "bell", false)
    }
}

private fun alarm(a: String?, n: String): EventText = when (a) {
    "powerCut" -> EventText("$n: le cortaron la batería", "Puede que lo estén desarmando", Tone.ERR, "battery", true)
    "powerOff" -> EventText("$n: el equipo se apagó", null, Tone.ERR, "battery", true)
    "lowBattery", "lowPower" -> EventText("$n: batería del equipo baja", "Puede quedarse sin rastreo", Tone.WARN, "battery", true)
    "sos" -> EventText("$n: botón de pánico", "Alguien apretó SOS", Tone.ERR, "alert", true)
    "vibration", "movement", "tow" -> EventText("$n se movió estando trabado", null, Tone.ERR, "lock", true)
    "overspeed" -> EventText("$n: exceso de velocidad", null, Tone.WARN, "alert", false)
    "geofenceEnter" -> EventText("$n entró a una zona", null, Tone.ON, "home", false)
    "geofenceExit" -> EventText("$n salió de una zona", null, Tone.PRI, "home", false)
    "gpsAntennaCut" -> EventText("$n: le cortaron la antena GPS", null, Tone.ERR, "alert", true)
    "door" -> EventText("$n: se abrió una puerta", null, Tone.WARN, "car", true)
    "accident" -> EventText("$n: posible choque", null, Tone.ERR, "alert", true)
    "hardBraking" -> EventText("$n: frenada brusca", null, Tone.WARN, "alert", false)
    "hardAcceleration" -> EventText("$n: aceleración brusca", null, Tone.WARN, "alert", false)
    else -> EventText("$n: alarma${a?.let { " ($it)" } ?: ""}", null, Tone.ERR, "alert", true)
}

/** Comandos que muestra la app, en botones. Los que el equipo no soporta no aparecen. */
data class CommandSpec(val type: String, val label: String, val detail: String, val dangerous: Boolean = false)

val COMMANDS = listOf(
    CommandSpec("positionSingle", "Pedir posición ahora", "Consulta inmediata al equipo"),
    CommandSpec("alarmArm", "Trabar (antirrobo)", "Avisa si el auto se mueve"),
    CommandSpec("alarmDisarm", "Destrabar", "Desarma la alarma de movimiento"),
    CommandSpec("rebootDevice", "Reiniciar equipo", "Si dejó de reportar bien"),
    CommandSpec("engineResume", "Restaurar corriente", "Vuelve a habilitar el motor"),
    CommandSpec("engineStop", "Cortar corriente", "Nunca con el auto en marcha", dangerous = true),
)
