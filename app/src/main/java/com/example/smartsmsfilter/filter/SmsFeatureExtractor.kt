package com.example.smartsmsfilter.filter

data class ExtractedFeatures(
    val tokens: List<String>,
    val structuralPatterns: List<String>,
    val candidateKeywords: List<String>,
    val senderPrefix: String?
)

object SmsFeatureExtractor {
    private val stopWords = setOf(
        // English
        "the", "and", "for", "you", "are", "with", "this", "that", "from", "your",
        "our", "have", "will", "can", "was", "were", "has", "had", "not", "but",
        // Persian / Arabic
        "از", "به", "در", "با", "که", "این", "آن", "برای", "شما", "ما", "است",
        "بود", "شد", "می", "را", "تا", "بر", "یا", "هم", "هر", "یک", "اگر", "شده",
        "من", "فی", "علی", "الی", "عن", "مع", "هذا", "هذه", "انت", "نحن", "او", "تم",
        // Turkish
        "ve", "ile", "icin", "bir", "bu", "su", "o", "da", "de", "mi", "mu", "cok", "daha", "en",
        // Spanish / French / German / Russian
        "las", "los", "una", "con", "por", "para", "que", "del", "les", "des", "une", "est",
        "und", "der", "die", "das", "mit", "fur", "ein", "eine", "для", "что", "это", "или", "при", "как", "ваш"
    )

    private val tokenSplitRegex = Regex("[^\\p{L}\\p{N}_]+")
    private val pureDigitsRegex = Regex("^\\d+$")

    private val urlRegex = Regex(
        "(https?://|www\\.|\\b[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.(ir|com|net|org|co|me|io|ly|shop|app|ink|link|cc|to|host|tr|sa|ae|de|fr|es|ru|uk|eu|xyz|site|store)\\b)"
    )
    private val shortUrlRegex = Regex(
        "\\b(?:bit\\.ly|b2n\\.ir|yun\\.ir|goo\\.gl|t\\.co|tinyurl\\.com|is\\.gd|rebrand\\.ly|zil\\.ink|cut\\.ly)\\b"
    )
    private val percentRegex = Regex(
        "(\\b\\d{1,2}\\s*[%٪]|[%٪]\\s*\\d{1,2}\\b|درصد\\s+تخفیف|\\b\\d{1,2}%\\s*(?:off|indirim|خصم|скидка)\\b)"
    )
    private val optOutRegex = Regex(
        "(لغو\\s*11|لغو=11|لغو ارسال|ارسال عدد 11|الغاء الاشتراك|\\bunsubscribe\\b|\\breply stop\\b|\\btext stop\\b|\\bsms iptal\\b|\\bb0(?:0[1-9]|[1-4]\\d)\\b)"
    )
    private val phoneInBodyRegex = Regex("(?<!\\d)(?:09\\d{9}|0\\d{2,3}[-\\s]?\\d{7,8})(?!\\d)")
    private val currencyRegex = Regex(
        "(تومان|تومن|میلیون|هزار\\s+تومان|ریال|\\$\\d+|\\d+\\s*(?:tl|try|sar|aed|eur|gbp|руб|₺|€|£|₽))"
    )
    private val promoEmojiRegex = Regex("[🔥🎉🎁💥✨📣🛒💰🏷✅⚡👇]|!!+|\\*\\*+")
    private val promoCodeRegex = Regex(
        "(?:کد\\s*تخفیف|كود\\s*خصم|indirim\\s*kodu|kupon\\s*kodu|promo\\s*code|code\\s*promo|gutscheincode|промокод|coupon|کد)\\s*[:\\-]?\\s*[a-z0-9]{3,16}"
    )
    private val otpContextRegex = Regex(
        "(کد\\s*تایید|کد\\s*ورود|کد\\s*فعال|رمز\\s*یک|رمز\\s*پویا|رمز\\s*دوم|رمز\\s*التحقق|كود\\s*التحقق|dogrulama|onay\\s*kodu|код\\s*подтверждения|пароль|\\botp\\b|\\bverification\\b|\\bpasscode\\b|\\b2fa\\b)"
    )
    private val otpDigitsRegex = Regex("(?<!\\d)\\d{4,8}(?!\\d)")
    private val bankShapeRegex = Regex(
        "(\\b\\d{4}[-\\s]?\\d{4}[-\\s]?\\d{4}[-\\s]?\\d{4}\\b|\\b(?:ir|tr|de|fr|es|sa|ae)\\d{16,26}\\b|\\biban\\b|شبا|تراکنش|مانده حساب|کارت به کارت|الرصيد|bakiye|баланс|kontostand)"
    )

    private val adGatewayPrefixes = listOf(
        "983000", "985000", "981000", "982000", "989000",
        "3000", "5000", "1000", "2000", "9000"
    )

