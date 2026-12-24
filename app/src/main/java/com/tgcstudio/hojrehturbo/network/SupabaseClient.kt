package com.tgcstudio.hojrehturbo.network

import com.tgcstudio.hojrehturbo.game.PlayerGender
import com.tgcstudio.hojrehturbo.game.PlayerProfileData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

object SupabaseClient {
    private const val SUPABASE_ROOT = "https://thowyglvcnplnothnrte.supabase.co"
    private const val BASE_URL = "$SUPABASE_ROOT/rest/v1/players"
    private const val API_KEY = "sb_publishable_4lCy9HUyRfMH1DmLhGxOrQ_zaP_IEKj"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private fun hashPassword(password: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(password.trim().toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    suspend fun loginOrRegister(
        username: String,
        password: String,
        gender: PlayerGender,
        isRegister: Boolean,
        email: String = ""
    ): Result<PlayerProfileData> = withContext(Dispatchers.IO) {
        try {
            val cleanUser = username.trim().lowercase()
            val cleanEmail = email.trim().lowercase()
            val passHash = hashPassword(password)

            if (cleanUser.length < 3 || password.length < 4) {
                return@withContext Result.failure(Exception("Username (3+ chars) & Password (4+ chars) required"))
            }

            if (isRegister) {
                if (cleanEmail.isNotEmpty() && !cleanEmail.contains("@")) {
                    return@withContext Result.failure(Exception("Invalid email format"))
                }
                val payload = JSONObject().apply {
                    put("username", cleanUser)
                    if (cleanEmail.isNotEmpty()) put("email", cleanEmail)
                    put("password_hash", passHash)
                    put("gender", gender.name)
                    put("total_credits", 0)
                    put("coins", 0)
                    put("high_score", 0)
                    put("boosters", JSONObject().apply {
                        put("esfand", 0)
                        put("tea_qand", 0)
                        put("old_clock", 0)
                    })
                    put("purchases", JSONArray())
                }
                val req = Request.Builder()
                    .url(BASE_URL)
                    .addHeader("apikey", API_KEY)
                    .addHeader("Authorization", "Bearer $API_KEY")
                    .addHeader("Prefer", "return=representation")
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                    .build()

                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(
                            Exception(if (body.contains("23505")) "Username already taken" else "Register failed (${resp.code})")
                        )
                    }
                    val arr = JSONArray(body)
                    Result.success(parseProfile(arr.getJSONObject(0)))
                }
            } else {
                // Allow login with either username or email
                val filter = if (cleanUser.contains("@")) "email=eq.$cleanUser" else "username=eq.$cleanUser"
                val url = "$BASE_URL?$filter&password_hash=eq.$passHash&select=*"
                val req = Request.Builder()
                    .url(url)
                    .addHeader("apikey", API_KEY)
                    .addHeader("Authorization", "Bearer $API_KEY")
                    .get()
                    .build()

                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(Exception("Login error (${resp.code})"))
                    }
                    val arr = JSONArray(body)
                    if (arr.length() == 0) {
                        return@withContext Result.failure(Exception("Invalid username or password"))
                    }
                    Result.success(parseProfile(arr.getJSONObject(0)))
                }
            }
        } catch (e: Exception) {
            Result.failure(Exception("Network error: ${e.message ?: "Check internet"}"))
        }
    }

    suspend fun requestPasswordReset(email: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanEmail = email.trim().lowercase()
            if (!cleanEmail.contains("@") || cleanEmail.length < 5) {
                return@withContext Result.failure(Exception("Invalid email"))
            }
            // Calls Supabase Auth recovery endpoint (works once Auth emails are enabled in Supabase dashboard)
            val payload = JSONObject().apply { put("email", cleanEmail) }
            val req = Request.Builder()
                .url("$SUPABASE_ROOT/auth/v1/recover")
                .addHeader("apikey", API_KEY)
                .addHeader("Authorization", "Bearer $API_KEY")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    Result.success("لینک بازیابی رمز عبور به ایمیل شما ارسال شد.")
                } else {
                    Result.failure(Exception("Reset failed (${resp.code})"))
                }
            }
        } catch (e: Exception) {
            Result.failure(Exception("Network error: ${e.message ?: "Check internet"}"))
        }
    }

    suspend fun syncProfile(profile: PlayerProfileData) = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("gender", profile.gender.name)
                put("total_credits", profile.totalCredits)
                put("coins", profile.coins)
                put("high_score", profile.highScore)
                put("boosters", JSONObject().apply {
                    put("esfand", profile.esfandCount)
                    put("tea_qand", profile.teaQandCount)
                    put("old_clock", profile.oldClockCount)
                })
                put("purchases", JSONArray(profile.purchases))
            }
            val req = Request.Builder()
                .url("$BASE_URL?username=eq.${profile.username}")
                .addHeader("apikey", API_KEY)
                .addHeader("Authorization", "Bearer $API_KEY")
                .patch(payload.toString().toRequestBody(JSON_MEDIA))
                .build()
            client.newCall(req).execute().close()
        } catch (_: Exception) {
            // Local cache retains data and retries on next sync
        }
    }

    private fun parseProfile(obj: JSONObject): PlayerProfileData {
        val boosters = obj.optJSONObject("boosters") ?: JSONObject()
        val purchasesArr = obj.optJSONArray("purchases") ?: JSONArray()
        val purchaseList = (0 until purchasesArr.length()).map { purchasesArr.getString(it) }
        return PlayerProfileData(
            username = obj.getString("username"),
            gender = if (obj.optString("gender") == "FEMALE") PlayerGender.FEMALE else PlayerGender.MALE,
            totalCredits = obj.optInt("total_credits", 0),
            coins = obj.optInt("coins", 0),
            highScore = obj.optInt("high_score", 0),
            esfandCount = boosters.optInt("esfand", 0),
            teaQandCount = boosters.optInt("tea_qand", 0),
            oldClockCount = boosters.optInt("old_clock", 0),
            purchases = purchaseList
        )
    }
}
