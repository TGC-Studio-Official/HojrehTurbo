package com.tgcstudio.hojrehturbo.ui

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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tgcstudio.hojrehturbo.game.*
import com.tgcstudio.hojrehturbo.network.HaioClient
import kotlinx.coroutines.delay
import kotlin.random.Random

@Composable
fun GameplayScreen(
    isBotMatch: Boolean,
    isTwoPlayerTest: Boolean = false,
    haioClient: HaioClient?,
    totalCredits: Int,
    gender: PlayerGender,
    incomingOpponentState: Triple<Int, Int, Int>?,
    incomingRottenTick: Int,
    onSellFruitsAndExit: (earnedCredits: Int) -> Unit
) {
    var me by remember { mutableStateOf(PlayerState("You (Hojreh)", isBot = false)) }
    var leftEnemy by remember {
        mutableStateOf(PlayerState(if (isBotMatch && !isTwoPlayerTest) "Bot Mirza" else "Opponent 1", isBot = isBotMatch && !isTwoPlayerTest))
    }
    var rightEnemy by remember {
        mutableStateOf(
            if (isTwoPlayerTest) PlayerState("Empty Slot", isBot = true, rottenCapacity = 100)
            else PlayerState(if (isBotMatch) "Bot Karim" else "Opponent 2", isBot = isBotMatch)
        )
    }

    val spawnCounts = remember { mutableStateMapOf<FruitType, Int>() }
    val gatheredBasket = remember { mutableStateMapOf<FruitType, Int>() }

    var fruits by remember { mutableStateOf(listOf<FallingFruit>()) }
    var elapsedSeconds by remember { mutableStateOf(0) }
    var nextId by remember { mutableStateOf(1L) }

    // Apply live opponent score & rotten capacity received from server
    LaunchedEffect(incomingOpponentState) {
        incomingOpponentState?.let { (enemyIdx, score, rotten) ->
            if (isTwoPlayerTest || enemyIdx == 0) {
                leftEnemy = leftEnemy.copy(score = score, rottenCapacity = rotten.coerceAtMost(100))
            } else {
                rightEnemy = rightEnemy.copy(score = score, rottenCapacity = rotten.coerceAtMost(100))
            }
        }
    }

    // Apply incoming rotten fruit thrown by an opponent
    LaunchedEffect(incomingRottenTick) {
        if (incomingRottenTick > 0) {
            me = me.copy(rottenCapacity = (me.rottenCapacity + 14).coerceAtMost(me.maxCapacity))
            haioClient?.sendScoreUpdate(me.score, me.rottenCapacity)
        }
    }

    val sessionCreditValue = gatheredBasket.entries.sumOf { (type, count) ->
        type.tier.creditValue * count
    }.coerceAtMost(50)

    val winnerText = remember(me, leftEnemy, rightEnemy, sessionCreditValue) {
        when {
            me.isEliminated -> "Your Hojreh Overflowed!"
            leftEnemy.isEliminated && rightEnemy.isEliminated -> "Victory! Last Hojreh Standing!"
            sessionCreditValue >= 50 -> "Session Complete! Basket Full (50 CR Max)"
            else -> null
        }
    }

    LaunchedEffect(winnerText) {
        var tick = 0
        while (winnerText == null) {
            delay(33L)
            tick++
            if (tick % 30 == 0) elapsedSeconds++

            val speedMultiplier = 1f + (elapsedSeconds / 8f) * 0.30f
            val spawnInterval = (24 - (elapsedSeconds / 4)).coerceAtLeast(9)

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
                me = me.copy(rottenCapacity = (me.rottenCapacity + addedRotten).coerceAtMost(me.maxCapacity))
                haioClient?.sendScoreUpdate(me.score, me.rottenCapacity)
            }

            if (isBotMatch && !isTwoPlayerTest && tick % 24 == 0) {
                if (!leftEnemy.isEliminated) {
                    leftEnemy = leftEnemy.copy(
                        score = leftEnemy.score + Random.nextInt(3, 9),
                        rottenCapacity = (leftEnemy.rottenCapacity + Random.nextInt(1, 6)).coerceAtMost(100)
                    )
                    if (Random.nextFloat() < 0.16f) {
                        if (Random.nextBoolean()) {
                            me = me.copy(rottenCapacity = (me.rottenCapacity + 9).coerceAtMost(100))
                        } else {
                            rightEnemy = rightEnemy.copy(rottenCapacity = (rightEnemy.rottenCapacity + 11).coerceAtMost(100))
                        }
                    }
                }
                if (!rightEnemy.isEliminated) {
                    rightEnemy = rightEnemy.copy(
                        score = rightEnemy.score + Random.nextInt(3, 9),
                        rottenCapacity = (rightEnemy.rottenCapacity + Random.nextInt(1, 6)).coerceAtMost(100)
                    )
                    if (Random.nextFloat() < 0.16f) {
                        if (Random.nextBoolean()) {
                            me = me.copy(rottenCapacity = (me.rottenCapacity + 9).coerceAtMost(100))
                        } else {
                            leftEnemy = leftEnemy.copy(rottenCapacity = (leftEnemy.rottenCapacity + 11).coerceAtMost(100))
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
            PlayerHudCard(leftEnemy, Modifier.weight(1f), accent = Color(0xFFE57373))
            PlayerHudCard(me, Modifier.weight(1.15f), accent = Color(0xFFFFD54F), extraInfo = "$sessionCreditValue/50 CR")
            if (!isTwoPlayerTest) {
                PlayerHudCard(rightEnemy, Modifier.weight(1f), accent = Color(0xFF64B5F6))
            }
        }

        val decalLevel = ((me.rottenCapacity / 20) + 1).coerceIn(1, 5)
        if (me.rottenCapacity > 0) {
            AssetImage(
                name = "decal_splat_$decalLevel",
                modifier = Modifier.align(Alignment.BottomCenter).size(180.dp).padding(bottom = 24.dp)
            )
        }

        fruits.forEach { fruit ->
            val assetName = "fruit_${fruit.type.baseName}_${if (fruit.isRotten) "rotten" else "good"}"
            Box(
                modifier = Modifier
                    .offset(x = screenWidth * fruit.xFraction - 28.dp, y = screenHeight * fruit.yFraction)
                    .size(58.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (fruit.isRotten) Color(0x554E342E) else Color(0x33FFD54F))
                    .clickable {
                        if (!fruit.isRotten) {
                            me = me.copy(score = me.score + fruit.type.tier.points)
                            gatheredBasket[fruit.type] = (gatheredBasket[fruit.type] ?: 0) + 1
                        } else {
                            me = me.copy(rottenCapacity = (me.rottenCapacity + 12).coerceAtMost(100))
                        }
                        haioClient?.sendScoreUpdate(me.score, me.rottenCapacity)
                        fruits = fruits.filterNot { it.id == fruit.id }
                    }
                    .pointerInput(fruit.id) {
                        detectHorizontalDragGestures { _, dragAmount ->
                            if (fruit.isRotten) {
                                if (dragAmount < -15f && !leftEnemy.isEliminated) {
                                    leftEnemy = leftEnemy.copy(rottenCapacity = (leftEnemy.rottenCapacity + 14).coerceAtMost(100))
                                    haioClient?.sendThrowRotten(0)
                                    fruits = fruits.filterNot { it.id == fruit.id }
                                } else if (dragAmount > 15f) {
                                    val targetIdx = if (isTwoPlayerTest) 0 else 1
                                    if (isTwoPlayerTest && !leftEnemy.isEliminated) {
                                        leftEnemy = leftEnemy.copy(rottenCapacity = (leftEnemy.rottenCapacity + 14).coerceAtMost(100))
                                        haioClient?.sendThrowRotten(targetIdx)
                                        fruits = fruits.filterNot { it.id == fruit.id }
                                    } else if (!rightEnemy.isEliminated) {
                                        rightEnemy = rightEnemy.copy(rottenCapacity = (rightEnemy.rottenCapacity + 14).coerceAtMost(100))
                                        haioClient?.sendThrowRotten(targetIdx)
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
                    modifier = Modifier.fillMaxSize().padding(4.dp),
                    fallbackLabel = if (fruit.isRotten) "🤢" else "+${fruit.type.tier.points}"
                )
            }
        }

        AssetImage(
            name = if (me.rottenCapacity > 60) "shagerd_lvl1_ouch" else "shagerd_lvl1_idle",
            modifier = Modifier.align(Alignment.BottomCenter).size(115.dp).padding(bottom = 8.dp),
            fallbackLabel = "Shagerd"
        )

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
                    Text("Match Score: ${me.score} pts", color = Color.White, fontSize = 16.sp)
                    Text("Gathered Fruits: $totalFruitsCount (Cap: 50 CR)", color = Color(0xFFB2DFDB), fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = if (newLevel > oldLevel) "LEVEL UP! LVL $oldLevel → LVL $newLevel" else "Level $newLevel",
                        color = Color(0xFFFFD54F),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text("مقام: $newTitle", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(18.dp))
                    Button(onClick = { onSellFruitsAndExit(sessionCreditValue) }) {
                        Text("Sell Fruits (+$sessionCreditValue Credits)")
                    }
                }
            }
        }
    }
}

@Composable
fun PlayerHudCard(player: PlayerState, modifier: Modifier = Modifier, accent: Color, extraInfo: String = "") {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xCC123C3E))
            .padding(6.dp)
    ) {
        Text(player.name, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(
            text = if (extraInfo.isNotEmpty()) "Pts: ${player.score} • $extraInfo" else "Pts: ${player.score}",
            color = Color.White,
            fontSize = 11.sp,
            maxLines = 1
        )
        Spacer(Modifier.height(3.dp))
        LinearProgressIndicator(
            progress = { player.rottenCapacity / 100f },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = Color(0xFFFF5252),
            trackColor = Color(0x44FFFFFF)
        )
    }
}
