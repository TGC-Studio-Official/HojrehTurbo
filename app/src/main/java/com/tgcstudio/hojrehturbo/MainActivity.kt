package com.tgcstudio.hojrehturbo

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import com.tgcstudio.hojrehturbo.game.PlayerGender
import com.tgcstudio.hojrehturbo.game.PlayerProfileStore
import com.tgcstudio.hojrehturbo.network.HaioClient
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
                mutableStateOf(netPrefs.getString("server_host", "10.234.184.90:3000") ?: "10.234.184.90:3000")
            }
            var searchStatus by remember { mutableStateOf("") }

            var inGame by remember { mutableStateOf(false) }
            var isSearching by remember { mutableStateOf(false) }
            var isBotMatch by remember { mutableStateOf(true) }
            var isTwoPlayerTest by remember { mutableStateOf(false) }
            var haioClient by remember { mutableStateOf<HaioClient?>(null) }

            var incomingOpponentState by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
            var incomingRottenTick by remember { mutableStateOf(0) }

            LaunchedEffect(isSearching) {
                if (isSearching) {
                    delay(12000L)
                    if (isSearching) {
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
                    onPlayClicked = {
                        isSearching = true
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
                            onReceiveRotten = {
                                incomingRottenTick++
                            },
                            onStatusChanged = { status ->
                                searchStatus = status
                            }
                        )
                        haioClient = client
                        client.findMatch(profile.username)
                    }
                )
            } else {
                GameplayScreen(
                    isBotMatch = isBotMatch,
                    isTwoPlayerTest = isTwoPlayerTest,
                    haioClient = haioClient,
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

                        haioClient?.close()
                        haioClient = null
                        inGame = false
                    }
                )
            }
        }
    }
}
