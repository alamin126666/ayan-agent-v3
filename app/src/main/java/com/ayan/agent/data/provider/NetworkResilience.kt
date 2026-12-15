package com.ayan.agent.data.provider

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import java.io.EOFException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Network resilience utilities for long-running background agent tasks.
 * Prevents transient socket aborts, DNS hiccups, or brief Wi-Fi/4G handoffs
 * while the phone screen is turned off or locked from terminating active runs.
 */
object NetworkResilience {

    fun isTransientNetworkException(e: Throwable): Boolean {
        if (e is CancellationException) return false
        var cur: Throwable? = e
        var depth = 0
        while (cur != null && depth < 6) {
            when (cur) {
                is ApiLimitException -> {
                    return cur.code in setOf(408, 425, 500, 502, 503, 504, 520, 521, 522, 523, 524)
                }
                is SocketTimeoutException,
                is InterruptedIOException,
                is SocketException,
                is UnknownHostException,
                is ConnectException,
                is NoRouteToHostException,
                is SSLException,
                is EOFException -> return true
                is IOException -> {
                    val msg = cur.message.orEmpty().lowercase()
                    if ("canceled" !in msg && "cancelled" !in msg) return true
                }
            }
            cur = cur.cause
            depth++
        }
        return false
    }

    fun hasInternetConnection(context: Context): Boolean {
        val cm = runCatching {
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        }.getOrNull() ?: return true

        return runCatching {
            val active = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(active) ?: return@runCatching false
            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ||
                !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
            hasInternet && validated
        }.getOrDefault(true)
    }

    /**
     * If internet connectivity is temporarily lost (e.g. Wi-Fi sleep or cellular handoff on lock),
     * suspends cleanly until a network returns or [maxWaitMs] elapses.
     * Respects coroutine cancellation so user Stop remains instantaneous.
     */
    suspend fun awaitNetworkReady(
        context: Context,
        maxWaitMs: Long = 35_000L,
        onWaiting: ((String) -> Unit)? = null
    ): Boolean {
        if (hasInternetConnection(context)) return true
        onWaiting?.invoke("নেটওয়ার্ক সংযোগ পুনঃস্থাপনের জন্য অপেক্ষা করছে…")

        val cm = runCatching {
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        }.getOrNull()

        if (cm == null) {
            delay(2000L)
            return true
        }

        val readySignal = CompletableDeferred<Boolean>()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val caps = cm.getNetworkCapabilities(network)
                if (caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true) {
                    readySignal.complete(true)
                }
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                if (networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                    readySignal.complete(true)
                }
            }
        }

        val registered = runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, callback)
            true
        }.getOrDefault(false)

        return try {
            if (!registered) {
                val started = System.currentTimeMillis()
                while (System.currentTimeMillis() - started < maxWaitMs) {
                    currentCoroutineContext().ensureActive()
                    if (hasInternetConnection(context)) return true
                    delay(1200L)
                }
                hasInternetConnection(context)
            } else {
                // Re-check right after registration in case network came back during setup.
                if (hasInternetConnection(context)) {
                    true
                } else {
                    withTimeoutOrNull(maxWaitMs) {
                        readySignal.await()
                    } ?: hasInternetConnection(context)
                }
            }
        } finally {
            if (registered) {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
    }
}
