package com.cunicella.cunicars.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Textos cortos en rioplatense, con las reglas del sistema de diseño. */
object Fmt {
    private val ES = Locale("es", "AR")
    private val HM = DateTimeFormatter.ofPattern("H:mm", ES)
    private val MONTHS = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
    private val DAYS = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")
    private val MONTHS_LONG = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")

    /** "hace 30 segundos", "hace 5 min", "hoy a las 10:40", "ayer a las 18:05", "3 ene a las 9:10". */
    fun ago(t: Instant?, now: Instant, zone: ZoneId): String {
        if (t == null) return "sin datos"
        val d = Duration.between(t, now)
        val s = d.seconds
        return when {
            s < 0 -> "recién"
            s < 10 -> "recién"
            s < 60 -> "hace $s segundos"
            s < 3600 -> "hace ${s / 60} min"
            else -> dayLabel(t, now, zone) + " a las " + time(t, zone)
        }
    }

    /** Hoy / Ayer / 3 ene / 3 ene 2025. */
    fun dayLabel(t: Instant, now: Instant, zone: ZoneId): String {
        val d = t.atZone(zone).toLocalDate()
        val today = now.atZone(zone).toLocalDate()
        return when (d) {
            today -> "hoy"
            today.minusDays(1) -> "ayer"
            else -> shortDate(d, today)
        }
    }

    fun shortDate(d: LocalDate, today: LocalDate): String =
        "${d.dayOfMonth} ${MONTHS[d.monthValue - 1]}" + if (d.year != today.year) " ${d.year}" else ""

    /** "Lunes 20 de octubre". */
    fun longDay(d: LocalDate): String = "${DAYS[d.dayOfWeek.value - 1]} ${d.dayOfMonth} de ${MONTHS_LONG[d.monthValue - 1]}"

    fun time(t: Instant, zone: ZoneId): String = HM.format(t.atZone(zone))

    /** 7h 30m · 45m · 20 s */
    fun duration(ms: Long): String {
        val min = ms / 60_000
        return when {
            ms < 60_000 -> "${ms / 1000} s"
            min < 60 -> "${min}m"
            min % 60 == 0L -> "${min / 60}h"
            else -> "${min / 60}h ${min % 60}m"
        }
    }

    /** Duración larga para el modo simple: "1 hora y 33 minutos". */
    fun durationLong(ms: Long): String {
        val min = (ms / 60_000).toInt()
        val h = min / 60
        val m = min % 60
        fun plural(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"
        return when {
            min < 1 -> "menos de un minuto"
            h == 0 -> plural(m, "minuto", "minutos")
            m == 0 -> plural(h, "hora", "horas")
            else -> plural(h, "hora", "horas") + " y " + plural(m, "minuto", "minutos")
        }
    }

    /** 38 km · 6,2 km · 850 m */
    fun distance(meters: Double): String = when {
        meters < 1000 -> "${(meters / 10).roundToInt() * 10} m"
        meters < 10_000 -> String.format(ES, "%.1f km", meters / 1000).replace('.', ',')
        else -> "${(meters / 1000).roundToInt().let(::thousands)} km"
    }

    fun kmh(knots: Double): String = "${knotsToKmh(knots).roundToInt()} km/h"

    /** 84312 -> "84.312" */
    fun thousands(n: Int): String = String.format(Locale.US, "%,d", n).replace(',', '.')

    fun volts(v: Double): String = String.format(ES, "%.1f V", v).replace('.', ',')

    /** Rumbo en palabras: "norte", "noreste"... */
    fun heading(course: Double): String {
        val names = listOf("norte", "noreste", "este", "sureste", "sur", "suroeste", "oeste", "noroeste")
        val i = (((course % 360) + 360) % 360 / 45.0).roundToInt() % 8
        return names[i]
    }

    fun satellites(n: Int?): String = when {
        n == null -> "–"
        n >= 7 -> "buena señal"
        n >= 4 -> "señal justa"
        else -> "poca señal"
    }
}