    private val patternLabels = mapOf(
        "__PAT_URL__" to "Link / URL",
        "__PAT_SHORT_URL__" to "Shortened URL",
        "__PAT_PERCENT__" to "Percentage discount",
        "__PAT_CRA_OPTOUT__" to "CRA Opt-out (لغو11)",
        "__PAT_PHONE_IN_BODY__" to "Phone number in text",
        "__PAT_CURRENCY__" to "Price / currency",
        "__PAT_EMOJI_PROMO__" to "Promo symbols/emoji",
        "__PAT_PROMO_CODE__" to "Promo code token",
        "__PAT_MULTI_LINE__" to "Multi-line template",
        "__PAT_LONG_MSG__" to "Long message",
        "__PAT_SENDER_ALPHA__" to "Brand sender",
        "__PAT_SENDER_AD_GATEWAY__" to "Ad gateway number",
        "__PAT_OTP_SHAPE__" to "OTP code shape",
        "__PAT_BANK_SHAPE__" to "Bank / account shape"
    )

    fun labelForFeature(feature: String): String {
        patternLabels[feature]?.let { return it }
        if (feature.startsWith("__PAT_SENDER_PREFIX:") && feature.endsWith("__")) {
            val prefix = feature.removePrefix("__PAT_SENDER_PREFIX:").removeSuffix("__")
            return "Sender prefix $prefix*"
        }
        return feature.replace('_', ' ')
    }

    fun extract(sender: String, rawText: String): ExtractedFeatures {
        val normSender = FilterEngine.normalize(sender)
        val normBody = FilterEngine.normalize(rawText)
        val combined = "$normSender $normBody".trim()

        val rawWords = tokenSplitRegex.split(normBody)
            .map { it.trim() }
            .filter { w ->
                w.length >= 2 &&
                    !stopWords.contains(w) &&
                    !(pureDigitsRegex.matches(w) && w.length >= 4)
            }

        val tokens = ArrayList<String>(rawWords.size * 2 + 12)
        tokens.addAll(rawWords)

        val bigrams = ArrayList<String>()
        for (i in 0 until rawWords.size - 1) {
            val bg = "${rawWords[i]}_${rawWords[i + 1]}"
            bigrams.add(bg)
            tokens.add(bg)
        }

        val patterns = ArrayList<String>()
        fun addPat(token: String, label: String) {
            tokens.add(token)
            if (!patterns.contains(label)) patterns.add(label)
        }

        if (urlRegex.containsMatchIn(combined)) addPat("__PAT_URL__", "Link / URL")
        if (shortUrlRegex.containsMatchIn(combined)) addPat("__PAT_SHORT_URL__", "Shortened URL")
        if (percentRegex.containsMatchIn(normBody)) addPat("__PAT_PERCENT__", "Percentage discount")
        if (optOutRegex.containsMatchIn(normBody)) addPat("__PAT_CRA_OPTOUT__", "CRA Opt-out (لغو11)")
        if (phoneInBodyRegex.containsMatchIn(normBody)) addPat("__PAT_PHONE_IN_BODY__", "Phone number in text")
        if (currencyRegex.containsMatchIn(normBody)) addPat("__PAT_CURRENCY__", "Price / currency")
        if (promoEmojiRegex.containsMatchIn(rawText)) addPat("__PAT_EMOJI_PROMO__", "Promo symbols/emoji")
        if (promoCodeRegex.containsMatchIn(normBody)) addPat("__PAT_PROMO_CODE__", "Promo code token")

        val nonBlankLines = rawText.lines().count { it.isNotBlank() }
        if (nonBlankLines >= 3) addPat("__PAT_MULTI_LINE__", "Multi-line template")
        if (rawText.length > 140) addPat("__PAT_LONG_MSG__", "Long message")

        val senderDigits = normSender.filter { it.isDigit() }
        val senderPrefix: String? = if (senderDigits.length >= 6) {
            if (senderDigits.startsWith("98") && senderDigits.length >= 8) senderDigits.take(6)
            else senderDigits.take(4)
        } else null

        if (normSender.any { it.isLetter() }) {
            addPat("__PAT_SENDER_ALPHA__", "Brand sender")
        }
        if (senderDigits.length >= 6 && adGatewayPrefixes.any { senderDigits.startsWith(it) }) {
            addPat("__PAT_SENDER_AD_GATEWAY__", "Ad gateway number")
        }
        if (senderDigits.length >= 6) {
            val p4 = senderDigits.take(4)
            addPat("__PAT_SENDER_PREFIX:${p4}__", "Sender prefix ${senderPrefix ?: p4}*")
        }

        if (otpContextRegex.containsMatchIn(normBody) && otpDigitsRegex.containsMatchIn(normBody)) {
            addPat("__PAT_OTP_SHAPE__", "OTP code shape")
        }
        if (bankShapeRegex.containsMatchIn(normBody)) {
            addPat("__PAT_BANK_SHAPE__", "Bank / account shape")
        }

        val candidates = LinkedHashSet<String>()
        rawWords.filter { it.length >= 3 && !pureDigitsRegex.matches(it) }.forEach {
            if (candidates.size < 9) candidates.add(it)
        }
        bigrams.map { it.replace('_', ' ') }.forEach {
            if (candidates.size < 12) candidates.add(it)
        }

        return ExtractedFeatures(
            tokens = tokens,
            structuralPatterns = patterns,
            candidateKeywords = candidates.toList(),
            senderPrefix = senderPrefix
        )
    }
}
