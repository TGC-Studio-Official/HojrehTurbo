package com.tgcstudio.hojrehturbo

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import com.tgcstudio.hojrehturbo.game.*
import com.tgcstudio.hojrehturbo.network.DirectPeerTransport
import com.tgcstudio.hojrehturbo.network.HaioClient
import com.tgcstudio.hojrehturbo.network.MatchTransport
import com.tgcstudio.hojrehturbo.network.SupabaseClient
import com.tgcstudio.hojrehturbo.ui.AuthScreen
import com.tgcstudio.hojrehturbo.ui.GameplayScreen
import com.tgcstudio.hojrehturbo.ui.MainMenuScreen
import com.tgcstudio.hojrehturbo.ui.SplashScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val profileStore = PlayerProfileStore(this)
        val economyStore = EconomyStore(this)
        val loanStore = LoanStore(this)
        val netPrefs = getSharedPreferences("hojreh_net_prefs", Context.MODE_PRIVATE)

        val customFontId = listOf("npiesfahan", "bazaar_font", "vazirmatn_regular", "game_font")
            .map { resources.getIdentifier(it, "font", packageName) }
            .firstOrNull { it != 0 } ?: 0
        com.tgcstudio.hojrehturbo.ui.useAsciiDigitsForCustomFont = (customFontId != 0)
        val appFontFamily = if (customFontId != 0) FontFamily(Font(customFontId)) else FontFamily.Default
        val defaultTypo = Typography()
        val appTypography = Typography(
            displayLarge = defaultTypo.displayLarge.copy(fontFamily = appFontFamily),
            displayMedium = defaultTypo.displayMedium.copy(fontFamily = appFontFamily),
            displaySmall = defaultTypo.displaySmall.copy(fontFamily = appFontFamily),
            headlineLarge = defaultTypo.headlineLarge.copy(fontFamily = appFontFamily),
            headlineMedium = defaultTypo.headlineMedium.copy(fontFamily = appFontFamily),
            headlineSmall = defaultTypo.headlineSmall.copy(fontFamily = appFontFamily),
            titleLarge = defaultTypo.titleLarge.copy(fontFamily = appFontFamily),
            titleMedium = defaultTypo.titleMedium.copy(fontFamily = appFontFamily),
            titleSmall = defaultTypo.titleSmall.copy(fontFamily = appFontFamily),
            bodyLarge = defaultTypo.bodyLarge.copy(fontFamily = appFontFamily),
            bodyMedium = defaultTypo.bodyMedium.copy(fontFamily = appFontFamily),
            bodySmall = defaultTypo.bodySmall.copy(fontFamily = appFontFamily),
            labelLarge = defaultTypo.labelLarge.copy(fontFamily = appFontFamily),
            labelMedium = defaultTypo.labelMedium.copy(fontFamily = appFontFamily),
            labelSmall = defaultTypo.labelSmall.copy(fontFamily = appFontFamily)
        )

        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            MaterialTheme(typography = appTypography) {
            var showSplash by remember { mutableStateOf(true) }
            var isLoggedIn by remember { mutableStateOf(profileStore.isLoggedIn()) }
            var profile by remember { mutableStateOf(profileStore.loadProfile()) }
            var economy by remember { mutableStateOf(economyStore.load(profile.username)) }
            var activeLoan by remember { mutableStateOf(loanStore.loadActiveLoan()) }

            // Apply 10% daily credit penalty on overdue loans whenever app opens
            LaunchedEffect(Unit) {
                val (updatedCredits, updatedLoan, penalizedDays) = loanStore.applyOverduePenaltyIfNeeded(profile.totalCredits)
                activeLoan = updatedLoan
                if (penalizedDays > 0 && updatedCredits != profile.totalCredits) {
                    val penalizedProfile = profile.copy(totalCredits = updatedCredits)
                    profile = penalizedProfile
                    profileStore.saveProfile(penalizedProfile)
                    SupabaseClient.syncProfile(penalizedProfile)
                }
            }
            val scope = rememberCoroutineScope()

            var serverHost by remember {
                mutableStateOf(netPrefs.getString("server_host", "hojreh-turbo-server.onrender.com") ?: "hojreh-turbo-server.onrender.com")
            }
            var searchStatus by remember { mutableStateOf("") }
            var isOnlineSearch by remember { mutableStateOf(false) }
            var onlineFormat by remember { mutableStateOf("1v1v1") }

            var inGame by remember { mutableStateOf(false) }
            var isSearching by remember { mutableStateOf(false) }
            var isBotMatch by remember { mutableStateOf(true) }
            var isTwoPlayerTest by remember { mutableStateOf(false) }
            var activeTransport by remember { mutableStateOf<MatchTransport?>(null) }

            var incomingOpponentState by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
            var incomingOpponentBooster by remember { mutableStateOf("") }
            var incomingRottenTick by remember { mutableStateOf(0) }

            LaunchedEffect(isSearching, isOnlineSearch) {
                if (isSearching && isOnlineSearch) {
                    delay(12000L)
                    if (isSearching && isOnlineSearch) {
                        isSearching = false
                        isBotMatch = true
                        isTwoPlayerTest = false
                        inGame = true
                    }
                }
            }

            if (showSplash) {
                SplashScreen(onSplashFinished = { showSplash = false })
            } else if (!isLoggedIn) {
                AuthScreen(
                    onAuthenticated = { loadedProfile ->
                        profileStore.saveProfile(loadedProfile)
                        profile = loadedProfile
                        economy = economyStore.load(loadedProfile.username)
                        isLoggedIn = true
                    }
                )
            } else if (!inGame) {
                MainMenuScreen(
                    isSearching = isSearching,
                    searchStatus = searchStatus,
                    serverHost = serverHost,
                    onServerHostChanged = { newHost ->
                        serverHost = newHost
                        netPrefs.edit().putString("server_host", newHost).apply()
                    },
                    profile = profile,
                    economy = economy,
                    maxAllowedBoosterLevel = economyStore.maxAllowedBoosterLevelForTitle(profile.totalCredits),
                    onWatchAdReward = {
                        val (newCoins, newCount) = economyStore.recordAdWatched(economy.coins, economy.adsWatchedToday)
                        economy = economy.copy(coins = newCoins, adsWatchedToday = newCount)
                    },
                    onClaimDailyBonus = {
                        val newCoins = economyStore.claimDailyBonus(economy.coins, economy.streakDay)
                        economy = economy.copy(coins = newCoins, dailyBonusClaimedToday = true)
                    },
                    activeLoan = activeLoan,
                    onAcceptLoan = { offer ->
                        activeLoan = loanStore.saveNewLoan(offer)
                        val nextCoins = economy.coins + offer.principalCoins
                        economyStore.saveCoins(nextCoins)
                        economy = economy.copy(coins = nextCoins)
                    },
                    onRepayLoan = {
                        val loan = activeLoan
                        if (loan != null && economy.coins >= loan.repayCoins) {
                            val nextCoins = economy.coins - loan.repayCoins
                            economyStore.saveCoins(nextCoins)
                            economy = economy.copy(coins = nextCoins)
                            loanStore.clearLoan()
                            activeLoan = null
                        }
                    },
                    onBuyCoinBundle = { bundle ->
                        val nextCoins = economy.coins + bundle.coins
                        economyStore.saveCoins(nextCoins)
                        economy = economy.copy(coins = nextCoins)
                    },
                    onUpgradeOrBuyBooster = { bType ->
                        val curLvl = economy.boosterLevels[bType] ?: 0
                        val cost = bType.upgradeCostFromLevel(curLvl)
                        if (economy.coins >= cost && curLvl < 10) {
                            val nextCoins = economy.coins - cost
                            val nextLvl = curLvl + 1
                            val nextCharges = (economy.boosterCharges[bType] ?: 0) + 1
                            economyStore.saveCoins(nextCoins)
                            economyStore.saveBoosterState(bType, nextLvl, nextCharges)
                            economy = economy.copy(
                                coins = nextCoins,
                                boosterLevels = economy.boosterLevels + (bType to nextLvl),
                                boosterCharges = economy.boosterCharges + (bType to nextCharges)
                            )
                        }
                    },
                    onUpdateAudioSettings = { mOn, mVol, sOn, sVol, vib ->
                        economyStore.saveAudioSettings(mOn, mVol, sOn, sVol, vib)
                        economy = economy.copy(
                            musicEnabled = mOn,
                            musicVolume = mVol,
                            sfxEnabled = sOn,
                            sfxVolume = sVol,
                            vibrationEnabled = vib
                        )
                    },
                    onUpdateProfileAppearance = { newDisplayName, newAvatarIdx, isFemale ->
                        val nextGender = if (isFemale) PlayerGender.FEMALE else PlayerGender.MALE
                        val updatedProfile = profile.copy(gender = nextGender)
                        profile = updatedProfile
                        profileStore.saveProfile(updatedProfile)
                        economyStore.saveProfileAppearance(newDisplayName, newAvatarIdx)
                        economy = economy.copy(displayName = newDisplayName, avatarIndex = newAvatarIdx)
                        scope.launch { SupabaseClient.syncProfile(updatedProfile) }
                    },
                    onlineFormat = onlineFormat,
                    onOnlineFormatChanged = { onlineFormat = it },
                    onPlayOnline = {
                        isSearching = true
                        isOnlineSearch = true
                        searchStatus = ""
                        incomingOpponentState = null
                        incomingOpponentBooster = ""
                        incomingRottenTick = 0
                        val client = HaioClient(
                            hostAndPort = serverHost,
                            onMatchFound = { botFallback, _ ->
                                isBotMatch = botFallback
                                isTwoPlayerTest = botFallback
                                isSearching = false
                                inGame = true
                            },
                            onOpponentEvent = { idx, score, rotten, booster ->
                                incomingOpponentState = Triple(idx, score, rotten)
                                incomingOpponentBooster = booster
                            },
                            onReceiveRotten = { incomingRottenTick++ },
                            onStatusChanged = { searchStatus = it }
                        )
                        activeTransport = client
                        client.findMatch(economy.displayName, onlineFormat)
                    },
                    onHostLocalWifi = {
                        isSearching = true
                        isOnlineSearch = false
                        incomingOpponentState = null
                        incomingOpponentBooster = ""
                        incomingRottenTick = 0
                        val pin = DirectPeerTransport.generatePin()
                        val peer = DirectPeerTransport(
                            onMatchFound = { _, _ ->
                                isBotMatch = true
                                isTwoPlayerTest = true
                                isSearching = false
                                inGame = true
                            },
                            onOpponentEvent = { idx, score, rotten, booster ->
                                incomingOpponentState = Triple(idx, score, rotten)
                                incomingOpponentBooster = booster
                            },
                            onReceiveRotten = { incomingRottenTick++ },
                            onStatusChanged = { searchStatus = it }
                        )
                        activeTransport = peer
                        peer.hostWifiWithPin(pin)
                    },
                    onJoinLocalWifi = { pin ->
                        isSearching = true
                        isOnlineSearch = false
                        incomingOpponentState = null
                        incomingOpponentBooster = ""
                        incomingRottenTick = 0
                        val peer = DirectPeerTransport(
                            onMatchFound = { _, _ ->
                                isBotMatch = true
                                isTwoPlayerTest = true
                                isSearching = false
                                inGame = true
                            },
                            onOpponentEvent = { idx, score, rotten, booster ->
                                incomingOpponentState = Triple(idx, score, rotten)
                                incomingOpponentBooster = booster
                            },
                            onReceiveRotten = { incomingRottenTick++ },
                            onStatusChanged = { searchStatus = it }
                        )
                        activeTransport = peer
                        peer.joinWifiWithPin(pin)
                    },
                    onHostBluetooth = { adapter ->
                        isSearching = true
                        isOnlineSearch = false
                        incomingOpponentState = null
                        incomingOpponentBooster = ""
                        incomingRottenTick = 0
                        val peer = DirectPeerTransport(
                            onMatchFound = { _, _ ->
                                isBotMatch = true
                                isTwoPlayerTest = true
                                isSearching = false
                                inGame = true
                            },
                            onOpponentEvent = { idx, score, rotten, booster ->
                                incomingOpponentState = Triple(idx, score, rotten)
                                incomingOpponentBooster = booster
                            },
                            onReceiveRotten = { incomingRottenTick++ },
                            onStatusChanged = { searchStatus = it }
                        )
                        activeTransport = peer
                        peer.hostBluetooth(adapter)
                    },
                    onJoinBluetooth = { adapter, device ->
                        isSearching = true
                        isOnlineSearch = false
                        incomingOpponentState = null
                        incomingOpponentBooster = ""
                        incomingRottenTick = 0
                        val peer = DirectPeerTransport(
                            onMatchFound = { _, _ ->
                                isBotMatch = true
                                isTwoPlayerTest = true
                                isSearching = false
                                inGame = true
                            },
                            onOpponentEvent = { idx, score, rotten, booster ->
                                incomingOpponentState = Triple(idx, score, rotten)
                                incomingOpponentBooster = booster
                            },
                            onReceiveRotten = { incomingRottenTick++ },
                            onStatusChanged = { searchStatus = it }
                        )
                        activeTransport = peer
                        peer.joinBluetooth(adapter, device)
                    },
                    onCancelSearch = {
                        activeTransport?.close()
                        activeTransport = null
                        isSearching = false
                        isOnlineSearch = false
                        searchStatus = ""
                    }
                )
            } else {
                GameplayScreen(
                    isBotMatch = isBotMatch,
                    isTwoPlayerTest = isTwoPlayerTest,
                    transport = activeTransport,
                    totalCredits = profile.totalCredits,
                    gender = profile.gender,
                    economy = economy,
                    incomingOpponentState = incomingOpponentState,
                    incomingOpponentBooster = incomingOpponentBooster,
                    incomingRottenTick = incomingRottenTick,
                    onSellFruitsAndExit = { earnedCredits, earnedCoins, matchScore ->
                        val updated = profile.copy(
                            totalCredits = profile.totalCredits + earnedCredits,
                            highScore = maxOf(profile.highScore, matchScore)
                        )
                        profile = updated
                        profileStore.saveProfile(updated)

                        if (earnedCoins > 0) {
                            val nextCoins = economy.coins + earnedCoins
                            economyStore.saveCoins(nextCoins)
                            economy = economy.copy(coins = nextCoins)
                        }

                        scope.launch { SupabaseClient.syncProfile(updated) }

                        activeTransport?.close()
                        activeTransport = null
                        inGame = false
                    }
                )
            }
            }
            }
        }
    }
}