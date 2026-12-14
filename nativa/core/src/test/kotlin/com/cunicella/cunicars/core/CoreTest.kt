package com.cunicella.cunicars.core

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonObject
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertNull
import kotlin.test.assertFailsWith

class StateTest {
    private val now = Instant.parse("2026-12-14T15:00:00Z")
    private fun dev(lastUpdate: String? = "2026-12-14T14:59:30Z", status: String = "online") = Device(id = 1, name = "DUCATO", lastUpdate = lastUpdate, status = status)
    private fun pos(fix: String = "2026-12-14T14:59:20Z", knots: Double = 0.0, ignition: Boolean? = null, valid: Boolean = true) =
        Position(deviceId = 1, fixTime = fix, speed = knots, valid = valid, latitude = -34.6, longitude = -58.4,
            attributes = JsonObject(ignition?.let { mapOf("ignition" to JsonPrimitive(it)) } ?: emptyMap()))

    @Test fun moving() = assertEquals(VehicleState.MOVING, vehicleState(dev(), pos(knots = 20.0), now))
    @Test fun idle() = assertEquals(VehicleState.IDLE, vehicleState(dev(), pos(ignition = true), now))
    @Test fun parked() = assertEquals(VehicleState.PARKED, vehicleState(dev(), pos(ignition = false), now))
    @Test fun offlineByTime() = assertEquals(VehicleState.OFFLINE, vehicleState(dev(lastUpdate = "2026-12-14T13:00:00Z"), pos(), now))
    @Test fun offlineByStatus() = assertEquals(VehicleState.OFFLINE, vehicleState(dev(status = "offline"), pos(), now))
    @Test fun staleFixIsNoGps() = assertEquals(VehicleState.NO_GPS, vehicleState(dev(), pos(fix = "2026-12-14T12:00:00Z"), now))
    @Test fun invalidIsNoGps() = assertEquals(VehicleState.NO_GPS, vehicleState(dev(), pos(valid = false), now))
    @Test fun noPositionNoData() = assertEquals(VehicleState.NO_DATA, vehicleState(dev(lastUpdate = null), null, now))
    @Test fun knots() = assertEquals(37.04, knotsToKmh(20.0), 0.01)

    @Test fun orderingAndSummary() {
        val d2 = Device(id = 2, name = "QUBO", lastUpdate = "2026-12-14T14:59:30Z", status = "online")
        val d3 = Device(id = 3, name = "BORA", lastUpdate = "2026-12-14T10:00:00Z", status = "offline")
        val list = buildVehicles(listOf(dev(), d2, d3), mapOf(
            1L to pos(ignition = false),
            2L to pos(knots = 30.0).copy(deviceId = 2),
            3L to pos(fix = "2026-12-14T10:00:00Z").copy(deviceId = 3)), now)
        assertEquals(listOf("QUBO", "BORA", "DUCATO"), list.map { it.name })
        assertEquals("Hay 1 cosa para mirar", fleetSummary(list).title)
        val ok = fleetSummary(list.filter { !it.needsAttention })
        assertTrue(ok.title.contains("bien"), ok.title)
    }
}

class FormatTest {
    private val z = ZoneId.of("America/Argentina/Buenos_Aires")
    private val now = Instant.parse("2026-12-14T15:00:00Z") // 12:00 en AR
    @Test fun ago() {
        assertEquals("recién", Fmt.ago(now.minusSeconds(3), now, z))
        assertEquals("hace 30 segundos", Fmt.ago(now.minusSeconds(30), now, z))
        assertEquals("hace 5 min", Fmt.ago(now.minusSeconds(300), now, z))
        assertEquals("hoy a las 10:40", Fmt.ago(Instant.parse("2026-12-14T13:40:00Z"), now, z))
        assertEquals("ayer a las 18:05", Fmt.ago(Instant.parse("2026-12-13T21:05:00Z"), now, z))
        assertEquals("sin datos", Fmt.ago(null, now, z))
    }
    @Test fun numbers() {
        assertEquals("84.312", Fmt.thousands(84312))
        assertEquals("1h 33m", Fmt.duration(93 * 60_000L))
        assertEquals("6,2 km", Fmt.distance(6200.0))
        assertEquals("37 km/h", Fmt.kmh(20.0))
        assertEquals("12,6 V", Fmt.volts(12.6))
    }
}

