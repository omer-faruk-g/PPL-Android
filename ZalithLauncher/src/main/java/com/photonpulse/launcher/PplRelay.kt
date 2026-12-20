package com.photonpulse.launcher

import com.movtery.zalithlauncher.keepalive.TaskKeepAlive
import com.photonpulse.core.relay.RelayCode
import com.photonpulse.core.relay.RelayGuest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * v7.8 PPL Röle (telefon = konuk). Bilgisayardaki arkadaş "İnternette Paylaş" ile dünyasını açar ve davet kodu verir;
 * telefonda kod girilince [RelayGuest] 127.0.0.1'de bir port açar ve oyun `--quickPlayMultiplayer 127.0.0.1:port` ile
 * oraya bağlanır. Oyun ":game" sürecinde çalışırken launcher süreci arka planda öldürülmesin diye ZL2'nin
 * TaskKeepAlive ön plan hizmeti tutulur. 10 dakika hiç bağlantı olmazsa (oyun kapandı) bağlantı kendiliğinden kapanır.
 */
object PplRelay {
    data class Ui(val code: String? = null, val busy: Boolean = false)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _ui = MutableStateFlow(Ui())
    val ui: StateFlow<Ui> = _ui.asStateFlow()
    private var guest: RelayGuest? = null
    private var held = false
    private const val IDLE_STOP_MS = 10 * 60_000L

    /** onReady ana iş parçacığında, yerel portla çağrılır. onError ppl_strings anahtarı alır. */
    fun join(code: String, url: String = RelayCode.DEFAULT_URL, onReady: (Int) -> Unit, onError: (String) -> Unit) {
        if (_ui.value.busy) return
        _ui.value = _ui.value.copy(busy = true)
        scope.launch {
            stopNow()
            val g = RelayGuest(url, code)
            val err = runCatching { g.start() }.getOrElse { "ppl_relay_unreachable" }
            withContext(Dispatchers.Main) {
                if (err != null) {
                    g.close()
                    _ui.value = Ui()
                    onError(err)
                } else {
                    guest = g
                    if (!held) { TaskKeepAlive.acquire(); held = true }
                    _ui.value = Ui(code = RelayCode.format(code))
                    watch(g)
                    onReady(g.port)
                }
            }
        }
    }

    private fun watch(g: RelayGuest) = scope.launch {
        while (isActive && guest === g) {
            delay(30_000)
            if (guest === g && g.idleMs() > IDLE_STOP_MS) withContext(Dispatchers.Main) { stop() }
        }
    }

    private fun stopNow() {
        guest?.close()
        guest = null
    }

    fun stop() {
        stopNow()
        if (held) { TaskKeepAlive.release(); held = false }
        _ui.value = Ui()
    }
}
