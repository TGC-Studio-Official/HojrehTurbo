package com.tgcstudio.hojrehturbo.ui

fun String.toPersianDigits(): String {
    val persianChars = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
    val sb = StringBuilder(length)
    for (ch in this) {
        if (ch in '0'..'9') {
            sb.append(persianChars[ch - '0'])
        } else {
            sb.append(ch)
        }
    }
    return sb.toString()
}

fun Int.toPersianDigits(): String = toString().toPersianDigits()

fun Long.toPersianDigits(): String = toString().toPersianDigits()

fun Float.toPersianSec(): String {
    val clean = if (this % 1.0f == 0f) toInt().toString() else toString()
    return clean.toPersianDigits()
}
