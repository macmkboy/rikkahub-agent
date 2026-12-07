package me.rerere.ai.provider.providers.openai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.ai.core.TokenUsage
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.ui.StreamChunk
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.provider.TextGenerationResult
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.ai.util.HttpException
import me.rerere.ai.util.KeyRoulette
import me.rerere.ai.util.mergeCustomBody
import me.rerere.ai.util.mergeCustomHeaders
import me.rerere.ai.util.parseErrorDetail
import me.rerere.ai.util.toHeaders
import me.rerere.common.http.await
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class DecisionsAPI(
    private val client: OkHttpClient,
    private val keyRoulette: KeyRoulette,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun generateText(
        providerSetting: ProviderSetting.OpenAI,
        messages: List<UIMessage>,
        params: TextGenerationParams,
    ): TextGenerationResult = withContext(Dispatchers.IO) {
        val endpoints = resolveCandidateEndpoints(providerSetting, params.model.modelId)
        val inputText = extractInputText(messages)
        val key = keyRoulette.next(providerSetting.apiKey, providerSetting.id.toString())

        val primaryBody = buildSystemOneRequestBody(inputText, params)
        val legacyBody = buildLegacyInputRequestBody(inputText, params)

        var lastFailure: Throwable? = null
        for ((index, endpoint) in endpoints.withIndex()) {
            val (responseCode, bodyStr) = executeDecisionPost(
                endpoint = endpoint,
                body = primaryBody,
                providerSetting = providerSetting,
                params = params,
                apiKey = key,
            )

            // Some legacy proxies expect `{ "input": "...", "questions": [...] }` instead of `{ "state": ..., "questions": {...} }`.
            if ((responseCode == 400 || responseCode == 422) && looksLikeLegacyDecisionSchemaError(bodyStr)) {
                val (retryCode, retryBody) = executeDecisionPost(
                    endpoint = endpoint,
                    body = legacyBody,
                    providerSetting = providerSetting,
                    params = params,
                    apiKey = key,
                )
                if (retryCode in 200..299) {
                    return@withContext parseDecisionSuccess(retryBody, retryCode, params.model.modelId)
                }
                throw toDecisionHttpError(retryCode, retryBody)
            }

            if (responseCode in 200..299) {
                return@withContext parseDecisionSuccess(bodyStr, responseCode, params.model.modelId)
            }

            lastFailure = toDecisionHttpError(responseCode, bodyStr)
            val hasNextEndpoint = index < endpoints.lastIndex
            if ((responseCode == 404 || responseCode == 405) && hasNextEndpoint) {
                continue
            }
            throw lastFailure
        }
        throw (lastFailure ?: HttpException("No decisions endpoint candidates available"))
    }

    private suspend fun executeDecisionPost(
        endpoint: String,
        body: JsonObject,
        providerSetting: ProviderSetting.OpenAI,
        params: TextGenerationParams,
        apiKey: String,
    ): Pair<Int, String> {
        val requestBuilder = Request.Builder()
            .url(endpoint)
            .headers(providerSetting.mergeCustomHeaders(params.customHeaders))
            .addHeader("Content-Type", "application/json")

        if (apiKey.isNotBlank() && providerSetting.customHeaders.none { it.name.equals("Authorization", ignoreCase = true) }) {
            requestBuilder.addHeader("Authorization", "Bearer $apiKey")
        }

        requestBuilder.post(body.toString().toRequestBody("application/json".toMediaType()))
        val response = client.newCall(requestBuilder.build()).await()
        return response.code to response.body.string()
    }

    private fun toDecisionHttpError(statusCode: Int, bodyStr: String): HttpException {
        val bodyElement = runCatching { json.parseToJsonElement(bodyStr) }.getOrNull()
        return if (bodyElement != null) {
            bodyElement.parseErrorDetail(statusCode = statusCode, rawBody = bodyStr)
        } else {
            HttpException("HTTP $statusCode: $bodyStr", statusCode = statusCode)
        }
    }

    private fun parseDecisionSuccess(
        bodyStr: String,
        statusCode: Int,
        modelId: String,
    ): TextGenerationResult {
        val bodyElement = json.parseToJsonElement(bodyStr)
        if (bodyElement !is JsonObject) {
            throw HttpException("Expected JSON object from decisions endpoint: $bodyStr")
        }

        // If the endpoint returned an error payload even with HTTP 200
        if (bodyElement["error"] != null) {
            throw bodyElement.parseErrorDetail(statusCode = statusCode, rawBody = bodyStr)
        }

        val answersElement = bodyElement["answers"]
        val formattedMarkdown = if (answersElement != null) {
            formatDecisionAnswers(answersElement)
        } else {
            bodyStr
        }

        val usage = parseUsage(bodyElement["usage"])
        val id = bodyElement["id"]?.jsonPrimitive?.contentOrNull ?: "decision_${System.currentTimeMillis()}"

        return TextGenerationResult(
            id = id,
            model = modelId,
            message = UIMessage.assistant(formattedMarkdown),
            usage = usage,
        )
    }

    internal fun buildSystemOneRequestBody(
        inputText: String,
        params: TextGenerationParams,
    ): JsonObject {
        val hasQuestions = params.customBody.any { it.key == "questions" }
        val hasState = params.customBody.any { it.key == "state" }
        return buildJsonObject {
            put("model", params.model.modelId)
            if (!hasState) {
                put("state", inputText)
            }
            if (!hasQuestions) {
                put("questions", buildJsonObject {
                    put("assessment", buildJsonObject {
                        put("type", "noul")
                        put("instructions", inputText.take(500).ifBlank { "Evaluate input" })
                        put("criteria", buildJsonObject {
                            put("true", "The statement, condition, or request is satisfied or affirmative.")
                            put("false", "The statement, condition, or request is not satisfied or negative.")
                        })
                    })
                })
            }
        }.mergeCustomBody(params.customBody)
    }

    private fun buildLegacyInputRequestBody(
        inputText: String,
        params: TextGenerationParams,
    ): JsonObject {
        val hasQuestions = params.customBody.any { it.key == "questions" }
        return buildJsonObject {
            put("model", params.model.modelId)
            put("input", inputText)
            if (!hasQuestions) {
                put("questions", buildJsonArray {
                    add(buildJsonObject {
                        put("type", "predicate")
                        put("name", "assessment")
                        put("instructions", inputText.take(500).ifBlank { "Evaluate input" })
                    })
                })
            }
        }.mergeCustomBody(params.customBody)
    }

    private fun looksLikeLegacyDecisionSchemaError(bodyStr: String): Boolean {
        val lower = bodyStr.lowercase()
        val mentionsMissingState = lower.contains("state") && lower.contains("required")
        if (mentionsMissingState) return false
        return (lower.contains("\"input\"") && lower.contains("required")) ||
            (lower.contains("expected array") && lower.contains("questions"))
    }

    fun streamText(
        providerSetting: ProviderSetting.OpenAI,
        messages: List<UIMessage>,
        params: TextGenerationParams,
    ): Flow<StreamChunk> = flow {
        // Decision models return complete structured decisions rather than SSE token streams.
        val result = generateText(providerSetting, messages, params)
        val text = result.message.parts.filterIsInstance<UIMessagePart.Text>().joinToString("") { it.text }
        val textId = "decision_text_${System.currentTimeMillis()}"
        emit(StreamChunk.TextStart(textId))
        emit(StreamChunk.TextDelta(textId, text))
        emit(StreamChunk.TextEnd(textId))
        result.usage?.let { u ->
            emit(StreamChunk.Usage(u))
        }
        emit(StreamChunk.Finish(finishReason = "stop", responseId = result.id, model = result.model))
    }.flowOn(Dispatchers.IO)

    internal fun resolveCandidateEndpoints(
        providerSetting: ProviderSetting.OpenAI,
        modelId: String = "",
    ): List<String> {
        val base = providerSetting.baseUrl.trimEnd('/')
        val host = runCatching { providerSetting.baseUrl.toHttpUrl().host }.getOrNull()
        val endpoints = linkedSetOf<String>()

        fun joinPath(rawPath: String): String {
            val path = rawPath.trimStart('/')
            val finalPath = if (base.endsWith("/v1") && path.startsWith("v1/")) {
                path.removePrefix("v1/")
            } else {
                path
            }
            return "$base/$finalPath"
        }

        if (host == "openrouter.ai") {
            endpoints += "https://openrouter.ai/api/alpha/decisions"
            endpoints += joinPath("/decisions")
            endpoints += joinPath("/systemone")
            return endpoints.toList()
        }

        val configuredChat = providerSetting.chatCompletionsPath.trim()
        if (configuredChat.contains("systemone", ignoreCase = true) ||
            configuredChat.contains("decision", ignoreCase = true)
        ) {
            endpoints += joinPath(configuredChat)
        }

        val customDecisionsPath = providerSetting.decisionsPath.trim().ifBlank { "/decisions" }
        val lowerId = modelId.lowercase()
        val prefersSystemOne = lowerId.contains("d3") ||
            lowerId.contains("clef") ||
            lowerId.contains("systemone") ||
            lowerId.contains("decider") ||
            host == "integrate.api.nvidia.com"

        if (prefersSystemOne) {
            endpoints += joinPath("/systemone")
            endpoints += joinPath(customDecisionsPath)
        } else {
            endpoints += joinPath(customDecisionsPath)
            endpoints += joinPath("/systemone")
        }
        return endpoints.toList()
    }

    private fun extractInputText(messages: List<UIMessage>): String {
        val texts = messages.mapNotNull { msg ->
            val content = msg.parts.filterIsInstance<UIMessagePart.Text>()
                .joinToString("\n") { it.text }
                .trim()
            if (content.isNotBlank()) {
                if (messages.size > 1) "${msg.role.name}: $content" else content
            } else null
        }
        return texts.joinToString("\n\n").ifBlank { "Evaluate input" }
    }

    private fun parseUsage(usageElement: JsonElement?): TokenUsage? {
        val obj = usageElement as? JsonObject ?: return null
        val promptTokens = obj["input_tokens"]?.jsonPrimitive?.intOrNull
            ?: obj["prompt_tokens"]?.jsonPrimitive?.intOrNull
            ?: 0
        val completionTokens = obj["output_tokens"]?.jsonPrimitive?.intOrNull
            ?: obj["completion_tokens"]?.jsonPrimitive?.intOrNull
            ?: 0
        val totalTokens = obj["total_tokens"]?.jsonPrimitive?.intOrNull
            ?: (promptTokens + completionTokens)
        val cost = obj["cost"]?.jsonPrimitive?.doubleOrNull
        return TokenUsage(
            promptTokens = promptTokens,
            completionTokens = completionTokens,
            totalTokens = totalTokens,
            cost = cost,
        )
    }

    internal fun formatDecisionAnswers(answersElement: JsonElement): String =
        me.rerere.ai.provider.providers.openai.formatDecisionAnswers(answersElement)
}

