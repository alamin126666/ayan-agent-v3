package com.ayan.agent

import com.ayan.agent.data.AgentToolSpec
import com.ayan.agent.data.provider.BaUnlimitedClient
import com.ayan.agent.data.provider.ChatMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BaUnlimitedClientTest {

    @Test
    fun sseStreamAccumulatorParsesThinkingResponseAndStripsReferences() {
        val thinkSb = StringBuilder()
        val ansSb = StringBuilder()
        val acc = BaUnlimitedClient.SseStreamAccumulator(
            onThinkingDelta = { thinkSb.append(it) },
            onAnswerDelta = { ansSb.append(it) }
        )

        val sseLines = listOf(
            "event: ready",
            """data: {"request_message_id":1,"response_message_id":42}""",
            "",
            "event: message",
            """data: {"v":{"response":{"message_id":42,"fragments":[]}}}""",
            "",
            """data: {"p":"response/fragments","o":"APPEND","v":[{"id":1,"type":"THINK","content":"Planning"}]}""",
            "",
            """data: {"v":" step"}""",
            "",
            """data: {"p":"response/fragments","o":"APPEND","v":[{"id":2,"type":"RESPONSE","content":"Hello [reference:1]"}]}""",
            "",
            """data: {"p":"response/fragments/-1/content","o":"APPEND","v":" world!"}""",
            "",
            """data: {"p":"response","o":"BATCH","v":[{"p":"status","o":"SET","v":"FINISHED"}]}""",
            "",
            "event: close"
        )

        var reachedClose = false
        for (line in sseLines) {
            if (acc.feedLine(line)) {
                reachedClose = true
                break
            }
        }
        acc.flushEvent()
        val finalized = acc.finalizeResult()

        assertTrue(reachedClose)
        assertEquals(42L, finalized.responseMessageId)
        assertEquals("Planning step", finalized.thinkingText)
        assertEquals("Hello world!", finalized.answerText)
        assertEquals("Planning step", thinkSb.toString())
        assertEquals("Hello world!", ansSb.toString())
    }

    @Test
    fun formatFullConversationPromptIncludesToolsAndHistory() {
        val tools = listOf(
            AgentToolSpec(
                name = "run_command",
                description = "Execute shell command",
                parametersJsonSchema = """{"type":"object","properties":{"command":{"type":"string"}}}"""
            )
        )
        val messages = listOf(
            ChatMessage(role = "system", content = "You are a concise coding agent."),
            ChatMessage(role = "user", content = "List project files")
        )

        val prompt = BaUnlimitedClient.formatFullConversationPrompt(messages, tools)

        assertTrue(prompt.contains("[SYSTEM INSTRUCTIONS]"))
        assertTrue(prompt.contains("[AVAILABLE WORKSPACE TOOLS & TOOL CALL PROTOCOL]"))
        assertTrue(prompt.contains("<tool_call>"))
        assertTrue(prompt.contains("run_command"))
        assertTrue(prompt.contains("List project files"))
    }

    @Test
    fun jsonNullPayloadsDoNotThrowClassCastException() {
        val acc = BaUnlimitedClient.SseStreamAccumulator()
        val lines = listOf(
            "event: ready",
            """data: {"response_message_id":null}""",
            "",
            """data: {"v":{"response":null}}""",
            "",
            """data: {"v":{"response":{"message_id":null,"fragments":null}}}""",
            "",
            """data: {"p":"response/fragments","o":"SET","v":[{"type":"RESPONSE","content":"Safe reply","queries":null,"results":null}]}""",
            "",
            """data: {"p":"response/fragments/-1/content","o":"APPEND","v":null}""",
            "",
            "event: close"
        )
        for (line in lines) {
            if (acc.feedLine(line)) break
        }
        acc.flushEvent()
        val res = acc.finalizeResult()
        assertEquals("Safe reply", res.answerText)

        val sessionErr = runCatching {
            BaUnlimitedClient.parseCreateSessionResponse("""{"code":40003,"msg":"Invalid auth","data":null}""")
        }.exceptionOrNull()
        assertTrue(sessionErr !is ClassCastException)

        val powErr = runCatching {
            BaUnlimitedClient.parsePowChallengeResponse("""{"code":0,"data":{"biz_code":1,"biz_msg":"Challenge missing","biz_data":null}}""")
        }.exceptionOrNull()
        assertTrue(powErr !is ClassCastException)
    }

    @Test
    fun extractUserTokenAndExpiredSessionCodeWork() {
        assertEquals("abc123", BaUnlimitedClient.extractUserToken("""{"value":"abc123","__version":"0"}"""))
        assertEquals("abc123", BaUnlimitedClient.extractUserToken("Bearer abc123"))
        assertEquals("abc123", BaUnlimitedClient.extractUserToken("  abc123  "))

        BaUnlimitedClient.syncCookiesFromString("ds_session_id=test_sess; smidV2=test_smid")

        val ex = runCatching {
            BaUnlimitedClient.parseCreateSessionResponse("""{"code":40003,"msg":"INVALID_TOKEN","data":null}""")
        }.exceptionOrNull()
        assertTrue(ex is com.ayan.agent.data.provider.ApiLimitException)
        val apiEx = ex as com.ayan.agent.data.provider.ApiLimitException
        assertEquals(401, apiEx.code)
        assertTrue(apiEx.body.contains("BA_UNLIMITED_EXPIRED"))
    }
}
