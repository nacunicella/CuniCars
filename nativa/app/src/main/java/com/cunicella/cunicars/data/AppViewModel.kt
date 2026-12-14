package com.cunicella.cunicars.data

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cunicella.cunicars.BuildConfig
import com.cunicella.cunicars.core.ApiException
import com.cunicella.cunicars.core.Device
import com.cunicella.cunicars.core.Event
import com.cunicella.cunicars.core.Geofence
import com.cunicella.cunicars.core.LinkState
import com.cunicella.cunicars.core.LiveSocket
import com.cunicella.cunicars.core.Position
import com.cunicella.cunicars.core.StopReport
import com.cunicella.cunicars.core.TraccarApi
import com.cunicella.cunicars.core.TripReport
import com.cunicella.cunicars.core.User
import com.cunicella.cunicars.core.Vehicle
import com.cunicella.cunicars.core.buildVehicles
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

sealed interface Phase {
    data object Starting : Phase
    data class Login(val url: String, val email: String, val error: String? = null, val busy: Boolean = false) : Phase
    data class Ready(val user: User) : Phase
}

/** Un día de un auto: viajes, paradas y el recorrido para dibujar. */
data class DayData(val trips: List<TripReport>, val stops: List<StopReport>, val route: List<Position>)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val zone: ZoneId = ZoneId.systemDefault()
    private val store = Store(app)
    private var api = TraccarApi(BuildConfig.TRACCAR_URL.ifBlank { "https://rastreo.cunicella.com" })
    private var socket: LiveSocket? = null

    private val _phase = MutableStateFlow<Phase>(Phase.Starting)
    val phase: StateFlow<Phase> = _phase.asStateFlow()

    private val _mode = MutableStateFlow(ModePref.AUTO)
    val mode: StateFlow<ModePref> = _mode.asStateFlow()

    private val devices = MutableStateFlow<Map<Long, Device>>(emptyMap())
    private val positions = MutableStateFlow<Map<Long, Position>>(emptyMap())
    private val _now = MutableStateFlow(Instant.now())
    val now: StateFlow<Instant> = _now.asStateFlow()

    val vehicles: StateFlow<List<Vehicle>> = combine(devices, positions, _now) { d, p, n -> buildVehicles(d.values, p, n) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _events = MutableStateFlow<List<Event>>(emptyList())
    /** Eventos de hoy, del más nuevo al más viejo. */
    val events: StateFlow<List<Event>> = _events.asStateFlow()

    private val _geofences = MutableStateFlow<List<Geofence>>(emptyList())
    val geofences: StateFlow<List<Geofence>> = _geofences.asStateFlow()

    private val _link = MutableStateFlow(LinkState.CONNECTING)
    val link: StateFlow<LinkState> = _link.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    /** Mensaje corto para el snackbar; la pantalla lo consume. */
    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()
    fun toastShown() { _toast.value = null }

    private var linkJob: Job? = null

    val serverUrl: String get() = api.base.toString().trimEnd('/')

    init {
        viewModelScope.launch { while (true) { delay(15_000); _now.value = Instant.now() } }
        viewModelScope.launch { start() }
    }

    private suspend fun start() {
        val saved = store.read(api.base.toString())
        _mode.value = saved.mode
        api = TraccarApi(saved.url)
        val token = saved.token
        if (token == null) { _phase.value = Phase.Login(saved.url, saved.email); return }
        try {
            enter(api.loginWithToken(token))
        } catch (e: ApiException) {
            if (e.code == 0) {
                // Sin internet: no lo sacamos de la sesión, reintentamos en un rato
                _phase.value = Phase.Login(saved.url, saved.email, "No hay conexión con el servidor. Revisá internet y tocá Entrar.")
            } else {
                store.clearToken()
                _phase.value = Phase.Login(saved.url, saved.email, "La sesión venció. Entrá de nuevo.")
            }
        }
    }

    fun login(url: String, email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            _phase.value = Phase.Login(url, email, "Completá email y contraseña."); return
        }
        _phase.value = Phase.Login(url, email, busy = true)
        viewModelScope.launch {
            try {
                api = TraccarApi(url)
                val user = api.login(email, password)
                val token = runCatching { api.createToken() }.getOrNull()
                store.saveLogin(TraccarApi.normalizeUrl(url), email.trim(), token)
                enter(user)
            } catch (e: Exception) {
                _phase.value = Phase.Login(url, email, e.message ?: "No se pudo entrar.")
            }
        }
    }

    fun retryWithToken() { _phase.value = Phase.Starting; viewModelScope.launch { start() } }

    private suspend fun enter(user: User) {
        _phase.value = Phase.Ready(user)
        refresh()
        socket?.stop()
        socket = LiveSocket(api, viewModelScope, ::onSocket) { refresh(quiet = true) }.also { s ->
            s.start()
            linkJob?.cancel()
            linkJob = viewModelScope.launch { s.state.collect { _link.value = it } }
        }
    }

    private fun onSocket(m: com.cunicella.cunicars.core.SocketMessage) {
        m.devices?.let { list -> devices.update { cur -> cur + list.associateBy { it.id } } }
        m.positions?.let { list -> positions.update { cur -> cur + list.associateBy { it.deviceId } } }
        m.events?.let { list -> _events.update { cur -> (list.reversed() + cur).distinctBy { it.id to it.type + it.eventTime }.take(300) } }
        _now.value = Instant.now()
    }

    fun refresh(quiet: Boolean = false) {
        viewModelScope.launch { refreshNow(quiet) }
    }

    private suspend fun refreshNow(quiet: Boolean) {
        if (!quiet) _loading.value = true
        try {
            val d = api.devices()
            devices.value = d.associateBy { it.id }
            positions.value = api.positions().associateBy { it.deviceId }
            _now.value = Instant.now()
            runCatching { _geofences.value = api.geofences() }
            val from = LocalDate.now(zone).atStartOfDay(zone).toInstant()
            runCatching {
                _events.value = api.events(d.map { it.id }, from, Instant.now().plusSeconds(60)).sortedByDescending { it.eventTime }
            }
        } catch (e: ApiException) {
            if (!quiet) _toast.value = e.message
            if (e.code == 401) logout(expired = true)
        } finally {
            _loading.value = false
        }
    }

    suspend fun day(deviceId: Long, date: LocalDate): DayData {
        val from = date.atStartOfDay(zone).toInstant()
        val to = date.plusDays(1).atStartOfDay(zone).toInstant()
        val trips = runCatching { api.trips(deviceId, from, to) }.getOrDefault(emptyList())
        val stops = runCatching { api.stops(deviceId, from, to) }.getOrDefault(emptyList())
        val route = api.route(deviceId, from, to).filter { it.valid && (it.latitude != 0.0 || it.longitude != 0.0) }
        return DayData(trips, stops, route)
    }

    suspend fun eventsBetween(from: Instant, to: Instant): List<Event> =
        api.events(devices.value.keys.toList(), from, to).sortedByDescending { it.eventTime }

    suspend fun commandTypes(deviceId: Long): Set<String> =
        runCatching { api.commandTypes(deviceId).map { it.type }.toSet() }.getOrDefault(emptySet())

    fun sendCommand(deviceId: Long, type: String, label: String) {
        viewModelScope.launch {
            _toast.value = try { api.sendCommand(deviceId, type); "Listo: $label. El equipo responde en unos segundos." }
            catch (e: ApiException) { e.message }
        }
    }

    fun addPlace(name: String, lat: Double, lon: Double, radius: Int, deviceIds: List<Long>) {
        viewModelScope.launch {
            _toast.value = try {
                val g = api.createGeofence(name, lat, lon, radius)
                deviceIds.forEach { runCatching { api.linkGeofence(it, g.id) } }
                _geofences.update { it + g }
                "Lugar \"$name\" guardado"
            } catch (e: ApiException) { e.message }
        }
    }

    fun setMode(m: ModePref) { _mode.value = m; viewModelScope.launch { store.saveMode(m) } }

    fun logout(expired: Boolean = false) {
        socket?.stop(); socket = null
        viewModelScope.launch {
            runCatching { if (!expired) api.logout() }
            store.clearToken()
            val s = store.read(api.base.toString())
            devices.value = emptyMap(); positions.value = emptyMap(); _events.value = emptyList()
            _phase.value = Phase.Login(s.url, s.email, if (expired) "La sesión venció. Entrá de nuevo." else null)
        }
    }

    fun vehicleName(id: Long): String = devices.value[id]?.name ?: "Auto"
    fun geofenceName(id: Long): String? = _geofences.value.firstOrNull { it.id == id }?.name

    override fun onCleared() { socket?.stop() }
}
