package com.tgcstudio.hojrehturbo

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import com.tgcstudio.hojrehturbo.game.PlayerGender
import com.tgcstudio.hojrehturbo.game.PlayerProfileStore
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
        val netPrefs = getSharedPreferences("hojreh_net_prefs", Context.MODE_PRIVATE)

        setContent {
            var showSplash by remember { mutableStateOf(true) }
            var isLoggedIn by remember { mutableStateOf(profileStore.isLoggedIn()) }
            var profile by remember { mutableStateOf(profileStore.loadProfile()) }
            val scope = rememberCoroutineScope()

            var serverHost by remember {
                mutableStateOf(netPrefs.getString("server_host", "10.226.198.90:3000") ?: "10.226.198.90:3000")
            }
            var searchStatus by remember { mutableStateOf("") }
            var isOnlineSearch by remember { mutableStateOf(false) }

            var inGame by remember { mutableStateOf(false) }
            var isSearching by remember { mutableStateOf(false) }
            var isBotMatch by remember { mutableStateOf(true) }
            var isTwoPlayerTest by remember { mutableStateOf(false) }
            var activeTransport by remember { mutableStateOf<MatchTransport?>(null) }

            var incomingOpponentState by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
            var incomingRottenTick by remember { mutableStateOf(0) }

            // Bot fallback applies only to Online queue after 12s (Local Wi-Fi & Bluetooth wait patiently for friend)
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
                    onToggleGender = {
                        val nextGender = if (profile.gender == PlayerGender.MALE) PlayerGender.FEMALE else PlayerGender.MALE
                        val updated = profile.copy(gender = nextGender)
                        profile = updated
                        profileStore.saveProfile(updated)
                        scope.launch { SupabaseClient.syncProfile(updated) }
                    },
                    onPlayOnline = {
                        isSearching = true
                        isOnlineSearch = true
                        searchStatus = ""
                        incomingOpponentState = null
                        incomingRottenTick = 0
                        val client = HaioClient(
                            hostAndPort = serverHost,
                            onMatchFound = { botFallback, _ ->
                                isBotMatch = botFallback
                                isTwoPlayerTest = botFallback
                                isSearching = false
                                inGame = true
                            },
                            onOpponentEvent = { idx, score, rotten ->
                                incomingOpponentState = Triple(idx, score, rotten)
                            },
                            onReceiveRotten = { incomingRottenTick++ },
                            onStatusChanged = { searchStatus = it }
                        )
                        activeTransport = client
                        client.findMatch(profile.username)
                    },
                    onHostLocalWifi = {
                        isSearching = true
                        isOnlineSearch = false
                        incomingOpponentState = null
                        incomingRottenTick = 0
                        val peer = DirectPeerTransport(
                            onMatchFound = { _, _ ->
                                isBotMatch = true
                                isTwoPlayerTest = true
                                isSearching = false
                                inGame = true
                            },
                            onOpponentEvent = { idx, score, rotten ->
                                incomingOpponentState = Triple(idx, score, rotten)
                            },
                            onReceiveRotten = { incomingRottenTick++ },
                            onStatusChanged = { searchStatus = it }
                        )
                        activeTransport = peer
                        peer.hostWifi(DirectPeerTransport.getLocalWifiIp(this))
                    },
                    onJoinLocalWifi = { friendIp ->
                        isSearching = true
                        isOnlineSearch = false
                        incomingOpponentState = null
                        incomingRottenTick = 0
                        val peer = DirectPeerTransport(
                            onMatchFound = { _, _ ->
                                isBotMatch = true
                                isTwoPlayerTest = true
                                isSearching = false
                                inGame = true
                            },
                            onOpponentEvent = { idx, score, rotten ->
                                incomingOpponentState = Triple(idx, score, rotten)
                            },
                            onReceiveRotten = { incomingRottenTick++ },
                            onStatusChanged = { searchStatus = it }
                        )
                        activeTransport = peer
                        peer.joinWifi(friendIp)
                    },
                    onHostBluetooth = { adapter ->
                        isSearching = true
                        isOnlineSearch = false
                        incomingOpponentState = null
                        incomingRottenTick = 0
                        val peer = DirectPeerTransport(
                            onMatchFound = { _, _ ->
                                isBotMatch = true
                                isTwoPlayerTest = true
                                isSearching = false
                                inGame = true
                            },
                            onOpponentEvent = { idx, score, rotten ->
                                incomingOpponentState = Triple(idx, score, rotten)
                            },
                            onReceiveRotten = { incomingRottenTick++ },
                            onStatusChanged = { searchStatus = it }
                        )
                        activeTransport = peer
                        peer.hostBluetooth(adapter)
                    },
                    onJoinBluetooth = { device ->
                        isSearching = true
                        isOnlineSearch = false
                        incomingOpponentState = null
                        incomingRottenTick = 0
                        val peer = DirectPeerTransport(
                            onMatchFound = { _, _ ->
                                isBotMatch = true
                                isTwoPlayerTest = true
                                isSearching = false
                                inGame = true
                            },
                            onOpponentEvent = { idx, score, rotten ->
                                incomingOpponentState = Triple(idx, score, rotten)
                            },
                            onReceiveRotten = { incomingRottenTick++ },
                            onStatusChanged = { searchStatus = it }
                        )
                        activeTransport = peer
                        peer.joinBluetooth(device)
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
                    incomingOpponentState = incomingOpponentState,
                    incomingRottenTick = incomingRottenTick,
                    onSellFruitsAndExit = { earnedCredits, matchScore ->
                        val updated = profile.copy(
                            totalCredits = profile.totalCredits + earnedCredits,
                            highScore = maxOf(profile.highScore, matchScore)
                        )
                        profile = updated
                        profileStore.saveProfile(updated)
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
