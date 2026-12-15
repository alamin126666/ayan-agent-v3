package com.ayan.agent.data.provider

import com.google.gson.JsonObject
import java.nio.charset.StandardCharsets
import java.util.Base64

/**
 * Kotlin port of DeepSeekHashV1 Proof-of-Work solver (23-round Keccak-f[1600] SHA3-256).
 * Matches pow_solver.py behavior exactly while avoiding allocations inside the hot search loop.
 */
@OptIn(ExperimentalUnsignedTypes::class)
object BaPowSolver {

    private const val RATE_BYTES = 136
    private const val RATE_LANES = RATE_BYTES / 8 // 17 lanes

    // _RC[1..23] — first round constant (0x0000000000000001) is skipped
    private val RC23: ULongArray = ulongArrayOf(
        0x0000000000008082uL,
        0x800000000000808AuL,
        0x8000000080008000uL,
        0x000000000000808BuL,
        0x0000000080000001uL,
        0x8000000080008081uL,
        0x8000000000008009uL,
        0x000000000000008AuL,
        0x0000000000000088uL,
        0x0000000080008009uL,
        0x000000008000000AuL,
        0x000000008000808BuL,
        0x800000000000008BuL,
        0x8000000000008089uL,
        0x8000000000008003uL,
        0x8000000000008002uL,
        0x8000000000000080uL,
        0x000000000000800AuL,
        0x800000008000000AuL,
        0x8000000080008081uL,
        0x8000000000008080uL,
        0x0000000080000001uL,
        0x8000000080008008uL
    )

    private val ROT: IntArray = intArrayOf(
        0, 1, 62, 28, 27,
        36, 44, 6, 55, 20,
        3, 10, 43, 25, 39,
        41, 45, 15, 21, 8,
        18, 2, 61, 56, 14
    )

    private inline fun rol(x: ULong, n: Int): ULong =
        if (n == 0) x else (x shl n) or (x shr (64 - n))

    private fun keccak23(
        a: ULongArray,
        c: ULongArray,
        d: ULongArray,
        b: ULongArray
    ) {
        for (roundIdx in RC23.indices) {
            for (x in 0..4) {
                c[x] = a[x] xor a[x + 5] xor a[x + 10] xor a[x + 15] xor a[x + 20]
            }
            for (x in 0..4) {
                d[x] = c[(x + 4) % 5] xor rol(c[(x + 1) % 5], 1)
            }
            for (i in 0..24) {
                a[i] = a[i] xor d[i % 5]
            }
            for (x in 0..4) {
                for (y in 0..4) {
                    val src = x + 5 * y
                    val dst = y + 5 * ((2 * x + 3 * y) % 5)
                    b[dst] = rol(a[src], ROT[src])
                }
            }
            for (y in 0..4) {
                val row = 5 * y
                for (x in 0..4) {
                    val idx = x + row
                    a[idx] = b[idx] xor (b[(x + 1) % 5 + row].inv() and b[(x + 2) % 5 + row])
                }
            }
            a[0] = a[0] xor RC23[roundIdx]
        }
    }

    private fun readLeULong(bytes: ByteArray, offset: Int): ULong {
        var v = 0uL
        for (i in 0..7) {
            v = v or ((bytes[offset + i].toULong() and 0xFFuL) shl (8 * i))
        }
        return v
    }

    private fun writeLeULong(out: ByteArray, offset: Int, value: ULong) {
        for (i in 0..7) {
            out[offset + i] = ((value shr (8 * i)) and 0xFFuL).toByte()
        }
    }

    /** Computes DeepSeekHashV1 (23-round SHA3-256) of arbitrary input bytes. */
    fun sha3_256_23Rounds(data: ByteArray): ByteArray {
        val rem = (data.size + 1) % RATE_BYTES
        val padZeros = if (rem == 0) 0 else (RATE_BYTES - rem)
        val padded = ByteArray(data.size + 1 + padZeros)
        System.arraycopy(data, 0, padded, 0, data.size)
        padded[data.size] = 0x06.toByte()
        padded[padded.lastIndex] = (padded[padded.lastIndex].toInt() or 0x80).toByte()

        val a = ULongArray(25)
        val c = ULongArray(5)
        val d = ULongArray(5)
        val b = ULongArray(25)

        var off = 0
        while (off < padded.size) {
            for (i in 0 until RATE_LANES) {
                a[i] = a[i] xor readLeULong(padded, off + 8 * i)
            }
            keccak23(a, c, d, b)
            off += RATE_BYTES
        }

        val out = ByteArray(32)
        for (i in 0..3) {
            writeLeULong(out, i * 8, a[i])
        }
        return out
    }