internal fun formatDecisionAnswers(answersElement: JsonElement): String {
    val sb = StringBuilder()
    sb.append("### Decision Output\n\n")
    when (answersElement) {
        is JsonObject -> {
            answersElement.forEach { (name, item) ->
                formatAnswerItem(sb, name, item)
            }
        }
        is JsonArray -> {
            answersElement.forEach { item ->
                val obj = item as? JsonObject
                val name = obj?.get("name")?.jsonPrimitive?.contentOrNull ?: "Decision"
                formatAnswerItem(sb, name, item)
            }
        }
        else -> sb.append(answersElement.toString()).append("\n")
    }
    return sb.toString().trim()
}

private fun formatAnswerItem(sb: StringBuilder, name: String, item: JsonElement) {
    val obj = item as? JsonObject
    if (obj == null) {
        sb.append("- **").append(name.replace('_', ' ').capitalizeWords()).append("**: ")
            .append(item.toString()).append("\n")
        return
    }

    val type = obj["type"]?.jsonPrimitive?.contentOrNull
    val readableName = name.replace('_', ' ').capitalizeWords()

    when (type) {
        "noul", "predicate" -> {
            val score = obj["noul"]?.jsonPrimitive?.doubleOrNull
                ?: obj["probability"]?.jsonPrimitive?.doubleOrNull
            if (score != null) {
                val percent = (score * 100.0)
                sb.append("- **").append(readableName).append("**: ")
                    .append(String.format(java.util.Locale.US, "%.2f (%.1f%%)", score, percent))
                    .append("\n")
            } else {
                sb.append("- **").append(readableName).append("**: ").append(obj).append("\n")
            }
        }
        "choice" -> {
            val choice = obj["choice"]?.jsonPrimitive?.contentOrNull ?: "unknown"
            val confidence = obj["confidence"]?.jsonPrimitive?.doubleOrNull
            sb.append("- **").append(readableName).append("**: `").append(choice).append("`")
            if (confidence != null) {
                sb.append(" (Confidence: ").append((confidence * 100).toInt()).append("%)")
            }
            sb.append("\n")
            val probs = obj["probabilities"] as? JsonObject
            if (probs != null && probs.isNotEmpty()) {
                val probStr = probs.entries.joinToString(", ") { (k, v) ->
                    val p = v.jsonPrimitive.doubleOrNull?.let { (it * 100).toInt() } ?: 0
                    "$k: $p%"
                }
                sb.append("  - Distribution: ").append(probStr).append("\n")
            }
        }
        "score" -> {
            val score = obj["score"]?.jsonPrimitive?.contentOrNull ?: "0"
            val legend = obj["legend"] as? JsonObject
            val legendLabel = legend?.get(score)?.jsonPrimitive?.contentOrNull
            val confidence = obj["confidence"]?.jsonPrimitive?.doubleOrNull
            sb.append("- **").append(readableName).append("**: `").append(score).append("`")
            if (legendLabel != null) {
                sb.append(" - ").append(legendLabel)
            }
            if (confidence != null) {
                sb.append(" (Confidence: ").append((confidence * 100).toInt()).append("%)")
            }
            sb.append("\n")
        }
        "locate" -> {
            val matches = obj["matches"] ?: obj["spans"] ?: obj
            sb.append("- **").append(readableName).append("**: ").append(matches.toString()).append("\n")
        }
        else -> {
            val value = obj["value"]?.jsonPrimitive?.contentOrNull
                ?: obj["result"]?.jsonPrimitive?.contentOrNull
                ?: obj.toString()
            sb.append("- **").append(readableName).append("**: ").append(value).append("\n")
        }
    }
}

private fun String.capitalizeWords(): String =
    split(" ").joinToString(" ") { word ->
        word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.US) else it.toString() }
    }
