package com.ddl.app.ai

import com.ddl.app.data.model.AiProviderProfile
import com.ddl.app.data.model.AiProviderType
import com.ddl.app.data.model.ThinkingLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

data class LlmImageAttachment(
    val mimeType: String = "image/jpeg",
    val base64Data: String
)

data class LlmCompletionResult(
    val content: String,
    val thinking: String = "",
    val latencyMs: Long = 0L,
    val modelUsed: String = ""
)

object LlmClient {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    suspend fun testConnection(
        profile: AiProviderProfile,
        decryptedApiKey: String
    ): Result<LlmCompletionResult> {
        return complete(
            profile = profile,
            decryptedApiKey = decryptedApiKey,
            systemPrompt = "You are a connectivity test assistant. Reply with a compact JSON object: {\"ok\": true, \"status\": \"ready\"}.",
            userPrompt = "Ping",
            useVisionModel = false,
            expectJson = true,
            maxTokens = 256,
            overrideThinking = ThinkingLevel.OFF
        )
    }

    suspend fun complete(
        profile: AiProviderProfile,
        decryptedApiKey: String,
        systemPrompt: String,
        userPrompt: String,
        images: List<LlmImageAttachment> = emptyList(),
        useVisionModel: Boolean = false,
        expectJson: Boolean = true,
        maxTokens: Int = 8192,
        overrideThinking: ThinkingLevel? = null
    ): Result<LlmCompletionResult> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val targetModel = if (useVisionModel && profile.visionModelName.isNotBlank()) {
            profile.visionModelName.trim()
        } else {
            profile.modelName.trim().ifBlank { profile.providerType.defaultModel }
        }
        val thinkingLevel = overrideThinking ?: profile.thinkingLevel

        val primaryAttempt = runCatching {
            executeOnce(
                profile = profile,
                apiKey = decryptedApiKey.trim(),
                model = targetModel,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                images = images,
                expectJson = expectJson,
                maxTokens = maxTokens,
                thinkingLevel = thinkingLevel,
                minimalFallback = false
            )
        }

        val finalResult = if (primaryAttempt.isSuccess && primaryAttempt.getOrThrow().content.isNotBlank()) {
            primaryAttempt
        } else {
            // Graceful degraded retry with minimal payload (handles strict endpoints / HTTP 400 / empty thinking truncation)
            runCatching {
                executeOnce(
                    profile = profile,
                    apiKey = decryptedApiKey.trim(),
                    model = targetModel,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    images = images,
                    expectJson = false,
                    maxTokens = maxTokens,
                    thinkingLevel = ThinkingLevel.OFF,
                    minimalFallback = true
                )
            }.recoverCatching { fallbackErr ->
                throw primaryAttempt.exceptionOrNull() ?: fallbackErr
            }
        }

