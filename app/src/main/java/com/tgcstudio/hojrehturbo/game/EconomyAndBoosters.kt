package com.tgcstudio.hojrehturbo.game

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class BoosterType(
    val id: String,
    val titleFa: String,
    val descFa: String,
    val iconName: String,
    val fallbackEmoji: String,
    val minPlayerLevel: Int,
    val durationsSec: List<Float>
) {
    REST(
        id = "rest",
        titleFa = "بوستر استراحت",
        descFa = "جمع‌آوری خودکار میوه‌های سالم",
        iconName = "ic_booster_rest",
        fallbackEmoji = "☕",
        minPlayerLevel = 1,
        durationsSec = listOf(2.0f, 2.5f, 2.7f, 2.8f, 3.0f, 3.5f, 3.8f, 4.0f, 4.5f, 6.0f)
    ),
    SPEED(
        id = "speed",
        titleFa = "بوستر کندی زمان",
        descFa = "آهسته کردن سرعت سقوط میوه‌ها",
        iconName = "ic_booster_speed",
        fallbackEmoji = "⏳",
        minPlayerLevel = 1,
        durationsSec = listOf(3.0f, 3.7f, 3.8f, 4.0f, 4.5f, 4.8f, 5.0f, 5.5f, 6.5f, 8.0f)
    ),
    MONEY(
        id = "money",
        titleFa = "بوستر چک پول",
        descFa = "بارش چک‌های 10 سکه‌ای بین میوه‌ها",
        iconName = "ic_booster_money",
        fallbackEmoji = "💵",
        minPlayerLevel = 1,
        durationsSec = listOf(1.0f, 1.5f, 1.7f, 1.8f, 2.0f, 2.5f, 2.8f, 3.0f, 3.6f, 5.0f)
    ),
    VALUE(
        id = "value",
        titleFa = "بوستر ارزش دوبرابر",
        descFa = "دو برابر شدن امتیاز و اعتبار میوه‌ها",
        iconName = "ic_booster_value",
        fallbackEmoji = "💎",
        minPlayerLevel = 1,
        durationsSec = listOf(2.0f, 2.5f, 2.7f, 2.8f, 3.0f, 3.5f, 3.8f, 4.0f, 4.5f, 6.0f)
    ),
    SHIELD(
        id = "shield",
        titleFa = "بوستر سپر محافظ",
        descFa = "محافظت کامل در برابر میوه‌های گندیده (سطح 25+)",
        iconName = "ic_booster_shield",
        fallbackEmoji = "🛡️",
        minPlayerLevel = 25,
        durationsSec = listOf(3.0f, 3.5f, 3.8f, 4.0f, 4.2f, 4.5f, 4.8f, 5.0f, 5.5f, 6.0f)
    );

    fun durationForLevel(level: Int): Float {
        if (level <= 0) return 0f
        return durationsSec[(level - 1).coerceIn(0, durationsSec.lastIndex)]
    }

    fun upgradeCostFromLevel(currentLevel: Int): Int {
        // 0 -> 1 unlock = 1000 coins; 1 -> 2 = 700; 2 -> 3 = 1400; etc.
        return if (currentLevel <= 0) 1000 else currentLevel * 700
    }
}

data class CoinBundle(
    val sku: String,
    val coins: Int,
    val priceTomansLabel: String,
    val iconName: String,
    val badgeFa: String = ""
)

val COIN_SHOP_BUNDLES = listOf(
    CoinBundle("coins_200", 200, "50,000 تومان", "bundle_1", "شروع سریع"),
    CoinBundle("coins_1000", 1000, "100,000 تومان", "bundle_2", "پرفروش‌ترین ★"),
    CoinBundle("coins_10000", 10000, "500,000 تومان", "bundle_3", "کیسه حجره‌دار"),
    CoinBundle("coins_100000", 100000, "1,000,000 تومان", "bundle_4", "گنج تاجر 👑")
)

