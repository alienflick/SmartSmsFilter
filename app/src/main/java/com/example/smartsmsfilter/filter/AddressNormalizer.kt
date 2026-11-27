package com.example.smartsmsfilter.filter

object AddressNormalizer {
    private fun asciiDigit(ch: Char): Char = when (ch) {
        in '۰'..'۹' -> '0' + (ch - '۰')
        in '٠'..'٩' -> '0' + (ch - '٠')
        else -> ch
    }

    fun normalize(raw: String): String {
        val trimmed = raw.trim().map { asciiDigit(it) }.joinToString("")
        if (trimmed.isEmpty()) return ""
        if (trimmed.any { it.isLetter() }) {
            return trimmed.lowercase().filterNot { it.isWhitespace() }
        }
        val hasPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return when {
            digits.startsWith("0098") && digits.length >= 14 -> "0" + digits.substring(4)
            hasPlus && digits.startsWith("98") && digits.length == 12 -> "0" + digits.substring(2)
            !hasPlus && digits.startsWith("98") && digits.length == 12 && digits[2] == '9' ->
                "0" + digits.substring(2)
            hasPlus -> "+$digits"
            else -> digits
        }
    }

    fun same(a: String, b: String): Boolean = normalize(a) == normalize(b)
}