        finalResult.map {
            it.copy(latencyMs = System.currentTimeMillis() - start, modelUsed = targetModel)
        }
    }

    private fun executeOnce(
        profile: AiProviderProfile,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        images: List<LlmImageAttachment>,
        expectJson: Boolean,
        maxTokens: Int,
        thinkingLevel: ThinkingLevel,
        minimalFallback: Boolean
    ): LlmCompletionResult {
        return when (profile.providerType) {
            AiProviderType.DEEPSEEK, AiProviderType.OPENAI_COMPAT -> callOpenAiCompatible(
                profile = profile,
                apiKey = apiKey,
                model = model,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                images = images,
                expectJson = expectJson,
                maxTokens = maxTokens,
                thinkingLevel = thinkingLevel,
                minimalFallback = minimalFallback
            )
            AiProviderType.GEMINI -> callGemini(
                profile = profile,
                apiKey = apiKey,
                model = model,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                images = images,
                expectJson = expectJson,
                maxTokens = maxTokens,
                thinkingLevel = thinkingLevel,
                minimalFallback = minimalFallback
            )
            AiProviderType.ANTHROPIC -> callAnthropic(
                profile = profile,
                apiKey = apiKey,
                model = model,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                images = images,
                maxTokens = maxTokens,
                thinkingLevel = thinkingLevel,
                minimalFallback = minimalFallback
            )
        }
    }

    internal fun buildOpenAiPayload(
        providerType: AiProviderType,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        images: List<LlmImageAttachment>,
        expectJson: Boolean,
        maxTokens: Int,
        thinkingLevel: ThinkingLevel,
        minimalFallback: Boolean
    ): JsonObject {
        val isDeepSeek = providerType == AiProviderType.DEEPSEEK
        val isThinkingEnabled = !minimalFallback && thinkingLevel != ThinkingLevel.OFF

        return buildJsonObject {
            put("model", model)
            put("max_tokens", maxTokens)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", systemPrompt)
                })
                add(buildJsonObject {
                    put("role", "user")
                    if (images.isEmpty()) {
                        put("content", userPrompt)
                    } else {
                        put("content", buildJsonArray {
                            add(buildJsonObject {
                                put("type", "text")
                                put("text", userPrompt)
                            })
                            images.forEach { img ->
                                add(buildJsonObject {
                                    put("type", "image_url")
                                    put("image_url", buildJsonObject {
                                        put("url", "data:${img.mimeType};base64,${img.base64Data}")
                                    })
                                })
                            }
                        })
                    }
                })
            })

            if (!minimalFallback) {
                if (isDeepSeek) {
                    put("thinking", buildJsonObject {
                        put("type", if (isThinkingEnabled) "enabled" else "disabled")
                    })
                    put("reasoning_effort", thinkingLevel.apiValue)
                } else if (isThinkingEnabled) {
                    put("reasoning_effort", thinkingLevel.apiValue)
                }

                // Do not send temperature when thinking mode is active (DeepSeek/reasoning models ignore or reject it)
                if (!isThinkingEnabled) {
                    put("temperature", 0.35)
                }

                if (expectJson && !isThinkingEnabled && !model.contains("reasoner", ignoreCase = true)) {
                    put("response_format", buildJsonObject {
                        put("type", "json_object")
                    })
                }
            }
        }
    }

    private fun callOpenAiCompatible(
        profile: AiProviderProfile,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        images: List<LlmImageAttachment>,
        expectJson: Boolean,
        maxTokens: Int,
        thinkingLevel: ThinkingLevel,
        minimalFallback: Boolean
    ): LlmCompletionResult {
        val base = profile.baseUrl.trim().ifBlank { profile.providerType.defaultBaseUrl }.trimEnd('/')
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"

        val payload = buildOpenAiPayload(
            providerType = profile.providerType,
            model = model,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            images = images,
            expectJson = expectJson,
            maxTokens = maxTokens,
            thinkingLevel = thinkingLevel,
            minimalFallback = minimalFallback
        )

        val reqBuilder = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
        if (apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $apiKey")
        }

        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("API HTTP ${resp.code}: ${raw.take(280)}")
            }
            val root = json.parseToJsonElement(raw).jsonObject
            val choice = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?: error("返回体缺少 choices")
            val message = choice["message"]?.jsonObject ?: error("返回体缺少 message")
            val reasoning = message["reasoning_content"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val rawContent = extractTextContent(message["content"])
            val (cleanContent, inlineThink) = stripThinkTags(rawContent)
            return LlmCompletionResult(
                content = cleanContent,
                thinking = (reasoning + "\n" + inlineThink).trim()
            )
        }
    }

    private fun callGemini(
        profile: AiProviderProfile,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        images: List<LlmImageAttachment>,
        expectJson: Boolean,
        maxTokens: Int,
        thinkingLevel: ThinkingLevel,
        minimalFallback: Boolean
    ): LlmCompletionResult {
        val base = profile.baseUrl.trim().ifBlank { AiProviderType.GEMINI.defaultBaseUrl }.trimEnd('/')
        val cleanModel = model.removePrefix("models/")
        val url = "$base/models/$cleanModel:generateContent?key=$apiKey"

        val thinkingBudget = when (thinkingLevel) {
            ThinkingLevel.OFF -> 0
            ThinkingLevel.LOW -> 1024
            ThinkingLevel.MEDIUM -> 4096
            ThinkingLevel.HIGH -> 8192
            ThinkingLevel.MAX -> 16384
        }

        val payload = buildJsonObject {
            put("systemInstruction", buildJsonObject {
                put("parts", buildJsonArray {
                    add(buildJsonObject { put("text", systemPrompt) })
                })
            })
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", userPrompt) })
                        images.forEach { img ->
                            add(buildJsonObject {
                                put("inlineData", buildJsonObject {
                                    put("mimeType", img.mimeType)
                                    put("data", img.base64Data)
                                })
                            })
                        }
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("maxOutputTokens", maxTokens)
                if (!minimalFallback && expectJson) {
                    put("responseMimeType", "application/json")
                }
                if (!minimalFallback && thinkingLevel != ThinkingLevel.OFF) {
                    put("thinkingConfig", buildJsonObject {
                        put("thinkingBudget", thinkingBudget)
                    })
                }
            })
        }

        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("Gemini HTTP ${resp.code}: ${raw.take(280)}")
            }
            val root = json.parseToJsonElement(raw).jsonObject
            val parts = root["candidates"]?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray
                ?: error("Gemini 响应为空")

            val textParts = mutableListOf<String>()
            val thoughtParts = mutableListOf<String>()
            parts.forEach { el ->
                val obj = el.jsonObject
                val isThought = obj["thought"]?.jsonPrimitive?.booleanOrNull == true
                val t = obj["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (t.isNotBlank()) {
                    if (isThought) thoughtParts += t else textParts += t
                }
            }
            val (cleanContent, inlineThink) = stripThinkTags(textParts.joinToString("\n"))
            return LlmCompletionResult(
                content = cleanContent,
                thinking = (thoughtParts.joinToString("\n") + "\n" + inlineThink).trim()
            )
        }
    }

    private fun callAnthropic(
        profile: AiProviderProfile,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        images: List<LlmImageAttachment>,
        maxTokens: Int,
        thinkingLevel: ThinkingLevel,
        minimalFallback: Boolean
    ): LlmCompletionResult {
        val base = profile.baseUrl.trim().ifBlank { AiProviderType.ANTHROPIC.defaultBaseUrl }.trimEnd('/')
        val url = if (base.endsWith("/messages")) base else "$base/messages"
        val isThinking = !minimalFallback && thinkingLevel != ThinkingLevel.OFF
        val budget = when (thinkingLevel) {
            ThinkingLevel.OFF -> 0
            ThinkingLevel.LOW -> 1024
            ThinkingLevel.MEDIUM -> 2048
            ThinkingLevel.HIGH -> 4096
            ThinkingLevel.MAX -> 8192
        }

        val payload = buildJsonObject {
            put("model", model)
            put("max_tokens", maxOf(maxTokens, budget + 2048))
            put("system", systemPrompt)
            if (isThinking) {
                put("thinking", buildJsonObject {
                    put("type", "enabled")
                    put("budget_tokens", budget)
                })
            }
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("content", buildJsonArray {
                        images.forEach { img ->
                            add(buildJsonObject {
                                put("type", "image")
                                put("source", buildJsonObject {
                                    put("type", "base64")
                                    put("media_type", img.mimeType)
                                    put("data", img.base64Data)
                                })
                            })
                        }
                        add(buildJsonObject {
                            put("type", "text")
                            put("text", userPrompt)
                        })
                    })
                })
            })
        }

        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .header("Content-Type", "application/json")
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("Anthropic HTTP ${resp.code}: ${raw.take(280)}")
            }
            val root = json.parseToJsonElement(raw).jsonObject
            val blocks = root["content"]?.jsonArray ?: error("Anthropic 响应缺少 content")
            val texts = mutableListOf<String>()
            val thoughts = mutableListOf<String>()
            blocks.forEach { el ->
                val obj = el.jsonObject
                when (obj["type"]?.jsonPrimitive?.contentOrNull) {
                    "thinking" -> obj["thinking"]?.jsonPrimitive?.contentOrNull?.let { thoughts += it }
                    "text" -> obj["text"]?.jsonPrimitive?.contentOrNull?.let { texts += it }
                }
            }
            val (cleanContent, inlineThink) = stripThinkTags(texts.joinToString("\n"))
            return LlmCompletionResult(
                content = cleanContent,
                thinking = (thoughts.joinToString("\n") + "\n" + inlineThink).trim()
            )
        }
    }

    private fun extractTextContent(element: JsonElement?): String {
        if (element == null) return ""
        return when (element) {
            is JsonPrimitive -> element.contentOrNull.orEmpty()
            is JsonArray -> element.mapNotNull { item ->
                (item as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull
            }.joinToString("\n")
            else -> element.toString()
        }
    }

    fun stripThinkTags(raw: String): Pair<String, String> {
        val regex = Regex("<think>([\\s\\S]*?)</think>", RegexOption.IGNORE_CASE)
        val thoughts = regex.findAll(raw).map { it.groupValues[1].trim() }.toList()
        val cleaned = raw.replace(regex, "").trim()
        return cleaned to thoughts.joinToString("\n")
    }

    /**
     * Extracts and repairs the primary JSON object or array from noisy LLM responses.
     */
    fun extractAndRepairJson(raw: String): String {
        val (noThink, _) = stripThinkTags(raw)
        var text = noThink.trim()

        // Strip markdown code fences if present
        val fenceRegex = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
        val fenced = fenceRegex.find(text)
        if (fenced != null) {
            text = fenced.groupValues[1].trim()
        }

        // Locate outer JSON object or array bounds
        val firstObj = text.indexOf('{')
        val firstArr = text.indexOf('[')
        val startIdx = when {
            firstObj >= 0 && firstArr >= 0 -> minOf(firstObj, firstArr)
            firstObj >= 0 -> firstObj
            firstArr >= 0 -> firstArr
            else -> -1
        }
        if (startIdx >= 0) {
            val openChar = text[startIdx]
            val closeChar = if (openChar == '{') '}' else ']'
            val endIdx = text.lastIndexOf(closeChar)
            if (endIdx > startIdx) {
                text = text.substring(startIdx, endIdx + 1)
            }
        }

        // Repair common LLM JSON glitches: trailing commas before } or ]
        text = text.replace(Regex(",\\s*([}\\]])"), "$1")
        return text.trim()
    }
}
