package st.monochrome.app.playback

import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import st.monochrome.app.AppContainer
import st.monochrome.core.PartyAction
import st.monochrome.core.PartyPlayback

class PartySync(private val player: Player, private val container: AppContainer, private val scope: CoroutineScope, private val topUp: () -> Unit) : PartyReceiver {
    private val party = container.party
    private val connect = container.connect
    private val main = Handler(Looper.getMainLooper())
    private val run = Runnable { sync() }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (party.state.value == null) return
            if (!events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_PLAY_WHEN_READY_CHANGED,
                    Player.EVENT_POSITION_DISCONTINUITY,
                    Player.EVENT_PLAYBACK_STATE_CHANGED,
                )
            ) return
            main.removeCallbacks(run)
            main.post(run)
        }
    }

    fun attach() {
        player.addListener(listener)
        party.receiver = this
        scope.launch {
            var was = false
            party.following.collect { on ->
                if (on) {
                    container.radio.set(null)
                    if (connect.casting.value != null) connect.stopCast()
                    player.shuffleModeEnabled = false
                    player.repeatMode = Player.REPEAT_MODE_OFF
                    val at = player.currentMediaItemIndex
                    if (at + 1 < player.mediaItemCount) player.removeMediaItems(at + 1, player.mediaItemCount)
                    if (at > 0) player.removeMediaItems(0, at)
                    sync()
                } else if (was) topUp()
                was = on
            }
        }
    }

    fun detach() {
        main.removeCallbacks(run)
        player.removeListener(listener)
        if (party.receiver === this) party.receiver = null
    }

    override fun snapshot(): PartyPlayback {
        val status = connect.status.value
        val remote = status.remote?.takeIf { it.track != null && !party.following.value }
        if (remote != null) {
            val waiting = connect.casting.value?.let { it.connecting || it.buffering } == true
            val elapsed = if (remote.playing && !waiting) (System.currentTimeMillis() - status.remoteAtMs).coerceAtLeast(0) / 1000.0 else 0.0
            val at = remote.position + elapsed
            return PartyPlayback(remote.track, remote.queue, remote.index, if (remote.duration > 0) at.coerceAtMost(remote.duration) else at, remote.duration, remote.playing, waiting, false)
        }
        val track = player.currentMediaItem?.track ?: return PartyMode.NOTHING
        val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: track.durationMs
        return PartyPlayback(
            track = track,
            queue = (0 until player.mediaItemCount).mapNotNull { player.getMediaItemAt(it).track },
            index = player.currentMediaItemIndex.coerceAtLeast(0).toUInt(),
            position = player.currentPosition / 1000.0,
            duration = dur / 1000.0,
            playing = player.playWhenReady,
            buffering = player.playbackState == Player.STATE_BUFFERING,
            failed = player.playerError != null,
        )
    }

    override fun sync() {
        if (party.state.value == null) return
        party.step(snapshot()).forEach(::perform)
    }

    private fun perform(action: PartyAction) {
        when (action) {
            is PartyAction.Load -> {
                container.radio.set(null)
                player.shuffleModeEnabled = false
                player.repeatMode = Player.REPEAT_MODE_OFF
                player.setMediaItems(listOf(action.track.toMediaItem(container.streaming.now)), 0, (action.position * 1000).toLong().coerceAtLeast(0))
                player.prepare()
                player.playWhenReady = action.play
            }
            PartyAction.Pause -> player.pause()
            PartyAction.Resume -> {
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                player.play()
            }
            is PartyAction.Seek -> player.seekTo((action.position * 1000).toLong().coerceAtLeast(0))
        }
    }
}
