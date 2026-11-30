package me.rerere.rikkahub.data.datastore

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import me.rerere.ai.core.ReasoningLevel
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.utils.JsonInstant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferencesStoreTest {
    @Test
    fun `compression target defaults to one percent of the active context`() {
        val settings = Settings()

        assertEquals(3_720, settings.getContextCompactionTargetTokens(372_000))
    }

    @Test
    fun `compression target uses a safe fallback without model metadata`() {
        val settings = Settings(contextCompactionTargetTokensK = null)

        assertEquals(2_000, settings.getContextCompactionTargetTokens(null))
        assertEquals(2_000, settings.getContextCompactionTargetTokens(0))
    }

    @Test
    fun `token threshold supplies context metadata for the one percent default`() {
        val settings = Settings(
            contextCompactionTargetTokensK = null,
            autoCompactionThresholdMode = AutoCompactionThresholdMode.TOKENS,
            autoCompactionThresholdTokensK = 372,
        )

        assertEquals(372_000, settings.getCompactionContextLength(null))
        assertEquals(3_720, settings.getContextCompactionTargetTokens(
            settings.getCompactionContextLength(null),
        ))
    }

    @Test
    fun `explicit compression target overrides the fixed default`() {
        val settings = Settings(contextCompactionTargetTokensK = 30)

        assertEquals(30_000, settings.getContextCompactionTargetTokens(372_000))
    }

    @Test
    fun `compression target enforces 2000 token floor on smaller contexts`() {
        val settings = Settings()

        assertEquals(2_000, settings.getContextCompactionTargetTokens(64_000))
        assertEquals(2_000, settings.getContextCompactionTargetTokens(32_000))
    }

    /**
     * #36: `subAgents` is a new field on [Settings]. An install that predates it wrote
     * JSON with no "subAgents" key at all - reproduced here by stripping the key from a fresh
     * encode - and it MUST still decode, defaulting to an empty list, the same way the
     * `mcpServers` / `assistants` list fields already do.
     */
    @Test
    fun `settings decodes when the subAgents key is absent, as in a pre-existing install`() {
        val fullJson = JsonInstant.encodeToString(Settings())
        val withoutSubAgents = JsonObject(
            JsonInstant.parseToJsonElement(fullJson).jsonObject.filterKeys { it != "subAgents" }
        )

        val decoded = JsonInstant.decodeFromString<Settings>(withoutSubAgents.toString())

        assertTrue(decoded.subAgents.isEmpty())
    }

    /**
     * Upstream RikkaHub added `MAX` (@SerialName "max") to `ReasoningLevel` on 2026-08-14. An
     * assistant JSON exported by upstream (or by this app after the level was added) carries
     * that literal string, so it MUST decode back to [ReasoningLevel.MAX] instead of failing
     * with an unknown-enum-constant error.
     */
    @Test
    fun `assistant decodes a reasoningLevel of max, as exported by upstream RikkaHub`() {
        val fullJson = JsonInstant.encodeToString(Assistant())
        val withMaxReasoning = JsonObject(
            JsonInstant.parseToJsonElement(fullJson).jsonObject.toMutableMap().apply {
                put("reasoningLevel", JsonPrimitive("max"))
            }
        )

        val decoded = JsonInstant.decodeFromString<Assistant>(withMaxReasoning.toString())

        assertEquals(ReasoningLevel.MAX, decoded.reasoningLevel)
    }

    @Test
    fun `settings decodes when harness fields are absent, as in a pre-existing install`() {
        val fullJson = JsonInstant.encodeToString(Settings())
        val harnessKeys = setOf(
            "fallbackModelId",
            "streamIdleTimeoutSeconds",
            "subAgentWorktreeIsolation",
            "maxToolsSoftCap",
            "enableExtractiveCompactionFallback",
            "enableLocalSlmAuxWorker",
            "enableToolOutputTruncation",
            "toolOutputMaxChars",
            "enableUpstreamContextDiscovery",
            "agent2ContextBrokerMaxTokens",
            "enableProjectCartography",
            "enableFileIntelligence",
            "enableVerificationLedger",
            "enableDynamicSkillsSelector",
            "enableUltraCodeEngine",
            "ultraCodeMaxCycles",
            "ultraCodeMaxWorkers",
            "ultraCodeMaxRetries",
        )
        val withoutHarness = JsonObject(
            JsonInstant.parseToJsonElement(fullJson).jsonObject.filterKeys { it !in harnessKeys }
        )

        val decoded = JsonInstant.decodeFromString<Settings>(withoutHarness.toString())

        assertNull(decoded.fallbackModelId)
        assertEquals(75, decoded.streamIdleTimeoutSeconds)
        assertTrue(decoded.subAgentWorktreeIsolation)
        assertEquals(128, decoded.maxToolsSoftCap)
        assertTrue(decoded.enableExtractiveCompactionFallback)
        assertTrue(decoded.enableLocalSlmAuxWorker)
        assertTrue(decoded.enableToolOutputTruncation)
        assertEquals(12_000, decoded.toolOutputMaxChars)
        assertTrue(decoded.enableUpstreamContextDiscovery)
        assertEquals(120_000, decoded.agent2ContextBrokerMaxTokens)
        assertTrue(decoded.enableProjectCartography)
        assertTrue(decoded.enableFileIntelligence)
        assertTrue(decoded.enableVerificationLedger)
        assertTrue(decoded.enableDynamicSkillsSelector)
        assertFalse(decoded.enableUltraCodeEngine)
        assertEquals(5, decoded.ultraCodeMaxCycles)
        assertEquals(4, decoded.ultraCodeMaxWorkers)
        assertEquals(2, decoded.ultraCodeMaxRetries)
    }
}
