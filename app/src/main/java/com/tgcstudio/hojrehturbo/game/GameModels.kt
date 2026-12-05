package com.tgcstudio.hojrehturbo.game

enum class FruitTier(val maxDropsPerSession: Int, val points: Int, val creditValue: Int) {
    // 3 Heavy * 10 = 30 max | 5 Medium * 5 = 25 max | 6 Small * 2 = 12 max -> Session hard-capped at 50 Credits
    HEAVY(maxDropsPerSession = 1, points = 5, creditValue = 10),
    MEDIUM(maxDropsPerSession = 2, points = 3, creditValue = 5),
    SMALL(maxDropsPerSession = 4, points = 1, creditValue = 2)
}

enum class FruitType(val baseName: String, val tier: FruitTier) {
    WATERMELON("watermelon", FruitTier.HEAVY),
    CANTALOUPE("cantaloupe", FruitTier.HEAVY),
    PUMPKIN("pumpkin", FruitTier.HEAVY),

    APPLE("apple", FruitTier.MEDIUM),
    ORANGE("orange", FruitTier.MEDIUM),
    POMEGRANATE("pomegranate", FruitTier.MEDIUM),
    BANANA("banana", FruitTier.MEDIUM),
    PLUM("plum", FruitTier.MEDIUM),

    CHERRY("cherry", FruitTier.SMALL),
    FIG("fig", FruitTier.SMALL),
    GRAPES("grapes", FruitTier.SMALL),
    GOJEH_SABZ("gojeh_sabz", FruitTier.SMALL),
    CHAGHALEH("chaghaleh", FruitTier.SMALL),
    TOMATO("tomato", FruitTier.SMALL)
}

enum class PlayerGender { MALE, FEMALE }

enum class BazaarTitle(
    val minLevel: Int,
    val maxLevel: Int,
    val maleTitle: String,
    val femaleTitle: String
) {
    NO_AMOOZ(1, 4, "نو آموز", "نو آموزه"),
    SHAGERD(5, 9, "شاگرد", "بانو شاگرد"),
    PADOU(10, 14, "پادو", "همیار حجره"),
    SHAGERD_HAJEB(15, 24, "شاگرد حاجب", "شاگرده حاجب"),
    OSTAD_KAR(25, 44, "استاد کار", "استاد کار بانو"),
    HOJREH_DAR(45, 69, "حجره دار", "حجره دار بانو"),
    HAJEB(70, 99, "حاجب", "بانو حاجب"),
    RAEES_SENF(100, 139, "رییس صنف", "بانو رییس"),
    PISHKESVAT(140, 239, "پیش کسوت صنف", "بانوی پیش کسوت"),
    KALANTAR(240, 240, "کلانتر بازار", "بانو کلانتر");

    fun getTitle(gender: PlayerGender): String =
        if (gender == PlayerGender.MALE) maleTitle else femaleTitle

    companion object {
        fun fromLevel(level: Int): BazaarTitle {
            val clamped = level.coerceIn(1, 240)
            return entries.lastOrNull { clamped >= it.minLevel } ?: NO_AMOOZ
        }
    }
}

object ProgressionSystem {
    private const val CREDITS_TO_REACH_100 = 99 * 250
    private const val MAX_CREDITS = CREDITS_TO_REACH_100 + (140 * 500)

    fun calculateLevel(totalCredits: Int): Int {
        val credits = totalCredits.coerceIn(0, MAX_CREDITS)
        return if (credits < CREDITS_TO_REACH_100) {
            1 + (credits / 250)
        } else {
            100 + ((credits - CREDITS_TO_REACH_100) / 500)
        }.coerceIn(1, 240)
    }

    fun creditsIntoCurrentLevel(totalCredits: Int): Int {
        val level = calculateLevel(totalCredits)
        if (level >= 240) return 500
        return if (level < 100) {
            totalCredits - ((level - 1) * 250)
        } else {
            totalCredits - CREDITS_TO_REACH_100 - ((level - 100) * 500)
        }
    }

    fun creditsRequiredForNextLevel(level: Int): Int = if (level < 100) 250 else 500
}

data class FallingFruit(
    val id: Long,
    val type: FruitType,
    val isRotten: Boolean,
    val xFraction: Float,
    val yFraction: Float,
    val speed: Float
)

data class PlayerState(
    val name: String,
    val isBot: Boolean,
    val score: Int = 0,
    val rottenCapacity: Int = 0,
    val maxCapacity: Int = 100
) {
    val isEliminated: Boolean get() = rottenCapacity >= maxCapacity
}
