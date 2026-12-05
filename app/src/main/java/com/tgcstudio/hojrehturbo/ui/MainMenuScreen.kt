package com.tgcstudio.hojrehturbo.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tgcstudio.hojrehturbo.game.BazaarTitle
import com.tgcstudio.hojrehturbo.game.PlayerGender
import com.tgcstudio.hojrehturbo.game.ProgressionSystem

@Composable
fun MainMenuScreen(
    isSearching: Boolean,
    totalCredits: Int,
    gender: PlayerGender,
    onToggleGender: () -> Unit,
    onPlayClicked: () -> Unit
) {
    val level = ProgressionSystem.calculateLevel(totalCredits)
    val bazaarTitle = BazaarTitle.fromLevel(level).getTitle(gender)
    val levelProgress = ProgressionSystem.creditsIntoCurrentLevel(totalCredits)
    val levelTarget = ProgressionSystem.creditsRequiredForNextLevel(level)

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF2B1B12))) {
        AssetImage(name = "bg_main_menu", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)

        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Bar: Ads, Ranking, Settings, Info
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                CircleHudIcon("ic_ads", "ADS")
                CircleHudIcon("ic_ranking", "RANK")
                CircleHudIcon("ic_settings", "SET")
                CircleHudIcon("ic_info", "INFO")
            }

            // Center Play Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xCC0F6E73))
                    .clickable(enabled = !isSearching) { onPlayClicked() },
                contentAlignment = Alignment.Center
            ) {
                if (isSearching) {
                    Text(
                        text = "Searching 1v1v1...",
                        color = Color(0xFFFFD54F),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    AssetImage(
                        name = "btn_play",
                        modifier = Modifier.size(110.dp),
                        fallbackLabel = "▶"
                    )
                }
            }

            // Lower Section: Daily Bonus, Shagerd Hojreh, Boosters + Title/Level/Credits Bar
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    CircleHudIcon("ic_daily_bonus", "GIFT", size = 72.dp)
                    AssetImage(
                        name = "shagerd_lvl1_idle",
                        modifier = Modifier.size(150.dp),
                        fallbackLabel = "Shagerd"
                    )
                    CircleHudIcon("ic_boosters", "BOOST", size = 72.dp)
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Tap Title badge to switch Male / Female titles
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xDD116A6E))
                            .clickable { onToggleGender() }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "$bazaarTitle • LVL $level",
                            color = Color(0xFFFFD54F),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (levelProgress.toFloat() / levelTarget).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                            color = Color(0xFFFFD54F),
                            trackColor = Color(0x44FFFFFF)
                        )
                    }

                    Spacer(Modifier.width(10.dp))

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xDD116A6E))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AssetImage("ic_coin_pouch", modifier = Modifier.size(22.dp), fallbackLabel = "🪙")
                        Spacer(Modifier.width(6.dp))
                        Text("$totalCredits CR", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun CircleHudIcon(assetName: String, fallback: String, size: androidx.compose.ui.unit.Dp = 64.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0xDD147A7E)),
        contentAlignment = Alignment.Center
    ) {
        AssetImage(name = assetName, modifier = Modifier.fillMaxSize().padding(6.dp), fallbackLabel = fallback)
    }
}

@Composable
fun AssetImage(
    name: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    fallbackLabel: String = ""
) {
    val context = LocalContext.current
    val resId = remember(name) {
        context.resources.getIdentifier(name, "drawable", context.packageName)
    }
    if (resId != 0) {
        Image(
            painter = painterResource(id = resId),
            contentDescription = name,
            modifier = modifier,
            contentScale = contentScale
        )
    } else if (fallbackLabel.isNotEmpty()) {
        Text(text = fallbackLabel, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}
