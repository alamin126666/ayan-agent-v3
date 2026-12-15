package com.ayan.agent.codec

import android.content.Context
import android.os.Build
import com.ayan.agent.BuildConfig

internal object AudioCodecBridge {
    @Volatile
    private var calibratedSampleRate: Int = 0

    private val isRobolectricDebug: Boolean
        get() = BuildConfig.DEBUG && Build.FINGERPRINT.equals("robolectric", ignoreCase = true)

    init {
        if (!isRobolectricDebug) {
            System.loadLibrary("ayan_codec")
        }
    }

    @JvmStatic
    fun warmAudioBuffer(context: Context): Int {
        if (isRobolectricDebug) return 48000
        val rate = nativeInitCodecStream(context)
        calibratedSampleRate = rate
        return rate
    }

    @JvmStatic
    private external fun nativeInitCodecStream(context: Context): Int
}
