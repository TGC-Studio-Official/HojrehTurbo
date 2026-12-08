package com.tgcstudio.hojrehturbo.ui

// NPIEsfahan and similar classic Persian fonts map ASCII '0'..'9' directly to Persian numerals,
// whereas Unicode U+06F0..U+06F9 maps to 'ژ' in legacy encodings.
var useAsciiDigitsForCustomFont: Boolean = true

fun String.toPersianDigits(): String {
    if (useAsciiDigitsForCustomFont) {
        // Convert any Unicode Persian/Arabic digits back to ASCII '0'..'9' so NPIEsfahan renders clean numerals instead of 'ژ'
        val sb = StringBuilder(length)
        for (ch in this) {
            when (ch) {
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
    val persianChars = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
    val sb = StringBuilder(length)
    for (ch in this) {
        if (ch in '0'..'9') sb.append(persianChars[ch - '0']) else sb.append(ch)
    }
    return sb.toString()
}

fun Int.toPersianDigits(): String = toString().toPersianDigits()

fun Long.toPersianDigits(): String = toString().toPersianDigits()

fun Float.toPersianSec(): String {
    val clean = if (this % 1.0f == 0f) toInt().toString() else toString()
    return clean.toPersianDigits()
}
