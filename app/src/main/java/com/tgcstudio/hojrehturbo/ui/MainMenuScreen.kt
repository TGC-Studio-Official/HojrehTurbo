package com.tgcstudio.hojrehturbo.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tgcstudio.hojrehturbo.game.BazaarTitle
import com.tgcstudio.hojrehturbo.game.PlayerProfileData
import com.tgcstudio.hojrehturbo.game.ProgressionSystem
import kotlinx.coroutines.delay

@Composable
fun MainMenuScreen(
    isSearching: Boolean,
    profile: PlayerProfileData,
    onToggleGender: () -> Unit,
    onPlayClicked: () -> Unit
) {
    val level = ProgressionSystem.calculateLevel(profile.totalCredits)
    val bazaarTitle = BazaarTitle.fromLevel(level).getTitle(profile.gender)
    val levelProgress = ProgressionSystem.creditsIntoCurrentLevel(profile.totalCredits)
    val levelTarget = ProgressionSystem.creditsRequiredForNextLevel(level)

    val context = LocalContext.current
    val walkFrames = remember {
        val walkId = context.resources.getIdentifier("shagerd_lvl1_walk", "drawable", context.packageName)
        if (walkId != 0) {
            val sheet = BitmapFactory.decodeResource(context.resources, walkId)
            if (sheet != null) {
                val cols = 10
                val rows = 10
                val totalFrames = 62
                val frameW = sheet.width / cols
                val frameH = sheet.height / rows
                (0 until totalFrames).map { idx ->
                    val r = idx / cols
                    val c = idx % cols
                    Bitmap.createBitmap(sheet, c * frameW, r * frameH, frameW, frameH).asImageBitmap()
                }
            } else emptyList()
        } else emptyList()
    }

    var isWalkingIn by remember { mutableStateOf(walkFrames.isNotEmpty()) }
    var currentWalkFrame by remember { mutableStateOf(0) }
    val walkOffsetX = remember { Animatable(if (walkFrames.isNotEmpty()) 170f else 0f) }

    LaunchedEffect(walkFrames) {
        if (walkFrames.isNotEmpty()) {
            // Animate horizontal entry while cycling 62 walk frames at ~30fps
            val totalDurationMs = 2000
            val steps = 62
            val stepDelay = (totalDurationMs / steps).toLong()
            for (i in 0 until steps) {
                currentWalkFrame = i % walkFrames.size
                val progress = (i + 1f) / steps
                walkOffsetX.snapTo(170f * (1f - progress))
                delay(stepDelay)
            }
            walkOffsetX.snapTo(0f)
            isWalkingIn = false
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF2B1B12))) {
        AssetImage(name = "bg_main_menu", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Section: Row 1 (4 large icons) + Row 2 Side Corners (ic_ledger & ic_old_about)
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TransparentHudIcon("ic_ads", "تبلیغ", size = 76.dp)
                    TransparentHudIcon("ic_ranking", "رتبه", size = 76.dp)
                    TransparentHudIcon("ic_settings", "تنظیمات", size = 76.dp)
                    TransparentHudIcon("ic_info", "راهنما", size = 76.dp)
                }

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TransparentHudIcon("ic_ledger", "دفترکل", size = 74.dp)
                    TransparentHudIcon("ic_old_about", "درباره ما", size = 74.dp)
                }
            }

            // Center Play Banner: Oversized ornate Play button matching mockup proportions
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (isSearching) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xDD183C3E))
                            .border(2.dp, Color(0xFFD4A253), RoundedCornerShape(18.dp))
                            .padding(horizontal = 28.dp, vertical = 16.dp)
                    ) {
                        Text(
                            text = "در حال جستجوی حریف...",
                            color = Color(0xFFFFD54F),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    AssetImage(
                        name = "btn_play",
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .height(175.dp)
                            .clickable { onPlayClicked() },
                        fallbackLabel = "▶ شروع بازی"
                    )
                }
            }

            // Lower Section: Large Shagerd (walk-in -> idle) flanked by oversized Daily Bonus & Boosters + Bottom Bar
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(255.dp)
                ) {
                    if (isWalkingIn && walkFrames.isNotEmpty()) {
                        Image(
                            bitmap = walkFrames[currentWalkFrame],
                            contentDescription = "shagerd_walk",
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .offset(x = walkOffsetX.value.dp)
                                .size(245.dp),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        AssetImage(
                            name = "shagerd_lvl1_idle",
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .size(245.dp),
                            fallbackLabel = "شاگرد"
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TransparentHudIcon("ic_daily_bonus", "جایزه", size = 122.dp)
                        TransparentHudIcon("ic_boosters", "تقویت", size = 122.dp)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssetImage(
                        name = "ic_avatar_default",
                        modifier = Modifier
                            .size(72.dp)
                            .clickable { onToggleGender() },
                        fallbackLabel = "👤"
                    )

                    Spacer(Modifier.width(8.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$bazaarTitle • ${profile.username}",
                                color = Color(0xFFFFE082),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1
                            )
                            Text(
                                text = "سطح $level",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xDD2B1810))
                                .border(1.5.dp, Color(0xFFD4A253), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                LinearProgressIndicator(
                                    progress = { (levelProgress.toFloat() / levelTarget).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = Color(0xFFFFB300),
                                    trackColor = Color(0x44FFFFFF)
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = "$levelProgress / $levelTarget اعتبار تا سطح ${level + 1}",
                                    color = Color(0xFFD7CCC8),
                                    fontSize = 10.sp
                                )
                            }

                            Spacer(Modifier.width(10.dp))

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AssetImage("ic_coin_pouch", modifier = Modifier.size(26.dp), fallbackLabel = "🪙")
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "${profile.totalCredits}",
                                    color = Color(0xFFFFD54F),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TransparentHudIcon(assetName: String, fallback: String, size: Dp = 76.dp, onClick: (() -> Unit)? = null) {
    Box(
        modifier = Modifier
            .size(size)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        contentAlignment = Alignment.Center
    ) {
        AssetImage(name = assetName, modifier = Modifier.fillMaxSize(), fallbackLabel = fallback)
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
        Text(text = fallbackLabel, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}