data class GameEconomyState(
    val coins: Int = 500,
    val displayName: String = "حجره‌دار",
    val avatarIndex: Int = 0,
    val musicEnabled: Boolean = true,
    val musicVolume: Float = 0.65f,
    val sfxEnabled: Boolean = true,
    val sfxVolume: Float = 0.85f,
    val vibrationEnabled: Boolean = true,
    val adsWatchedToday: Int = 0,
    val streakDay: Int = 1,
    val dailyBonusClaimedToday: Boolean = false,
    val boosterLevels: Map<BoosterType, Int> = emptyMap(),
    val boosterCharges: Map<BoosterType, Int> = emptyMap()
)

class EconomyStore(context: Context) {
    private val prefs = context.getSharedPreferences("hojreh_economy_v2", Context.MODE_PRIVATE)

    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun yesterdayKey(): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -1)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    fun load(defaultDisplayName: String): GameEconomyState {
        val today = todayKey()
        val savedAdDate = prefs.getString("ads_date", "") ?: ""
        val adsCount = if (savedAdDate == today) prefs.getInt("ads_count", 0) else 0

        val lastClaimDate = prefs.getString("bonus_last_claim", "") ?: ""
        val savedStreak = prefs.getInt("bonus_streak", 1).coerceIn(1, 7)
        val claimedToday = (lastClaimDate == today)

        val effectiveStreak = when {
            claimedToday -> savedStreak
            lastClaimDate == yesterdayKey() -> ((savedStreak % 7) + 1)
            lastClaimDate.isEmpty() -> 1
            else -> 1
        }

        val levels = BoosterType.entries.associateWith { b ->
            prefs.getInt("booster_lvl_${b.id}", 0)
        }
        val charges = BoosterType.entries.associateWith { b ->
            prefs.getInt("booster_chg_${b.id}", 0)
        }

        return GameEconomyState(
            coins = prefs.getInt("coins", 1200),
            displayName = prefs.getString("display_name", defaultDisplayName) ?: defaultDisplayName,
            avatarIndex = prefs.getInt("avatar_index", 0),
            musicEnabled = prefs.getBoolean("music_enabled", true),
            musicVolume = prefs.getFloat("music_volume", 0.65f),
            sfxEnabled = prefs.getBoolean("sfx_enabled", true),
            sfxVolume = prefs.getFloat("sfx_volume", 0.85f),
            vibrationEnabled = prefs.getBoolean("vibration_enabled", true),
            adsWatchedToday = adsCount,
            streakDay = effectiveStreak,
            dailyBonusClaimedToday = claimedToday,
            boosterLevels = levels,
            boosterCharges = charges
        )
    }

    fun saveCoins(coins: Int) {
        prefs.edit().putInt("coins", coins.coerceAtLeast(0)).apply()
    }

    fun saveProfileAppearance(displayName: String, avatarIndex: Int) {
        prefs.edit()
            .putString("display_name", displayName.trim().ifEmpty { "حجره‌دار" })
            .putInt("avatar_index", avatarIndex)
            .apply()
    }

    fun saveAudioSettings(
        musicEnabled: Boolean,
        musicVolume: Float,
        sfxEnabled: Boolean,
        sfxVolume: Float,
        vibrationEnabled: Boolean
    ) {
        prefs.edit()
            .putBoolean("music_enabled", musicEnabled)
            .putFloat("music_volume", musicVolume)
            .putBoolean("sfx_enabled", sfxEnabled)
            .putFloat("sfx_volume", sfxVolume)
            .putBoolean("vibration_enabled", vibrationEnabled)
            .apply()
    }

    fun recordAdWatched(currentCoins: Int, currentAdsToday: Int): Pair<Int, Int> {
        val nextAds = (currentAdsToday + 1).coerceAtMost(10)
        val nextCoins = currentCoins + 10
        prefs.edit()
            .putString("ads_date", todayKey())
            .putInt("ads_count", nextAds)
            .putInt("coins", nextCoins)
            .apply()
        return nextCoins to nextAds
    }

    fun claimDailyBonus(currentCoins: Int, streakDay: Int): Int {
        val reward = streakDay * 5
        val nextCoins = currentCoins + reward
        prefs.edit()
            .putString("bonus_last_claim", todayKey())
            .putInt("bonus_streak", streakDay)
            .putInt("coins", nextCoins)
            .apply()
        return nextCoins
    }

    fun saveBoosterState(type: BoosterType, level: Int, charges: Int) {
        prefs.edit()
            .putInt("booster_lvl_${type.id}", level)
            .putInt("booster_chg_${type.id}", charges.coerceAtLeast(0))
            .apply()
    }

    fun maxAllowedBoosterLevelForTitle(playerCredits: Int): Int {
        val level = ProgressionSystem.calculateLevel(playerCredits)
        val titleOrdinal = BazaarTitle.fromLevel(level).ordinal
        // 5 BazaarTitle tiers -> each title tier unlocks +2 booster upgrade levels (up to 10)
        return ((titleOrdinal + 1) * 2).coerceIn(2, 10)
    }
}


