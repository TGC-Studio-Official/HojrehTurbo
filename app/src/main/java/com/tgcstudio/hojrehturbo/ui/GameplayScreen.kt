package com.tgcstudio.hojrehturbo.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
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
    val points: Int,
    val xFraction: Float,
    val yFraction: Float
)

@Composable
fun GameplayScreen(
    isBotMatch: Boolean,
    isTwoPlayerTest: Boolean = false,
    transport: MatchTransport?,
    totalCredits: Int,
    gender: PlayerGender,
    incomingOpponentState: Triple<Int, Int, Int>?,
    incomingRottenTick: Int,
    onSellFruitsAndExit: (earnedCredits: Int, matchScore: Int) -> Unit
) {
    val context = LocalContext.current
    val cleanFrames = remember { sliceSpriteSheet(context, "shagerd_clean", cols = 6, rows = 4, totalFrames = 24) }
    val broomFrames = remember { sliceSpriteSheet(context, "shagerd_broom", cols = 6, rows = 4, totalFrames = 24) }

    // 2x Rotten Capacity (200) for 2x longer matches
    val maxRottenCap = 200

    var me by remember { mutableStateOf(PlayerState("حجره شما", isBot = false, maxCapacity = maxRottenCap)) }
    var leftEnemy by remember {
        mutableStateOf(
            PlayerState(
                if (isBotMatch && !isTwoPlayerTest) "میرزا (ربات)" else "حریف ۱",
                isBot = isBotMatch && !isTwoPlayerTest,
                maxCapacity = maxRottenCap
            )
        )
    }
    var rightEnemy by remember {
        mutableStateOf(
            if (isTwoPlayerTest) PlayerState("خالی", isBot = true, rottenCapacity = maxRottenCap, maxCapacity = maxRottenCap)
            else PlayerState(if (isBotMatch) "کریم (ربات)" else "حریف ۲", isBot = isBotMatch, maxCapacity = maxRottenCap)
        )
    }

    val spawnCounts = remember { mutableStateMapOf<FruitType, Int>() }
    val gatheredBasket = remember { mutableStateMapOf<FruitType, Int>() }

    var fruits by remember { mutableStateOf(listOf<FallingFruit>()) }
    var projectiles by remember { mutableStateOf(listOf<ThrownProjectile>()) }
    var scorePopups by remember { mutableStateOf(listOf<ScorePopup>()) }
    var elapsedSeconds by remember { mutableStateOf(0) }
    var nextId by remember { mutableStateOf(1L) }
    var shagerdAnimTick by remember { mutableStateOf(0) }

    // Stage 2+ on a 200-capacity floor triggers at 80 rotten buildup
    val broomThreshold = 80
    val isBrooming = me.rottenCapacity >= broomThreshold

    LaunchedEffect(incomingOpponentState) {
        incomingOpponentState?.let { (enemyIdx, score, rotten) ->
            if (isTwoPlayerTest || enemyIdx == 0) {
                leftEnemy = leftEnemy.copy(score = score, rottenCapacity = rotten.coerceAtMost(maxRottenCap))
            } else {
                rightEnemy = rightEnemy.copy(score = score, rottenCapacity = rotten.coerceAtMost(maxRottenCap))
            }
        }
    }

    LaunchedEffect(incomingRottenTick) {
        if (incomingRottenTick > 0) {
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
            transport?.sendScoreUpdate(me.score, me.rottenCapacity)
        }
    }

    // 2x Session Credit Cap (100 credits per match)
    val sessionCreditCap = 100
    val sessionCreditValue = gatheredBasket.entries.sumOf { (type, count) ->
        type.tier.creditValue * count
    }.coerceAtMost(sessionCreditCap)

    val winnerText = remember(me, leftEnemy, rightEnemy, sessionCreditValue) {
        when {
            me.isEliminated || me.rottenCapacity >= maxRottenCap -> "حجره شما پر از میوه گندیده شد!"
            (leftEnemy.isEliminated || leftEnemy.rottenCapacity >= maxRottenCap) &&
                (rightEnemy.isEliminated || rightEnemy.rottenCapacity >= maxRottenCap) -> "پیروزی! حجره شما پابرجا ماند!"
            sessionCreditValue >= sessionCreditCap -> "پایان دست! سبد پر شد (سقف ۱۰۰ اعتبار)"
            else -> null
        }
    }

    LaunchedEffect(winnerText) {
        var tick = 0
        while (winnerText == null) {
            delay(33L)
            tick++
            if (tick % 3 == 0) shagerdAnimTick++
            if (tick % 30 == 0) elapsedSeconds++

            // Active broom sweeping when rotten buildup reaches Stage 2+ (80/200)
            if (tick % 45 == 0 && me.rottenCapacity >= broomThreshold) {
                me = me.copy(rottenCapacity = (me.rottenCapacity - 6).coerceAtLeast(0))
                transport?.sendScoreUpdate(me.score, me.rottenCapacity)
            }

            // Ramp speed half as fast (every 16s instead of 8s) to match 2x gameplay length
            val speedMultiplier = 1f + (elapsedSeconds / 16f) * 0.30f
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

            var addedRotten = 0
            fruits = fruits.mapNotNull { f ->
                val newY = f.yFraction + f.speed
                if (newY >= 0.86f) {
                    if (f.isRotten) addedRotten += 14
                    null
                } else {
                    f.copy(yFraction = newY)
                }
            }

            if (addedRotten > 0) {
                me = me.copy(rottenCapacity = (me.rottenCapacity + addedRotten).coerceAtMost(maxRottenCap))
                transport?.sendScoreUpdate(me.score, me.rottenCapacity)
            }

            if (isBotMatch && !isTwoPlayerTest && tick % 24 == 0) {
                if (!leftEnemy.isEliminated && leftEnemy.rottenCapacity < maxRottenCap) {
                    leftEnemy = leftEnemy.copy(
                        score = leftEnemy.score + Random.nextInt(3, 9),
                        rottenCapacity = (leftEnemy.rottenCapacity + Random.nextInt(1, 6)).coerceAtMost(maxRottenCap)
                    )
                    if (Random.nextFloat() < 0.16f) {
                        val randomRotten = "fruit_${FruitType.entries.random().baseName}_rotten"
                        if (Random.nextBoolean()) {
                            projectiles = projectiles + ThrownProjectile(nextId++, randomRotten, 0.18f, 0.08f, 0.50f, 0.84f)
                            me = me.copy(rottenCapacity = (me.rottenCapacity + 9).coerceAtMost(maxRottenCap))
                        } else {
                            projectiles = projectiles + ThrownProjectile(nextId++, randomRotten, 0.18f, 0.08f, 0.82f, 0.08f)
                            rightEnemy = rightEnemy.copy(rottenCapacity = (rightEnemy.rottenCapacity + 11).coerceAtMost(maxRottenCap))
                        }
                    }
                }
                if (!rightEnemy.isEliminated && rightEnemy.rottenCapacity < maxRottenCap) {
                    rightEnemy = rightEnemy.copy(
                        score = rightEnemy.score + Random.nextInt(3, 9),
                        rottenCapacity = (rightEnemy.rottenCapacity + Random.nextInt(1, 6)).coerceAtMost(maxRottenCap)
                    )
                    if (Random.nextFloat() < 0.16f) {
                        val randomRotten = "fruit_${FruitType.entries.random().baseName}_rotten"
                        if (Random.nextBoolean()) {
                            projectiles = projectiles + ThrownProjectile(nextId++, randomRotten, 0.82f, 0.08f, 0.50f, 0.84f)
                            me = me.copy(rottenCapacity = (me.rottenCapacity + 9).coerceAtMost(maxRottenCap))
                        } else {
                            projectiles = projectiles + ThrownProjectile(nextId++, randomRotten, 0.82f, 0.08f, 0.18f, 0.08f)
                            leftEnemy = leftEnemy.copy(rottenCapacity = (leftEnemy.rottenCapacity + 11).coerceAtMost(maxRottenCap))
                        }
                    }
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(Color(0xFF1E130C))) {
        val screenWidth = maxWidth
        val screenHeight = maxHeight

        AssetImage(name = "bg_gameplay", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)

        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PlayerHudCard(leftEnemy, maxRottenCap, Modifier.weight(1f), accent = Color(0xFFE57373))
            PlayerHudCard(me, maxRottenCap, Modifier.weight(1.15f), accent = Color(0xFFFFD54F), extraInfo = "$sessionCreditValue/$sessionCreditCap اعتبار")
            if (!isTwoPlayerTest) {
                PlayerHudCard(rightEnemy, maxRottenCap, Modifier.weight(1f), accent = Color(0xFF64B5F6))
            }
        }

        // Rotten pile splat decal on floor (Stage 1..5 scaled across 200 capacity: 40 per stage)
        val decalLevel = ((me.rottenCapacity / 40) + 1).coerceIn(1, 5)
        if (me.rottenCapacity > 0) {
            AssetImage(
                name = "decal_splat_$decalLevel",
                modifier = Modifier.align(Alignment.BottomCenter).size(105.dp).padding(bottom = 12.dp)
            )
        }

        if (isBrooming) {
            val broomMod = Modifier
                .align(Alignment.BottomCenter)
                .offset(x = (-18).dp)
                .size(135.dp)
                .padding(bottom = 10.dp)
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
                .size(84.dp)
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

        fruits.forEach { fruit ->
            val assetName = "fruit_${fruit.type.baseName}_${if (fruit.isRotten) "rotten" else "good"}"
            Box(
                modifier = Modifier
                    .offset(x = screenWidth * fruit.xFraction - 32.dp, y = screenHeight * fruit.yFraction)
                    .size(64.dp)
                    .clickable {
                        if (!fruit.isRotten) {
                            val earnedPts = fruit.type.tier.points
                            me = me.copy(score = me.score + earnedPts)
                            gatheredBasket[fruit.type] = (gatheredBasket[fruit.type] ?: 0) + 1
                            scorePopups = scorePopups + ScorePopup(
                                id = nextId++,
                                points = earnedPts,
                                xFraction = fruit.xFraction,
                                yFraction = fruit.yFraction
                            )
                        } else {
                            me = me.copy(rottenCapacity = (me.rottenCapacity + 12).coerceAtMost(maxRottenCap))
                        }
                        transport?.sendScoreUpdate(me.score, me.rottenCapacity)
                        fruits = fruits.filterNot { it.id == fruit.id }
                    }
                    .pointerInput(fruit.id) {
                        detectHorizontalDragGestures { _, dragAmount ->
                            if (fruit.isRotten) {
                                if (dragAmount < -15f && !leftEnemy.isEliminated && leftEnemy.rottenCapacity < maxRottenCap) {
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
                                    if (isTwoPlayerTest && !leftEnemy.isEliminated && leftEnemy.rottenCapacity < maxRottenCap) {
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
                                    } else if (!rightEnemy.isEliminated && rightEnemy.rottenCapacity < maxRottenCap) {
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
                    text = "+${popup.points}",
                    color = Color(0xFFFFEA00),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .offset(x = screenWidth * popup.xFraction - 16.dp, y = screenHeight * floatY)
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
                        .offset(x = screenWidth * curX - 28.dp, y = screenHeight * curY)
                        .size(56.dp)
                        .scale(curScale)
                        .rotate(curRotation)
                ) {
                    AssetImage(name = proj.assetName, modifier = Modifier.fillMaxSize())
                }
            }
        }

        if (winnerText != null) {
            val projectedCredits = totalCredits + sessionCreditValue
            val oldLevel = ProgressionSystem.calculateLevel(totalCredits)
            val newLevel = ProgressionSystem.calculateLevel(projectedCredits)
            val newTitle = BazaarTitle.fromLevel(newLevel).getTitle(gender)
            val totalFruitsCount = gatheredBasket.values.sum()

            Box(
                modifier = Modifier.fillMaxSize().background(Color(0xDD000000)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .padding(24.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF144B4E))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(winnerText, color = Color(0xFFFFD54F), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    Text("امتیاز دست: ${me.score}", color = Color.White, fontSize = 16.sp)
                    Text("میوه‌های جمع‌شده: $totalFruitsCount (سقف: ۱۰۰ اعتبار)", color = Color(0xFFB2DFDB), fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = if (newLevel > oldLevel) "ارتقای سطح! سطح $oldLevel ← سطح $newLevel" else "سطح فعلی: $newLevel",
                        color = Color(0xFFFFD54F),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text("مقام: $newTitle", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(18.dp))
                    Button(onClick = { onSellFruitsAndExit(sessionCreditValue, me.score) }) {
                        Text("فروش میوه‌ها (+$sessionCreditValue اعتبار)")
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
    modifier: Modifier = Modifier,
    accent: Color,
    extraInfo: String = ""
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xCC123C3E))
            .padding(6.dp)
    ) {
        Text(player.name, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(
            text = if (extraInfo.isNotEmpty()) "امتیاز: ${player.score} • $extraInfo" else "امتیاز: ${player.score}",
            color = Color.White,
            fontSize = 11.sp,
            maxLines = 1
        )
        Spacer(Modifier.height(3.dp))
        LinearProgressIndicator(
            progress = { (player.rottenCapacity.toFloat() / maxRottenCap).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = Color(0xFFFF5252),
            trackColor = Color(0x44FFFFFF)
        )
    }
}