class EventsTest {
    @Test fun texts() {
        assertEquals("QUBO llegó a Casa", describeEvent(Event(type = "geofenceEnter"), "QUBO", "Casa").title)
        val o = describeEvent(Event(type = "deviceOffline"), "BORA")
        assertTrue(o.urgent); assertEquals(Tone.ERR, o.tone)
        val s = describeEvent(Event(type = "deviceOverspeed", attributes = JsonObject(mapOf("speed" to JsonPrimitive(60.0)))), "DUCATO")
        assertEquals("DUCATO iba a 111 km/h", s.title)
        assertTrue(COMMANDS.any { it.type == "engineStop" })
    }
}

class ApiTest {
    @Test fun normalize() {
        assertEquals("https://rastreo.cunicella.com/", TraccarApi.normalizeUrl(" rastreo.cunicella.com/ "))
        assertEquals("http://192.168.8.50:8082/", TraccarApi.normalizeUrl("http://192.168.8.50:8082/api"))
    }

    @Test fun loginDevicesReports() = runBlocking {
        val s = MockWebServer()
        s.enqueue(MockResponse().setBody("""{"id":7,"name":"Mamá","email":"m@x","administrator":false,"extra":1}""").addHeader("Set-Cookie", "JSESSIONID=abc; Path=/"))
        s.enqueue(MockResponse().setBody("""[{"id":1,"name":"DUCATO","uniqueId":"123","status":"online","lastUpdate":"2026-12-14T14:59:30.000+00:00"}]"""))
        s.enqueue(MockResponse().setBody("""[{"id":9,"deviceId":1,"fixTime":"2026-12-14T14:59:20.000+00:00","speed":10.5,"latitude":-34.6,"longitude":-58.4,"address":null,"attributes":{"ignition":true,"sat":9,"totalDistance":84312000.0}}]"""))
        s.enqueue(MockResponse().setBody("[]"))
        s.start()
        val api = TraccarApi(s.url("/").toString())
        val u = api.login("m@x", "secreto")
        assertTrue(u.simpleMode)
        val r1 = s.takeRequest()
        assertEquals("/api/session", r1.path); assertTrue(r1.body.readUtf8().contains("email=m%40x"))
        assertEquals("DUCATO", api.devices().single().name)
        assertTrue(s.takeRequest().getHeader("Cookie")!!.contains("JSESSIONID=abc"))
        val p = api.positions().single()
        assertEquals(9, p.satellites); assertEquals(84312.0, p.odometerKm); assertNull(p.address)
        s.takeRequest()
        api.events(listOf(1, 2), Instant.parse("2026-12-14T03:00:00Z"), Instant.parse("2026-12-15T03:00:00Z"))
        val ev = s.takeRequest().path!!
        assertTrue(ev.startsWith("/api/reports/events?deviceId=1&deviceId=2&from=2026-12-14T03"), ev)
        s.shutdown()
    }

    @Test fun badLogin() = runBlocking {
        val s = MockWebServer(); s.enqueue(MockResponse().setResponseCode(401)); s.start()
        val e = assertFailsWith<ApiException> { TraccarApi(s.url("/").toString()).login("a", "b") }
        assertEquals("Email o contraseña incorrectos.", e.message)
        s.shutdown()
    }

    @Test fun socketParse() {
        val m = TraccarApi.parseSocket("""{"positions":[{"deviceId":2,"speed":0}]}""")!!
        assertEquals(2, m.positions!!.single().deviceId)
        assertEquals(1000, LiveSocket.backoffMs(1)); assertEquals(30_000, LiveSocket.backoffMs(9))
    }
}
