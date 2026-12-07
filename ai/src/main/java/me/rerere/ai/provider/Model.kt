package me.rerere.ai.provider

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

@Serializable
data class Model(
    val modelId: String = "",
    val displayName: String = "",
    val id: Uuid = Uuid.random(),
    val type: ModelType = ModelType.CHAT,
    val customHeaders: List<CustomHeader> = emptyList(),
    val customBodies: List<CustomBody> = emptyList(),
    val inputModalities: List<Modality> = listOf(Modality.TEXT),
    val outputModalities: List<Modality> = listOf(Modality.TEXT),
    val abilities: List<ModelAbility> = emptyList(),
    val tools: Set<BuiltInTools> = emptySet(),
    val providerOverwrite: ProviderSetting? = null,
    // Optional capability/pricing metadata, populated from OpenRouter's /models endpoint.
    val contextLength: Int? = null,
    val supportedParameters: List<String> = emptyList(),
    val pricePromptPerToken: Double? = null,
    val priceCompletionPerToken: Double? = null,
    val maxTools: Int? = null,
)

/**
 * 按空格分隔的关键词筛选模型：忽略大小写，每个关键词都要命中模型 ID 或显示名称的一部分，
 * 关键词之间不要求顺序。没有关键词时返回原列表。
 */
fun List<Model>.filterByKeywords(query: String): List<Model> {
    val keywords = query.split(" ").filter { it.isNotBlank() }
    if (keywords.isEmpty()) return this
    return filter { model ->
        keywords.all { keyword ->
            model.modelId.contains(keyword, ignoreCase = true) ||
                model.displayName.contains(keyword, ignoreCase = true)
        }
    }
}

@Serializable
enum class ModelType {
    CHAT,
    IMAGE,
    EMBEDDING,
    DECISION,
}

private val decisionClefRegex = Regex("(^|[/\\-_:\\s])clef($|[/\\-_:\\s0-9.])")
private val decisionD3Regex = Regex("(^|[/\\-_:\\s])d3($|[/\\-_:\\s])")
private val toolCallOnlyRegex = Regex("(^|[/\\-_:\\s])toolcall($|[/\\-_:\\s0-9.])")

/**
 * Detect authentic decision / System One model families (`jev`, `laya`, `clef`, `d3`, `decider`).
 * Used for auto-detection when models are listed, discovered, imported, or hit a 404 on `/chat/completions`.
 */
fun isAuthenticDecisionModel(modelId: String, displayName: String = ""): Boolean {
    val id = modelId.lowercase()
    val name = displayName.lowercase()
    return id.contains("jev") ||
        id.contains("laya") ||
        id.contains("decider") ||
        id.contains("systemone") ||
        id.contains("system-one") ||
        id.contains("system_one") ||
        name.contains("jev") ||
        name.contains("laya") ||
        name.contains("decider") ||
        name.contains("systemone") ||
        decisionClefRegex.containsMatchIn(id) ||
        decisionClefRegex.containsMatchIn(name) ||
        decisionD3Regex.containsMatchIn(id) ||
        decisionD3Regex.containsMatchIn(name)
}

/**
 * Detect constrained tool-call-only models (e.g. `scaledown/toolcall:free`) that reject requests
 * unless a non-empty `tools` array is included on `/chat/completions`.
 */
fun isToolCallOnlyModel(modelId: String, displayName: String = ""): Boolean {
    val id = modelId.lowercase()
    val name = displayName.lowercase()
    return toolCallOnlyRegex.containsMatchIn(id) || toolCallOnlyRegex.containsMatchIn(name)
}

@Serializable
enum class Modality {
    TEXT,
    IMAGE,
}

@Serializable
enum class ModelAbility {
    TOOL,
    REASONING,
}

// 模型(提供商)提供的内置工具选项
@Serializable
sealed class BuiltInTools {
    // https://ai.google.dev/gemini-api/docs/google-search?hl=zh-cn
    @Serializable
    @SerialName("search")
    data object Search : BuiltInTools()

    // https://ai.google.dev/gemini-api/docs/url-context?hl=zh-cn
    @Serializable
    @SerialName("url_context")
    data object UrlContext : BuiltInTools()

    @Serializable
    @SerialName("image_generation")
    data object ImageGeneration : BuiltInTools()
}
