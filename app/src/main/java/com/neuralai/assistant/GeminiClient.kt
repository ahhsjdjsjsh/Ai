package com.neuralai.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object GeminiClient {
    fun ask(context: Context, question: String): String {
        val apiKey = context.getSharedPreferences("neural", Context.MODE_PRIVATE)
            .getString("api_key", "").orEmpty()
        require(apiKey.isNotBlank()) { "Please add your Gemini API key in app settings." }

        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$encodedKey"
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8000
            readTimeout = 12000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            val body = JSONObject()
                .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "You are NEURAL AI, a helpful and accurate assistant. Answer clearly and concisely in the language the user used. This is a text chat; never generate audio."))))
                .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", question)))))
                .put("generationConfig", JSONObject().put("temperature", 0.5).put("maxOutputTokens", 512))
            connection.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream.bufferedReader().use { it.readText() }
            if (code !in 200..299) {
                val message = try { JSONObject(response).optJSONObject("error")?.optString("message") ?: "Gemini request failed ($code)" }
                catch (_: Exception) { "Gemini request failed ($code)" }
                throw IllegalStateException(message)
            }
            return JSONObject(response).optJSONArray("candidates")
                ?.optJSONObject(0)?.optJSONObject("content")
                ?.optJSONArray("parts")?.optJSONObject(0)?.optString("text")
                ?.takeIf { !it.isNullOrBlank() }
                ?: "I couldn't generate an answer. Please try again."
        } finally {
            connection.disconnect()
        }
    }
}
