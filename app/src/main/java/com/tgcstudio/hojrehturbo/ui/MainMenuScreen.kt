package com.tgcstudio.hojrehturbo.ui

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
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
import com.tgcstudio.hojrehturbo.network.DirectPeerTransport
import kotlinx.coroutines.delay

fun sliceSpriteSheet(
    context: Context,
    resName: String,
    cols: Int,
    rows: Int,
    totalFrames: Int
): List<ImageBitmap> {
    val id = context.resources.getIdentifier(resName, "drawable", context.packageName)
    if (id == 0) return emptyList()
    val opts = BitmapFactory.Options().apply { inScaled = false }
    val sheet = BitmapFactory.decodeResource(context.resources, id, opts) ?: return emptyList()
    val frameW = sheet.width / cols
    val frameH = sheet.height / rows
    return (0 until totalFrames).map { idx ->
        val r = idx / cols
        val c = idx % cols
        Bitmap.createBitmap(sheet, c * frameW, r * frameH, frameW, frameH).asImageBitmap()
    }
}

@SuppressLint("MissingPermission")
@Composable
fun MainMenuScreen(
    isSearching: Boolean,
    searchStatus: String,
    serverHost: String,
    onServerHostChanged: (String) -> Unit,
    profile: PlayerProfileData,
    onToggleGender: () -> Unit,
    onPlayOnline: () -> Unit,
    onHostLocalWifi: () -> Unit,
    onJoinLocalWifi: (String) -> Unit,
    onHostBluetooth: (BluetoothAdapter?) -> Unit,
    onJoinBluetooth: (BluetoothDevice) -> Unit,
    onCancelSearch: () -> Unit
) {
    val level = ProgressionSystem.calculateLevel(profile.totalCredits)
    val bazaarTitle = BazaarTitle.fromLevel(level).getTitle(profile.gender)
    val levelProgress = ProgressionSystem.creditsIntoCurrentLevel(profile.totalCredits)
    val levelTarget = ProgressionSystem.creditsRequiredForNextLevel(level)
    val progressFraction = (levelProgress.toFloat() / levelTarget).coerceIn(0f, 1f)

    // 0 = Online 1v1v1, 1 = Local Wi-Fi, 2 = Bluetooth Friend
    var selectedMode by remember { mutableStateOf(0) }
    var showServerDialog by remember { mutableStateOf(false) }
    var showLocalWifiDialog by remember { mutableStateOf(false) }
    var showBluetoothDialog by remember { mutableStateOf(false) }

    var tempHostInput by remember(serverHost) { mutableStateOf(serverHost) }
    var friendWifiIp by remember { mutableStateOf("192.168.1.") }
    var pairedDevices by remember { mutableStateOf<List<BluetoothDevice>>(emptyList()) }

    val context = LocalContext.current
    val bluetoothAdapter = remember {
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        bm?.adapter
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        pairedDevices = try {
            bluetoothAdapter?.bondedDevices?.toList() ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        showBluetoothDialog = true
    }

    // Background Music Player
    DisposableEffect(Unit) {
        val bgmId = context.resources.getIdentifier("bgm_main_menu", "raw", context.packageName)
        val player = if (bgmId != 0) {
            MediaPlayer.create(context, bgmId)?.apply {
                isLooping = true
                setVolume(0.65f, 0.65f)
                start()
            }
        } else null

        onDispose {
            try {
                player?.stop()
                player?.release()
            } catch (_: Exception) {}
        }
    }

    // Prefer crisp high-res shagerd_walk_hq (6x4 = 24 frames), falling back to legacy sheet if not generated yet
    val walkFrames = remember {
        val hq = sliceSpriteSheet(context, "shagerd_walk_hq", cols = 6, rows = 4, totalFrames = 24)
        if (hq.isNotEmpty()) hq else sliceSpriteSheet(context, "shagerd_lvl1_walk", cols = 10, rows = 7, totalFrames = 62)
    }
    val dance1Frames = remember { sliceSpriteSheet(context, "shagerd_dance_1", cols = 6, rows = 4, totalFrames = 24) }
    val dance2Frames = remember { sliceSpriteSheet(context, "shagerd_dance_2", cols = 6, rows = 4, totalFrames = 24) }

    var shagerdMode by remember { mutableStateOf(0) }
    var isWalkingIn by remember { mutableStateOf(walkFrames.isNotEmpty()) }
    var currentFrameIdx by remember { mutableStateOf(0) }
    val walkOffsetX = remember { Animatable(if (walkFrames.isNotEmpty()) -165f else 0f) }

    LaunchedEffect(walkFrames) {
        if (walkFrames.isNotEmpty() && shagerdMode == 0) {
            val steps = walkFrames.size * 2
            for (i in 0 until steps) {
                if (shagerdMode != 0) break
                currentFrameIdx = i % walkFrames.size
                val progress = (i + 1f) / steps
                walkOffsetX.snapTo(-165f * (1f - progress))
                delay(36L)
            }
            walkOffsetX.snapTo(0f)
            isWalkingIn = false
        }
    }

    LaunchedEffect(shagerdMode) {
        if (shagerdMode == 1 || shagerdMode == 2) {
            isWalkingIn = false
            walkOffsetX.snapTo(0f)
            val activeFrames = if (shagerdMode == 1) dance1Frames else dance2Frames
            if (activeFrames.isNotEmpty()) {
                var f = 0
                while (shagerdMode == 1 || shagerdMode == 2) {
                    currentFrameIdx = f % activeFrames.size
                    f++
                    delay(75L)
                }
            }
        }
    }

    val copperBorderBrush = Brush.horizontalGradient(
        listOf(Color(0xFF8C5327), Color(0xFFD99B52), Color(0xFF9E6131))
    )
    val copperFillBrush = Brush.horizontalGradient(
        listOf(Color(0xFFA6632E), Color(0xFFE0A458), Color(0xFFB87333))
    )
    val panelBgBrush = Brush.verticalGradient(
        listOf(Color(0xEE183F42), Color(0xEE0F292B))
    )

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF2B1B12))) {
        AssetImage(name = "bg_main_menu", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TransparentHudIcon("ic_ads", "تبلیغ", size = 66.dp)
                    TransparentHudIcon("ic_ranking", "رتبه", size = 66.dp)
                    TransparentHudIcon("ic_settings", "تنظیمات", size = 66.dp) {
                        showServerDialog = true
                    }
                    TransparentHudIcon("ic_info", "راهنما", size = 66.dp)
                }

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TransparentHudIcon("ic_ledger", "دفترکل", size = 62.dp)
                        TransparentHudIcon("ic_shop", "فروشگاه", size = 62.dp)
                    }

                    // Mode Selector Pills (Online / Local Wi-Fi / Bluetooth)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xDD143639))
                                .border(1.5.dp, Color(0xFFD99B52), RoundedCornerShape(12.dp))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            ModePill("آنلاین", selectedMode == 0) { selectedMode = 0 }
                            ModePill("وای‌فای", selectedMode == 1) { selectedMode = 1 }
                            ModePill("بلوتوث", selectedMode == 2) { selectedMode = 2 }
                        }

                        if (selectedMode == 0) {
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xBB183F42))
                                    .border(1.dp, Color(0xFFD99B52), RoundedCornerShape(8.dp))
                                    .clickable { showServerDialog = true }
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("IP: $serverHost", color = Color(0xFFFFE0B2), fontSize = 10.sp)
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TransparentHudIcon("ic_loan", "وام بازار", size = 62.dp)
                        TransparentHudIcon("ic_old_about", "درباره ما", size = 62.dp)
                    }
                }
            }

            // Center Play Banner
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (isSearching) {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(panelBgBrush)
                            .border(2.dp, copperBorderBrush, RoundedCornerShape(18.dp))
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "در انتظار هم‌بازی...",
                            color = Color(0xFFFFE0B2),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (searchStatus.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(text = searchStatus, color = Color(0xFF80CBC4), fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "لغو جستجو ✕",
                            color = Color(0xFFFF8A80),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { onCancelSearch() }
                        )
                    }
                } else {
                    AssetImage(
                        name = "btn_play",
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .height(108.dp)
                            .clickable {
                                when (selectedMode) {
                                    0 -> onPlayOnline()
                                    1 -> showLocalWifiDialog = true
                                    2 -> {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            btPermissionLauncher.launch(
                                                arrayOf(
                                                    Manifest.permission.BLUETOOTH_CONNECT,
                                                    Manifest.permission.BLUETOOTH_SCAN,
                                                    Manifest.permission.BLUETOOTH_ADVERTISE
                                                )
                                            )
                                        } else {
                                            pairedDevices = bluetoothAdapter?.bondedDevices?.toList() ?: emptyList()
                                            showBluetoothDialog = true
                                        }
                                    }
                                }
                            },
                        fallbackLabel = "▶ شروع بازی"
                    )
                }
            }

            // Lower Section: Shagerd + Daily Bonus & Boosters + Copper Credit Bar
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                ) {
                    val shagerdModifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset(x = walkOffsetX.value.dp)
                        .size(195.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            shagerdMode = when (shagerdMode) {
                                0 -> if (dance1Frames.isNotEmpty()) 1 else 0
                                1 -> if (dance2Frames.isNotEmpty()) 2 else 0
                                else -> 0
                            }
                        }

                    when {
                        shagerdMode == 1 && dance1Frames.isNotEmpty() -> {
                            Image(
                                bitmap = dance1Frames[currentFrameIdx % dance1Frames.size],
                                contentDescription = "shagerd_dance_1",
                                modifier = shagerdModifier,
                                contentScale = ContentScale.Fit,
                                filterQuality = FilterQuality.High
                            )
                        }
                        shagerdMode == 2 && dance2Frames.isNotEmpty() -> {
                            Image(
                                bitmap = dance2Frames[currentFrameIdx % dance2Frames.size],
                                contentDescription = "shagerd_dance_2",
                                modifier = shagerdModifier,
                                contentScale = ContentScale.Fit,
                                filterQuality = FilterQuality.High
                            )
                        }
                        isWalkingIn && walkFrames.isNotEmpty() -> {
                            Image(
                                bitmap = walkFrames[currentFrameIdx % walkFrames.size],
                                contentDescription = "shagerd_walk",
                                modifier = shagerdModifier,
                                contentScale = ContentScale.Fit,
                                filterQuality = FilterQuality.High
                            )
                        }
                        else -> {
                            AssetImage(
                                name = "shagerd_lvl1_idle",
                                modifier = shagerdModifier,
                                fallbackLabel = "شاگرد"
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp, start = 4.dp, end = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TransparentHudIcon("ic_daily_bonus", "جایزه", size = 86.dp)
                        TransparentHudIcon("ic_boosters", "تقویت", size = 86.dp)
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
                            .size(66.dp)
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
                                color = Color(0xFFF3C68F),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1
                            )
                            Text(
                                text = "سطح $level",
                                color = Color(0xFFFFE0B2),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(panelBgBrush)
                                .border(2.dp, copperBorderBrush, RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(Color(0xFF0A1D1F))
                                        .border(1.dp, Color(0xFF8C5327), RoundedCornerShape(5.dp))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(progressFraction)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(copperFillBrush)
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "$levelProgress / $levelTarget اعتبار تا سطح ${level + 1}",
                                    color = Color(0xFFE6C8A0),
                                    fontSize = 10.sp
                                )
                            }

                            Spacer(Modifier.width(10.dp))

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AssetImage("ic_coin_pouch", modifier = Modifier.size(26.dp), fallbackLabel = "🪙")
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "${profile.totalCredits}",
                                    color = Color(0xFFF3C68F),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // Online Server IP Dialog
        if (showServerDialog) {
            AlertDialog(
                onDismissRequest = { showServerDialog = false },
                containerColor = Color(0xFF183F42),
                title = { Text("آدرس سرور آنلاین (IP:Port)", color = Color(0xFFFFE0B2)) },
                text = {
                    OutlinedTextField(
                        value = tempHostInput,
                        onValueChange = { tempHostInput = it },
                        singleLine = true,
                        label = { Text("مثال: 10.226.198.90:3000", color = Color.White) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFFD99B52),
                            unfocusedBorderColor = Color(0xFF80CBC4)
                        )
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onServerHostChanged(tempHostInput.trim())
                            showServerDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD99B52))
                    ) { Text("ذخیره", color = Color(0xFF1B1B1B), fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { showServerDialog = false }) { Text("انصراف", color = Color.White) }
                }
            )
        }

        // Local Wi-Fi Direct Host/Join Dialog
        if (showLocalWifiDialog) {
            val myWifiIp = remember { DirectPeerTransport.getLocalWifiIp(context) }
            AlertDialog(
                onDismissRequest = { showLocalWifiDialog = false },
                containerColor = Color(0xFF183F42),
                title = { Text("بازی محلی روی وای‌فای (بدون اینترنت)", color = Color(0xFFFFE0B2)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("IP این گوشی: $myWifiIp", color = Color(0xFF80CBC4), fontWeight = FontWeight.Bold)
                        Button(
                            onClick = {
                                showLocalWifiDialog = false
                                onHostLocalWifi()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD99B52))
                        ) { Text("ساخت اتاق میزبان (Host)", color = Color(0xFF1B1B1B), fontWeight = FontWeight.Bold) }

                        HorizontalDivider(color = Color(0x44FFFFFF))
                        OutlinedTextField(
                            value = friendWifiIp,
                            onValueChange = { friendWifiIp = it },
                            singleLine = true,
                            label = { Text("IP گوشی دوست (برای پیوستن)", color = Color.White) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFFD99B52),
                                unfocusedBorderColor = Color(0xFF80CBC4)
                            )
                        )
                        Button(
                            onClick = {
                                showLocalWifiDialog = false
                                onJoinLocalWifi(friendWifiIp)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF26A69A))
                        ) { Text("ورود به اتاق دوست (Join)", color = Color.White, fontWeight = FontWeight.Bold) }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { showLocalWifiDialog = false }) { Text("بستن", color = Color.White) }
                }
            )
        }

        // Bluetooth Friend Host/Join Dialog
        if (showBluetoothDialog) {
            AlertDialog(
                onDismissRequest = { showBluetoothDialog = false },
                containerColor = Color(0xFF183F42),
                title = { Text("بازی بلوتوثی با دوست", color = Color(0xFFFFE0B2)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                showBluetoothDialog = false
                                onHostBluetooth(bluetoothAdapter)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD99B52))
                        ) { Text("ساخت اتاق بلوتوث (میزبان)", color = Color(0xFF1B1B1B), fontWeight = FontWeight.Bold) }

                        Text("یا انتخاب گوشی دوست از دستگاه‌های جفت‌شده:", color = Color(0xFFE0F2F1), fontSize = 12.sp)
                        if (pairedDevices.isEmpty()) {
                            Text("ابتدا دو گوشی را در تنظیمات بلوتوث اندروید جفت (Pair) کنید.", color = Color(0xFFFF8A80), fontSize = 12.sp)
                        } else {
                            pairedDevices.take(5).forEach { dev ->
                                Button(
                                    onClick = {
                                        showBluetoothDialog = false
                                        onJoinBluetooth(dev)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF26A69A))
                                ) { Text("اتصال به ${dev.name ?: dev.address}", color = Color.White) }
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { showBluetoothDialog = false }) { Text("بستن", color = Color.White) }
                }
            )
        }
    }
}

@Composable
private fun ModePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) Color(0xFFD99B52) else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFF1B1B1B) else Color(0xFFFFE0B2),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun TransparentHudIcon(assetName: String, fallback: String, size: Dp = 66.dp, onClick: (() -> Unit)? = null) {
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
