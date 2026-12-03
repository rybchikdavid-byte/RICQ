package com.ricq.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder

class RicqException(val code: String, override val message: String) : Exception(message)

class SupabaseApi(
    baseUrl: String,
    private val anonKey: String,
    private val http: OkHttpClient,
) {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val base = baseUrl.trim().trimEnd('/')
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun requireConfigured() {
        if (base.isBlank() || anonKey.isBlank()) {
            throw RicqException("config", "Облако RICQ не настроено. Укажите Supabase URL и anon key.")
        }
    }

    suspend fun rpc(name: String, params: JsonObject): JsonElement = withContext(Dispatchers.IO) {
        requireConfigured()
        val request = Request.Builder()
            .url("$base/rest/v1/rpc/$name")
            .addHeader("apikey", anonKey)
            .addHeader("Authorization", "Bearer $anonKey")
            .addHeader("Content-Type", "application/json")
            .post(params.toString().toRequestBody(jsonMedia))
            .build()

        http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw parseError(text, response.code)
            }
            if (text.isBlank()) JsonNull else json.parseToJsonElement(text)
        }
    }

    suspend fun upload(bucket: String, objectPath: String, bytes: ByteArray, mime: String): String =
        withContext(Dispatchers.IO) {
            requireConfigured()
            val safePath = objectPath.split('/').joinToString("/") {
                URLEncoder.encode(it, "UTF-8").replace("+", "%20")
            }
            val request = Request.Builder()
                .url("$base/storage/v1/object/$bucket/$safePath")
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", "Bearer $anonKey")
                .addHeader("x-upsert", "true")
                .post(bytes.toRequestBody(mime.toMediaTypeOrNull()))
                .build()

            http.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw parseError(text, response.code)
                }
            }
            "$base/storage/v1/object/public/$bucket/$safePath"
        }

    private fun parseError(body: String, httpCode: Int): RicqException {
        val raw = runCatching {
            val obj = json.parseToJsonElement(body).jsonObject
            obj["message"]?.jsonPrimitive?.content
                ?: obj["error"]?.jsonPrimitive?.content
        }.getOrNull().orEmpty().ifBlank { "HTTP $httpCode" }

        return RicqException(raw, friendly(raw, httpCode))
    }

    private fun friendly(code: String, httpCode: Int): String = when {
        code == "nick_taken" -> "Этот ник уже занят. Придумайте другой."
        code == "bad_nick" -> "Ник должен быть от 2 до 24 символов."
        code == "bad_password" -> "Пароль должен быть не короче 4 символов."
        code == "bad_login" -> "Неверный ник или пароль."
        code == "auth_failed" -> "Сессия истекла. Войдите снова."
        code == "user_not_found" -> "Пользователь с таким UIN не найден."
        code == "self_chat" -> "Это ваш собственный UIN."
        code == "no_access" -> "Нет доступа к этому чату."
        code == "empty_message" -> "Пустое сообщение."
        code == "empty_media" -> "Файл не загрузился. Попробуйте ещё раз."
        code == "bad_kind" -> "Неподдерживаемый тип сообщения."
        code.contains("Could not find the function") ||
            code.contains("PGRST202") ->
            "В Supabase не выполнена схема RICQ. Откройте supabase/schema.sql и нажмите Run."
        code.contains("does not exist") ->
            "В Supabase нет таблиц RICQ. Выполните supabase/schema.sql в SQL Editor."
        code.contains("Invalid API key") || code.contains("JWT") ->
            "Неверный Supabase anon key. Проверьте ключ в настройках."
        code.contains("row-level security") ->
            "Supabase закрыл доступ. Проверьте, что schema.sql выполнен полностью."
        code.contains("duplicate key") ->
            "Такая запись уже есть."
        httpCode == 401 || httpCode == 403 ->
            "Supabase отклонил ключ доступа. Проверьте anon key."
        code.length > 160 -> "Ошибка облака: $httpCode"
        else -> code
    }
}
