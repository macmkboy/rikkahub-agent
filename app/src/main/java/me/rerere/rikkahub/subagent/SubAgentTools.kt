package me.rerere.rikkahub.subagent

import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import kotlin.uuid.Uuid

private fun errEnv(error: String, detail: String): List<UIMessagePart> {
    val obj = buildJsonObject {
        put("error", error)
        put("detail", detail)
    }
    return listOf(UIMessagePart.Text(obj.toString()))
}

internal fun encodeRun(run: SubAgentRun): kotlinx.serialization.json.JsonObject = buildJsonObject {
    put("id", run.id)
    if (run.conversationId != null) put("conversation_id", run.conversationId)
    put("status", run.status.name)
    put("label", run.label)
    if (run.agentName != null) {
        put("agent", run.agentName)
        put("role", run.agentName)
        put("subagent_name", run.agentName)
    }
    if (run.modelId != null) put("model_id", run.modelId)
    if (run.attemptedModel != null) put("attempted_model", run.attemptedModel)
    if (run.resolvedModelSlug != null) put("resolved_model", run.resolvedModelSlug)
    if (run.resolvedModelId != null) put("resolved_model_uuid", run.resolvedModelId)
    if (run.providerName != null) put("provider", run.providerName)
    if (run.providerType != null) put("provider_type", run.providerType)
    if (run.endpoint != null) put("endpoint", run.endpoint)
    if (run.fallbackReason != null) put("fallback_reason", run.fallbackReason)
    if (run.httpStatus != null) put("http_status", run.httpStatus)
    if (run.resumedAfterMs != null) put("resumed_after_ms", run.resumedAfterMs)
    put("run_in_background", run.runInBackground)
    put("timeout_seconds", run.timeoutSeconds)
    put("max_trips", run.maxTrips)
    put("started_at_ms", run.startedAtMs)
    if (run.finishedAtMs != null) put("finished_at_ms", run.finishedAtMs)
    if (run.result != null && !run.noResult) {
        put("result", run.result)
    } else if (run.noResult) {
        put("result_suppressed", true)
    }
    if (run.error != null) put("error", run.error)
    put("tokens_in", run.tokensIn)
    put("tokens_out", run.tokensOut)
    put("trip_count", run.tripCount)
    if (run.capabilities.isNotEmpty()) {
        put("capabilities", buildJsonArray {
            run.capabilities.forEach { add(it) }
        })
    }
}

