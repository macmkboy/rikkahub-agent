package me.rerere.rikkahub.subagent

/**
 * Deterministic filters and prompt anchors that keep sub-agent workers isolated from
 * orchestrator-level directives (in AGENTS.md/rules, assistant memory, and recency prompts).
 */
object SubAgentPromptFilter {

    private val headingPattern = Regex("^(#{1,6})\\s+(.+)$")

    private val orchestratorHeadingMarkers = listOf(
        "universal orchestrator",
        "orchestrator",
        "triage",
        "fan-out",
        "sub-agent roster",
        "sub-agent dispatch",
        "rule 0",
        "rule 2",
        "delegation",
    )

    private val orchestratorLineMarkers = listOf(
        "functions as the universal orchestrator",
        "subagent_dispatch",
        "dispatch canonical roles",
    )

    private val blockedMemorySubstrings = listOf(
        "orchestrat",
        "subagent",
        "sub-agent",
        "dispatch",
        "delegat",
        "triage",
    )

    fun extractSubAgentRoleFromTitle(title: String): String? {
        if (!title.startsWith("[Sub-agent: ")) return null
        return title.substringAfter("[Sub-agent: ", "")
            .substringBefore("]")
            .trim()
            .takeIf { it.isNotEmpty() }
    }

    fun isOrchestratorMemoryPath(path: String): Boolean {
        val normalized = path.trim().lowercase()
        if (normalized.isEmpty()) return false
        if (
            normalized == "/profile" ||
            normalized.startsWith("/profile.") ||
            normalized.startsWith("/profile/") ||
            normalized == "/preferences" ||
            normalized.startsWith("/preferences.") ||
            normalized.startsWith("/preferences/")
        ) {
            return true
        }
        return blockedMemorySubstrings.any { it in normalized }
    }

    /**
     * Strips orchestrator, triage, fan-out, and delegation sections/lines from workspace rules
     * (e.g. AGENTS.md) when no dedicated `.rikkahub/subagent-rules.md` exists, leaving coding,
     * style, tooling, and verification rules intact.
     */
    fun stripOrchestratorRules(raw: String): String {
        if (raw.isBlank()) return ""
        val lines = raw.lineSequence().toList()
        val kept = mutableListOf<String>()
        var skipLevel: Int? = null

        for (line in lines) {
            val match = headingPattern.matchEntire(line.trimStart())
            if (match != null) {
                val level = match.groupValues[1].length
                val headingText = match.groupValues[2].lowercase()
                if (skipLevel != null && level > skipLevel) {
                    continue
                }
                val isOrchestratorHeading = orchestratorHeadingMarkers.any { it in headingText }
                if (isOrchestratorHeading) {
                    skipLevel = level
                    continue
                }
                skipLevel = null
            } else if (skipLevel != null) {
                continue
            }

            val lowerLine = line.lowercase()
            if (orchestratorLineMarkers.any { it in lowerLine }) {
                continue
            }
            kept += line
        }

        return kept.joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    fun recencyRoleAnchor(role: String?): String =
        "[Active Role Reminder: You are a SUB-AGENT worker${role?.let { " ($it)" }.orEmpty()} " +
            "executing ONE delegated task. You are NOT the orchestrator. " +
            "Do not dispatch sub-agents or modify assistant memory.]"
}
