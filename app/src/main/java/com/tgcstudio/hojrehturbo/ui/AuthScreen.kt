package com.tgcstudio.hojrehturbo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tgcstudio.hojrehturbo.game.BazaarTitle
import com.tgcstudio.hojrehturbo.game.PlayerGender
import com.tgcstudio.hojrehturbo.game.PlayerProfileData
import com.tgcstudio.hojrehturbo.network.SupabaseClient
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(onAuthenticated: (PlayerProfileData) -> Unit) {
    var isRegister by remember { mutableStateOf(true) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf(PlayerGender.MALE) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF2B1B12)), contentAlignment = Alignment.Center) {
        AssetImage(name = "bg_main_menu", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xEE183C3E))
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "حجره توربو • Hojreh Turbo",
                color = Color(0xFFFFD54F),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (isRegister) "Create Your Bazaar Account" else "Welcome Back to the Bazaar",
                color = Color(0xFFB2DFDB),
                fontSize = 14.sp
            )
            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username", color = Color.White) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFFFFD54F),
                    unfocusedBorderColor = Color(0xFF80CBC4)
                )
            )
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password", color = Color.White) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFFFFD54F),
                    unfocusedBorderColor = Color(0xFF80CBC4)
                )
            )

            if (isRegister) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Select Character Gender (Determines Bazaar Titles):",
                    color = Color(0xFFE0F2F1),
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GenderChip("مرد (Male)", gender == PlayerGender.MALE, Modifier.weight(1f)) {
                        gender = PlayerGender.MALE
                    }
                    GenderChip("بانو (Female)", gender == PlayerGender.FEMALE, Modifier.weight(1f)) {
                        gender = PlayerGender.FEMALE
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Starting Title: ${BazaarTitle.NO_AMOOZ.getTitle(gender)}",
                    color = Color(0xFFFFE082),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            errorMsg?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, color = Color(0xFFFF8A80), fontSize = 13.sp)
            }

            Spacer(Modifier.height(18.dp))

            Button(
                onClick = {
                    loading = true
                    errorMsg = null
                    scope.launch {
                        val res = SupabaseClient.loginOrRegister(username, password, gender, isRegister)
                        loading = false
                        res.onSuccess { onAuthenticated(it) }
                            .onFailure { errorMsg = it.message }
                    }
                },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFB300))
            ) {
                Text(
                    text = if (loading) "Please wait..." else if (isRegister) "Register & Enter" else "Login",
                    color = Color(0xFF1B1B1B),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = if (isRegister) "Already have an account? Login" else "New merchant? Register here",
                color = Color(0xFFFFD54F),
                fontSize = 13.sp,
                modifier = Modifier.clickable {
                    isRegister = !isRegister
                    errorMsg = null
                }
            )
        }
    }
}

@Composable
private fun GenderChip(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color(0xFFFFB300) else Color(0x44FFFFFF))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) Color.White else Color(0x66FFFFFF),
                shape = RoundedCornerShape(12.dp)
            )
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFF1B1B1B) else Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )
    }
}