internal fun extractAgentName(
    params: kotlinx.serialization.json.JsonObject,
    enabledProfiles: List<SubAgentProfile> = emptyList(),
): String? {
    val candidates = listOf(
        "agent",
        "role",
        "agent_name",
        "subagent",
        "subagent_name",
        "profile",
        "profile_name",
        "name",
        "type",
        "typeName",
    )
    for (key in candidates) {
        val candidate = params[key]?.jsonPrimitive?.contentOrNull?.trim()
        if (!candidate.isNullOrEmpty()) {
            return candidate
        }
    }
    val label = params["label"]?.jsonPrimitive?.contentOrNull?.trim()
    val task = params["task"]?.jsonPrimitive?.contentOrNull?.trim()
    val systemPrompt = params["system_prompt"]?.jsonPrimitive?.contentOrNull?.trim()
    val fullText = listOfNotNull(label, task, systemPrompt).joinToString(" ")

    if (enabledProfiles.isNotEmpty()) {
        // 1. Direct prefix check on label or task: [builder] or builder:
        for (p in enabledProfiles) {
            val name = p.name.trim()
            if (name.isEmpty()) continue
            if (label != null && (label.startsWith("[$name]", ignoreCase = true) || label.startsWith("$name:", ignoreCase = true))) {
                return name
            }
            if (task != null && (task.startsWith("[$name]", ignoreCase = true) || task.startsWith("$name:", ignoreCase = true))) {
                return name
            }
        }

        // 2. Exact word boundary match for profile name in label, task, or systemPrompt
        for (p in enabledProfiles) {
            val name = p.name.trim()
            if (name.isEmpty()) continue
            val wordRegex = Regex("""(?i)\b${Regex.escape(name)}\b""")
            if (wordRegex.containsMatchIn(fullText)) {
                return name
            }
        }

        // 3. Keyword / role intent match (e.g. builder, researcher, critic, planner, designer, merger)
        val roleKeywords = mapOf(
            "builder" to listOf("build", "adapter", "implement", "fix", "code", "refactor", "patch", "create"),
            "researcher" to listOf("research", "find", "search", "investigate", "explore", "query", "look up", "survey"),
            "critic" to listOf("review", "verify", "audit", "lint", "test", "inspect", "critique", "check"),
            "planner" to listOf("plan", "architect", "spec", "roadmap", "triage", "break down"),
            "designer" to listOf("design", "wireframe", "mockup", "ui", "ux", "component", "token"),
            "merger" to listOf("merge", "integrate", "reconcile", "combine")
        )
        for ((roleName, keywords) in roleKeywords) {
            val matchingProfile = enabledProfiles.firstOrNull { it.name.equals(roleName, ignoreCase = true) }
            if (matchingProfile != null) {
                for (kw in keywords) {
                    val kwRegex = Regex("""(?i)\b${Regex.escape(kw)}\b""")
                    if (kwRegex.containsMatchIn(fullText)) {
                        return matchingProfile.name
                    }
                }
            }
        }

        // 4. Default fallback: if there is only one enabled profile, default to it!
        if (enabledProfiles.size == 1) {
            return enabledProfiles.first().name
        }

        // 5. If "builder" profile exists among enabled profiles and no other match, default to "builder"
        val defaultBuilder = enabledProfiles.firstOrNull { it.name.equals("builder", ignoreCase = true) }
        if (defaultBuilder != null) {
            return defaultBuilder.name
        }
    }
    return null
}

/**
 * Phase 11 — sub-agent dispatch + observation tools. The tools register when the
 * assistant has the `Sub-agents` Local Tools toggle on.
 */

