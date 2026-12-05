package com.tgcstudio.hojrehturbo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import com.tgcstudio.hojrehturbo.game.PlayerGender
import com.tgcstudio.hojrehturbo.game.PlayerProfileStore
import com.tgcstudio.hojrehturbo.network.HaioClient
import com.tgcstudio.hojrehturbo.ui.GameplayScreen
import com.tgcstudio.hojrehturbo.ui.MainMenuScreen
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val profileStore = PlayerProfileStore(this)

        setContent {
            var inGame by remember { mutableStateOf(false) }
            var isSearching by remember { mutableStateOf(false) }
            var isBotMatch by remember { mutableStateOf(true) }
            var isTwoPlayerTest by remember { mutableStateOf(false) }
            var haioClient by remember { mutableStateOf<HaioClient?>(null) }

            var incomingOpponentState by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
            var incomingRottenTick by remember { mutableStateOf(0) }

            var totalCredits by remember { mutableStateOf(profileStore.totalCredits) }
            var gender by remember { mutableStateOf(profileStore.gender) }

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

            if (!inGame) {
                MainMenuScreen(
                    isSearching = isSearching,
                    totalCredits = totalCredits,
                    gender = gender,
                    onToggleGender = {
                        val next = if (gender == PlayerGender.MALE) PlayerGender.FEMALE else PlayerGender.MALE
                        gender = next
                        profileStore.gender = next
                    },
                    onPlayClicked = {
                        isSearching = true
                        incomingOpponentState = null
                        incomingRottenTick = 0
                        val client = HaioClient(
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
                            }
                        )
                        haioClient = client
                        client.findMatch("Reza")
                    }
                )
            } else {
                GameplayScreen(
                    isBotMatch = isBotMatch,
                    isTwoPlayerTest = isTwoPlayerTest,
                    haioClient = haioClient,
                    totalCredits = totalCredits,
                    gender = gender,
                    incomingOpponentState = incomingOpponentState,
                    incomingRottenTick = incomingRottenTick,
                    onSellFruitsAndExit = { earnedCredits ->
                        totalCredits = profileStore.addCredits(earnedCredits)
                        haioClient?.close()
                        haioClient = null
                        inGame = false
                    }
                )
            }
        }
    }
}
