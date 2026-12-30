package st.monochrome.app.playback

import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.ToInt16PcmAudioProcessor
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder

// With float output on, DefaultAudioSink plays hi-res PCM without its own processors (equaliser, speed), and automix
// mixes 16-bit. So float is passed on only at normal speed with automix off, with the equaliser applied here;
// anything else is handed over as 16-bit and takes the usual path.
class HiResSink(
    private val sink: AudioSink,
    effects: AudioEffects,
    private val chain: AudioProcessorChain,
    private val automix: () -> Boolean,
) : ForwardingAudioSink(sink) {
    private val dsp = DspAudioProcessor(effects)
    private val floatToInt16 = FloatToInt16()
    private val toInt16 = ToInt16PcmAudioProcessor()
    private var input: AudioSink.AudioSinkConfig? = null
    private var processor: AudioProcessor = dsp
    private var params = PlaybackParameters.DEFAULT
    private var pending: ByteBuffer? = null

    override fun configure(config: AudioSink.AudioSinkConfig) {
        input = config.takeIf { Util.isEncodingHighResolutionPcm(it.format.pcmEncoding) }
        if (input == null) sink.configure(config) else route(config)
    }

    override fun setPlaybackParameters(playbackParameters: PlaybackParameters) {
        params = playbackParameters
        sink.setPlaybackParameters(playbackParameters)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        val config = input ?: return sink.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        val out = pending ?: run {
            if (pick(config) !== processor) {
                route(config)
                // The sink forgets a speed it was given while it could not apply it to float output.
                sink.setPlaybackParameters(params)
            }
            processor.queueInput(buffer)
            processor.output.also { pending = it }
        }
        if (!sink.handleBuffer(out, presentationTimeUs, encodedAccessUnitCount)) return false
        pending = null
        return true
    }

    override fun flush() {
        pending = null
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        sink.flush()
    }

    override fun reset() {
        pending = null
        sink.reset()
    }

    private fun pick(config: AudioSink.AudioSinkConfig): AudioProcessor = when {
        config.format.pcmEncoding != C.ENCODING_PCM_FLOAT -> toInt16
        params == PlaybackParameters.DEFAULT && !automix() -> dsp
        else -> floatToInt16
    }

    private fun route(config: AudioSink.AudioSinkConfig) {
        val next = pick(config)
        val encoding = try {
            next.configure(AudioProcessor.AudioFormat(config.format)).encoding
        } catch (e: AudioProcessor.UnhandledAudioFormatException) {
            throw AudioSink.ConfigurationException(e, config.format)
        }
        next.flush(AudioProcessor.StreamMetadata.DEFAULT)
        processor = next
        // The sink scales its position by the chain's speed even while float output leaves the chain out.
        if (next === dsp) chain.applyPlaybackParameters(PlaybackParameters.DEFAULT)
        sink.configure(
            if (encoding == config.format.pcmEncoding) config
            else AudioSink.AudioSinkConfig.Builder(config.format.buildUpon().setPcmEncoding(encoding).build())
                .setPreferredBufferSizeOverride(config.preferredBufferSizeOverride)
                .setOutputChannelMapping(config.outputChannelMapping)
                .setTimeline(config.timeline)
                .setMediaPeriodId(config.mediaPeriodId)
                .build(),
        )
    }
}

// Rounds at the scale decoders divide by, so a 16-bit source decoded to float comes back bit for bit;
// ToInt16PcmAudioProcessor scales by 32767 and truncates.
private class FloatToInt16 : BaseAudioProcessor() {
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat) =
        AudioProcessor.AudioFormat(inputAudioFormat.sampleRate, inputAudioFormat.channelCount, C.ENCODING_PCM_16BIT)

    override fun queueInput(inputBuffer: ByteBuffer) {
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        val out = replaceOutputBuffer(input.remaining() / 2)
        while (input.hasRemaining()) out.putShort(Math.round(input.getFloat() * 32768f).coerceIn(-32768, 32767).toShort())
        out.flip()
    }
}
