package com.ayan.agent

import android.os.Build
import android.speech.RecognizerIntent
import com.ayan.agent.voice.VoiceLanguageMode
import com.ayan.agent.voice.VoiceSpeechHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VoiceSpeechHelperTest {

    @Test
    fun autoModeConfiguresMultilingualSwitchingOnApi34Plus() {
        val intent = VoiceSpeechHelper.buildRecognizerIntent(
            mode = VoiceLanguageMode.AUTO,
            defaultLocaleTag = "en-US",
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        assertEquals(
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL)
        )
        assertTrue(intent.getBooleanExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false))
        assertEquals(
            "bn-BD",
            intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE)
        )
        assertEquals(
            RecognizerIntent.LANGUAGE_SWITCH_BALANCED,
            intent.getStringExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH)
        )
        val allowed = intent.getStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES)
        assertTrue(allowed?.contains("bn-BD") == true)
        assertTrue(allowed?.contains("en-US") == true)
        assertTrue(allowed?.contains("hi-IN") == true)
    }

    @Test
    fun banglaAndEnglishModesTargetExactLocales() {
        val bnIntent = VoiceSpeechHelper.buildRecognizerIntent(VoiceLanguageMode.BANGLA)
        assertEquals("bn-BD", bnIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))

        val enIntent = VoiceSpeechHelper.buildRecognizerIntent(VoiceLanguageMode.ENGLISH)
        assertEquals("en-US", enIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
    }

    @Test
    fun selectBestTranscriptPrefersHighestConfidenceMatch() {
        val best = VoiceSpeechHelper.selectBestTranscript(
            matches = listOf("হ্যালো কোড বানাও", "হ্যালো কোড বানান", "hello code"),
            confidences = floatArrayOf(0.71f, 0.94f, 0.65f)
        )
        assertEquals("হ্যালো কোড বানান", best)

        val fallback = VoiceSpeechHelper.selectBestTranscript(
            matches = listOf("   ", "Create login screen"),
            confidences = null
        )
        assertEquals("Create login screen", fallback)
    }

    @Test
    fun mergeSpeechIntoPromptAppendsCleanlyWithoutErasingTypedText() {
        assertEquals(
            "আমার প্রজেক্টে add voice input",
            VoiceSpeechHelper.mergeSpeechIntoPrompt("আমার প্রজেক্টে ", "  add   voice input  ")
        )
        assertEquals(
            "নতুন বাটন বানাও",
            VoiceSpeechHelper.mergeSpeechIntoPrompt("", "নতুন বাটন বানাও")
        )
        assertEquals(
            "existing prompt",
            VoiceSpeechHelper.mergeSpeechIntoPrompt("existing prompt", "   ")
        )
    }

    @Test
    fun continuousSilenceAutoStopWaitsThreeAndHalfSecondsAfterSpeech() {
        assertEquals(3_500L, VoiceSpeechHelper.SILENCE_TIMEOUT_MS)

        // While user is still speaking or pausing briefly (< 3.5s), must NOT auto-stop
        assertEquals(
            false,
            VoiceSpeechHelper.shouldAutoStopForSilence(hasDetectedSpeech = true, silentDurationMs = 3_400L)
        )
        // Once silent for >= 3.5s after speaking, auto-stop triggers
        assertTrue(
            VoiceSpeechHelper.shouldAutoStopForSilence(hasDetectedSpeech = true, silentDurationMs = 3_500L)
        )

        // Before first speech arrives, uses longer initial grace window
        assertEquals(
            false,
            VoiceSpeechHelper.shouldAutoStopForSilence(hasDetectedSpeech = false, silentDurationMs = 4_000L)
        )
        assertTrue(
            VoiceSpeechHelper.shouldAutoStopForSilence(hasDetectedSpeech = false, silentDurationMs = 5_600L)
        )
    }

    @Test
    fun multilingualModesAndMultiClauseAccumulationWorkCorrectly() {
        val hiIntent = VoiceSpeechHelper.buildRecognizerIntent(VoiceLanguageMode.HINDI)
        assertEquals("hi-IN", hiIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))

        val autoIntent = VoiceSpeechHelper.buildRecognizerIntent(
            mode = VoiceLanguageMode.AUTO,
            defaultLocaleTag = "en-US",
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        val allowed = autoIntent.getStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES)
        assertTrue(allowed?.contains("hi-IN") == true)
        assertTrue(allowed?.contains("bn-BD") == true)
        assertTrue(allowed?.contains("en-US") == true)

        var committed = ""
        committed = VoiceSpeechHelper.appendCommittedSegment(committed, "আমি একটা অ্যাপ বানাতে চাই")
        committed = VoiceSpeechHelper.appendCommittedSegment(committed, "যার মধ্যে login থাকবে")
        committed = VoiceSpeechHelper.appendCommittedSegment(committed, "যার মধ্যে login থাকবে") // duplicate skipped
        val combined = VoiceSpeechHelper.combineTranscriptSegments(committed, "and dark mode")
        assertEquals("আমি একটা অ্যাপ বানাতে চাই যার মধ্যে login থাকবে and dark mode", combined)
    }
}