fun subagentDispatchTool(
    engine: SubAgentEngine,
    callerContext: me.rerere.rikkahub.data.ai.tools.ToolInvocationContext =
        me.rerere.rikkahub.data.ai.tools.ToolInvocationContext.EMPTY,
    // #36: named sub-agent profiles, passed in fresh at tool-construction time (the
    // caller reads them from current settings) so the description below - and whether `agent`
    // is offered as a parameter at all - always reflects what's configured right now.
    profiles: List<SubAgentProfile> = emptyList(),
): Tool {
    val enabledProfiles = SubAgentProfileResolver.enabledProfiles(profiles)
    val description = buildString {
        append(
            """
                Dispatch a focused sub-agent — a clean-context LLM run that returns a concise
                summary. Use when the task is independent (research, lookup, multi-step work)
                and would otherwise pollute your context with intermediate output, OR when the
                user explicitly asks for parallel work.

                Pass a clear, self-contained task — the sub-agent doesn't see your conversation,
                so restate any context it needs. Pass a short label so the user can recognise
                the running sub-agent. For long-running work, set run_in_background=true and
                poll with subagent_get; otherwise foreground (default) blocks until terminal.

                Concurrency caps: each assistant has its own (default 3, configurable 1-8) and
                there's a global cap of 30 across all assistants. Over-cap dispatches fail with
                a clear error — back off and retry, or wait for a slot.

                Approval-required: every dispatch needs explicit confirmation. Eligible for
                Always Allow if the user trusts the assistant to delegate freely.

                Do NOT include orchestrator-only directives (such as triage blocks, spawning or
                dispatching other sub-agents, or editing assistant memory) in `task` or `system_prompt`.
            """.trimIndent()
        )
        if (enabledProfiles.isNotEmpty()) {
            appendLine()
            appendLine()
            append("MANDATORY: You MUST pass the sub-agent profile name as `agent` (e.g. `agent: \"builder\"`).\n")
            append("Configured profiles:\n")
            append(enabledProfiles.joinToString("\n") { "- ${it.name}: ${it.description} (Model: ${it.modelSlug ?: "configured"})" })
        }
    }
    return Tool(
        name = "subagent_dispatch",
        description = description,
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("task", buildJsonObject { put("type", "string") })
                    put("label", buildJsonObject { put("type", "string") })
                    if (enabledProfiles.isNotEmpty()) {
                        val profileNames = enabledProfiles.joinToString(", ") { it.name }
                        val desc = "MANDATORY. Name or canonical role of a configured sub-agent profile (case-insensitive): " +
                            "$profileNames. Supplies that profile's model and system prompt. Unknown " +
                            "names fail the dispatch and the error lists valid names. model_id, if also given, " +
                            "wins over the profile's model."
                        put("agent", buildJsonObject {
                            put("type", "string")
                            put("description", desc)
                        })
                        put("role", buildJsonObject {
                            put("type", "string")
                            put("description", desc)
                        })
                    }
                    put("model_id", buildJsonObject {
                        put("type", "string")
                        put(
                            "description",
                            "Model for this sub-agent: a model uuid, a provider model id, or a " +
                                "display name (case-insensitive exact match). Ambiguous or unknown " +
                                "values fail the dispatch and the error lists the valid options. " +
                                "When 'agent' is specified, omit model_id to use the profile's configured model.",
                        )
                    })
                    put("system_prompt", buildJsonObject { put("type", "string") })
                    put("tools", buildJsonObject {
                        put("type", "array")
                        put("items", buildJsonObject { put("type", "string") })
                    })
                    put("run_in_background", buildJsonObject { put("type", "boolean") })
                    put("no_result", buildJsonObject {
                        put("type", "boolean")
                        put(
                            "description",
                            "When true the sub-agent's final output is not returned to you " +
                                "(only status, ids and counters). Use for fire-and-forget work " +
                                "whose result you do not need, to keep your context small.",
                        )
                    })
                    put("timeout_seconds", buildJsonObject { put("type", "integer") })
                    put("max_trips", buildJsonObject { put("type", "integer") })
                    put("wait_for_slot", buildJsonObject {
                        put("type", "boolean")
                        put(
                            "description",
                            "When true, wait up to 30s for a slot if concurrency cap is reached instead of immediately rejecting."
                        )
                    })
                    put("capabilities", buildJsonObject {
                        put("type", "array")
                        put("items", buildJsonObject { put("type", "string") })
                        put(
                            "description",
                            "Opt-in capability categories. Sub-agents get ONLY workspace tools, read-only " +
                                "file inspection tools, and the explicit `tools` list by default. Grant more with any of: " +
                                SubAgentCapability.entries.filter { it != SubAgentCapability.SUBAGENT }.joinToString(", ") { it.wire } + ".",
                        )
                    })
                },
                required = if (enabledProfiles.isNotEmpty()) listOf("task", "agent") else listOf("task"),
            )
        },
        needsApproval = { true },
        execute = { args ->
            // Recursion guard — refuse dispatch from any sub-agent or headless run (orchestrator-only).
            val callerConvUuid = callerContext.callerConversationId?.let { runCatching { Uuid.parse(it) }.getOrNull() }
            if (callerContext.isHeadless || SubAgentToolPolicies.isSubAgent(callerConvUuid)) {
                return@Tool errEnv(
                    "no_recursion",
                    "Sub-agents cannot dispatch other sub-agents. Only the parent orchestrator may dispatch sub-agents.",
                )
            }
            val params = args.jsonObject
            val task = params["task"]?.jsonPrimitive?.contentOrNull
                ?: return@Tool errEnv("invalid_task", "task is required")
            val request = SubAgentRequest(
                task = task,
                modelId = params["model_id"]?.jsonPrimitive?.contentOrNull,
                agentName = extractAgentName(params, enabledProfiles),
                systemPrompt = params["system_prompt"]?.jsonPrimitive?.contentOrNull,
                tools = params["tools"]?.let { runCatching { it.jsonArray }.getOrNull() }
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull },
                runInBackground = params["run_in_background"]?.jsonPrimitive?.booleanOrNull ?: false,
                noResult = params["no_result"]?.jsonPrimitive?.booleanOrNull ?: false,
                timeoutSeconds = params["timeout_seconds"]?.jsonPrimitive?.intOrNull
                    ?: SubAgentDefaults.DEFAULT_TIMEOUT_SECONDS,
                maxTrips = params["max_trips"]?.jsonPrimitive?.intOrNull
                    ?: SubAgentDefaults.DEFAULT_MAX_TRIPS,
                label = params["label"]?.jsonPrimitive?.contentOrNull,
                capabilities = params["capabilities"]?.let { runCatching { it.jsonArray }.getOrNull() }
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull },
                waitForSlot = params["wait_for_slot"]?.jsonPrimitive?.booleanOrNull ?: false,
            )
            val parentAssistantId = callerContext.callerAssistantId.orEmpty()
            val parentChatId: String? = callerContext.callerConversationId
            when (val res = engine.dispatch(parentAssistantId, parentChatId, request)) {
                is SubAgentEngine.DispatchResult.Reject ->
                    return@Tool errEnv(res.error, res.detail)
                is SubAgentEngine.DispatchResult.Ok ->
                    listOf(UIMessagePart.Text(encodeRun(res.run).toString()))
            }
        },
    )
}

