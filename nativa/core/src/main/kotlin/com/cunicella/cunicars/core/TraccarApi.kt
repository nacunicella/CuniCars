package com.cunicella.cunicars.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit

/** Error con un texto que se puede mostrar tal cual. */
class ApiException(val code: Int, message: String) : IOException(message)

val TraccarJson = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false; isLenient = true }

/** Guarda la cookie de sesión (JSESSIONID) en memoria. La app guarda aparte el token para volver a entrar. */
class MemoryCookieJar : CookieJar {
    private val store = mutableMapOf<String, Cookie>()
    @Synchronized override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) { cookies.forEach { store[it.name] = it } }
    @Synchronized override fun loadForRequest(url: HttpUrl): List<Cookie> = store.values.filter { it.matches(url) }
    @Synchronized fun clear() = store.clear()
    @Synchronized fun hasSession(): Boolean = store.containsKey("JSESSIONID")
}

/**
 * Cliente de la API de Traccar 6. Todas las llamadas son suspend y corren en IO.
 * El servidor está en una casa detrás de un túnel: timeouts generosos y errores en criollo.
 */
class TraccarApi(baseUrl: String, client: OkHttpClient? = null) {
    val base: HttpUrl = normalizeUrl(baseUrl).toHttpUrl()
    val cookies = MemoryCookieJar()
    val http: OkHttpClient = (client?.newBuilder() ?: OkHttpClient.Builder())
        .cookieJar(cookies)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .pingInterval(30, TimeUnit.SECONDS)
        .build()

    private fun url(path: String, vararg q: Pair<String, Any?>): HttpUrl = base.newBuilder().apply {
        addPathSegments("api/" + path.trimStart('/'))
        q.forEach { (k, v) ->
            when (v) {
                null -> Unit
                is Collection<*> -> v.forEach { addQueryParameter(k, it.toString()) }
                else -> addQueryParameter(k, v.toString())
            }
        }
    }.build()

    private suspend fun call(req: Request): String = withContext(Dispatchers.IO) {
        val r = try { http.newCall(req.newBuilder().header("Accept", "application/json").build()).execute() } catch (e: IOException) {
            throw ApiException(0, "Sin conexión con el servidor. Probá de nuevo en un rato.")
        }
        r.use { readBody(it) }
    }

    private fun readBody(r: Response): String {
        val body = r.body?.string().orEmpty()
        if (r.isSuccessful) return body
        throw ApiException(r.code, when (r.code) {
            401 -> "Email o contraseña incorrectos."
            403 -> "No tenés permiso para hacer eso."
            404 -> "No se encontró en el servidor."
            in 500..599 -> if (body.contains("Session", true) || body.contains("token", true)) "La sesión venció. Entrá de nuevo." else "El servidor tuvo un problema. Probá de nuevo en un rato."
            else -> "No se pudo completar (${r.code})."
        })
    }

    private suspend inline fun <reified T> get(path: String, vararg q: Pair<String, Any?>): T =
        TraccarJson.decodeFromString(call(Request.Builder().url(url(path, *q)).get().build()))

    // ---- sesión ----
    suspend fun login(email: String, password: String): User {
        val form = FormBody.Builder().add("email", email.trim()).add("password", password).build()
        return TraccarJson.decodeFromString(call(Request.Builder().url(url("session")).post(form).build()))
    }

    /** Token para volver a entrar sin guardar la contraseña. Vence en [days] días. */
    suspend fun createToken(days: Long = 365): String {
        val exp = Instant.now().plusSeconds(days * 86_400).toString()
        val form = FormBody.Builder().add("expiration", exp).build()
        return call(Request.Builder().url(url("session/token")).post(form).build()).trim().trim('"')
    }

    suspend fun loginWithToken(token: String): User = get("session", "token" to token)

    /** null si no hay sesión abierta. */
    suspend fun session(): User? = try { get<User>("session") } catch (e: ApiException) { if (e.code == 401 || e.code == 404) null else throw e }

