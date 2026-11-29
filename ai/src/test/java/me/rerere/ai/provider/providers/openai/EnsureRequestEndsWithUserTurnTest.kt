package me.rerere.ai.provider.providers.openai

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.junit.Assert.assertEquals
import org.junit.Test

class EnsureRequestEndsWithUserTurnTest {
    @Test
    fun `appends user Continue nudge when ending with plain assistant message`() {
        val messages = buildJsonArray {
            add(buildJsonObject {
                put("role", "user")
                put("content", "Hello")
            })
            add(buildJsonObject {
                put("role", "assistant")
                put("content", "Partial reply")
            })
        }

        val result = ensureRequestEndsWithUserTurn(messages)

        assertEquals(3, result.size)
        val last = result.last().jsonObject
        assertEquals("user", last["role"]?.jsonPrimitive?.content)
        assertEquals("Continue.", last["content"]?.jsonPrimitive?.content)
    }

    @Test
    fun `leaves request unchanged when ending with user message`() {
        val messages = buildJsonArray {
            add(buildJsonObject {
                put("role", "user")
                put("content", "Hello")
            })
        }

        val result = ensureRequestEndsWithUserTurn(messages)

        assertEquals(messages, result)
    }

    @Test
    fun `leaves request unchanged when ending with tool message`() {
        val messages = buildJsonArray {
            add(buildJsonObject {
                put("role", "assistant")
                put("content", "")
                putJsonArray("tool_calls") {
                    add(buildJsonObject { put("id", "call_1") })
                }
            })
            add(buildJsonObject {
                put("role", "tool")
                put("tool_call_id", "call_1")
                put("content", "ok")
            })
        }

        val result = ensureRequestEndsWithUserTurn(messages)

        assertEquals(messages, result)
    }

    @Test
    fun `leaves request unchanged when ending with assistant message containing tool_calls`() {
        val messages = buildJsonArray {
            add(buildJsonObject {
                put("role", "assistant")
                put("content", "")
                putJsonArray("tool_calls") {
                    add(buildJsonObject { put("id", "call_1") })
                }
            })
        }

        val result = ensureRequestEndsWithUserTurn(messages)

        assertEquals(messages, result)
    }

    @Test
    fun `leaves empty array unchanged`() {
        val messages = JsonArray(emptyList())

        val result = ensureRequestEndsWithUserTurn(messages)

        assertEquals(messages, result)
    }
}
