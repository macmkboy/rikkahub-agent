package me.rerere.rikkahub.subagent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubAgentPromptFilterTest {

    @Test
    fun `stripOrchestratorRules removes orchestrator and triage sections while keeping coding gates`() {
        val raw = """
            # RikkaHub Multi-Agent Universal Policy & Contract

            ## 1. Python Policy (`uv` by default)
            - Enforce `uv` for every Python project.

            ## 2. Universal Orchestrator Protocol & Contract
            Any active agent functions as the Universal Orchestrator across all tasks.

            ### Rule 0: Triage Before Tokens
            Size: small | medium | large — why

            ### Rule 2: Fan-Out Modes
            Dispatch canonical roles via subagent_dispatch.

            ## 4. Code-Quality Gates v4
            1. Single Responsibility: Every function does exactly one thing.
        """.trimIndent()

        val filtered = SubAgentPromptFilter.stripOrchestratorRules(raw)

        assertTrue(filtered.contains("Python Policy"))
        assertTrue(filtered.contains("Enforce `uv` for every Python project."))
        assertTrue(filtered.contains("Code-Quality Gates v4"))
        assertTrue(filtered.contains("Single Responsibility"))

        assertFalse(filtered.contains("Universal Orchestrator"))
        assertFalse(filtered.contains("Triage Before Tokens"))
        assertFalse(filtered.contains("Fan-Out Modes"))
        assertFalse(filtered.contains("subagent_dispatch"))
    }

    @Test
    fun `isOrchestratorMemoryPath blocks personal and orchestration paths but keeps project paths`() {
        assertTrue(SubAgentPromptFilter.isOrchestratorMemoryPath("/profile.md"))
        assertTrue(SubAgentPromptFilter.isOrchestratorMemoryPath("/preferences.md"))
        assertTrue(SubAgentPromptFilter.isOrchestratorMemoryPath("/topics/orchestration-protocol-git-hygiene.md"))
        assertTrue(SubAgentPromptFilter.isOrchestratorMemoryPath("/topics/subagent-dispatch.md"))

        assertFalse(SubAgentPromptFilter.isOrchestratorMemoryPath("/topics/project-architecture.md"))
        assertFalse(SubAgentPromptFilter.isOrchestratorMemoryPath("/topics/api-endpoints.md"))
    }

    @Test
    fun `extractSubAgentRoleFromTitle extracts role cleanly`() {
        assertEquals(
            "planner",
            SubAgentPromptFilter.extractSubAgentRoleFromTitle("[Sub-agent: planner] Plan policy page"),
        )
        assertNull(SubAgentPromptFilter.extractSubAgentRoleFromTitle("[Sub-agent] Unnamed task"))
        assertNull(SubAgentPromptFilter.extractSubAgentRoleFromTitle("Normal conversation title"))
    }
}
