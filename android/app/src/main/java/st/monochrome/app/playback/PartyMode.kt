package st.monochrome.app.playback

import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import st.monochrome.app.R
import st.monochrome.app.data.Track
import st.monochrome.app.i18n.UiText
import st.monochrome.core.Party
import st.monochrome.core.PartyAction
import st.monochrome.core.PartyListener
import st.monochrome.core.PartyPlayback
import st.monochrome.core.PartyPrompt
import st.monochrome.core.PartyState

interface PartyReceiver {
    fun snapshot(): PartyPlayback
    fun sync()
}

class PartyMode(private val party: Party) {
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var revision = 0uL
    private val _state = MutableStateFlow<PartyState?>(null)
    val state: StateFlow<PartyState?> = _state.asStateFlow()
    val following: StateFlow<Boolean> = _state.map { it?.isHost == false }.stateIn(scope, SharingStarted.Eagerly, false)
    val pending = MutableStateFlow<String?>(null)
    val messages = MutableSharedFlow<UiText>(extraBufferCapacity = 4)
    var receiver: PartyReceiver? = null

    init {
        party.setListener(object : PartyListener {
            override fun onParty(state: PartyState?, revision: ULong) {
                main.post {
                    if (revision > this@PartyMode.revision) {
                        this@PartyMode.revision = revision
                        _state.value = state
                    }
                }
            }

            override fun onPartyEnded() {
                main.post { messages.tryEmit(UiText.Res(R.string.party_ended_body)) }
            }

            override fun onPartySync() {
                main.post { receiver?.sync() }
            }
        })
    }

    val ownerName: String? get() = party.ownerName()
    val returnable: String? get() = party.returnable()

    fun prompt(id: String): PartyPrompt = party.prompt(id)

    suspend fun available(): Boolean = party.available()

    suspend fun create(name: String): String = party.create(name, receiver?.snapshot() ?: NOTHING)

    suspend fun join(id: String, nickname: String?): String = party.join(id, nickname)

    fun leave() = party.leave()

    fun reconnect() = party.reconnect()

    fun step(playback: PartyPlayback): List<PartyAction> = party.step(playback)

    fun chat(text: String): Boolean = party.chat(text)

    fun typing(active: Boolean) = party.typing(active)

    fun request(track: Track): Boolean = party.request(track)

    fun accept(id: String): Track? = party.accept(id)

    fun blocked(): Boolean {
        if (!following.value) return false
        messages.tryEmit(UiText.Res(R.string.party_host_controls))
        return true
    }

    fun waiting(): Boolean {
        val s = _state.value ?: return false
        if (s.isHost || s.playing) return false
        messages.tryEmit(UiText.Res(if (s.track == null) R.string.party_guest_wait else R.string.party_host_paused))
        return true
    }

    companion object {
        val NOTHING = PartyPlayback(null, emptyList(), 0u, 0.0, 0.0, false, false, false)
    }
}