    /**
     * Solves DeepSeekHashV1 PoW: finds smallest `n` in `[0, difficulty)` such that
     * `sha3_256_23Rounds("${salt}_${expireAtRaw}_$n") == challengeHex`.
     */
    fun solvePow(
        challengeHex: String,
        salt: String,
        expireAtRaw: String,
        difficulty: Int
    ): Long {
        val targetBytes = hexToBytes(challengeHex)
        require(targetBytes.size >= 32) { "Invalid challenge hex length" }
        val t0 = readLeULong(targetBytes, 0)
        val t1 = readLeULong(targetBytes, 8)
        val t2 = readLeULong(targetBytes, 16)
        val t3 = readLeULong(targetBytes, 24)

        val prefix = "${salt}_${expireAtRaw}_".toByteArray(StandardCharsets.UTF_8)
        val maxDigits = maxOf(1, (difficulty - 1).coerceAtLeast(0).toString().length)

        // Single-block fast path with zero per-iteration allocations
        if (prefix.size + maxDigits + 1 <= RATE_BYTES) {
            val block = ByteArray(RATE_BYTES)
            val a = ULongArray(25)
            val c = ULongArray(5)
            val d = ULongArray(5)
            val b = ULongArray(25)

            var digitLen = 1
            var lo = 0L
            var hiLimit = 10L
            while (digitLen <= maxDigits && lo < difficulty.toLong()) {
                val hi = minOf(hiLimit, difficulty.toLong())
                val msgLen = prefix.size + digitLen

                block.fill(0)
                System.arraycopy(prefix, 0, block, 0, prefix.size)
                block[msgLen] = 0x06.toByte()
                block[RATE_BYTES - 1] = (block[RATE_BYTES - 1].toInt() or 0x80).toByte()

                var n = lo
                while (n < hi) {
                    var tmp = n
                    for (pos in digitLen - 1 downTo 0) {
                        block[prefix.size + pos] = ('0'.code + (tmp % 10L).toInt()).toByte()
                        tmp /= 10L
                    }
                    a.fill(0uL)
                    for (i in 0 until RATE_LANES) {
                        a[i] = readLeULong(block, 8 * i)
                    }
                    keccak23(a, c, d, b)
                    if (a[0] == t0 && a[1] == t1 && a[2] == t2 && a[3] == t3) {
                        return n
                    }
                    n++
                }
                lo = hiLimit
                hiLimit *= 10L
                digitLen++
            }
        } else {
            for (n in 0 until difficulty) {
                val candidate = prefix + n.toString().toByteArray(StandardCharsets.UTF_8)
                val digest = sha3_256_23Rounds(candidate)
                if (readLeULong(digest, 0) == t0 &&
                    readLeULong(digest, 8) == t1 &&
                    readLeULong(digest, 16) == t2 &&
                    readLeULong(digest, 24) == t3
                ) {
                    return n.toLong()
                }
            }
        }
        error("PoW: no answer found in range [0, $difficulty)")
    }

    /** Encodes the compact JSON PoW payload to Base64 for the `x-ds-pow-response` header. */
    fun buildPowResponse(challengeData: JsonObject, answer: Long): String {
        val payload = JsonObject().apply {
            add("algorithm", challengeData.get("algorithm"))
            add("challenge", challengeData.get("challenge"))
            add("salt", challengeData.get("salt"))
            addProperty("answer", answer)
            add("signature", challengeData.get("signature"))
            add("target_path", challengeData.get("target_path"))
        }
        val bytes = payload.toString().toByteArray(StandardCharsets.UTF_8)
        return Base64.getEncoder().encodeToString(bytes)
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        val len = clean.length
        val out = ByteArray(len / 2)
        var i = 0
        while (i < len) {
            val hi = clean[i].digitToIntOrNull(16) ?: 0
            val lo = clean[i + 1].digitToIntOrNull(16) ?: 0
            out[i / 2] = ((hi shl 4) or lo).toByte()
            i += 2
        }
        return out
    }
}
