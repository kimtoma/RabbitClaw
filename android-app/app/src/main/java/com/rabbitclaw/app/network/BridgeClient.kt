package com.rabbitclaw.app.network

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.FormBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class BridgeClient(
    private val baseUrlProvider: () -> String,
    private val authTokenProvider: () -> String
) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    data class VoiceResponse(
        val audioBytes: ByteArray,
        val userText: String,
        val assistantReply: String,
        val sttMs: Long,
        val llmMs: Long,
        val ttsMs: Long
    )

    data class TextResponse(
        val userText: String,
        val assistantReply: String
    )

    data class HealthResponse(
        val connected: Boolean,
        val status: String
    )

    fun sendVoice(wavBytes: ByteArray): VoiceResponse {
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("audio", "recording.wav",
                wavBytes.toRequestBody("audio/wav".toMediaType()))
            .build()

        val request = buildRequest("/voice")
            .post(body)
            .build()

        val response = client.newCall(request).execute()
        if (!response.isSuccessful) throw IOException("Voice request failed: ${response.code}")

        val audioBytes = response.body?.bytes() ?: throw IOException("Empty audio response")
        val userText = response.header("X-Text-Response", "") ?: ""
        val assistantReply = response.header("X-Assistant-Reply", "") ?: ""
        val sttMs = response.header("X-STT-Time-Ms", "0")?.toLongOrNull() ?: 0
        val llmMs = response.header("X-LLM-Time-Ms", "0")?.toLongOrNull() ?: 0
        val ttsMs = response.header("X-TTS-Time-Ms", "0")?.toLongOrNull() ?: 0

        return VoiceResponse(audioBytes, userText, assistantReply, sttMs, llmMs, ttsMs)
    }

    fun sendVision(jpegBytes: ByteArray, prompt: String = "이 이미지를 분석해주세요"): VoiceResponse {
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("image", "capture.jpg",
                jpegBytes.toRequestBody("image/jpeg".toMediaType()))
            .addFormDataPart("prompt", prompt)
            .build()

        val request = buildRequest("/vision")
            .post(body)
            .build()

        val response = client.newCall(request).execute()
        if (!response.isSuccessful) throw IOException("Vision request failed: ${response.code}")

        val audioBytes = response.body?.bytes() ?: throw IOException("Empty audio response")
        val assistantReply = response.header("X-Assistant-Reply", "") ?: ""

        return VoiceResponse(audioBytes, "", assistantReply, 0, 0, 0)
    }

    fun sendText(message: String): TextResponse {
        val body = FormBody.Builder()
            .add("message", message)
            .build()

        val request = buildRequest("/text")
            .post(body)
            .build()

        val response = client.newCall(request).execute()
        if (!response.isSuccessful) throw IOException("Text request failed: ${response.code}")

        val json = response.body?.string() ?: throw IOException("Empty text response")
        val userText = extractJsonField(json, "user")
        val reply = extractJsonField(json, "reply")

        return TextResponse(userText, reply)
    }

    fun checkHealth(): HealthResponse {
        return try {
            val request = buildRequest("/health")
                .get()
                .build()

            val response = client.newCall(request).execute()
            if (response.isSuccessful) {
                val json = response.body?.string() ?: ""
                val status = extractJsonField(json, "status")
                HealthResponse(true, status)
            } else {
                HealthResponse(false, "HTTP ${response.code}")
            }
        } catch (e: Exception) {
            HealthResponse(false, e.message ?: "Unknown error")
        }
    }

    private fun buildRequest(path: String): Request.Builder {
        val url = baseUrlProvider().trimEnd('/') + path
        val builder = Request.Builder().url(url)
        val token = authTokenProvider()
        if (token.isNotBlank()) {
            builder.header("Authorization", "Bearer $token")
        }
        return builder
    }

    private fun extractJsonField(json: String, field: String): String {
        val pattern = """"$field"\s*:\s*"((?:[^"\\]|\\.)*)"""".toRegex()
        return pattern.find(json)?.groupValues?.get(1)
            ?.replace("\\n", "\n")
            ?.replace("\\\"", "\"")
            ?.replace("\\\\", "\\")
            ?: ""
    }

    companion object {
        private val IMAGE_URL_PATTERN =
            """https?://\S+\.(jpg|jpeg|png|gif|webp)(\?\S*)?""".toRegex(RegexOption.IGNORE_CASE)

        fun extractImageUrls(text: String): List<String> {
            return IMAGE_URL_PATTERN.findAll(text).map { it.value }.toList()
        }
    }
}
