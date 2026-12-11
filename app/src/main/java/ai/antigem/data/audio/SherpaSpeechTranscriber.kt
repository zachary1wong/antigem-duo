package ai.antigem.data.audio

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineCtcFstDecoderConfig
import com.k2fsa.sherpa.onnx.OnlineLMConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Duo: dictation that runs **on the phone**, no Google speech services and no network.
 *
 * The bundled recognizer is sherpa-onnx's streaming bilingual Zipformer (the same models the AZ watch assistant uses:
 * `assets/sherpa/encoder-int8.onnx` + decoder + joiner + `tokens.txt`, ~190MB). The watch proved this works here: no
 * `SpeechRecognizer` at all, ~200ms of latency per partial, endpointing built in.
 *
 * The interface is the app's own [SpeechTranscriber], so the composer's mic needs no changes: partials go to the text
 * box while you speak, an endpoint finalizes the utterance, and the session keeps listening for the next one.
 */
class SherpaSpeechTranscriber(private val context: Context) : SpeechTranscriber {

    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    private val _amp = MutableStateFlow(0.08f)
    override val latestAmplitude: StateFlow<Float> = _amp.asStateFlow()

    @Volatile private var recognizer: OnlineRecognizer? = null
    @Volatile private var stream: OnlineStream? = null
    @Volatile private var active = false
    @Volatile private var paused = false

    private var recorder: AudioRecord? = null
    private var worker: Thread? = null
    private var onPartial: (String) -> Unit = {}
    private var onFinal: (String) -> Unit = {}
    private var onError: (String) -> Unit = {}
    @Volatile private var pendingDone: ((String) -> Unit)? = null

    override fun startTranscriptionSession(
        scope: CoroutineScope,
        cascadeId: String,
        preCursorText: String,
        postCursorText: String,
        onPartialText: (String) -> Unit,
        onFinalText: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        onPartial = onPartialText
        onFinal = onFinalText
        this.onError = onError
        active = true
        paused = false
        if (worker?.isAlive == true) return
        worker = Thread({ runSession() }, "duo-sherpa-asr").also {
            it.isDaemon = true
            it.start()
        }
    }