data class LoanOffer(
    val principalCoins: Int = 500,
    val repayCoins: Int = 600,
    val durationLabel: String = "5 دست بازی (موقت)",
    val noteFa: String = "شرایط وام متغیر است و به‌زودی نهایی می‌شود"
)


data class ActiveLoan(
    val principalCoins: Int,
    val repayCoins: Int,
    val takenAtMs: Long,
    val dueAtMs: Long,
    val lastPenaltyDayApplied: Int = 0
)

fun calculateLoanOffer(principalCoins: Int): LoanOffer {
    val cleanPrincipal = principalCoins.coerceAtLeast(0)
    val repay = (cleanPrincipal * 1.20f).toInt()
    return LoanOffer(
        principalCoins = cleanPrincipal,
        repayCoins = repay,
        durationLabel = "7 روز واقعی (یک هفته)",
        noteFa = "هر روز تأخیر = 10٪ کسر از اعتبار"
    )
}

class LoanStore(context: android.content.Context) {
    private val prefs = context.getSharedPreferences("hojreh_loan_v1", android.content.Context.MODE_PRIVATE)
    private val oneDayMs = 24L * 60L * 60L * 1000L
    private val sevenDaysMs = 7L * oneDayMs

    fun loadActiveLoan(): ActiveLoan? {
        val principal = prefs.getInt("principal", 0)
        if (principal <= 0) return null
        return ActiveLoan(
            principalCoins = principal,
            repayCoins = prefs.getInt("repay", 0),
            takenAtMs = prefs.getLong("taken_at", 0L),
            dueAtMs = prefs.getLong("due_at", 0L),
            lastPenaltyDayApplied = prefs.getInt("last_penalty_day", 0)
        )
    }

    fun saveNewLoan(offer: LoanOffer): ActiveLoan {
        val now = System.currentTimeMillis()
        val loan = ActiveLoan(
            principalCoins = offer.principalCoins,
            repayCoins = offer.repayCoins,
            takenAtMs = now,
            dueAtMs = now + sevenDaysMs,
            lastPenaltyDayApplied = 0
        )
        prefs.edit()
            .putInt("principal", loan.principalCoins)
            .putInt("repay", loan.repayCoins)
            .putLong("taken_at", loan.takenAtMs)
            .putLong("due_at", loan.dueAtMs)
            .putInt("last_penalty_day", 0)
            .apply()
        return loan
    }

    fun clearLoan() {
        prefs.edit().clear().apply()
    }

    /**
     * Deducts 10% of the player's current credits for each full overdue calendar day after day 7.
     * Returns (updatedCredits, updatedLoan, daysPenalizedNow).
     */
    fun applyOverduePenaltyIfNeeded(currentCredits: Int): Triple<Int, ActiveLoan?, Int> {
        val loan = loadActiveLoan() ?: return Triple(currentCredits, null, 0)
        val now = System.currentTimeMillis()
        if (now <= loan.dueAtMs) return Triple(currentCredits, loan, 0)

        val overdueDays = ((now - loan.dueAtMs) / oneDayMs).toInt().coerceAtLeast(0)
        val unappliedDays = overdueDays - loan.lastPenaltyDayApplied
        if (unappliedDays <= 0) return Triple(currentCredits, loan, 0)

        var newCredits = currentCredits.toDouble()
        repeat(unappliedDays) {
            newCredits *= 0.90
        }
        val finalCredits = newCredits.toInt().coerceAtLeast(0)
        val updatedLoan = loan.copy(lastPenaltyDayApplied = overdueDays)
        prefs.edit().putInt("last_penalty_day", overdueDays).apply()
        return Triple(finalCredits, updatedLoan, unappliedDays)
    }
}
