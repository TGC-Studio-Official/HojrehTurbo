package com.tgcstudio.hojrehturbo.game

import android.content.Context
import org.json.JSONArray

data class PlayerProfileData(
    val username: String,
    val gender: PlayerGender = PlayerGender.MALE,
    val totalCredits: Int = 0,
    val coins: Int = 0,
    val highScore: Int = 0,
    val esfandCount: Int = 0,
    val teaQandCount: Int = 0,
    val oldClockCount: Int = 0,
    val purchases: List<String> = emptyList()
)

class PlayerProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("hojreh_turbo_profile", Context.MODE_PRIVATE)

    fun isLoggedIn(): Boolean = !prefs.getString("username", "").isNullOrBlank()

    fun loadProfile(): PlayerProfileData {
        val purchasesJson = prefs.getString("purchases", "[]") ?: "[]"
        val arr = JSONArray(purchasesJson)
        val list = (0 until arr.length()).map { arr.getString(it) }
        return PlayerProfileData(
            username = prefs.getString("username", "") ?: "",
            gender = if (prefs.getString("gender", "MALE") == "FEMALE") PlayerGender.FEMALE else PlayerGender.MALE,
            totalCredits = prefs.getInt("total_credits", 0),
            coins = prefs.getInt("coins", 0),
            highScore = prefs.getInt("high_score", 0),
            esfandCount = prefs.getInt("esfand_count", 0),
            teaQandCount = prefs.getInt("tea_qand_count", 0),
            oldClockCount = prefs.getInt("old_clock_count", 0),
            purchases = list
        )
    }

    fun saveProfile(data: PlayerProfileData) {
        prefs.edit()
            .putString("username", data.username)
            .putString("gender", data.gender.name)
            .putInt("total_credits", data.totalCredits.coerceAtLeast(0))
            .putInt("coins", data.coins.coerceAtLeast(0))
            .putInt("high_score", data.highScore.coerceAtLeast(0))
            .putInt("esfand_count", data.esfandCount.coerceAtLeast(0))
            .putInt("tea_qand_count", data.teaQandCount.coerceAtLeast(0))
            .putInt("old_clock_count", data.oldClockCount.coerceAtLeast(0))
            .putString("purchases", JSONArray(data.purchases).toString())
            .apply()
    }

    fun logout() {
        prefs.edit().clear().apply()
    }
}
