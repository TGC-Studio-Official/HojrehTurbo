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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.tgcstudio.hojrehturbo.game.BazaarTitle
import com.tgcstudio.hojrehturbo.game.PlayerGender
import com.tgcstudio.hojrehturbo.game.PlayerProfileData
import com.tgcstudio.hojrehturbo.network.SupabaseClient
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(onAuthenticated: (PlayerProfileData) -> Unit) {
    var isRegister by remember { mutableStateOf(true) }
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf(PlayerGender.MALE) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showForgotDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF2B1B12)), contentAlignment = Alignment.Center) {
            AssetImage(name = "bg_main_menu", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xEE183C3E))
                    .border(2.dp, Color(0xFFD4A253), RoundedCornerShape(24.dp))
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "حجره توربو",
                    color = Color(0xFFFFD54F),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (isRegister) "ساخت حساب حجره دار جدید" else "خوش آمدید به بازار بزرگ",
                    color = Color(0xFFB2DFDB),
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(16.dp))

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(if (isRegister) "نام کاربری (انگلیسی)" else "نام کاربری یا ایمیل", color = Color.White) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFFFFD54F),
                        unfocusedBorderColor = Color(0xFF80CBC4)
                    )
                )

                if (isRegister) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("ایمیل (برای بازیابی رمز عبور)", color = Color.White) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFFFFD54F),
                            unfocusedBorderColor = Color(0xFF80CBC4)
                        )
                    )
                }

                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("رمز عبور", color = Color.White) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation('*'),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFFFFD54F),
                        unfocusedBorderColor = Color(0xFF80CBC4)
                    )
                )

                if (!isRegister) {
                    Spacer(Modifier.height(6.dp))
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        Text(
                            text = "فراموشی رمز عبور؟",
                            color = Color(0xFF80CBC4),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { showForgotDialog = true }
                        )
                    }
                }

                if (isRegister) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "انتخاب جنسیت (تعیین کننده عناوین بازار):",
                        color = Color(0xFFE0F2F1),
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GenderChip("آقا (مرد)", gender == PlayerGender.MALE, Modifier.weight(1f)) {
                            gender = PlayerGender.MALE
                        }
                        GenderChip("بانو (زن)", gender == PlayerGender.FEMALE, Modifier.weight(1f)) {
                            gender = PlayerGender.FEMALE
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "مقام شروع: ${BazaarTitle.NO_AMOOZ.getTitle(gender)}",
                        color = Color(0xFFFFE082),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                errorMsg?.let {
                    Spacer(Modifier.height(10.dp))
                    val farsiError = when {
                        it.contains("3+") -> "نام کاربری حداقل 3 حرف و رمز عبور حداقل 4 حرف باشد"
                        it.contains("Invalid email") -> "لطفاً یک ایمیل معتبر وارد کنید"
                        it.contains("taken") -> "این نام کاربری قبلاً انتخاب شده است"
                        it.contains("Invalid") -> "نام کاربری یا رمز عبور اشتباه است"
                        else -> "خطا در اتصال به سرور، اینترنت را بررسی کنید"
                    }
                    Text(farsiError, color = Color(0xFFFF8A80), fontSize = 13.sp)
                }

                Spacer(Modifier.height(18.dp))

                Button(
                    onClick = {
                        loading = true
                        errorMsg = null
                        scope.launch {
                            val res = SupabaseClient.loginOrRegister(username, password, gender, isRegister, email)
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
                        text = if (loading) "لطفاً صبر کنید..." else if (isRegister) "ثبت نام و ورود به بازار" else "ورود به حجره",
                        color = Color(0xFF1B1B1B),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    text = if (isRegister) "قبلاً ثبت نام کرده‌اید؟ ورود" else "تازه وارد هستید؟ ساخت حساب جدید",
                    color = Color(0xFFFFD54F),
                    fontSize = 13.sp,
                    modifier = Modifier.clickable {
                        isRegister = !isRegister
                        errorMsg = null
                    }
                )
            }
        }

        if (showForgotDialog) {
            var resetEmail by remember { mutableStateOf("") }
            var resetStatus by remember { mutableStateOf<String?>(null) }
            var resetting by remember { mutableStateOf(false) }

            Dialog(onDismissRequest = { showForgotDialog = false }) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFA183C3E))
                            .border(2.dp, Color(0xFFD4A253), RoundedCornerShape(20.dp))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("بازیابی رمز عبور", color = Color(0xFFFFD54F), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "ایمیل حساب خود را وارد کنید تا لینک بازیابی ارسال شود:",
                            color = Color(0xFFB2DFDB),
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = resetEmail,
                            onValueChange = { resetEmail = it },
                            label = { Text("ایمیل شما", color = Color.White) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFFFFD54F),
                                unfocusedBorderColor = Color(0xFF80CBC4)
                            )
                        )
                        resetStatus?.let {
                            Spacer(Modifier.height(8.dp))
                            Text(it, color = Color(0xFFFFE082), fontSize = 12.sp, textAlign = TextAlign.Center)
                        }
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = {
                                resetting = true
                                resetStatus = null
                                scope.launch {
                                    val r = SupabaseClient.requestPasswordReset(resetEmail)
                                    resetting = false
                                    resetStatus = r.fold(
                                        onSuccess = { it },
                                        onFailure = { "خطا در ارسال ایمیل بازیابی. ایمیل را بررسی کنید." }
                                    )
                                }
                            },
                            enabled = !resetting && resetEmail.contains("@"),
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFB300))
                        ) {
                            Text(if (resetting) "در حال ارسال..." else "ارسال لینک بازیابی", color = Color(0xFF1B1B1B), fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "بستن",
                            color = Color(0xFFE6C8A0),
                            fontSize = 13.sp,
                            modifier = Modifier.clickable { showForgotDialog = false }
                        )
                    }
                }
            }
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