fun subagentListTool(registry: SubAgentRegistry): Tool = Tool(
    name = "subagent_list",
    description = """
        List sub-agent runs visible to this assistant. Set active_only=true to omit
        terminal runs. Read-only.
    """.trimIndent().replace("\n", " "),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("active_only", buildJsonObject { put("type", "boolean") })
            },
            required = emptyList(),
        )
    },
    execute = { args ->
        val activeOnly = args.jsonObject["active_only"]?.jsonPrimitive?.booleanOrNull ?: false
        val list = registry.list(activeOnly)
        val arr = buildJsonArray {
            list.forEach { addJsonObject {
                put("id", it.id)
                put("label", it.label)
                put("status", it.status.name)
                if (it.modelId != null) put("model_id", it.modelId)
                put("started_at_ms", it.startedAtMs)
                put("trip_count", it.tripCount)
            } }
        }
        listOf(UIMessagePart.Text(buildJsonObject {
            put("runs", arr)
        }.toString()))
    },
)

fun subagentGetTool(registry: SubAgentRegistry): Tool = Tool(
    name = "subagent_get",
    description = "Fetch the full run record for a sub-agent by id. Read-only.".trimIndent(),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("id", buildJsonObject { put("type", "string") })
            },
            required = listOf("id"),
        )
    },
    execute = { args ->
        val id = args.jsonObject["id"]?.jsonPrimitive?.contentOrNull
            ?: return@Tool errEnv("invalid_id", "id is required")
        val run = registry.get(id)
            ?: return@Tool errEnv("unknown_id", "no sub-agent run with id $id")
        listOf(UIMessagePart.Text(encodeRun(run).toString()))
    },
)

fun subagentCancelTool(registry: SubAgentRegistry): Tool = Tool(
    name = "subagent_cancel",
    description = """
        Cancel a running sub-agent by id. Marks the run CANCELLED; safe to call on
        already-terminal runs (returns ok=false). Read-only from the user's perspective
        — no approval required.
    """.trimIndent().replace("\n", " "),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("id", buildJsonObject { put("type", "string") })
            },
            required = listOf("id"),
        )
    },
    execute = { args ->
        val id = args.jsonObject["id"]?.jsonPrimitive?.contentOrNull
            ?: return@Tool errEnv("invalid_id", "id is required")
        val cancelled = registry.cancelOrReap(id)
        listOf(UIMessagePart.Text(buildJsonObject {
            put("ok", cancelled)
            put("id", id)
        }.toString()))
    },
)

