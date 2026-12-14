package com.cunicella.cunicars.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.CompletableDeferred
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

enum class LinkState { CONNECTING, LIVE, RETRYING }

/** Mantiene abierto /api/socket. Si se cae, reintenta con espera creciente y avisa para refrescar por REST. */
class LiveSocket(
    private val api: TraccarApi,
    private val scope: CoroutineScope,
    private val onMessage: (SocketMessage) -> Unit,
    private val onReconnected: suspend () -> Unit = {},
) {
    private val _state = MutableStateFlow(LinkState.CONNECTING)
    val state: StateFlow<LinkState> = _state
    private var job: Job? = null
    private var ws: WebSocket? = null

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            var attempt = 0
            while (isActive) {
                _state.value = if (attempt == 0) LinkState.CONNECTING else LinkState.RETRYING
                val closed = CompletableDeferred<Unit>()
                ws = api.openSocket(object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        _state.value = LinkState.LIVE
                        if (attempt > 0) scope.launch { runCatching { onReconnected() } }
                        attempt = 0
                    }
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        TraccarApi.parseSocket(text)?.let(onMessage)
                    }
                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { closed.complete(Unit) }
                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { closed.complete(Unit) }
                })
                closed.await()
                attempt++
                _state.value = LinkState.RETRYING
                delay(backoffMs(attempt))
            }
        }
    }

    fun stop() {
        job?.cancel(); job = null
        ws?.close(1000, "bye"); ws = null
    }

    companion object {
        fun backoffMs(attempt: Int): Long = (1000L shl (attempt - 1).coerceIn(0, 5)).coerceAtMost(30_000L)
    }
}
