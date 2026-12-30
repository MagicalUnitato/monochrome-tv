package st.monochrome.app.playback

import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class HiResSinkTest {
    @Test fun floatIsKeptOnlyAtNormalSpeedWithoutAutomix() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val encodings = mutableListOf<Int>()
        var last = ByteBuffer.allocate(0)
        val inner = object : ForwardingAudioSink(DefaultAudioSink.Builder(context).build()) {
            override fun configure(config: AudioSink.AudioSinkConfig) {
                encodings += config.format.pcmEncoding
            }

            override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
                last = ByteBuffer.allocate(buffer.remaining()).order(ByteOrder.nativeOrder()).put(buffer).apply { flip() }
                return true
            }

            override fun setPlaybackParameters(playbackParameters: PlaybackParameters) = Unit

            override fun flush() = Unit
        }
        var automix = false
        val effects = AudioEffects.get(context)
        val sink = HiResSink(inner, effects, DefaultAudioSink.DefaultAudioProcessorChain()) { automix }
        fun play() {
            val pcm = ByteBuffer.allocateDirect(8).order(ByteOrder.nativeOrder())
            pcm.putFloat(1000 / 32768f).putFloat(-32768 / 32768f).flip()
            sink.handleBuffer(pcm, 0, 1)
        }

        sink.configure(AudioSink.AudioSinkConfig.Builder(Util.getPcmFormat(C.ENCODING_PCM_FLOAT, 2, 44100)).build())
        play()
        assertEquals(8, last.remaining())

        // The effects still reach float output: mono turns both channels into their mean.
        val saved = effects.settings.value
        effects.edit { it.copy(mono = true) }
        play()
        effects.edit { saved }
        assertEquals(listOf(-15884 / 32768f, -15884 / 32768f), listOf(last.getFloat(0), last.getFloat(4)))

        automix = true
        play()
        assertEquals(listOf<Short>(1000, -32768), listOf(last.getShort(0), last.getShort(2)))

        automix = false
        play()
        sink.setPlaybackParameters(PlaybackParameters(1.5f))
        play()
        assertEquals(listOf(C.ENCODING_PCM_FLOAT, C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT, C.ENCODING_PCM_16BIT), encodings)
    }
}