fun subagentReinjectTool(
    engine: SubAgentEngine,
    callerContext: me.rerere.rikkahub.data.ai.tools.ToolInvocationContext =
        me.rerere.rikkahub.data.ai.tools.ToolInvocationContext.EMPTY,
): Tool = Tool(
    name = "subagent_reinject",
    description = """
        Reinject a continuation prompt to a sub-agent that failed, timed out, was cancelled,
        or needs follow-up work. The sub-agent retains its full conversation history, past tool
        results, and workspace context, and resumes execution with your new prompt.

        Pass `id` (the sub-agent run id) and `prompt` (guidance, corrective instructions, or
        the next step). Set `run_in_background=true` for asynchronous execution.
    """.trimIndent().replace("\n", " "),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("id", buildJsonObject {
                    put("type", "string")
                    put("description", "The id of the sub-agent run to reinject/resume.")
                })
                put("prompt", buildJsonObject {
                    put("type", "string")
                    put("description", "The new prompt or continuation instruction for the sub-agent.")
                })
                put("conversation_id", buildJsonObject {
                    put("type", "string")
                    put("description", "Optional target conversation id. If omitted or running in a forked conversation, binds to the target conversation context.")
                })
                put("run_in_background", buildJsonObject {
                    put("type", "boolean")
                    put("description", "Whether to run asynchronously in the background. Defaults to previous setting.")
                })
                put("timeout_seconds", buildJsonObject {
                    put("type", "integer")
                    put("description", "Timeout in seconds for this continuation. Defaults to 1800.")
                })
                put("capabilities", buildJsonObject {
                    put("type", "array")
                    put("items", buildJsonObject { put("type", "string") })
                    put("description", "Optional extra capability suites to grant for this continuation.")
                })
            },
            required = listOf("id", "prompt"),
        )
    },
    needsApproval = { true },
    execute = { args ->
        val callerConvUuid = callerContext.callerConversationId?.let { runCatching { Uuid.parse(it) }.getOrNull() }
        if (callerContext.isHeadless || SubAgentToolPolicies.isSubAgent(callerConvUuid)) {
            return@Tool errEnv(
                "no_recursion",
                "Sub-agents cannot reinject other sub-agents. Only the parent orchestrator may manage sub-agents.",
            )
        }
        val params = args.jsonObject
        val id = params["id"]?.jsonPrimitive?.contentOrNull
            ?: return@Tool errEnv("invalid_id", "id is required")
        val prompt = params["prompt"]?.jsonPrimitive?.contentOrNull
            ?: return@Tool errEnv("invalid_prompt", "prompt is required")
        val runInBackground = params["run_in_background"]?.jsonPrimitive?.booleanOrNull
        val timeoutSeconds = params["timeout_seconds"]?.jsonPrimitive?.intOrNull
        val capabilities = params["capabilities"]?.let { runCatching { it.jsonArray }.getOrNull() }
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
        val targetConversationId = params["conversation_id"]?.jsonPrimitive?.contentOrNull
        val callerParentChatId = callerContext.callerConversationId

        when (val res = engine.reinject(
            runId = id,
            prompt = prompt,
            additionalCapabilities = capabilities,
            runInBackground = runInBackground,
            timeoutSeconds = timeoutSeconds,
            targetConversationId = targetConversationId,
            callerParentChatId = callerParentChatId,
        )) {
            is SubAgentEngine.DispatchResult.Reject ->
                errEnv(res.error, res.detail)
            is SubAgentEngine.DispatchResult.Ok ->
                listOf(UIMessagePart.Text(encodeRun(res.run).toString()))
        }
    },
)
