package io.github.nianztianp.yurusaka.platform.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.route.walk.BriskVoiceCue
import io.github.nianztianp.yurusaka.core.route.walk.BriskVoiceKind
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Spoken 快走 cues (`docs/BRISK_WALK.md`, "Voice cues"). An interface so that tests can fake it.
 *
 * Lifetime: [prepare] when a workout with voice cues starts, [speak] at the cue moments, [shutdown] when it ends (finished,
 * discarded, or its owner goes away). Owned by whoever runs the session (today `RouteViewModel`; later a foreground service),
 * so it depends on neither: application context only.
 */
interface BriskSpeaker {
    /** Starts the engine (asynchronous). Calling it again while prepared is a no-op. */
    fun prepare()

    /** Speaks [cue] if the engine is ready with Japanese; otherwise nothing (the vibration still runs). Never throws. */
    fun speak(cue: BriskVoiceCue)

    /** Stops speaking and releases the engine and the audio focus. Safe to call at any time, also twice. */
    fun shutdown()
}

/**
 * [TextToSpeech] in ja-JP. Init is asynchronous (no ANR); a cue that arrives while it starts is kept (the latest one, for a few
 * seconds) and spoken once ready. Missing Japanese voice data, an unsupported language, no engine or any engine error leaves it
 * silent. Audio focus `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK` (music ducks) is taken per utterance and released when the
 * engine is done with it; attributes are `USAGE_ASSISTANCE_NAVIGATION_GUIDANCE`, like turn-by-turn guidance.
 */
@Singleton
class AndroidBriskSpeaker @Inject constructor(@ApplicationContext private val context: Context) : BriskSpeaker {
    private val lock = Any()
    private var tts: TextToSpeech? = null
    private var ready = false
    /** Bumped by [shutdown]: an init callback of an engine that was already shut down is ignored. */
    private var generation = 0
    private var pending: Pair<String, Long>? = null
    private var earlyStatus: Int? = null
    private val speaking = HashSet<String>()
    private var nextId = 0L
    private var focus: AudioFocusRequest? = null

    private val attributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val audio: AudioManager? get() = context.getSystemService(AudioManager::class.java)

    override fun prepare() {
        synchronized(lock) {
            if (tts != null) return
            val gen = generation
            earlyStatus = null
            try {
                tts = TextToSpeech(context.applicationContext) { status -> onInit(gen, status) }
            } catch (_: RuntimeException) {
                tts = null
                return
            }
            // Some failures (no engine installed) call back from inside the constructor, before `tts` is set.
            earlyStatus?.let { onInit(gen, it) }
        }
    }

    private fun onInit(gen: Int, status: Int) {
        synchronized(lock) {
            if (gen != generation) return
            val engine = tts
            if (engine == null) {
                earlyStatus = status
                return
            }
            if (status != TextToSpeech.SUCCESS) {
                release()
                return
            }
            try {
                val lang = engine.setLanguage(Locale.JAPAN)
                if (lang == TextToSpeech.LANG_MISSING_DATA || lang == TextToSpeech.LANG_NOT_SUPPORTED) {
                    release() // silent fallback: no Japanese voice on this device
                    return
                }
                engine.setAudioAttributes(attributes)
                engine.setOnUtteranceProgressListener(Listener())
                ready = true
                val p = pending
                pending = null
                if (p != null && SystemClock.elapsedRealtime() - p.second <= PENDING_MAX_AGE_MS) say(engine, p.first)
            } catch (_: RuntimeException) {
                release()
            }
        }
    }

    override fun speak(cue: BriskVoiceCue) {
        val text = try {
            textOf(cue)
        } catch (_: RuntimeException) {
            return
        }
        synchronized(lock) {
            val engine = tts ?: return // not prepared, or no usable engine: silent
            if (!ready) {
                pending = text to SystemClock.elapsedRealtime()
                return
            }
            say(engine, text)
        }
    }

    /** Under [lock]. */
    private fun say(engine: TextToSpeech, text: String) {
        val id = "brisk-${nextId++}"
        if (speaking.isEmpty()) requestFocus()
        speaking += id
        val result = try {
            engine.speak(text, TextToSpeech.QUEUE_ADD, null, id)
        } catch (_: RuntimeException) {
            TextToSpeech.ERROR
        }
        if (result != TextToSpeech.SUCCESS) finished(id)
    }

    /** An utterance ended (done, error or stopped): the focus goes back once nothing is left to say. */
    private fun finished(id: String?) {
        synchronized(lock) {
            if (id != null) speaking -= id
            if (speaking.isEmpty()) abandonFocus()
        }
    }

    private fun requestFocus() {
        try {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attributes)
                .build()
            audio?.requestAudioFocus(request)
            focus = request
        } catch (_: RuntimeException) {
            focus = null // speak anyway, just without ducking
        }
    }

    private fun abandonFocus() {
        val request = focus ?: return
        focus = null
        try {
            audio?.abandonAudioFocusRequest(request)
        } catch (_: RuntimeException) {
        }
    }

    override fun shutdown() {
        synchronized(lock) {
            generation++
            release()
        }
    }

    /** Under [lock]. */
    private fun release() {
        val engine = tts
        tts = null
        ready = false
        pending = null
        speaking.clear()
        abandonFocus()
        try {
            engine?.stop()
            engine?.shutdown()
        } catch (_: RuntimeException) {
        }
    }

    private fun textOf(cue: BriskVoiceCue): String = when (cue.kind) {
        BriskVoiceKind.FAST -> context.getString(R.string.brisk_voice_fast)
        BriskVoiceKind.FAST_AFTER_SETS -> context.getString(R.string.brisk_voice_fast_after_sets, cue.sets)
        BriskVoiceKind.SLOW -> context.getString(R.string.brisk_voice_slow)
        BriskVoiceKind.BEHIND -> context.getString(R.string.brisk_voice_behind, cue.seconds)
        BriskVoiceKind.CAUGHT_UP -> context.getString(R.string.brisk_voice_caught_up)
    }

    /** Called on a binder thread. */
    private inner class Listener : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit
        override fun onDone(utteranceId: String?) = finished(utteranceId)

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) = finished(utteranceId)
        override fun onError(utteranceId: String?, errorCode: Int) = finished(utteranceId)
        override fun onStop(utteranceId: String?, interrupted: Boolean) = finished(utteranceId)
    }

    private companion object {
        /** A cue that waited longer than this for the engine is stale (the phase may have changed): dropped. */
        const val PENDING_MAX_AGE_MS = 4_000L
    }
}
