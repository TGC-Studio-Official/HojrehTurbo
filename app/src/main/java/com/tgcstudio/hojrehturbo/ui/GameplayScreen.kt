package com.tgcstudio.hojrehturbo.ui

import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tgcstudio.hojrehturbo.game.*
import com.tgcstudio.hojrehturbo.network.MatchTransport
import kotlinx.coroutines.delay
import kotlin.random.Random

data class ThrownProjectile(
    val id: Long,
    val assetName: String,
    val startX: Float,
    val startY: Float,
    val targetX: Float,
    val targetY: Float
)

data class ScorePopup(
    val id: Long,
    val label: String,
    val color: Color,
    val xFraction: Float,
    val yFraction: Float
)

data class FallingCheque(
    val id: Long,
    val xFraction: Float,
    val yFraction: Float,
    val speed: Float
)

@Composable
fun GameplayScreen(
    isBotMatch: Boolean,
    isTwoPlayerTest: Boolean = false,
    transport: MatchTransport?,
    totalCredits: Int,
    gender: PlayerGender,
    economy: GameEconomyState,
    incomingOpponentState: Triple<Int, Int, Int>?,
    incomingOpponentBooster: String,
    incomingRottenTick: Int,
    onSellFruitsAndExit: (earnedCredits: Int, earnedCoins: Int, matchScore: Int) -> Unit
) {
    val context = LocalContext.current
    val cleanFrames = remember { sliceSpriteSheet(context, "shagerd_clean", cols = 6, rows = 4, totalFrames = 24) }
    val broomFrames = remember { sliceSpriteSheet(context, "shagerd_broom", cols = 6, rows = 4, totalFrames = 24) }

    val maxRottenCap = 200
    val playerLevel = ProgressionSystem.calculateLevel(totalCredits)
    val playerTitle = BazaarTitle.fromLevel(playerLevel).getTitle(gender)

    var me by remember {
        mutableStateOf(PlayerState(economy.displayName, isBot = false, maxCapacity = maxRottenCap))
    }
    var leftEnemy by remember {
        mutableStateOf(
            PlayerState(
                if (isBotMatch && !isTwoPlayerTest) "میرزا (ربات)" else "حریف 1",
                isBot = isBotMatch && !isTwoPlayerTest,
                maxCapacity = maxRottenCap
            )
        )
    }
    var rightEnemy by remember {
        mutableStateOf(
            if (isTwoPlayerTest) PlayerState("خالی", isBot = true, rottenCapacity = maxRottenCap, maxCapacity = maxRottenCap)
            else PlayerState(if (isBotMatch) "کریم (ربات)" else "حریف 2", isBot = isBotMatch, maxCapacity = maxRottenCap)
        )
    }

    // Active booster timers (remaining ms) & one-time match use flags
    val activeBoosterRemainingMs = remember { mutableStateMapOf<BoosterType, Long>() }
    val usedBoostersInMatch = remember { mutableStateMapOf<BoosterType, Boolean>() }
    var leftEnemyBoosterId by remember { mutableStateOf("") }
    var rightEnemyBoosterId by remember { mutableStateOf("") }

    val spawnCounts = remember { mutableStateMapOf<FruitType, Int>() }
    val gatheredBasket = remember { mutableStateMapOf<FruitType, Int>() }

    var fruits by remember { mutableStateOf(listOf<FallingFruit>()) }
    var cheques by remember { mutableStateOf(listOf<FallingCheque>()) }
    var projectiles by remember { mutableStateOf(listOf<ThrownProjectile>()) }
    var scorePopups by remember { mutableStateOf(listOf<ScorePopup>()) }
    var earnedMatchCoins by remember { mutableStateOf(0) }
    var elapsedSeconds by remember { mutableStateOf(0) }
    var nextId by remember { mutableStateOf(1L) }
    var shagerdAnimTick by remember { mutableStateOf(0) }
    val sfxTone = remember {
        try { ToneGenerator(AudioManager.STREAM_MUSIC, (economy.sfxVolume * 100).toInt().coerceIn(0, 100)) } catch (_: Exception) { null }
    }
    DisposableEffect(Unit) {
        val bgmId = context.resources.getIdentifier("bgm_gameplay", "raw", context.packageName)
            .takeIf { it != 0 } ?: context.resources.getIdentifier("bgm_main_menu", "raw", context.packageName)
        val mp = if (bgmId != 0 && economy.musicEnabled) {
            MediaPlayer.create(context, bgmId)?.apply {
                isLooping = true
                setVolume(economy.musicVolume, economy.musicVolume)
                start()
            }
        } else null
        onDispose {
            try { mp?.stop(); mp?.release() } catch (_: Exception) {}
            try { sfxTone?.release() } catch (_: Exception) {}
        }
    }

    val broomThreshold = 80
    val isBrooming = me.rottenCapacity >= broomThreshold

    val meEliminated = me.rottenCapacity >= maxRottenCap
    val leftEliminated = leftEnemy.rottenCapacity >= maxRottenCap
    val rightEliminated = rightEnemy.rottenCapacity >= maxRottenCap

    LaunchedEffect(incomingOpponentState, incomingOpponentBooster) {
        incomingOpponentState?.let { (enemyIdx, score, rotten) ->
            if (isTwoPlayerTest || enemyIdx == 0) {
                leftEnemy = leftEnemy.copy(score = score, rottenCapacity = rotten.coerceAtMost(maxRottenCap))
                leftEnemyBoosterId = incomingOpponentBooster
            } else {
                rightEnemy = rightEnemy.copy(score = score, rottenCapacity = rotten.coerceAtMost(maxRottenCap))
                rightEnemyBoosterId = incomingOpponentBooster
            }
        }
    }

    LaunchedEffect(incomingRottenTick) {
        if (incomingRottenTick > 0 && !meEliminated) {
            // Shield booster blocks incoming rotten fruit attacks!
            if ((activeBoosterRemainingMs[BoosterType.SHIELD] ?: 0L) > 0L) {
                scorePopups = scorePopups + ScorePopup(nextId++, "سپر محافظ! 🛡️", Color(0xFF69F0AE), 0.50f, 0.72f)
            } else {
                val randomRotten = "fruit_${FruitType.entries.random().baseName}_rotten"
                projectiles = projectiles + ThrownProjectile(
                    id = nextId++,
                    assetName = randomRotten,
                    startX = 0.22f,
                    startY = 0.08f,
                    targetX = 0.50f,
                    targetY = 0.84f
                )
                me = me.copy(rottenCapacity = (me.rottenCapacity + 14).coerceAtMost(maxRottenCap))
                transport?.sendScoreUpdate(me.score, me.rottenCapacity, activeBoosterRemainingMs.keys.firstOrNull()?.id ?: "")
            }
        }
    }

    val sessionCreditCap = 100
    val sessionCreditValue = gatheredBasket.entries.sumOf { (type, count) ->
        type.tier.creditValue * count
    }.coerceAtMost(sessionCreditCap)

    // Last-Survivor Match End Logic:
    // Match ends only when:
    // 1) All players are eliminated, OR
    // 2) Only 1 survivor remains alive (last survivor wins!), OR
    // 3) Survivor reaches the 100-credit basket cap
    val activeSurvivors = listOf(!meEliminated, !leftEliminated, !rightEliminated).count { it }
    val matchOverReason = remember(meEliminated, leftEliminated, rightEliminated, activeSurvivors, sessionCreditValue) {
        when {
            activeSurvivors == 0 -> "پایان رقابت! همه حجره‌ها پر شدند"
            activeSurvivors == 1 && !meEliminated -> "پیروزی! شما آخرین بازمانده بازار شدید!"
            activeSurvivors == 1 && meEliminated -> "حجره شما پر شد! نفر آخر برنده شد"
            sessionCreditValue >= sessionCreditCap -> "پایان دست! سبد پر شد (سقف 100 اعتبار)"
            else -> null
        }
    }

    LaunchedEffect(matchOverReason) {
        var tick = 0
        while (matchOverReason == null) {
            delay(33L)
            tick++
            if (tick % 3 == 0) shagerdAnimTick++
            if (tick % 30 == 0) elapsedSeconds++

            // Tick down active boosters
            val expired = mutableListOf<BoosterType>()
            activeBoosterRemainingMs.forEach { (bType, rem) ->
                val nextRem = rem - 33L
                if (nextRem <= 0L) expired.add(bType)
                else activeBoosterRemainingMs[bType] = nextRem
            }
            expired.forEach { activeBoosterRemainingMs.remove(it) }

            val restActive = (activeBoosterRemainingMs[BoosterType.REST] ?: 0L) > 0L
            val speedActive = (activeBoosterRemainingMs[BoosterType.SPEED] ?: 0L) > 0L
            val moneyActive = (activeBoosterRemainingMs[BoosterType.MONEY] ?: 0L) > 0L
            val valueActive = (activeBoosterRemainingMs[BoosterType.VALUE] ?: 0L) > 0L
            val shieldActive = (activeBoosterRemainingMs[BoosterType.SHIELD] ?: 0L) > 0L

            if (!meEliminated) {
                // Broom sweeps away rotten buildup at Stage 2+ (80/200)
                if (tick % 45 == 0 && me.rottenCapacity >= broomThreshold) {
                    me = me.copy(rottenCapacity = (me.rottenCapacity - 6).coerceAtLeast(0))
                    transport?.sendScoreUpdate(me.score, me.rottenCapacity, activeBoosterRemainingMs.keys.firstOrNull()?.id ?: "")
                }

                val baseSpeedMultiplier = 1f + (elapsedSeconds / 16f) * 0.30f
                val speedMultiplier = if (speedActive) baseSpeedMultiplier * 0.45f else baseSpeedMultiplier
                val spawnInterval = (24 - (elapsedSeconds / 8)).coerceAtLeast(9)

                if (tick % spawnInterval == 0) {
                    val rotten = Random.nextFloat() < 0.65f
                    val availableGoodTypes = FruitType.entries.filter {
                        (spawnCounts[it] ?: 0) < it.tier.maxDropsPerSession
                    }

                    val chosenType = if (!rotten && availableGoodTypes.isNotEmpty()) {
                        val selected = availableGoodTypes.random()
                        spawnCounts[selected] = (spawnCounts[selected] ?: 0) + 1
                        selected
                    } else {
                        FruitType.entries.random()
                    }

                    val finalRotten = if (availableGoodTypes.isEmpty()) true else rotten

                    fruits = fruits + FallingFruit(
                        id = nextId++,
                        type = chosenType,
                        isRotten = finalRotten,
                        xFraction = Random.nextFloat() * 0.74f + 0.13f,
                        yFraction = 0.05f,
                        speed = 0.012f * speedMultiplier
                    )
                }

                // Money Booster spawns frequent +10 coin cheques!
                if (moneyActive && tick % 12 == 0) {
                    cheques = cheques + FallingCheque(
                        id = nextId++,
                        xFraction = Random.nextFloat() * 0.74f + 0.13f,
                        yFraction = 0.05f,
                        speed = 0.011f
                    )
                }

                // Rest Booster automatically gathers healthy fruits mid-air!
                if (restActive) {
                    val autoGathered = fruits.filter { !it.isRotten && it.yFraction >= 0.35f }
                    if (autoGathered.isNotEmpty()) {
                        var bonusPts = 0
                        autoGathered.forEach { gf ->
                            val mult = if (valueActive) 2 else 1
                            bonusPts += gf.type.tier.points * mult
                            gatheredBasket[gf.type] = (gatheredBasket[gf.type] ?: 0) + mult
                            scorePopups = scorePopups + ScorePopup(
                                nextId++,
                                "+${(gf.type.tier.points * mult).toPersianDigits()}",
                                Color(0xFF69F0AE),
                                gf.xFraction,
                                gf.yFraction
                            )
                        }
                        me = me.copy(score = me.score + bonusPts)
                        fruits = fruits.filterNot { f -> autoGathered.any { it.id == f.id } }
                    }
                }

                var addedRotten = 0
                fruits = fruits.mapNotNull { f ->
                    val newY = f.yFraction + f.speed
                    if (newY >= 0.86f) {
                        if (f.isRotten && !shieldActive) addedRotten += 14
                        null
                    } else {
                        f.copy(yFraction = newY)
                    }
                }

                cheques = cheques.mapNotNull { c ->
                    val newY = c.yFraction + c.speed
                    if (newY >= 0.86f) null else c.copy(yFraction = newY)
                }

                if (addedRotten > 0) {
                    me = me.copy(rottenCapacity = (me.rottenCapacity + addedRotten).coerceAtMost(maxRottenCap))
                    transport?.sendScoreUpdate(me.score, me.rottenCapacity, activeBoosterRemainingMs.keys.firstOrNull()?.id ?: "")
                }
            }

            // Bot simulation continues until only 1 survivor remains
            if (isBotMatch && !isTwoPlayerTest && tick % 24 == 0) {
                if (!leftEliminated) {
                    if (Random.nextFloat() < 0.04f && leftEnemyBoosterId.isEmpty()) leftEnemyBoosterId = BoosterType.entries.filter { playerLevel >= it.minPlayerLevel }.random().id
                    leftEnemy = leftEnemy.copy(
                        score = leftEnemy.score + if (tick % 48 == 0) Random.nextInt(1, 4) else 0,
                        rottenCapacity = (leftEnemy.rottenCapacity + Random.nextInt(2, 7)).coerceAtMost(maxRottenCap)
                    )
                    if (Random.nextFloat() < 0.16f) {
                        val randomRotten = "fruit_${FruitType.entries.random().baseName}_rotten"
                        if (!meEliminated && (rightEliminated || Random.nextBoolean())) {
                            projectiles = projectiles + ThrownProjectile(nextId++, randomRotten, 0.18f, 0.08f, 0.50f, 0.84f)
                            if (!shieldActive) {
                                me = me.copy(rottenCapacity = (me.rottenCapacity + 9).coerceAtMost(maxRottenCap))
                            }
                        } else {
                            projectiles = projectiles + ThrownProjectile(nextId++, randomRotten, 0.18f, 0.08f, 0.82f, 0.08f)
                            rightEnemy = rightEnemy.copy(rottenCapacity = (rightEnemy.rottenCapacity + 11).coerceAtMost(maxRottenCap))
                        }
                    }
                }
                if (!rightEliminated) {
                    if (Random.nextFloat() < 0.04f && rightEnemyBoosterId.isEmpty()) rightEnemyBoosterId = BoosterType.entries.filter { playerLevel >= it.minPlayerLevel }.random().id
                    rightEnemy = rightEnemy.copy(
                        score = rightEnemy.score + if (tick % 48 == 0) Random.nextInt(1, 4) else 0,
                        rottenCapacity = (rightEnemy.rottenCapacity + Random.nextInt(2, 7)).coerceAtMost(maxRottenCap)
                    )
                    if (Random.nextFloat() < 0.16f) {
                        val randomRotten = "fruit_${FruitType.entries.random().baseName}_rotten"
                        if (!meEliminated && (leftEliminated || Random.nextBoolean())) {
                            projectiles = projectiles + ThrownProjectile(nextId++, randomRotten, 0.82f, 0.08f, 0.50f, 0.84f)
                            if (!shieldActive) {
                                me = me.copy(rottenCapacity = (me.rottenCapacity + 9).coerceAtMost(maxRottenCap))
                            }
                        } else if (!leftEliminated) {
                    if (Random.nextFloat() < 0.04f && leftEnemyBoosterId.isEmpty()) leftEnemyBoosterId = BoosterType.entries.filter { playerLevel >= it.minPlayerLevel }.random().id
                            projectiles = projectiles + ThrownProjectile(nextId++, randomRotten, 0.82f, 0.08f, 0.18f, 0.08f)
                            leftEnemy = leftEnemy.copy(rottenCapacity = (leftEnemy.rottenCapacity + 11).coerceAtMost(maxRottenCap))
                        }
                    }
                }
            }
        }
    }

    val myAvatarRes = if (economy.avatarIndex == 0) "ic_avatar_default" else "ic_avatar_${economy.avatarIndex}"

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(Color(0xFF1E130C))) {
        val screenWidth = maxWidth
        val screenHeight = maxHeight

        AssetImage(name = "bg_gameplay", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)

        // Top HUD with Active Booster Badges under Avatars
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PlayerHudCard(
                player = leftEnemy,
                maxRottenCap = maxRottenCap,
                avatarAsset = "ic_avatar_1",
                activeBoosterId = leftEnemyBoosterId,
                modifier = Modifier.weight(1f),
                accent = Color(0xFFE57373)
            )
            PlayerHudCard(
                player = me,
                maxRottenCap = maxRottenCap,
                avatarAsset = myAvatarRes,
                activeBoosterId = activeBoosterRemainingMs.keys.firstOrNull()?.id ?: "",
                modifier = Modifier.weight(1.2f),
                accent = Color(0xFFFFD54F),
                extraInfo = "${sessionCreditValue.toPersianDigits()}/${sessionCreditCap.toPersianDigits()}"
            )
            if (!isTwoPlayerTest) {
                PlayerHudCard(
                    player = rightEnemy,
                    maxRottenCap = maxRottenCap,
                    avatarAsset = "ic_avatar_2",
                    activeBoosterId = rightEnemyBoosterId,
                    modifier = Modifier.weight(1f),
                    accent = Color(0xFF64B5F6)
                )
            }
        }

        val decalLevel = ((me.rottenCapacity / 40) + 1).coerceIn(1, 5)
        if (me.rottenCapacity > 0) {
            AssetImage(
                name = "decal_splat_$decalLevel",
                modifier = Modifier.align(Alignment.BottomCenter).size(105.dp).padding(bottom = 64.dp)
            )
        }

        if (isBrooming) {
            val broomMod = Modifier
                .align(Alignment.BottomCenter)
                .offset(x = (-18).dp)
                .size(165.dp)
                .padding(bottom = 60.dp)
            if (broomFrames.isNotEmpty()) {
                Image(
                    bitmap = broomFrames[shagerdAnimTick % broomFrames.size],
                    contentDescription = "shagerd_broom",
                    modifier = broomMod,
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.High
                )
            } else {
                AssetImage(name = "shagerd_lvl1_ouch", modifier = broomMod, fallbackLabel = "جارو")
            }
        } else {
            val cleanMod = Modifier
                .align(Alignment.Center)
                .offset(y = 28.dp)
                .size(150.dp)
            if (cleanFrames.isNotEmpty()) {
                Image(
                    bitmap = cleanFrames[shagerdAnimTick % cleanFrames.size],
                    contentDescription = "shagerd_clean",
                    modifier = cleanMod,
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.High
                )
            } else {
                AssetImage(name = "shagerd_lvl1_idle", modifier = cleanMod, fallbackLabel = "شاگرد")
            }
        }

        // In-Game Booster Activation Bar along the bottom edge
        val unlockedBoosters = BoosterType.entries.filter { (economy.boosterLevels[it] ?: 0) > 0 }
        if (unlockedBoosters.isNotEmpty() && !meEliminated) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xDD123C3E))
                    .border(1.5.dp, Color(0xFFD99B52), RoundedCornerShape(16.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                unlockedBoosters.forEach { b ->
                    val bLvl = economy.boosterLevels[b] ?: 1
                    val alreadyUsed = usedBoostersInMatch[b] == true
                    val remMs = activeBoosterRemainingMs[b] ?: 0L
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (remMs > 0L) Color(0x88FFD54F) else Color(0x660A1D1F))
                            .border(
                                1.5.dp,
                                if (remMs > 0L) Color(0xFFFFEA00) else if (alreadyUsed) Color.Gray else Color(0xFFD99B52),
                                CircleShape
                            )
                            .alpha(if (alreadyUsed && remMs <= 0L) 0.4f else 1f)
                            .then(
                                if (!alreadyUsed) Modifier.clickable {
                                    usedBoostersInMatch[b] = true
                                    activeBoosterRemainingMs[b] = (b.durationForLevel(bLvl) * 1000L).toLong()
                                    transport?.sendScoreUpdate(me.score, me.rottenCapacity, b.id)
                                } else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        AssetImage(name = b.iconName, modifier = Modifier.size(32.dp), fallbackLabel = b.fallbackEmoji)
                        if (remMs > 0L) {
                            Text(
                                text = "${((remMs / 1000) + 1).toPersianDigits()} ث",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .background(Color(0xAA000000), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 3.dp)
                            )
                        }
                    }
                }
            }
        }

        // Falling Bank Cheques (Money Booster: +10 coins each)
        cheques.forEach { cheque ->
            Box(
                modifier = Modifier
                    .absoluteOffset(x = screenWidth * cheque.xFraction - 28.dp, y = screenHeight * cheque.yFraction)
                    .size(56.dp)
                    .clickable {
                        earnedMatchCoins += 10
                        scorePopups = scorePopups + ScorePopup(
                            nextId++,
                            "+10 سکه",
                            Color(0xFF69F0AE),
                            cheque.xFraction,
                            cheque.yFraction
                        )
                        cheques = cheques.filterNot { it.id == cheque.id }
                    },
                contentAlignment = Alignment.Center
            ) {
                AssetImage(name = "ic_cheque", modifier = Modifier.fillMaxSize(), fallbackLabel = "💵+10")
            }
        }

        // Falling Fruits
        if (!meEliminated) {
            fruits.forEach { fruit ->
                val assetName = "fruit_${fruit.type.baseName}_${if (fruit.isRotten) "rotten" else "good"}"
                val valueActive = (activeBoosterRemainingMs[BoosterType.VALUE] ?: 0L) > 0L
                val shieldActive = (activeBoosterRemainingMs[BoosterType.SHIELD] ?: 0L) > 0L

                Box(
                    modifier = Modifier
                        .absoluteOffset(x = screenWidth * fruit.xFraction - 32.dp, y = screenHeight * fruit.yFraction)
                        .size(64.dp)
                        .clickable {
                            if (!fruit.isRotten) {
                                val mult = if (valueActive) 2 else 1
                                val earnedPts = fruit.type.tier.points * mult
                                me = me.copy(score = me.score + earnedPts)
                                gatheredBasket[fruit.type] = (gatheredBasket[fruit.type] ?: 0) + mult
                                scorePopups = scorePopups + ScorePopup(
                                    id = nextId++,
                                    label = "+${earnedPts.toPersianDigits()}",
                                    color = if (valueActive) Color(0xFF69F0AE) else Color(0xFFFFEA00),
                                    xFraction = fruit.xFraction,
                                    yFraction = fruit.yFraction
                                )
                            } else if (!shieldActive) {
                                me = me.copy(rottenCapacity = (me.rottenCapacity + 12).coerceAtMost(maxRottenCap))
                            }
                            transport?.sendScoreUpdate(me.score, me.rottenCapacity, activeBoosterRemainingMs.keys.firstOrNull()?.id ?: "")
                            fruits = fruits.filterNot { it.id == fruit.id }
                        }
                        .pointerInput(fruit.id) {
                            detectHorizontalDragGestures { _, dragAmount ->
                                if (fruit.isRotten) {
                                    if (dragAmount < -15f) {
                                        projectiles = projectiles + ThrownProjectile(
                                            id = nextId++,
                                            assetName = assetName,
                                            startX = fruit.xFraction,
                                            startY = fruit.yFraction,
                                            targetX = 0.18f,
                                            targetY = 0.06f
                                        )
                                        leftEnemy = leftEnemy.copy(rottenCapacity = (leftEnemy.rottenCapacity + 14).coerceAtMost(maxRottenCap))
                                        transport?.sendThrowRotten(0)
                                        fruits = fruits.filterNot { it.id == fruit.id }
                                    } else if (dragAmount > 15f) {
                                        val targetIdx = if (isTwoPlayerTest) 0 else 1
                                        val targetX = if (isTwoPlayerTest) 0.18f else 0.82f
                                        if (isTwoPlayerTest) {
                                            projectiles = projectiles + ThrownProjectile(
                                                id = nextId++,
                                                assetName = assetName,
                                                startX = fruit.xFraction,
                                                startY = fruit.yFraction,
                                                targetX = targetX,
                                                targetY = 0.06f
                                            )
                                            leftEnemy = leftEnemy.copy(rottenCapacity = (leftEnemy.rottenCapacity + 14).coerceAtMost(maxRottenCap))
                                            transport?.sendThrowRotten(targetIdx)
                                            fruits = fruits.filterNot { it.id == fruit.id }
                                        } else {
                                            projectiles = projectiles + ThrownProjectile(
                                                id = nextId++,
                                                assetName = assetName,
                                                startX = fruit.xFraction,
                                                startY = fruit.yFraction,
                                                targetX = targetX,
                                                targetY = 0.06f
                                            )
                                            rightEnemy = rightEnemy.copy(rottenCapacity = (rightEnemy.rottenCapacity + 14).coerceAtMost(maxRottenCap))
                                            transport?.sendThrowRotten(targetIdx)
                                            fruits = fruits.filterNot { it.id == fruit.id }
                                        }
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AssetImage(
                        name = assetName,
                        modifier = Modifier.fillMaxSize(),
                        fallbackLabel = if (fruit.isRotten) "🤢" else "+${fruit.type.tier.points}"
                    )
                }
            }
        } else if (matchOverReason == null) {
            // Spectator banner while remaining opponents finish the match
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xDD183F42))
                    .border(2.dp, Color(0xFFFF5252), RoundedCornerShape(16.dp))
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "حجره شما پر شد! در انتظار پایان رقابت بقیه...",
                    color = Color(0xFFFFCDD2),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }

        scorePopups.forEach { popup ->
            key(popup.id) {
                val anim = remember { Animatable(0f) }
                LaunchedEffect(popup.id) {
                    anim.animateTo(1f, animationSpec = tween(durationMillis = 650))
                    scorePopups = scorePopups.filterNot { it.id == popup.id }
                }
                val t = anim.value
                val floatY = (popup.yFraction - 0.08f * t).coerceAtLeast(0.02f)
                val fadeAlpha = (1f - t).coerceIn(0f, 1f)

                Text(
                    text = popup.label,
                    color = popup.color,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .absoluteOffset(x = screenWidth * popup.xFraction - 18.dp, y = screenHeight * floatY)
                        .alpha(fadeAlpha)
                )
            }
        }

        projectiles.forEach { proj ->
            key(proj.id) {
                val progress = remember { Animatable(0f) }
                LaunchedEffect(proj.id) {
                    progress.animateTo(1f, animationSpec = tween(durationMillis = 360))
                    projectiles = projectiles.filterNot { it.id == proj.id }
                }
                val t = progress.value
                val curX = proj.startX + (proj.targetX - proj.startX) * t
                val arcLift = -0.10f * (4f * t * (1f - t))
                val curY = proj.startY + (proj.targetY - proj.startY) * t + arcLift
                val curScale = 1.15f - (0.45f * t)
                val curRotation = t * 540f

                Box(
                    modifier = Modifier
                        .absoluteOffset(x = screenWidth * curX - 28.dp, y = screenHeight * curY)
                        .size(56.dp)
                        .scale(curScale)
                        .rotate(curRotation)
                ) {
                    AssetImage(name = proj.assetName, modifier = Modifier.fillMaxSize())
                }
            }
        }

        // End-of-Match Full Podium (2 or 3 Players with Avatar, Title, Survivor Status & Score)
        if (matchOverReason != null) {
            val projectedCredits = totalCredits + sessionCreditValue
            val oldLevel = ProgressionSystem.calculateLevel(totalCredits)
            val newLevel = ProgressionSystem.calculateLevel(projectedCredits)
            val newTitle = BazaarTitle.fromLevel(newLevel).getTitle(gender)

            data class PodiumEntry(
                val name: String,
                val title: String,
                val avatarAsset: String,
                val score: Int,
                val rottenPct: Int,
                val survived: Boolean
            )

            val allParticipants = buildList {
                add(PodiumEntry(me.name, playerTitle, myAvatarRes, me.score, (me.rottenCapacity * 100) / maxRottenCap, !meEliminated))
                add(PodiumEntry(leftEnemy.name, "حجره‌دار بازار", "ic_avatar_1", leftEnemy.score, (leftEnemy.rottenCapacity * 100) / maxRottenCap, !leftEliminated))
                if (!isTwoPlayerTest) {
                    add(PodiumEntry(rightEnemy.name, "تاجر بازار", "ic_avatar_2", rightEnemy.score, (rightEnemy.rottenCapacity * 100) / maxRottenCap, !rightEliminated))
                }
            }.sortedWith(compareByDescending<PodiumEntry> { it.survived }.thenBy { it.rottenPct }.thenByDescending { it.score })

            Box(
                modifier = Modifier.fillMaxSize().background(Color(0xE6000000)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.90f)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF144B4E))
                        .border(2.dp, Color(0xFFD99B52), RoundedCornerShape(22.dp))
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(matchOverReason, color = Color(0xFFFFD54F), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))

                    allParticipants.forEachIndexed { idx, entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (idx == 0) Color(0x44FFD54F) else Color(0x33000000))
                                .border(1.dp, if (idx == 0) Color(0xFFFFD54F) else Color(0x33FFFFFF), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "#${(idx + 1).toPersianDigits()}",
                                color = if (idx == 0) Color(0xFFFFD54F) else Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp
                            )
                            Spacer(Modifier.width(8.dp))
                            AssetImage(name = entry.avatarAsset, modifier = Modifier.size(36.dp), fallbackLabel = "👤")
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(
                                    text = if (entry.survived) "برنده (حجره سالم - گندیدگی ${entry.rottenPct.toPersianDigits()}٪)"
                                    else "حذف شد (حجره پر شد - 100٪)",
                                    color = if (entry.survived) Color(0xFF69F0AE) else Color(0xFFFF8A80),
                                    fontSize = 11.sp
                                )
                            }
                            Text(
                                text = "${entry.score.toPersianDigits()} امتیاز",
                                color = Color(0xFFFFE082),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = if (newLevel > oldLevel) "ارتقای سطح! سطح ${oldLevel.toPersianDigits()} ← سطح ${newLevel.toPersianDigits()} ($newTitle)"
                        else "مقام فعلی: $newTitle (سطح ${newLevel.toPersianDigits()})",
                        color = Color(0xFFFFD54F),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (earnedMatchCoins > 0) {
                        Text("چک‌های جمع‌شده: +${earnedMatchCoins.toPersianDigits()} سکه", color = Color(0xFF69F0AE), fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = { onSellFruitsAndExit(sessionCreditValue, earnedMatchCoins, me.score) }) {
                        Text("فروش میوه‌ها (+${sessionCreditValue.toPersianDigits()} اعتبار)")
                    }
                }
            }
        }
    }
}

