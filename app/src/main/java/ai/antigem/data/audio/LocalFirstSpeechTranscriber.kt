package ai.antigem.data.audio

import android.content.Context
import ai.antigem.data.jarvis.AndroidSpeechTranscriber
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/**
 * Duo: on-device dictation first, Android's speech service as the fallback.
 *
 * This phone has no working speech recognizer (the system one asks for a language pack and fails), which is why the
 * composer's mic only ever produced an error. [SherpaSpeechTranscriber] needs no Google services and no network; if
 * its models are missing or cannot load, this falls back to [AndroidSpeechTranscriber] exactly as before.
 */
class LocalFirstSpeechTranscriber(
    private val context: Context,
    private val language: () -> String,
) : SpeechTranscriber {

    private val local = SherpaSpeechTranscriber(context)
    private val system = AndroidSpeechTranscriber(context, language)
    @Volatile private var useLocal = SherpaSpeechTranscriber.isAvailable(context)

    override val latestAmplitude: StateFlow<Float>
        get() = if (useLocal) local.latestAmplitude else system.latestAmplitude

    override fun startTranscriptionSession(
        scope: CoroutineScope,
        cascadeId: String,
        preCursorText: String,
        postCursorText: String,
        onPartialText: (String) -> Unit,
        onFinalText: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        if (!useLocal) {
            system.startTranscriptionSession(scope, cascadeId, preCursorText, postCursorText, onPartialText, onFinalText, onError)
            return
        }
        local.startTranscriptionSession(
            scope = scope,
            cascadeId = cascadeId,
            preCursorText = preCursorText,
            postCursorText = postCursorText,
            onPartialText = onPartialText,
            onFinalText = onFinalText,
            onError = { message ->
                // The local model is not usable after all: remember that, and report it once. The next tap goes through
                // the system recognizer (which is what this app used before), so dictation is never left dead.
                useLocal = false
                local.cancelTranscriptionSession()
                onError(message)
            },
        )
    }

    override fun stopTranscriptionSession(onDone: ((String) -> Unit)?) {
        if (useLocal) local.stopTranscriptionSession(onDone) else system.stopTranscriptionSession(onDone)
    }

    override fun cancelTranscriptionSession() {
        local.cancelTranscriptionSession()
        system.cancelTranscriptionSession()
    }

    override fun pauseTranscriptionSession() {
        if (useLocal) local.pauseTranscriptionSession() else system.pauseTranscriptionSession()
    }

    override fun resumeTranscriptionSession() {
        if (useLocal) local.resumeTranscriptionSession() else system.resumeTranscriptionSession()
    }
}