    suspend fun logout() { runCatching { call(Request.Builder().url(url("session")).delete().build()) }; cookies.clear() }

    suspend fun resetPassword(email: String) {
        val form = FormBody.Builder().add("email", email.trim()).build()
        call(Request.Builder().url(url("password/reset")).post(form).build())
    }

    suspend fun server(): ServerInfo = get("server")

    // ---- datos ----
    suspend fun devices(): List<Device> = get("devices")
    /** Última posición conocida de cada dispositivo. */
    suspend fun positions(): List<Position> = get("positions")
    suspend fun geofences(): List<Geofence> = get("geofences")

    suspend fun createGeofence(name: String, lat: Double, lon: Double, radiusM: Int): Geofence {
        val g = Geofence(name = name, area = "CIRCLE ($lat $lon, $radiusM)")
        return postJson("geofences", TraccarJson.encodeToString(Geofence.serializer(), g))
    }

    suspend fun linkGeofence(deviceId: Long, geofenceId: Long) {
        call(Request.Builder().url(url("permissions")).post("""{"deviceId":$deviceId,"geofenceId":$geofenceId}""".toRequestBody(JSON)).build())
    }

    // ---- reportes (from/to en UTC ISO 8601) ----
    suspend fun route(deviceId: Long, from: Instant, to: Instant): List<Position> = get("reports/route", "deviceId" to deviceId, "from" to from, "to" to to)
    suspend fun trips(deviceId: Long, from: Instant, to: Instant): List<TripReport> = get("reports/trips", "deviceId" to deviceId, "from" to from, "to" to to)
    suspend fun stops(deviceId: Long, from: Instant, to: Instant): List<StopReport> = get("reports/stops", "deviceId" to deviceId, "from" to from, "to" to to)
    suspend fun summary(deviceIds: List<Long>, from: Instant, to: Instant): List<SummaryReport> = get("reports/summary", "deviceId" to deviceIds, "from" to from, "to" to to)
    suspend fun events(deviceIds: List<Long>, from: Instant, to: Instant): List<Event> =
        if (deviceIds.isEmpty()) emptyList() else get("reports/events", "deviceId" to deviceIds, "from" to from, "to" to to)

    // ---- comandos ----
    suspend fun commandTypes(deviceId: Long): List<CommandType> = get("commands/types", "deviceId" to deviceId)
    suspend fun sendCommand(deviceId: Long, type: String) {
        val c = Command(deviceId = deviceId, type = type, attributes = JsonObject(emptyMap()))
        call(Request.Builder().url(url("commands/send")).post(TraccarJson.encodeToString(Command.serializer(), c).toRequestBody(JSON)).build())
    }

    private suspend inline fun <reified T> postJson(path: String, json: String): T =
        TraccarJson.decodeFromString(call(Request.Builder().url(url(path)).post(json.toRequestBody(JSON)).build()))

    // ---- tiempo real ----
    /** Abre /api/socket. Necesita la cookie de sesión: un token en la URL no alcanza. */
    fun openSocket(listener: WebSocketListener): WebSocket {
        val wsUrl = url("socket").toString().replaceFirst("http", "ws")
        return http.newWebSocket(Request.Builder().url(wsUrl).build(), listener)
    }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()

        /** "rastreo.cunicella.com" -> "https://rastreo.cunicella.com/"; respeta http:// para la IP de la casa. */
        fun normalizeUrl(input: String): String {
            var s = input.trim().trimEnd('/')
            if (!s.startsWith("http://") && !s.startsWith("https://")) s = "https://$s"
            if (s.endsWith("/api")) s = s.removeSuffix("/api")
            return "$s/"
        }

        fun parseSocket(text: String): SocketMessage? = runCatching { TraccarJson.decodeFromString(SocketMessage.serializer(), text) }.getOrNull()
    }
}
