package com.tgcstudio.hojrehturbo.game

import android.content.Context

class PlayerProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("hojreh_turbo_profile", Context.MODE_PRIVATE)

    var totalCredits: Int
        get() = prefs.getInt("total_credits", 0)
        set(value) = prefs.edit().putInt("total_credits", value.coerceAtLeast(0)).apply()

    var gender: PlayerGender
        get() = if (prefs.getString("gender", "MALE") == "FEMALE") PlayerGender.FEMALE else PlayerGender.MALE
        set(value) = prefs.edit().putString("gender", value.name).apply()

    fun addCredits(earned: Int): Int {
        val updated = totalCredits + earned
        totalCredits = updated
        return updated
    }
}
