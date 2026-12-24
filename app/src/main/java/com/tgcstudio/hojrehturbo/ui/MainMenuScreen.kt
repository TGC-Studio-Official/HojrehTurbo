package com.tgcstudio.hojrehturbo.ui

import androidx.compose.ui.text.font.Font

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import android.widget.VideoView
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import com.tgcstudio.hojrehturbo.game.*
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
    economy: GameEconomyState,
    maxAllowedBoosterLevel: Int,
    onWatchAdReward: () -> Unit,
    onClaimDailyBonus: () -> Unit,
    onBuyCoinBundle: (CoinBundle) -> Unit,
    activeLoan: ActiveLoan? = null,
    onAcceptLoan: (LoanOffer) -> Unit = {},
    onRepayLoan: () -> Unit = {},
    onUpgradeOrBuyBooster: (BoosterType) -> Unit,
    onUpdateAudioSettings: (Boolean, Float, Boolean, Float, Boolean) -> Unit,
    onUpdateProfileAppearance: (String, Int, Boolean) -> Unit,
    onlineFormat: String = "1v1v1",
    onOnlineFormatChanged: (String) -> Unit = {},
    onPlayOnline: () -> Unit,
    onHostLocalWifi: () -> Unit,
    onJoinLocalWifi: (String) -> Unit,
    onHostBluetooth: (BluetoothAdapter?) -> Unit,
    onJoinBluetooth: (BluetoothAdapter?, BluetoothDevice) -> Unit,
    onCancelSearch: () -> Unit
) {
    val level = ProgressionSystem.calculateLevel(profile.totalCredits)
    val bazaarTitle = BazaarTitle.fromLevel(level).getTitle(profile.gender)
    val levelProgress = ProgressionSystem.creditsIntoCurrentLevel(profile.totalCredits)
    val levelTarget = ProgressionSystem.creditsRequiredForNextLevel(level)
    val progressFraction = (levelProgress.toFloat() / levelTarget).coerceIn(0f, 1f)

    var selectedMode by remember { mutableStateOf(0) }
    var activeModal by remember { mutableStateOf<String?>(null) }
    var showLocalWifiDialog by remember { mutableStateOf(false) }
    var showBluetoothDialog by remember { mutableStateOf(false) }

    var tempHostInput by remember(serverHost) { mutableStateOf(serverHost) }
    var roomPinInput by remember { mutableStateOf("") }
    var discoveredDevices by remember { mutableStateOf<List<BluetoothDevice>>(emptyList()) }
    var isScanningBt by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val bluetoothAdapter = remember {
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        bm?.adapter
    }

    val btDiscoverableLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        onHostBluetooth(bluetoothAdapter)
    }

    // Lifecycle-aware Background Music (stops immediately when leaving app / locking screen!)
    val mediaPlayer = remember {
        val bgmId = context.resources.getIdentifier("bgm_main_menu", "raw", context.packageName)
        if (bgmId != 0) {
            MediaPlayer.create(context, bgmId)?.apply { isLooping = true }
        } else null
    }

    LaunchedEffect(economy.musicEnabled, economy.musicVolume) {
        mediaPlayer?.let { mp ->
            val vol = if (economy.musicEnabled) economy.musicVolume else 0f
            mp.setVolume(vol, vol)
            if (economy.musicEnabled && !mp.isPlaying) {
                try { mp.start() } catch (_: Exception) {}
            } else if (!economy.musicEnabled && mp.isPlaying) {
                try { mp.pause() } catch (_: Exception) {}
            }
        }
    }

    DisposableEffect(lifecycleOwner, mediaPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    try { if (mediaPlayer?.isPlaying == true) mediaPlayer.pause() } catch (_: Exception) {}
                }
                Lifecycle.Event.ON_RESUME -> {
                    try {
                        if (economy.musicEnabled && mediaPlayer != null && !mediaPlayer.isPlaying) {
                            mediaPlayer.start()
                        }
                    } catch (_: Exception) {}
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            try {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            } catch (_: Exception) {}
        }
    }

    DisposableEffect(showBluetoothDialog) {
        if (!showBluetoothDialog || bluetoothAdapter == null) {
            onDispose {}
        } else {
            discoveredDevices = emptyList()
            isScanningBt = true

            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    when (intent?.action) {
                        BluetoothDevice.ACTION_FOUND -> {
                            val dev: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                            } else {
                                @Suppress("DEPRECATION")
                                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                            }
                            if (dev != null && discoveredDevices.none { it.address == dev.address }) {
                                discoveredDevices = discoveredDevices + dev
                            }
                        }
                        BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> isScanningBt = false
                    }
                }
            }

            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            }
            context.registerReceiver(receiver, filter)
            try {
                if (bluetoothAdapter.isDiscovering) bluetoothAdapter.cancelDiscovery()
                bluetoothAdapter.startDiscovery()
            } catch (_: Exception) {
                isScanningBt = false
            }

            onDispose {
                try { bluetoothAdapter.cancelDiscovery() } catch (_: Exception) {}
                try { context.unregisterReceiver(receiver) } catch (_: Exception) {}
                isScanningBt = false
            }
        }
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        showBluetoothDialog = true
    }

    val walkFrames = remember {
        val hq = sliceSpriteSheet(context, "shagerd_walk_hq", cols = 8, rows = 6, totalFrames = 48)
        if (hq.isNotEmpty()) hq else sliceSpriteSheet(context, "shagerd_lvl1_walk", cols = 10, rows = 7, totalFrames = 62)
    }
    val dance1Frames = remember { sliceSpriteSheet(context, "shagerd_dance_1", cols = 6, rows = 6, totalFrames = 36) }
    val dance2Frames = remember { sliceSpriteSheet(context, "shagerd_dance_2", cols = 6, rows = 6, totalFrames = 36) }

    var shagerdMode by remember { mutableStateOf(0) }
    var isWalkingIn by remember { mutableStateOf(walkFrames.isNotEmpty()) }
    var currentFrameIdx by remember { mutableStateOf(0) }
    val walkOffsetX = remember { Animatable(if (walkFrames.isNotEmpty()) -175f else 0f) }

    LaunchedEffect(walkFrames) {
        if (walkFrames.isNotEmpty() && shagerdMode == 0) {
            val totalSteps = walkFrames.size
            for (i in 0 until totalSteps) {
                if (shagerdMode != 0) break
                currentFrameIdx = i
                val progress = (i + 1f) / totalSteps
                walkOffsetX.snapTo(-175f * (1f - progress))
                delay(45L)
            }
            walkOffsetX.snapTo(0f)
            currentFrameIdx = 0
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
                    delay(150L)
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
        listOf(Color(0xF5183F42), Color(0xF50C2325))
    )

    val avatarAssetName = if (economy.avatarIndex == 0) "ic_avatar_default" else "ic_avatar_${economy.avatarIndex}"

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
                    TransparentHudIcon("ic_ads", "تبلیغ", size = 66.dp) { activeModal = "ads" }
                    TransparentHudIcon("ic_ranking", "رتبه", size = 66.dp) { activeModal = "ranking" }
                    TransparentHudIcon("ic_settings", "تنظیمات", size = 66.dp) { activeModal = "settings" }
                    TransparentHudIcon("ic_info", "راهنما", size = 66.dp) { activeModal = "info" }
                }

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TransparentHudIcon("ic_ledger", "دفترکل", size = 62.dp) { activeModal = "ledger" }
                        TransparentHudIcon("ic_shop", "فروشگاه", size = 62.dp) { activeModal = "shop" }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xEE143639))
                                .border(1.5.dp, copperBorderBrush, RoundedCornerShape(14.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ModePill("آنلاین", selectedMode == 0) { selectedMode = 0 }
                            ModePill("وای‌فای", selectedMode == 1) { selectedMode = 1 }
                            ModePill("بلوتوث", selectedMode == 2) { selectedMode = 2 }
                        }
                        if (selectedMode == 0) {
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xCC143639))
                                    .border(1.dp, Color(0x88D99B52), RoundedCornerShape(10.dp))
                                    .padding(2.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ModePill("1v1", onlineFormat == "1v1") { onOnlineFormatChanged("1v1") }
                                ModePill("1v1v1", onlineFormat == "1v1v1") { onOnlineFormatChanged("1v1v1") }
                            }
                        }

                        if (selectedMode == 0) {
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xCC183F42))
                                    .border(1.dp, Color(0xFFD99B52), RoundedCornerShape(8.dp))
                                    .clickable { activeModal = "settings" }
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("IP: $serverHost", color = Color(0xFFFFE0B2), fontSize = 10.sp)
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TransparentHudIcon("ic_loan", "وام بازار", size = 62.dp) { activeModal = "loan" }
                        TransparentHudIcon("ic_old_about", "درباره ما", size = 62.dp) { activeModal = "about" }
                    }
                }
            }

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (isSearching) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.86f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(panelBgBrush)
                            .border(2.dp, copperBorderBrush, RoundedCornerShape(20.dp))
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "در انتظار هم‌بازی...",
                            color = Color(0xFFFFE0B2),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (searchStatus.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = searchStatus,
                                color = Color(0xFF80CBC4),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x33FF5252))
                                .border(1.dp, Color(0xFFFF8A80), RoundedCornerShape(10.dp))
                                .clickable { onCancelSearch() }
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "لغو جستجو ✕",
                                color = Color(0xFFFF8A80),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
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
                                    1 -> {
                                        roomPinInput = ""
                                        showLocalWifiDialog = true
                                    }
                                    2 -> {
                                        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            arrayOf(
                                                Manifest.permission.BLUETOOTH_CONNECT,
                                                Manifest.permission.BLUETOOTH_SCAN,
                                                Manifest.permission.BLUETOOTH_ADVERTISE,
                                                Manifest.permission.ACCESS_FINE_LOCATION
                                            )
                                        } else {
                                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                                        }
                                        btPermissionLauncher.launch(perms)
                                    }
                                }
                            },
                        fallbackLabel = "▶ شروع بازی"
                    )
                }
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                ) {
                    val shagerdModifier = Modifier
                        .align(Alignment.BottomCenter)
                        .absoluteOffset(x = walkOffsetX.value.dp)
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
                        walkFrames.isNotEmpty() -> {
                            val frameBitmap = if (isWalkingIn) {
                                walkFrames[currentFrameIdx % walkFrames.size]
                            } else {
                                walkFrames.first()
                            }
                            Image(
                                bitmap = frameBitmap,
                                contentDescription = "shagerd_walk_idle",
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
                        TransparentHudIcon("ic_daily_bonus", "جایزه", size = 86.dp) { activeModal = "daily_bonus" }
                        TransparentHudIcon("ic_boosters", "تقویت", size = 86.dp) { activeModal = "boosters" }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(66.dp)
                            .clickable { activeModal = "avatar" },
                        contentAlignment = Alignment.Center
                    ) {
                        AssetImage(
                            name = avatarAssetName,
                            modifier = Modifier.fillMaxSize(),
                            fallbackLabel = "👤"
                        )
                    }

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
                                text = "$bazaarTitle - ${economy.displayName}",
                                color = Color(0xFFF3C68F),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1
                            )
                            Text(
                                text = "سطح ${level.toPersianDigits()}",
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
                                    text = "${levelProgress.toPersianDigits()} / ${levelTarget.toPersianDigits()} اعتبار تا سطح ${(level + 1).toPersianDigits()}",
                                    color = Color(0xFFE6C8A0),
                                    fontSize = 10.sp
                                )
                            }

                            Spacer(Modifier.width(10.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { activeModal = "shop" }
                            ) {
                                AssetImage("ic_coin_pouch", modifier = Modifier.size(26.dp), fallbackLabel = "🪙")
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = economy.coins.toPersianDigits(),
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

        // ==================== ALL FEATURE MODALS ====================
        when (activeModal) {
            "ads" -> {
                val remaining = (10 - economy.adsWatchedToday).coerceAtLeast(0)
                BazaarModalDialog(
                    title = "تماشای تبلیغ و دریافت سکه",
                    subtitle = "روزانه تا 10 تبلیغ تماشا کنید و هر بار 10 سکه بگیرید",
                    onDismiss = { activeModal = null }
                ) {
                    Text(
                        text = "باقی‌مانده امروز: ${remaining.toPersianDigits()} از 10",
                        color = Color(0xFFFFE082),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(12.dp))
                    BazaarActionButton(
                        text = if (remaining > 0) "تماشای ویدیو (+10 سکه)" else "سقف تبلیغ امروز تمام شد",
                        isPrimary = true,
                        enabled = remaining > 0,
                        onClick = { onWatchAdReward() }
                    )
                }
            }

            "settings" -> {
                var mOn by remember { mutableStateOf(economy.musicEnabled) }
                var mVol by remember { mutableStateOf(economy.musicVolume) }
                var sOn by remember { mutableStateOf(economy.sfxEnabled) }
                var sVol by remember { mutableStateOf(economy.sfxVolume) }
                var vib by remember { mutableStateOf(economy.vibrationEnabled) }

                BazaarModalDialog(
                    title = "تنظیمات صدا و بازی",
                    subtitle = "کنترل موسیقی، افکت‌های صوتی و سرور",
                    onDismiss = { activeModal = null }
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("موسیقی متن", color = Color.White, fontWeight = FontWeight.Bold)
                        Switch(checked = mOn, onCheckedChange = { mOn = it })
                    }
                    Slider(value = mVol, onValueChange = { mVol = it }, enabled = mOn)

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("افکت‌های صوتی (SFX)", color = Color.White, fontWeight = FontWeight.Bold)
                        Switch(checked = sOn, onCheckedChange = { sOn = it })
                    }
                    Slider(value = sVol, onValueChange = { sVol = it }, enabled = sOn)

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("لرزش هنگام برخورد میوه گندیده", color = Color.White, fontSize = 13.sp)
                        Switch(checked = vib, onCheckedChange = { vib = it })
                    }

                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = tempHostInput,
                        onValueChange = { tempHostInput = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("آدرس سرور آنلاین (IP:Port)", color = Color(0xFFB2DFDB)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFFD99B52),
                            unfocusedBorderColor = Color(0xFF4DB6AC)
                        )
                    )

                    Spacer(Modifier.height(14.dp))
                    BazaarActionButton(
                        text = "ذخیره تنظیمات",
                        isPrimary = true,
                        onClick = {
                            onUpdateAudioSettings(mOn, mVol, sOn, sVol, vib)
                            onServerHostChanged(tempHostInput.trim())
                            activeModal = null
                        }
                    )
                }
            }

            "daily_bonus" -> {
                val pulseAnim = rememberInfiniteTransition(label = "bonus_pulse")
                val glowAlpha by pulseAnim.animateFloat(
                    initialValue = 0.45f,
                    targetValue = 1.0f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(900, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "glow"
                )

                BazaarModalDialog(
                    title = "✨ صندوقچه عیدی روزانه ✨",
                    subtitle = "زنجیره حضور: روز ${economy.streakDay.toPersianDigits()} از 7 — هر روز 5 سکه بیشتر!",
                    onDismiss = { activeModal = null }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(listOf(1, 2, 3), listOf(4, 5, 6)).forEach { rowDays ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowDays.forEach { day ->
                                    val reward = day * 5
                                    val isCurrent = day == economy.streakDay
                                    val isClaimed = day < economy.streakDay || (isCurrent && economy.dailyBonusClaimedToday)
                                    val cardBg = when {
                                        isCurrent && !economy.dailyBonusClaimedToday -> Brush.verticalGradient(
                                            listOf(Color(0xFF8C5327), Color(0xFF4A2810))
                                        )
                                        isClaimed -> Brush.verticalGradient(
                                            listOf(Color(0xFF0E3B3E), Color(0xFF082224))
                                        )
                                        else -> Brush.verticalGradient(
                                            listOf(Color(0xAA163D40), Color(0xAA0C2426))
                                        )
                                    }
                                    val borderColor = when {
                                        isCurrent && !economy.dailyBonusClaimedToday -> Color(0xFFFFD54F).copy(alpha = glowAlpha)
                                        isClaimed -> Color(0xFF4DB6AC)
                                        else -> Color(0x55D99B52)
                                    }

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(cardBg)
                                            .border(if (isCurrent) 2.dp else 1.dp, borderColor, RoundedCornerShape(14.dp))
                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = if (isCurrent) "امروز" else "روز ${day.toPersianDigits()}",
                                            color = if (isCurrent) Color(0xFFFFE082) else Color(0xFFB2DFDB),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        AssetImage(
                                            name = if (isClaimed) "ic_bonus_chest_open" else "ic_bonus_chest_closed",
                                            modifier = Modifier.size(36.dp),
                                            fallbackLabel = if (isClaimed) "✅" else "🎁"
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = if (isClaimed) "گرفتی!" else "+${reward.toPersianDigits()} سکه",
                                            color = if (isClaimed) Color(0xFF80CBC4) else Color(0xFF69F0AE),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                        }

                        val day7Current = economy.streakDay == 7
                        val day7Claimed = day7Current && economy.dailyBonusClaimedToday
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFF5C3314), Color(0xFF9C5D25), Color(0xFF5C3314))
                                    )
                                )
                                .border(
                                    2.dp,
                                    if (day7Current && !day7Claimed) Color(0xFFFFEA00).copy(alpha = glowAlpha) else Color(0xFFE5AA5E),
                                    RoundedCornerShape(16.dp)
                                )
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AssetImage(
                                    name = if (day7Claimed) "ic_bonus_chest_open" else "ic_bonus_chest_closed",
                                    modifier = Modifier.size(44.dp),
                                    fallbackLabel = "👑"
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "روز 7 - گنجینه بزرگ بازار",
                                        color = Color(0xFFFFE082),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = "پاداش ویژه هفتمین روز متوالی",
                                        color = Color(0xFFFFECB3),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            Text(
                                text = if (day7Claimed) "✓" else "+35 سکه",
                                color = Color(0xFF69F0AE),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    val todayReward = economy.streakDay * 5
                    BazaarActionButton(
                        text = if (economy.dailyBonusClaimedToday) "عیدی امروز دریافت شد ✓" else "باز کردن صندوقچه (+${todayReward.toPersianDigits()} سکه)",
                        isPrimary = true,
                        enabled = !economy.dailyBonusClaimedToday,
                        onClick = { onClaimDailyBonus() }
                    )
                }
            }

            "boosters" -> {
                BazaarModalDialog(
                    title = "تقویت‌کننده‌های حجره (Boosters)",
                    subtitle = "سقف ارتقا بر اساس مقام فعلی ($bazaarTitle): سطح ${maxAllowedBoosterLevel.toPersianDigits()} از 10",
                    onDismiss = { activeModal = null }
                ) {
                    val boosterScroll = rememberScrollState()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp)
                                .verticalScroll(boosterScroll),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BoosterType.entries.forEach { b ->
                                val curLvl = economy.boosterLevels[b] ?: 0
                                val levelLocked = playerLevel < b.minPlayerLevel
                                val titleLocked = curLvl >= maxAllowedBoosterLevel && curLvl < 10
                                val cost = b.upgradeCostForNext(curLvl)
                                val canBuy = !levelLocked && !titleLocked && curLvl < 10 && economy.coins >= cost

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xAA0A1D1F))
                                        .border(1.dp, Color(0x66D99B52), RoundedCornerShape(12.dp))
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        AssetImage(name = b.iconRes, modifier = Modifier.size(40.dp))
                                        Column {
                                            Text(
                                                text = "${b.titleFa} (سطح ${curLvl.toPersianDigits()})",
                                                color = Color(0xFFFFE082),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                            Text(
                                                text = b.descFa,
                                                color = Color(0xFFD7CCC8),
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (canBuy) Color(0xFFFFB300) else Color(0x44FFFFFF))
                                            .clickable(enabled = canBuy) { onUpgradeBooster(b) }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = when {
                                                levelLocked -> "سطح ${b.minPlayerLevel.toPersianDigits()}+"
                                                curLvl >= 10 -> "تکمیل"
                                                titleLocked -> "ارتقای مقام"
                                                curLvl == 0 -> "باز کردن\n${cost.toPersianDigits()} سکه"
                                                else -> "ارتقا\n${cost.toPersianDigits()} سکه"
                                            },
                                            color = if (canBuy) Color(0xFF1B1B1B) else Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }

                        if (boosterScroll.maxValue > 0) {
                            val fraction = (boosterScroll.value.toFloat() / boosterScroll.maxValue.toFloat()).coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .width(4.dp)
                                    .height(280.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color(0x44FFFFFF))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .offset(y = (220f * fraction).dp)
                                        .width(4.dp)
                                        .height(60.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color(0xFFFFD54F))
                                )
                            }
                        }
                    }
                }
            }

            "shop" -> {
                BazaarModalDialog(
                    title = "🏛️ سرای سکه و صرافی بازار 🏛️",
                    subtitle = "کیسه فعلی شما: ${economy.coins.toPersianDigits()} سکه طلا",
                    onDismiss = { activeModal = null }
                ) {
                    AssetImage(
                        name = "bg_shop_banner",
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 76.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.height(8.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        COIN_SHOP_BUNDLES.chunked(2).forEach { rowBundles ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowBundles.forEach { bundle ->
                                    val isFeatured = bundle.sku == "coins_1000" || bundle.sku == "coins_100000"
                                    val stallBg = if (isFeatured) {
                                        Brush.verticalGradient(listOf(Color(0xFF3E2714), Color(0xFF163D40), Color(0xFF0C2325)))
                                    } else {
                                        Brush.verticalGradient(listOf(Color(0xFF1C4A4E), Color(0xFF0E282A)))
                                    }

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp, bottomStart = 14.dp, bottomEnd = 14.dp))
                                            .background(stallBg)
                                            .border(
                                                if (isFeatured) 2.dp else 1.5.dp,
                                                if (isFeatured) Color(0xFFFFD54F) else Color(0xFFD99B52),
                                                RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp, bottomStart = 14.dp, bottomEnd = 14.dp)
                                            )
                                            .clickable { onBuyCoinBundle(bundle) }
                                            .padding(10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isFeatured) Color(0xFFD99B52) else Color(0x660A1D1F))
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = bundle.badgeFa,
                                                color = if (isFeatured) Color(0xFF1B120B) else Color(0xFFFFE0B2),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }

                                        Spacer(Modifier.height(6.dp))

                                        Box(
                                            modifier = Modifier
                                                .size(86.dp)
                                                .background(
                                                    Brush.radialGradient(
                                                        listOf(Color(0x55FFD54F), Color.Transparent)
                                                    ),
                                                    CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            AssetImage(
                                                name = bundle.iconName,
                                                modifier = Modifier.size(78.dp),
                                                fallbackLabel = "🪙"
                                            )
                                        }

                                        Spacer(Modifier.height(4.dp))

                                        Text(
                                            text = "${bundle.coins.toPersianDigits()} سکه",
                                            color = Color(0xFFFFEA00),
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 16.sp
                                        )

                                        Spacer(Modifier.height(8.dp))

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    Brush.horizontalGradient(
                                                        listOf(Color(0xFF00695C), Color(0xFF26A69A), Color(0xFF00695C))
                                                    )
                                                )
                                                .border(1.dp, Color(0xFFFFE082), RoundedCornerShape(10.dp))
                                                .padding(vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = bundle.priceTomansLabel,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "info" -> {
                BazaarModalDialog(
                    title = "راهنمای بازی حجره توربو",
                    subtitle = "",
                    onDismiss = { activeModal = null }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("1. جمع‌آوری میوه‌های سالم: روی میوه‌های تازه ضربه بزنید تا امتیاز و اعتبار سبد شما بالا برود.", color = Color.White, fontSize = 13.sp)
                        Text("2. پرتاب میوه‌های گندیده: میوه‌های گندیده را به سمت چپ یا راست بکشید (Swipe) تا به حجره حریفان پرتاب شوند!", color = Color(0xFFFFCC80), fontSize = 13.sp)
                        Text("3. آخرین بازمانده برنده است: اگر کف حجره حریفی پر از میوه گندیده شود حذف می‌شود و رقابت تا آخرین نفر ادامه دارد.", color = Color(0xFF80CBC4), fontSize = 13.sp)
                        Text("4. بوسترها و ارتقا: از پایین صفحه در حین بازی بوسترهای فعال را بزنید و با سکه‌هایتان آن‌ها را ارتقا دهید.", color = Color(0xFFE0F2F1), fontSize = 13.sp)
                    }
                }
            }

            "about" -> {
                BazaarModalDialog(
                    title = "درباره ما - استودیو TGC",
                    subtitle = "The Gaming Couple Studio",
                    onDismiss = { activeModal = null }
                ) {
                    Text(
                        text = "به زودی...\nما یک زوج علاقه‌مند به بازی‌سازی هستیم که تصمیم گرفتیم با عشق و خلاقیت، بازی‌هایی با حال‌وهوای اصیل ایرانی بسازیم. حجره توربو اولین ثمره این مسیر مشترک است!",
                        color = Color(0xFFFFE0B2),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }

            "avatar" -> {
                var nameInput by remember { mutableStateOf(economy.displayName) }
                var pickedAvatar by remember { mutableStateOf(economy.avatarIndex) }
                var isFemale by remember { mutableStateOf(profile.gender == PlayerGender.FEMALE) }

                BazaarModalDialog(
                    title = "ویرایش پروفایل حجره‌دار",
                    subtitle = "نام کاربری ثابت: ${profile.username}",
                    onDismiss = { activeModal = null }
                ) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { if (it.length <= 18) nameInput = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("نام نمایشی شما در بازی", color = Color(0xFFB2DFDB)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFFD99B52),
                            unfocusedBorderColor = Color(0xFF4DB6AC)
                        )
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("عنوان لقب:", color = Color.White, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ModePill("آقا", !isFemale) { isFemale = false }
                            ModePill("بانو", isFemale) { isFemale = true }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("انتخاب تصویر پروفایل:", color = Color(0xFFE6C8A0), fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        (0..3).forEach { idx ->
                            val icon = if (idx == 0) "ic_avatar_default" else "ic_avatar_$idx"
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x660A1D1F))
                                    .border(
                                        2.dp,
                                        if (pickedAvatar == idx) Color(0xFFFFD54F) else Color(0x44FFFFFF),
                                        CircleShape
                                    )
                                    .clickable { pickedAvatar = idx }
                                    .padding(4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                AssetImage(name = icon, modifier = Modifier.fillMaxSize(), fallbackLabel = "👤${(idx + 1).toPersianDigits()}")
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    BazaarActionButton(
                        text = "ذخیره تغییرات پروفایل",
                        isPrimary = true,
                        onClick = {
                            onUpdateProfileAppearance(nameInput, pickedAvatar, isFemale)
                            activeModal = null
                        }
                    )
                }
            }

            "loan" -> {
                LoanMerchantDialog(
                    maxLoanAmount = profile.totalCredits.coerceAtLeast(0),
                    playerCoins = economy.coins,
                    activeLoan = activeLoan,
                    onSignLoan = { offer ->
                        onAcceptLoan(offer)
                        activeModal = null
                    },
                    onRepayLoan = {
                        onRepayLoan()
                        activeModal = null
                    },
                    onDismiss = { activeModal = null }
                )
            }

            "ranking", "ledger" -> {
                BazaarModalDialog(
                    title = "بخش ویژه بازار",
                    subtitle = "به زودی فعال می‌شود",
                    onDismiss = { activeModal = null }
                ) {
                    Text(
                        text = "به زودی این بخش در به‌روزرسانی بعدی بازارچه باز خواهد شد!",
                        color = Color(0xFFFFE0B2),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Local Wi-Fi 4-Digit PIN Modal
        if (showLocalWifiDialog) {
            BazaarModalDialog(
                title = "رقابت محلی روی وای‌فای",
                subtitle = "بدون نیاز به اینترنت — هر دو گوشی به یک وای‌فای وصل باشند",
                onDismiss = { showLocalWifiDialog = false }
            ) {
                BazaarActionButton(
                    text = "ساخت حجره میزبان و دریافت کد 4 رقمی",
                    isPrimary = true,
                    onClick = {
                        showLocalWifiDialog = false
                        onHostLocalWifi()
                    }
                )

                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = Color(0x44D99B52))
                    Text("  یا ورود با کد دوست  ", color = Color(0xFFE6C8A0), fontSize = 12.sp)
                    HorizontalDivider(modifier = Modifier.weight(1f), color = Color(0x44D99B52))
                }
                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = roomPinInput,
                    onValueChange = { if (it.length <= 4) roomPinInput = it.filter { ch -> ch.isDigit() } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = LocalTextStyle.current.copy(
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        letterSpacing = 6.sp
                    ),
                    label = { Text("کد 4 رقمی اتاق میزبان", color = Color(0xFFB2DFDB)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color(0xFFFFE082),
                        unfocusedTextColor = Color(0xFFFFE082),
                        focusedBorderColor = Color(0xFFD99B52),
                        unfocusedBorderColor = Color(0xFF4DB6AC)
                    )
                )

                Spacer(Modifier.height(10.dp))
                BazaarActionButton(
                    text = "پیوستن به اتاق دوست",
                    isPrimary = false,
                    enabled = roomPinInput.length == 4,
                    onClick = {
                        showLocalWifiDialog = false
                        onJoinLocalWifi(roomPinInput)
                    }
                )
            }
        }

        // SHAREit-Style Bluetooth Radar Scanner Modal
        if (showBluetoothDialog) {
            val radarAnim = rememberInfiniteTransition(label = "radar")
            val pulseScale by radarAnim.animateFloat(
                initialValue = 0.25f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1400, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "pulse"
            )

            BazaarModalDialog(
                title = "رادار بلوتوثی بازی (بدون جفت‌سازی)",
                subtitle = "یک نفر میزبان شود و نفر دوم روی نام گوشی ضربه بزند",
                onDismiss = { showBluetoothDialog = false }
            ) {
                BazaarActionButton(
                    text = "ساخت اتاق میزبان (قابل مشاهده شدن)",
                    isPrimary = true,
                    onClick = {
                        showBluetoothDialog = false
                        val discoverableIntent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
                        }
                        try {
                            btDiscoverableLauncher.launch(discoverableIntent)
                        } catch (_: Exception) {
                            onHostBluetooth(bluetoothAdapter)
                        }
                    }
                )

                Spacer(Modifier.height(14.dp))

                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(Color(0x550A1D1F))
                        .border(1.5.dp, Color(0xFF4DB6AC), CircleShape)
                        .clickable {
                            try {
                                discoveredDevices = emptyList()
                                bluetoothAdapter?.cancelDiscovery()
                                bluetoothAdapter?.startDiscovery()
                                isScanningBt = true
                            } catch (_: Exception) {}
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            color = Color(0xFF26A69A).copy(alpha = 1f - pulseScale),
                            radius = (size.minDimension / 2f) * pulseScale,
                            style = Stroke(width = 3f)
                        )
                        drawCircle(color = Color(0xFFD99B52), radius = 8f)
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (isScanningBt) "رادار در حال اسکن گوشی‌های نزدیک..." else "برای اسکن مجدد روی رادار ضربه بزنید",
                    color = Color(0xFF80CBC4),
                    fontSize = 11.sp
                )

                Spacer(Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 170.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (discoveredDevices.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0x440A1D1F))
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "در انتظار شناسایی گوشی میزبان...\n(مکان/Location گوشی برای اسکن بلوتوث روشن باشد)",
                                color = Color(0xFFD7CCC8),
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        discoveredDevices.take(8).forEach { dev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xCC0E2C2F))
                                    .border(1.5.dp, Color(0xFFD99B52), RoundedCornerShape(12.dp))
                                    .clickable {
                                        showBluetoothDialog = false
                                        onJoinBluetooth(bluetoothAdapter, dev)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = dev.name ?: "گوشی ناشناس",
                                        color = Color(0xFFFFE082),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1
                                    )
                                    Text(text = dev.address, color = Color(0xFF80CBC4), fontSize = 10.sp)
                                }
                                Text(
                                    text = "ورود به بازی ←",
                                    color = Color(0xFF69F0AE),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


}

@Composable
private fun BazaarModalDialog(
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val copperBorder = Brush.horizontalGradient(
        listOf(Color(0xFF8C5327), Color(0xFFE5AA5E), Color(0xFF8C5327))
    )
    val bgBrush = Brush.verticalGradient(
        listOf(Color(0xFA1A4548), Color(0xFA0D2527))
    )

    Dialog(onDismissRequest = onDismiss) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(bgBrush)
                .border(2.5.dp, copperBorder, RoundedCornerShape(24.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                color = Color(0xFFFFE082),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                color = Color(0xFFB2DFDB),
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))

            content()

            Spacer(Modifier.height(12.dp))
            Text(
                text = "بستن پنجره",
                color = Color(0xFFE6C8A0),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clickable { onDismiss() }
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }
        }
    }
}

@Composable
private fun BazaarActionButton(
    text: String,
    isPrimary: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val fill = when {
        !enabled -> Brush.horizontalGradient(listOf(Color(0xFF37474F), Color(0xFF455A64)))
        isPrimary -> Brush.horizontalGradient(listOf(Color(0xFFB87333), Color(0xFFE5AA5E), Color(0xFFB87333)))
        else -> Brush.horizontalGradient(listOf(Color(0xFF00695C), Color(0xFF26A69A), Color(0xFF00695C)))
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(fill)
            .border(1.5.dp, if (enabled) Color(0xFFFFE0B2) else Color(0x44FFFFFF), RoundedCornerShape(14.dp))
            .then(if (enabled) Modifier.clickable { onClick() } else Modifier)
            .padding(vertical = 12.dp, horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (!enabled) Color(0x88FFFFFF) else if (isPrimary) Color(0xFF1B120B) else Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ModePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0xFFD99B52) else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFF1B1B1B) else Color(0xFFFFE0B2),
            fontSize = 12.sp,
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


@Composable
private fun LoanMerchantDialog(
    maxLoanAmount: Int,
    playerCoins: Int,
    activeLoan: ActiveLoan?,
    onSignLoan: (LoanOffer) -> Unit,
    onRepayLoan: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val askVideoId = remember {
        context.resources.getIdentifier("loan_ask", "raw", context.packageName)
    }
    val introVideoId = remember {
        context.resources.getIdentifier("loan_intro", "raw", context.packageName)
    }
    val handwritingFontId = remember {
        context.resources.getIdentifier("handwriting", "font", context.packageName)
    }
    val handwritingFamily = remember(handwritingFontId) {
        if (handwritingFontId != 0) FontFamily(Font(handwritingFontId)) else FontFamily.Cursive
    }

    // 0 = play loan_ask.mp4, 1 = slider amount selector, 2 = play loan_intro.mp4, 3 = transparent handwritten contract on paper
    var stage by remember {
        mutableStateOf(
            when {
                activeLoan != null -> 4
                askVideoId != 0 -> 0
                else -> 1
            }
        )
    }
    var selectedAmount by remember(maxLoanAmount) {
        mutableStateOf(maxLoanAmount.toFloat())
    }
    val chosenPrincipal = selectedAmount.toInt().coerceIn(0, maxLoanAmount)
    val currentOffer = remember(chosenPrincipal) { calculateLoanOffer(chosenPrincipal) }
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }

    LaunchedEffect(stage, introVideoId) {
        if (stage == 2) {
            if (introVideoId == 0) {
                stage = 3
            } else {
                delay(7800L)
                stage = 3
            }
        }
    }

    val copperBorder = Brush.horizontalGradient(
        listOf(Color(0xFF8C5327), Color(0xFFE5AA5E), Color(0xFF8C5327))
    )

    Dialog(onDismissRequest = onDismiss) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFA143639))
                    .border(2.5.dp, copperBorder, RoundedCornerShape(22.dp))
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "📜 حجره‌دار وام و اعتبار",
                        color = Color(0xFFFFE082),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    if (stage == 0 || stage == 2) {
                        Text(
                            text = "رد کردن ⏭",
                            color = Color(0xFF80CBC4),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x44000000))
                                .clickable {
                                    if (stage == 0) {
                                        stage = 1
                                    } else {
                                        videoViewRef?.let { vv ->
                                            try {
                                                if (vv.duration > 8500) vv.seekTo(8500)
                                            } catch (_: Exception) {}
                                        }
                                        stage = 3
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                when (stage) {
                    // STAGE 0: New First Animation (loan_ask.mp4)
                    0 -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF1E130C))
                                .border(1.5.dp, Color(0xFFD99B52), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            AndroidView(
                                factory = { ctx ->
                                    VideoView(ctx).apply {
                                        setVideoURI(Uri.parse("android.resource://${ctx.packageName}/$askVideoId"))
                                        setOnPreparedListener { mp ->
                                            mp.isLooping = false
                                            start()
                                        }
                                        setOnCompletionListener { stage = 1 }
                                        setOnErrorListener { _, _, _ ->
                                            stage = 1
                                            true
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // STAGE 1: Slider Amount Selection (max = player's current credit)
                    1 -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xAA0A1D1F))
                                .border(1.dp, Color(0x66D99B52), RoundedCornerShape(14.dp))
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "مبلغ وام درخواستی را انتخاب کنید",
                                color = Color(0xFFFFE0B2),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "حداکثر مجاز (معادل اعتبار شما): ${maxLoanAmount.toPersianDigits()} سکه",
                                color = Color(0xFF80CBC4),
                                fontSize = 12.sp
                            )
                            Spacer(Modifier.height(10.dp))

                            if (maxLoanAmount <= 0) {
                                Text(
                                    text = "برای دریافت وام، ابتدا کمی اعتبار در بازی جمع کنید!",
                                    color = Color(0xFFFFAB91),
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                            } else {
                                Text(
                                    text = "${chosenPrincipal.toPersianDigits()} سکه",
                                    color = Color(0xFFFFD54F),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Slider(
                                    value = selectedAmount,
                                    onValueChange = { selectedAmount = it },
                                    valueRange = 0f..maxLoanAmount.toFloat()
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "بازپرداخت (با 20٪ سود): ${currentOffer.repayCoins.toPersianDigits()} سکه",
                                    color = Color(0xFFFFAB91),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "مهلت: 1 هفته واقعی (تأخیر = 10٪ کسر اعتبار در هر روز)",
                                    color = Color(0xFFD7CCC8),
                                    fontSize = 11.sp,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(12.dp))
                                BazaarActionButton(
                                    text = "ادامه و تنظیم سند",
                                    isPrimary = true,
                                    enabled = chosenPrincipal > 0,
                                    onClick = { stage = 2 }
                                )
                            }
                        }
                    }

                    // STAGE 2 & 3: loan_intro.mp4 + Transparent Handwritten Contract directly on held paper
                    2, 3 -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF1E130C))
                                .border(1.5.dp, Color(0xFFD99B52), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (introVideoId != 0) {
                                AndroidView(
                                    factory = { ctx ->
                                        VideoView(ctx).apply {
                                            setVideoURI(Uri.parse("android.resource://${ctx.packageName}/$introVideoId"))
                                            setOnPreparedListener { mp ->
                                                mp.isLooping = false
                                                start()
                                            }
                                            setOnCompletionListener { stage = 3 }
                                            setOnErrorListener { _, _, _ ->
                                                stage = 3
                                                true
                                            }
                                            videoViewRef = this
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            // TRANSPARENT handwritten text directly over the merchant's held white paper
                            androidx.compose.animation.AnimatedVisibility(
                                visible = stage == 3,
                                enter = fadeIn(animationSpec = tween(450)),
                                modifier = Modifier
                                    .fillMaxWidth(0.62f)
                                    .fillMaxHeight(0.80f)
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 8.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "سند وام بازارچه",
                                        color = Color(0xFF261812),
                                        fontFamily = handwritingFamily,
                                        fontStyle = FontStyle.Italic,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center
                                    )
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "مبلغ وام: ${currentOffer.principalCoins.toPersianDigits()} سکه",
                                            color = Color(0xFF1A237E),
                                            fontFamily = handwritingFamily,
                                            fontStyle = FontStyle.Italic,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                        Text(
                                            text = "بازپرداخت: ${currentOffer.repayCoins.toPersianDigits()} سکه",
                                            color = Color(0xFF880E4F),
                                            fontFamily = handwritingFamily,
                                            fontStyle = FontStyle.Italic,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                        Text(
                                            text = "مهلت: 7 روز (20٪ سود)",
                                            color = Color(0xFF2E1E16),
                                            fontFamily = handwritingFamily,
                                            fontStyle = FontStyle.Italic,
                                            fontSize = 10.sp
                                        )
                                        Text(
                                            text = "تأخیر: روزی 10٪ کسر اعتبار",
                                            color = Color(0xFF4E342E),
                                            fontFamily = handwritingFamily,
                                            fontStyle = FontStyle.Italic,
                                            fontSize = 10.sp
                                        )
                                    }
                                    Text(
                                        text = "امضا: ..............",
                                        color = Color(0xFF1A237E),
                                        fontFamily = handwritingFamily,
                                        fontStyle = FontStyle.Italic,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        if (stage == 3) {
                            BazaarActionButton(
                                text = "✍️ امضای قرارداد و دریافت ${currentOffer.principalCoins.toPersianDigits()} سکه",
                                isPrimary = true,
                                onClick = { onSignLoan(currentOffer) }
                            )
                        } else {
                            Text(
                                text = "حجره‌دار در حال نوشتن سند وام شماست...",
                                color = Color(0xFFE6C8A0),
                                fontSize = 12.sp
                            )
                        }
                    }

                    // STAGE 4: Active Loan Repayment View
                    4 -> if (activeLoan != null) {
                        val now = System.currentTimeMillis()
                        val remainingMs = activeLoan.dueAtMs - now
                        val oneDayMs = 24L * 60L * 60L * 1000L
                        val isOverdue = remainingMs < 0L
                        val daysVal = if (isOverdue) {
                            ((-remainingMs) / oneDayMs).toInt().coerceAtLeast(1)
                        } else {
                            ((remainingMs / oneDayMs) + 1).toInt()
                        }
                        val canRepay = playerCoins >= activeLoan.repayCoins

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xAA0A1D1F))
                                .border(1.dp, if (isOverdue) Color(0xFFFF5252) else Color(0xFFD99B52), RoundedCornerShape(14.dp))
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (isOverdue) "⚠️ وام شما معوق شده است!" else "شما یک وام فعال دارید",
                                color = if (isOverdue) Color(0xFFFF8A80) else Color(0xFFFFE082),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "مبلغ دریافتی: ${activeLoan.principalCoins.toPersianDigits()} سکه",
                                color = Color.White,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "مبلغ بازپرداخت: ${activeLoan.repayCoins.toPersianDigits()} سکه",
                                color = Color(0xFFFFD54F),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = if (isOverdue) {
                                    "تأخیر: ${daysVal.toPersianDigits()} روز (هر روز 10٪ اعتبار کسر می‌شود)"
                                } else {
                                    "مهلت باقی‌مانده: حدود ${daysVal.toPersianDigits()} روز"
                                },
                                color = if (isOverdue) Color(0xFFFF8A80) else Color(0xFF80CBC4),
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(12.dp))
                            BazaarActionButton(
                                text = if (canRepay) {
                                    "تسویه وام (${activeLoan.repayCoins.toPersianDigits()} سکه)"
                                } else {
                                    "سکه کافی نیست (${activeLoan.repayCoins.toPersianDigits()} لازم است)"
                                },
                                isPrimary = true,
                                enabled = canRepay,
                                onClick = onRepayLoan
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text(
                    text = "بستن پنجره",
                    color = Color(0xFFE6C8A0),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { onDismiss() }
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
        }
    }
}