    private fun runSession() {
        val rec = try {
            ensureRecognizer()
        } catch (t: Throwable) {
            active = false
            main.post { onError("本地语音模型加载失败：${t.message ?: t.javaClass.simpleName}") }
            return
        }
        val st = rec.createStream("")
        stream = st

        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL, ENCODING)
        val audio = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            CHANNEL,
            ENCODING,
            maxOf(minBuf, SAMPLE_RATE * 2),
        )
        if (audio.state != AudioRecord.STATE_INITIALIZED) {
            audio.release()
            active = false
            main.post { onError("录音器初始化失败（麦克风被占用？）") }
            return
        }
        recorder = audio
        audio.startRecording()

        val pcm = ShortArray(1600) // 100ms at 16kHz
        var lastPartialAt = 0L
        var lastPartialText = ""
        try {
            while (active) {
                if (paused) {
                    Thread.sleep(40)
                    continue
                }
                val n = audio.read(pcm, 0, pcm.size)
                if (n <= 0) continue
                val samples = FloatArray(n) { pcm[it] / 32768f }
                st.acceptWaveform(samples, SAMPLE_RATE)
                while (rec.isReady(st)) rec.decode(st)
                _amp.value = level(pcm, n)

                if (rec.isEndpoint(st)) {
                    val text = clean(rec.getResult(st).text)
                    rec.reset(st)
                    lastPartialText = ""
                    lastPartialAt = SystemClock.uptimeMillis()
                    if (text.isNotBlank()) main.post { onFinal(text) }
                } else {
                    val now = SystemClock.uptimeMillis()
                    if (now - lastPartialAt > 300) {
                        lastPartialAt = now
                        val text = clean(rec.getResult(st).text)
                        if (text.isNotBlank() && text != lastPartialText) {
                            lastPartialText = text
                            main.post { onPartial(text) }
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "dictation stopped: ${t.message}")
            if (active) main.post { onError("语音识别出错：${t.message ?: t.javaClass.simpleName}") }
        } finally {
            active = false
            val rest = drain(rec, st)
            _amp.value = 0.08f
            runCatching {
                audio.stop()
                audio.release()
            }
            if (recorder === audio) recorder = null
            stream = null
            val done = pendingDone
            pendingDone = null
            main.post {
                when {
                    done != null -> done(rest)
                    rest.isNotBlank() -> onFinal(rest)
                }
            }
        }
    }

    /** Flushes the tail: silence padding, inputFinished, then decode what is left. Must run off the main thread. */
    private fun drain(rec: OnlineRecognizer, st: OnlineStream): String = try {
        st.acceptWaveform(FloatArray(6400), SAMPLE_RATE) // 400ms of silence: closes the last word
        st.inputFinished()
        while (rec.isReady(st)) rec.decode(st)
        val text = clean(rec.getResult(st).text)
        rec.reset(st)
        text
    } catch (t: Throwable) {
        ""
    }

    private fun level(pcm: ShortArray, n: Int): Float {
        var peak = 0
        for (i in 0 until n) {
            val v = if (pcm[i] < 0) -pcm[i].toInt() else pcm[i].toInt()
            if (v > peak) peak = v
        }
        return (peak / 20000f).coerceIn(0.08f, 1f)
    }

    private fun ensureRecognizer(): OnlineRecognizer {
        recognizer?.let { return it }
        synchronized(lock) {
            recognizer?.let { return it }
            val transducer = OnlineTransducerModelConfig().apply {
                encoder = ENCODER
                decoder = DECODER
                joiner = JOINER
            }
            val model = OnlineModelConfig().apply {
                this.transducer = transducer
                tokens = TOKENS
                numThreads = 2
                modelType = "zipformer"
            }
            val cfg = OnlineRecognizerConfig().apply {
                featConfig = FeatureConfig().apply {
                    sampleRate = SAMPLE_RATE
                    featureDim = 80
                }
                modelConfig = model
                lmConfig = OnlineLMConfig()
                ctcFstDecoderConfig = OnlineCtcFstDecoderConfig()
                endpointConfig = EndpointConfig() // sherpa's defaults: 2.4s / 1.2s / 20s
                enableEndpoint = true
                decodingMethod = "greedy_search"
            }
            val started = SystemClock.uptimeMillis()
            val created = OnlineRecognizer(app.assets, cfg)
            Log.i(TAG, "local ASR model loaded in ${SystemClock.uptimeMillis() - started}ms")
            recognizer = created
            return created
        }
    }

    override fun stopTranscriptionSession(onDone: ((String) -> Unit)?) {
        pendingDone = onDone
        active = false
        // unblocks a read() that is waiting for samples; the worker drains the tail and calls onDone
        runCatching { recorder?.stop() }
    }

    override fun cancelTranscriptionSession() {
        pendingDone = null
        active = false
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        _amp.value = 0.08f
    }

    override fun pauseTranscriptionSession() {
        paused = true
        _amp.value = 0.08f
    }

    override fun resumeTranscriptionSession() {
        paused = false
    }

    companion object {
        private const val TAG = "DuoSherpaAsr"
        private const val SAMPLE_RATE = 16000
        private const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
        private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT

        private const val ENCODER = "sherpa/encoder-int8.onnx"
        private const val DECODER = "sherpa/decoder-int8.onnx"
        private const val JOINER = "sherpa/joiner-int8.onnx"
        private const val TOKENS = "sherpa/tokens.txt"

        /** One engine for the whole app: the models are ~190MB and stay mapped once loaded. */
        private val lock = Any()

        /** Whether the bundled model is actually in this build (a slim build can leave it out). */
        fun isAvailable(context: Context): Boolean = runCatching {
            context.assets.open(ENCODER).use { }
            context.assets.open(TOKENS).use { }
            true
        }.getOrDefault(false)
    }
}

/** Drops the model's unknown-token placeholders and the double spaces they leave. */
private fun clean(text: String): String = text
    .replace("<unk>", " ")
    .replace("<UNK>", " ")
    .replace(Regex(" {2,}"), " ")
    .trim()
