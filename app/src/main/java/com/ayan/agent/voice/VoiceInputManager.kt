package com.ayan.agent.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

enum class VoiceLanguageMode(
    val id: String,
    val label: String,
    val primaryLocaleTag: String?
) {
    AUTO("auto", "Auto", null),
    BANGLA("bn-BD", "বাংলা", "bn-BD"),
    ENGLISH("en-US", "English", "en-US"),
    HINDI("hi-IN", "हिन्दी", "hi-IN"),
    BANGLA_IN("bn-IN", "বাংলা (IN)", "bn-IN"),
    URDU("ur-PK", "اردو", "ur-PK"),
    ARABIC("ar-SA", "العربية", "ar-SA"),
    DEVICE("device", "System", null);

    companion object {
        fun fromId(id: String?): VoiceLanguageMode =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

object VoiceSpeechHelper {
    /** Auto-stop only after 3.5 seconds of continuous silence (3–4s window). */
    const val SILENCE_TIMEOUT_MS = 3500L

    /** Initial grace period before any speech is detected after tapping mic. */
    const val INITIAL_SPEECH_GRACE_MS = 5500L

    /** RMS threshold above typical quiet room noise to count as active voice. */
    const val VOICE_RMS_ACTIVITY_THRESHOLD_DB = 3.8f

    private val AUTO_MULTILINGUAL_ALLOWED = arrayListOf(
        "bn-BD",
        "en-US",
        "hi-IN",
        "bn-IN",
        "en-GB",
        "en-IN",
        "ur-PK",
        "ar-SA"
    )

    fun shouldAutoStopForSilence(hasDetectedSpeech: Boolean, silentDurationMs: Long): Boolean {
        val limit = if (hasDetectedSpeech) SILENCE_TIMEOUT_MS else INITIAL_SPEECH_GRACE_MS
        return silentDurationMs >= limit
    }

    fun silenceProgressFraction(hasDetectedSpeech: Boolean, silentDurationMs: Long): Float {
        val limit = if (hasDetectedSpeech) SILENCE_TIMEOUT_MS else INITIAL_SPEECH_GRACE_MS
        if (limit <= 0L) return 0f
        return (silentDurationMs.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
    }

    fun buildRecognizerIntent(
        mode: VoiceLanguageMode,
        defaultLocaleTag: String = Locale.getDefault().toLanguageTag(),
        sdkInt: Int = Build.VERSION.SDK_INT
    ): Intent {
        val primaryLang = when (mode) {
            VoiceLanguageMode.AUTO -> resolveAutoPrimaryLocale(defaultLocaleTag)
            VoiceLanguageMode.DEVICE -> defaultLocaleTag.ifBlank { "en-US" }
            else -> mode.primaryLocaleTag ?: "en-US"
        }

        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, primaryLang)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, primaryLang)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_CONFIDENCE_SCORES, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, SILENCE_TIMEOUT_MS)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, SILENCE_TIMEOUT_MS)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)

            if (mode == VoiceLanguageMode.AUTO) {
                val allowed = ArrayList(AUTO_MULTILINGUAL_ALLOWED)
                if (defaultLocaleTag.isNotBlank() && defaultLocaleTag !in allowed) {
                    allowed.add(defaultLocaleTag)
                }
                putStringArrayListExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", allowed)

                if (sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    putExtra(
                        RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH,
                        RecognizerIntent.LANGUAGE_SWITCH_BALANCED
                    )
                    putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, allowed)
                }
            }
        }
    }

    internal fun resolveAutoPrimaryLocale(defaultLocaleTag: String): String {
        val lower = defaultLocaleTag.lowercase(Locale.ROOT)
        return when {
            lower.startsWith("bn-in") -> "bn-IN"
            lower.startsWith("bn") -> "bn-BD"
            lower.startsWith("hi") -> "hi-IN"
            lower.startsWith("ur") -> "ur-PK"
            lower.startsWith("ar") -> "ar-SA"
            // On most phones the system UI locale is en-US; defaulting Auto primary to bn-BD
            // prevents Google SpeechRecognizer from locking into English phonetics when Bangla is spoken,
            // while balanced multilingual switching keeps English & Hindi seamless.
            else -> "bn-BD"
        }
    }

    fun selectBestTranscript(matches: List<String>?, confidences: FloatArray?): String {
        if (matches.isNullOrEmpty()) return ""
        if (confidences != null && confidences.isNotEmpty()) {
            var bestIndex = -1
            var bestScore = -1f
            val limit = minOf(matches.size, confidences.size)
            for (i in 0 until limit) {
                val candidate = normalizeTranscript(matches[i])
                val score = confidences[i]
                if (candidate.isNotEmpty() && score >= 0f && score > bestScore) {
                    bestScore = score
                    bestIndex = i
                }
            }
            if (bestIndex >= 0) {
                return normalizeTranscript(matches[bestIndex])
            }
        }
        return matches
            .asSequence()
            .map { normalizeTranscript(it) }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()
    }

    fun normalizeTranscript(raw: String): String =
        raw.replace(Regex("\\s+"), " ").trim()

    fun appendCommittedSegment(existingCommitted: String, newSegment: String): String {
        val cleanNew = normalizeTranscript(newSegment)
        if (cleanNew.isEmpty()) return existingCommitted
        val cleanExisting = normalizeTranscript(existingCommitted)
        if (cleanExisting.isEmpty()) return cleanNew
        if (cleanExisting.equals(cleanNew, ignoreCase = true) ||
            cleanExisting.endsWith(" $cleanNew", ignoreCase = true)
        ) {
            return cleanExisting
        }
        return "$cleanExisting $cleanNew"
    }

    fun combineTranscriptSegments(committed: String, currentPartial: String): String {
        val cleanCommitted = normalizeTranscript(committed)
        val cleanPartial = normalizeTranscript(currentPartial)
        return when {
            cleanCommitted.isEmpty() -> cleanPartial
            cleanPartial.isEmpty() -> cleanCommitted
            cleanCommitted.endsWith(" $cleanPartial", ignoreCase = true) ||
                cleanCommitted.equals(cleanPartial, ignoreCase = true) -> cleanCommitted
            else -> "$cleanCommitted $cleanPartial"
        }
    }

    fun mergeSpeechIntoPrompt(prefix: String, spoken: String): String {
        val cleanSpoken = normalizeTranscript(spoken)
        if (cleanSpoken.isEmpty()) return prefix
        val trimmedEndPrefix = prefix.trimEnd()
        if (trimmedEndPrefix.isEmpty()) return cleanSpoken
        return "$trimmedEndPrefix $cleanSpoken"
    }

    fun mapSpeechErrorMessage(errorCode: Int): String = when (errorCode) {
        SpeechRecognizer.ERROR_AUDIO -> "অডিও রেকর্ড করতে সমস্যা হয়েছে — আবার চেষ্টা করুন।"
        SpeechRecognizer.ERROR_CLIENT -> "ভয়েস সেশন বাতিল হয়েছে।"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "মাইক্রোফোন অনুমতি প্রয়োজন।"
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "নেটওয়ার্ক দুর্বল — আবার চেষ্টা করুন।"
        SpeechRecognizer.ERROR_NO_MATCH -> "কথা স্পষ্টভাবে বোঝা যায়নি — আবার বলুন।"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "ভয়েস সার্ভিস ব্যস্ত — একটু পর চেষ্টা করুন।"
        SpeechRecognizer.ERROR_SERVER -> "সার্ভারে সাময়িক সমস্যা — আবার চেষ্টা করুন।"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "কোনো কথা শোনা যায়নি।"
        else -> "ভয়েস ইনপুট চালু করা যায়নি।"
    }
}

