package com.ayan.agent

import com.ayan.agent.data.provider.BaPowSolver
import com.google.gson.Gson
import com.google.gson.JsonObject
import java.nio.charset.StandardCharsets
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BaPowSolverTest {

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    @Test
    fun sha3_23RoundsIsDeterministicAndDistinctFromStandardLength() {
        val digest1 = BaPowSolver.sha3_256_23Rounds("salt_1700000000_42".toByteArray(StandardCharsets.UTF_8))
        val digest2 = BaPowSolver.sha3_256_23Rounds("salt_1700000000_42".toByteArray(StandardCharsets.UTF_8))
        val digestDiff = BaPowSolver.sha3_256_23Rounds("salt_1700000000_43".toByteArray(StandardCharsets.UTF_8))

        assertEquals(32, digest1.size)
        assertEquals(digest1.toHex(), digest2.toHex())
        assertTrue(digest1.toHex() != digestDiff.toHex())
    }

    @Test
    fun solvePowFindsExactAnswerFastPathAndFallbackPath() {
        val salt = "somesalt"
        val expireAt = "1740000000000"
        val expectedN = 37L
        val targetHex = BaPowSolver.sha3_256_23Rounds("${salt}_${expireAt}_$expectedN".toByteArray(StandardCharsets.UTF_8)).toHex()

        val found = BaPowSolver.solvePow(
            challengeHex = targetHex,
            salt = salt,
            expireAtRaw = expireAt,
            difficulty = 200
        )
        assertEquals(expectedN, found)

        // Multi-block (> 136 bytes prefix) fallback path
        val longSalt = "a".repeat(140)
        val expectedLongN = 12L
        val longTargetHex = BaPowSolver.sha3_256_23Rounds("${longSalt}_${expireAt}_$expectedLongN".toByteArray(StandardCharsets.UTF_8)).toHex()
        val foundLong = BaPowSolver.solvePow(
            challengeHex = longTargetHex,
            salt = longSalt,
            expireAtRaw = expireAt,
            difficulty = 50
        )
        assertEquals(expectedLongN, foundLong)
    }

    @Test
    fun buildPowResponseOutputsValidBase64Json() {
        val challenge = JsonObject().apply {
            addProperty("algorithm", "DeepSeekHashV1")
            addProperty("challenge", "abcd1234")
            addProperty("salt", "xyz")
            addProperty("signature", "sig-999")
            addProperty("target_path", "/api/v0/chat/completion")
        }
        val b64 = BaPowSolver.buildPowResponse(challenge, 12345L)
        val decodedJson = String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_8)
        val parsed = Gson().fromJson(decodedJson, JsonObject::class.java)

        assertEquals("DeepSeekHashV1", parsed.get("algorithm").asString)
        assertEquals("abcd1234", parsed.get("challenge").asString)
        assertEquals("xyz", parsed.get("salt").asString)
        assertEquals(12345L, parsed.get("answer").asLong)
        assertEquals("sig-999", parsed.get("signature").asString)
        assertEquals("/api/v0/chat/completion", parsed.get("target_path").asString)
    }
}