@Composable
fun PlayerHudCard(
    player: PlayerState,
    maxRottenCap: Int,
    avatarAsset: String,
    activeBoosterId: String,
    modifier: Modifier = Modifier,
    accent: Color,
    extraInfo: String = ""
) {
    val activeBooster = remember(activeBoosterId) {
        BoosterType.entries.find { it.id == activeBoosterId }
    }

    val isFull = player.rottenCapacity >= maxRottenCap
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xCC123C3E))
    ) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isFull) 0.45f else 1f)
            .padding(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AssetImage(name = avatarAsset, modifier = Modifier.size(26.dp), fallbackLabel = "👤")
                if (activeBooster != null) {
                    Spacer(Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(Color(0xAAFFD54F)),
                        contentAlignment = Alignment.Center
                    ) {
                        AssetImage(
                            name = activeBooster.iconName,
                            modifier = Modifier.size(14.dp),
                            fallbackLabel = activeBooster.fallbackEmoji
                        )
                    }
                }
            }
            Spacer(Modifier.width(5.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(player.name, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(
                    text = if (extraInfo.isNotEmpty()) "${player.score.toPersianDigits()} - $extraInfo" else player.score.toPersianDigits(),
                    color = Color.White,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        LinearProgressIndicator(
            progress = { (player.rottenCapacity.toFloat() / maxRottenCap).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = Color(0xFFFF5252),
            trackColor = Color(0x44FFFFFF)
        )
    }
    if (isFull) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Color(0x88000000)),
            contentAlignment = Alignment.Center
        ) {
            Text("پر شد", color = Color(0xFFFF8A80), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
        }
    }
    }
}