/**
 * Continuous SpeechRecognizer controller:
 * - Keeps listening across natural pauses & clause breaks by transparently restarting
 *   internal recognizer cycles when Android fires premature onResults / NO_MATCH / SPEECH_TIMEOUT.
 * - Stops automatically only when continuous silence exceeds 3.5 seconds (or user taps Stop).
 */
class AndroidVoiceInputController(
    private val context: Context,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onRmsChangedDb: (Float) -> Unit,
    private val onSilenceProgress: (Float) -> Unit = {},
    private val onPartialText: (String) -> Unit,
    private val onFinalText: (String) -> Unit,
    private val onError: (String, Boolean) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null

    private var activeSession = false
    private var userStopped = false
    private var activeMode = VoiceLanguageMode.AUTO
    private var committedText = ""
    private var currentSegmentPartial = ""
    private var hasDetectedAnySpeech = false
    private var lastActivityAtMs = 0L
    private var consecutiveQuickErrors = 0

    private val restartRunnable = Runnable {
        if (activeSession && !userStopped) {
            startListeningCycle()
        }
    }

    private val watchdogRunnable = object : Runnable {
        override fun run() {
            if (!activeSession || userStopped) return
            val silentMs = (SystemClock.elapsedRealtime() - lastActivityAtMs).coerceAtLeast(0L)
            val progress = VoiceSpeechHelper.silenceProgressFraction(hasDetectedAnySpeech, silentMs)
            onSilenceProgress(progress)

            if (VoiceSpeechHelper.shouldAutoStopForSilence(hasDetectedAnySpeech, silentMs)) {
                finishSession(reportTimeoutIfEmpty = true)
            } else {
                mainHandler.postDelayed(this, 200L)
            }
        }
    }

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun start(mode: VoiceLanguageMode) {
        if (!isAvailable()) {
            onError("ডিভাইস সিস্টেম ডায়ালগে ভয়েস নেওয়া হচ্ছে…", true)
            return
        }

        cleanupSession(notifyStop = false)

        activeMode = mode
        activeSession = true
        userStopped = false
        committedText = ""
        currentSegmentPartial = ""
        hasDetectedAnySpeech = false
        consecutiveQuickErrors = 0
        lastActivityAtMs = SystemClock.elapsedRealtime()

        onListeningChanged(true)
        onSilenceProgress(0f)
        startListeningCycle()
        mainHandler.postDelayed(watchdogRunnable, 200L)
    }

    private fun startListeningCycle() {
        if (!activeSession || userStopped) return

        destroyRecognizerOnly()
        val instance = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        if (instance == null) {
            val preserved = VoiceSpeechHelper.combineTranscriptSegments(committedText, currentSegmentPartial)
            cleanupSession(notifyStop = true)
            if (preserved.isNotEmpty()) {
                onFinalText(preserved)
            } else {
                onError("ডিভাইস সিস্টেম ডায়ালগে ভয়েস নেওয়া হচ্ছে…", true)
            }
            return
        }

        recognizer = instance
        instance.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (activeSession && !userStopped) {
                    onListeningChanged(true)
                }
            }

            override fun onBeginningOfSpeech() {
                if (!activeSession || userStopped) return
                hasDetectedAnySpeech = true
                lastActivityAtMs = SystemClock.elapsedRealtime()
                onSilenceProgress(0f)
            }

            override fun onRmsChanged(rmsdB: Float) {
                if (!activeSession || userStopped) return
                onRmsChangedDb(rmsdB)
                val voiceThreshold = if (hasDetectedAnySpeech) 3.5f else 4.5f
                if (rmsdB >= voiceThreshold) {
                    lastActivityAtMs = SystemClock.elapsedRealtime()
                    onSilenceProgress(0f)
                }
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                // Do not stop session here — Android fires onEndOfSpeech early on brief pauses.
                onRmsChangedDb(0f)
            }

            override fun onError(error: Int) {
                if (!activeSession || userStopped) return
                onRmsChangedDb(0f)

                if (currentSegmentPartial.isNotBlank()) {
                    committedText = VoiceSpeechHelper.appendCommittedSegment(committedText, currentSegmentPartial)
                    currentSegmentPartial = ""
                    onPartialText(committedText)
                }

                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        val silentMs = SystemClock.elapsedRealtime() - lastActivityAtMs
                        if (!VoiceSpeechHelper.shouldAutoStopForSilence(hasDetectedAnySpeech, silentMs)) {
                            scheduleRestart(100L)
                        } else {
                            finishSession(reportTimeoutIfEmpty = true)
                        }
                    }
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                    SpeechRecognizer.ERROR_CLIENT -> {
                        consecutiveQuickErrors++
                        if (consecutiveQuickErrors <= 3) {
                            scheduleRestart(240L)
                        } else {
                            val preserved = committedText.trim()
                            cleanupSession(notifyStop = true)
                            if (preserved.isNotEmpty()) {
                                onFinalText(preserved)
                            } else {
                                onError(VoiceSpeechHelper.mapSpeechErrorMessage(error), true)
                            }
                        }
                    }
                    else -> {
                        val preserved = committedText.trim()
                        cleanupSession(notifyStop = true)
                        if (preserved.isNotEmpty()) {
                            onFinalText(preserved)
                        }
                        onError(VoiceSpeechHelper.mapSpeechErrorMessage(error), false)
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                if (!activeSession || userStopped) return
                onRmsChangedDb(0f)

                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val conf = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                val best = VoiceSpeechHelper.selectBestTranscript(matches, conf)
                if (best.isNotEmpty()) {
                    committedText = VoiceSpeechHelper.appendCommittedSegment(committedText, best)
                    currentSegmentPartial = ""
                    hasDetectedAnySpeech = true
                    lastActivityAtMs = SystemClock.elapsedRealtime()
                    consecutiveQuickErrors = 0
                    onSilenceProgress(0f)
                    onPartialText(committedText)
                }

                val silentMs = SystemClock.elapsedRealtime() - lastActivityAtMs
                if (!VoiceSpeechHelper.shouldAutoStopForSilence(hasDetectedAnySpeech, silentMs)) {
                    scheduleRestart(80L)
                } else {
                    finishSession(reportTimeoutIfEmpty = false)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (!activeSession || userStopped) return
                val partialMatches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val bestPartial = partialMatches
                    ?.asSequence()
                    ?.map { VoiceSpeechHelper.normalizeTranscript(it) }
                    ?.firstOrNull { it.isNotEmpty() }
                    .orEmpty()
                if (bestPartial.isNotEmpty() && bestPartial != currentSegmentPartial) {
                    currentSegmentPartial = bestPartial
                    hasDetectedAnySpeech = true
                    lastActivityAtMs = SystemClock.elapsedRealtime()
                    consecutiveQuickErrors = 0
                    onSilenceProgress(0f)
                    onPartialText(VoiceSpeechHelper.combineTranscriptSegments(committedText, currentSegmentPartial))
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        runCatching {
            instance.startListening(VoiceSpeechHelper.buildRecognizerIntent(activeMode))
        }.onFailure {
            val preserved = VoiceSpeechHelper.combineTranscriptSegments(committedText, currentSegmentPartial)
            cleanupSession(notifyStop = true)
            if (preserved.isNotEmpty()) {
                onFinalText(preserved)
            } else {
                onError("ডিভাইস সিস্টেম ডায়ালগে ভয়েস নেওয়া হচ্ছে…", true)
            }
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs)
    }

    private fun finishSession(reportTimeoutIfEmpty: Boolean) {
        val combined = VoiceSpeechHelper.combineTranscriptSegments(committedText, currentSegmentPartial)
        runCatching { recognizer?.stopListening() }
        cleanupSession(notifyStop = true)
        if (combined.isNotEmpty()) {
            onFinalText(combined)
        } else if (reportTimeoutIfEmpty) {
            onError(VoiceSpeechHelper.mapSpeechErrorMessage(SpeechRecognizer.ERROR_SPEECH_TIMEOUT), false)
        }
    }

    fun stop() {
        if (!activeSession && recognizer == null) return
        userStopped = true
        val combined = VoiceSpeechHelper.combineTranscriptSegments(committedText, currentSegmentPartial)
        runCatching { recognizer?.stopListening() }
        cleanupSession(notifyStop = true)
        if (combined.isNotEmpty()) {
            onFinalText(combined)
        }
    }

    fun cancel() {
        userStopped = true
        cleanupSession(notifyStop = true)
    }

    private fun cleanupSession(notifyStop: Boolean) {
        activeSession = false
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.removeCallbacks(watchdogRunnable)
        runCatching { recognizer?.cancel() }
        destroyRecognizerOnly()
        if (notifyStop) {
            onListeningChanged(false)
            onRmsChangedDb(0f)
            onSilenceProgress(0f)
        }
    }

    private fun destroyRecognizerOnly() {
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    fun destroy() {
        userStopped = true
        cleanupSession(notifyStop = true)
    }
}
