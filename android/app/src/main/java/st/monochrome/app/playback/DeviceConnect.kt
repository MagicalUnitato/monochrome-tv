package st.monochrome.app.playback

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.util.UUID
import st.monochrome.app.R
import st.monochrome.app.i18n.UiText
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import st.monochrome.core.Connect
import st.monochrome.core.ConnectListener
import st.monochrome.core.ConnectPlayback
import st.monochrome.core.ConnectStatus

interface ConnectReceiver {
    fun snapshot(): ConnectPlayback?
    fun onTakeover(playback: ConnectPlayback, play: Boolean)
    fun onRelease()
    fun onCommand(action: String, value: Double?)
}

class DeviceConnect(context: Context, private val connect: Connect) {
    private val prefs = context.getSharedPreferences("connect", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())

    val deviceId: String = prefs.getString("device_id", null) ?: "android_${UUID.randomUUID()}".also {
        prefs.edit().putString("device_id", it).apply()
    }
    private val kind = if (context.resources.configuration.smallestScreenWidthDp >= 600) "tablet" else "phone"

    private val _enabled = MutableStateFlow(prefs.getBoolean("enabled", true))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()
    private val _name = MutableStateFlow(prefs.getString("name", null) ?: Build.MODEL)
    val name: StateFlow<String> = _name.asStateFlow()
    private val _status = MutableStateFlow(EMPTY)
    val status: StateFlow<ConnectStatus> = _status.asStateFlow()
    val messages = MutableSharedFlow<UiText>(extraBufferCapacity = 4)

    var receiver: ConnectReceiver? = null

    init {
        connect.setListener(object : ConnectListener {
            override fun onStatus(status: ConnectStatus) {
                main.post { if (_enabled.value) _status.value = status }
            }

            override fun onTakeover(playback: ConnectPlayback, play: Boolean) {
                main.post { receiver?.onTakeover(playback, play) }
            }

            override fun onRelease(byName: String?) {
                main.post {
                    receiver?.onRelease()
                    messages.tryEmit(if (byName.isNullOrBlank()) UiText.Res(R.string.connect_playing_on_other_device) else UiText.Res(R.string.connect_playing_on_device, byName))
                }
            }

            override fun onCommand(action: String, value: Double?) {
                main.post { receiver?.onCommand(action, value) }
            }
        })
        if (_enabled.value) start()
    }

    private fun start() = connect.start(deviceId, _name.value, kind)

    fun setEnabled(on: Boolean) {
        if (on == _enabled.value) return
        _enabled.value = on
        prefs.edit().putBoolean("enabled", on).apply()
        if (on) start() else {
            connect.stop()
            _status.value = EMPTY
        }
    }

    fun setName(value: String) {
        val n = value.trim().take(64)
        if (n.isEmpty() || n == _name.value) return
        _name.value = n
        prefs.edit().putString("name", n).apply()
        connect.rename(n)
    }

    fun reconnect() {
        if (_enabled.value) connect.reconnect()
    }

    val active: Boolean get() = _enabled.value && connect.isActive()

    fun report(playback: ConnectPlayback, claim: Boolean) {
        if (_enabled.value) connect.report(playback, claim)
    }

    fun command(action: String, value: Double? = null) = connect.command(action, value)

    fun transfer(to: String) = connect.transfer(to, receiver?.snapshot())

    companion object {
        private val EMPTY = ConnectStatus(false, emptyList(), null, null, null, 0L)
    }
}
