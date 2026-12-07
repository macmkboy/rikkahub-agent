package me.rerere.ai.provider.providers.openai

import kotlinx.serialization.json.Json
import me.rerere.ai.util.KeyRoulette
import okhttp3.OkHttpClient
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.provider.isAuthenticDecisionModel
import me.rerere.ai.provider.isToolCallOnlyModel
import me.rerere.ai.util.HttpException
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DecisionsApiTest {
    private lateinit var api: DecisionsAPI
    private lateinit var provider: OpenAIProvider
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        val client = OkHttpClient()
        val keyRoulette = KeyRoulette.default()
        api = DecisionsAPI(client, keyRoulette)
        provider = OpenAIProvider(client, context = null)
    }

    @Test
    fun `formats apinex decision answers into clean markdown`() {
        val payload = """
            {
              "assessment": {"type": "noul", "noul": 0.68},
              "is_safe": {"type": "noul", "noul": 0.99},
              "category": {
                "type": "choice",
                "choice": "general",
                "probabilities": {"coding": 0, "general": 1, "analysis": 0},
                "confidence": 1.0
              },
              "complexity": {
                "type": "score",
                "score": 0,
                "legend": {"0": "trivial", "1": "easy", "2": "moderate", "3": "hard"},
                "confidence": 1.0
              }
            }
        """.trimIndent()

        val element = json.parseToJsonElement(payload)
        val formatted = api.formatDecisionAnswers(element)

        assertTrue(formatted.contains("### Decision Output"))
        assertTrue(formatted.contains("Assessment") && formatted.contains("0.68 (68.0%)"))
        assertTrue(formatted.contains("Is Safe") && formatted.contains("0.99 (99.0%)"))
        assertTrue(formatted.contains("Category") && formatted.contains("`general`") && formatted.contains("Confidence: 100%"))
        assertTrue(formatted.contains("Complexity") && formatted.contains("`0` - trivial"))
    }

    @Test
    fun `formats array answers into clean markdown`() {
        val payload = """
            [
              {
                "name": "correctness_assessment",
                "type": "score",
                "score": 2,
                "confidence": 0.95
              }
            ]
        """.trimIndent()

        val element = json.parseToJsonElement(payload)
        val formatted = api.formatDecisionAnswers(element)

        assertTrue(formatted.contains("Correctness Assessment") && formatted.contains("`2`") && formatted.contains("Confidence: 95%"))
    }

    @Test
    fun `beam model is treated as chat and not decision model`() {
        val beamModel = Model(
            modelId = "reflection/beam-free",
            displayName = "reflection/beam-free",
            type = ModelType.CHAT,
        )
        val providerSetting = ProviderSetting.OpenAI(
            apiKey = "sk-test",
            baseUrl = "https://api.kilo.ai/api/gateway",
        )
        val params = TextGenerationParams(model = beamModel)
        assertFalse(provider.isDecisionRequest(params, providerSetting))
    }

    @Test
    fun `authentic decision families include jev laya clef d3 and decider`() {
        assertTrue(isAuthenticDecisionModel("free/jev-1.13"))
        assertTrue(isAuthenticDecisionModel("convaiinnovations/laya-free"))
        assertTrue(isAuthenticDecisionModel("Clef", "Clef"))
        assertTrue(isAuthenticDecisionModel("d3-flash"))
        assertTrue(isAuthenticDecisionModel("perplexity-ai/pplx-decider-v1.3"))

        assertFalse(isAuthenticDecisionModel("reflection/beam-free"))
        assertFalse(isAuthenticDecisionModel("laguna-7b"))
        assertFalse(isAuthenticDecisionModel("gpt-4o"))
        assertFalse(isAuthenticDecisionModel("scaledown/toolcall:free"))
    }

    @Test
    fun `toolcall-only detector matches scaledown toolcall without matching normal models`() {
        assertTrue(isToolCallOnlyModel("scaledown/toolcall:free"))
        assertTrue(isToolCallOnlyModel("scaledown/toolcall-1"))
        assertFalse(isToolCallOnlyModel("gpt-4o"))
        assertFalse(isToolCallOnlyModel("d3-flash"))
    }

    @Test
    fun `resolveCandidateEndpoints orders systemone and decisions appropriately`() {
        val openRouter = ProviderSetting.OpenAI(baseUrl = "https://openrouter.ai/api/v1")
        assertEquals(
            "https://openrouter.ai/api/alpha/decisions",
            api.resolveCandidateEndpoints(openRouter, "typesafe/jev-router").first(),
        )

        val amd = ProviderSetting.OpenAI(baseUrl = "https://api.example.com/v1")
        val amdEndpoints = api.resolveCandidateEndpoints(amd, "d3-flash")
        assertEquals("https://api.example.com/v1/systemone", amdEndpoints[0])
        assertEquals("https://api.example.com/v1/decisions", amdEndpoints[1])

        val nvidia = ProviderSetting.OpenAI(baseUrl = "https://integrate.api.nvidia.com/v1")
        val nvidiaEndpoints = api.resolveCandidateEndpoints(nvidia, "perplexity-ai/pplx-decider-v1.3")
        assertEquals("https://integrate.api.nvidia.com/v1/systemone", nvidiaEndpoints[0])
        assertEquals("https://integrate.api.nvidia.com/v1/decisions", nvidiaEndpoints[1])
    }

    @Test
    fun `buildSystemOneRequestBody sends state string and keyed noul question`() {
        val body = api.buildSystemOneRequestBody(
            inputText = "hello",
            params = TextGenerationParams(model = Model(modelId = "typesafe/jev-router", displayName = "Jev Router")),
        )
        assertEquals("typesafe/jev-router", body["model"]?.jsonPrimitive?.contentOrNull)
        assertEquals("hello", body["state"]?.jsonPrimitive?.contentOrNull)
        val questions = body["questions"]?.jsonObject
        val assessment = questions?.get("assessment")?.jsonObject
        assertEquals("noul", assessment?.get("type")?.jsonPrimitive?.contentOrNull)
    }

    @Test
    fun `shouldFallbackToDecisions handles systemone redirect and decision 404`() {
        val d3 = Model(modelId = "d3-flash", displayName = "d3-flash", type = ModelType.CHAT)
        val err400 = HttpException(
            "Failed to get response: 400 {\"error\":{\"message\":\"Model d3-flash is not a chat model; call /v1/systemone instead of /v1/chat/completions\"}}",
            statusCode = 400,
        )
        assertTrue(provider.shouldFallbackToDecisions(err400, d3))

        val decider = Model(modelId = "perplexity-ai/pplx-decider-v1.3", displayName = "pplx-decider", type = ModelType.CHAT)
        val err404 = HttpException("HTTP 404: 404 page not found", statusCode = 404)
        assertTrue(provider.shouldFallbackToDecisions(err404, decider))

        val normal = Model(modelId = "gpt-4o", displayName = "gpt-4o", type = ModelType.CHAT)
        assertFalse(provider.shouldFallbackToDecisions(err404, normal))
    }

    @Test
    fun `user settings override auto-detect for decision and chat models`() {
        val providerSetting = ProviderSetting.OpenAI(
            apiKey = "sk-test",
            baseUrl = "https://api.example.com/v1",
        )

        // When user chooses CHAT for a decision model, user setting persists and overrides auto-detect
        val jevModelAsChat = Model(
            modelId = "free/jev-1.13",
            displayName = "free/jev-1.13",
            type = ModelType.CHAT,
        )
        assertFalse(provider.isDecisionRequest(TextGenerationParams(model = jevModelAsChat), providerSetting))

        val layaModelAsChat = Model(
            modelId = "convaiinnovations/laya-free",
            displayName = "convaiinnovations/laya-free",
            type = ModelType.CHAT,
        )
        assertFalse(provider.isDecisionRequest(TextGenerationParams(model = layaModelAsChat), providerSetting))

        // When user chooses DECISION for a chat model, user setting persists and overrides auto-detect
        val beamModelAsDecision = Model(
            modelId = "reflection/beam-free",
            displayName = "reflection/beam-free",
            type = ModelType.DECISION,
        )
        assertTrue(provider.isDecisionRequest(TextGenerationParams(model = beamModelAsDecision), providerSetting))

        // Explicit DECISION model
        val explicitDecision = Model(
            modelId = "custom-model",
            displayName = "Custom Model",
            type = ModelType.DECISION,
        )
        assertTrue(provider.isDecisionRequest(TextGenerationParams(model = explicitDecision), providerSetting))
    }

    @Test
    fun `formatDecisionAnswers formats real apinex payload from jev`() {
        val payload = """
            {
              "assessment": {"type": "noul", "noul": 0.49},
              "is_safe": {"type": "noul", "noul": 0.96},
              "category": {
                "type": "choice",
                "choice": "general",
                "probabilities": {"coding": 0, "general": 0.94, "analysis": 0.06}
              }
            }
        """.trimIndent()
        val element = json.parseToJsonElement(payload)
        val formatted = formatDecisionAnswers(element)
        assertTrue(formatted.contains("### Decision Output"))
        assertTrue(formatted.contains("Assessment") && formatted.contains("0.49 (49.0%)"))
        assertTrue(formatted.contains("Is Safe") && formatted.contains("0.96 (96.0%)"))
        assertTrue(formatted.contains("Category") && formatted.contains("`general`"))
        assertTrue(formatted.contains("coding: 0%") && formatted.contains("general: 94%") && formatted.contains("analysis: 6%"))
    }

    @Test
    fun `evaluation model type from upstream metadata is identified as decision model`() {
        val model = Model(
            modelId = "custom-eval-model",
            displayName = "Custom Evaluation",
            type = ModelType.DECISION,
        )
        val providerSetting = ProviderSetting.OpenAI(
            apiKey = "sk-test",
            baseUrl = "https://ai-gateway.vercel.sh/v1",
        )
        assertTrue(provider.isDecisionRequest(TextGenerationParams(model = model), providerSetting))
    }
}
