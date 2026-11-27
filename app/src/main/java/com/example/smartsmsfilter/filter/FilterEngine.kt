package com.example.smartsmsfilter.filter

data class FilterDecision(
    val category: String,
    val confidence: Float,
    val suppress: Boolean,
    val reason: String
)

enum class FilterSensitivity { CONSERVATIVE, BALANCED, AGGRESSIVE }

data class CustomRules(
    val promoWords: Set<String> = emptySet(),
    val safeWords: Set<String> = emptySet(),
    val promoSenderPatterns: Set<String> = emptySet(),
    val sensitivity: FilterSensitivity = FilterSensitivity.BALANCED
)

data class DetailedFilterDecision(
    val decision: FilterDecision,
    val ruleScore: Float,
    val mlProbability: Float,
    val detectedPatterns: List<String>,
    val matchedCustomWords: List<String>,
    val otpCode: String?
)

/** Local rule + custom pattern + on-device ML classification engine supporting 8 languages. */
class FilterEngine {

    fun extractOtpCode(rawText: String): String? {
        val norm = normalize(rawText)
        if (norm.isBlank() || !otpContextRegex.containsMatchIn(norm)) return null
        val matches = otpCandidateRegex.findAll(norm).toList()
        for (m in matches) {
            val code = m.value
            if (phoneLikeRegex.matches(code)) continue
            val asInt = code.toIntOrNull()
            val after = norm.substring(m.range.last + 1).trimStart()
            if (after.startsWith("ریال") || after.startsWith("تومان") || after.startsWith("تومن") ||
                after.startsWith("tl") || after.startsWith("sar") || after.startsWith("aed") ||
                after.startsWith("руб") || after.startsWith("eur")
            ) continue
            if (code.length == 4 && asInt != null && (asInt in 1390..1410 || asInt in 2020..2035)) continue
            return code
        }
        return null
    }

    fun classify(sender: String, rawText: String): FilterDecision {
        return evaluateBaseRules(sender, rawText).decision
    }

    fun classifyDetailed(
        sender: String,
        rawText: String,
        customRules: CustomRules = CustomRules(),
        mlModel: OnDeviceMlModel? = null
    ): DetailedFilterDecision {
        val normSender = normalize(sender)
        val normText = normalize("$sender $rawText")
        val extracted = SmsFeatureExtractor.extract(sender, rawText)
        val otp = extractOtpCode(rawText)

        if (normText.isBlank()) {
            return DetailedFilterDecision(
                decision = FilterDecision("NORMAL", 0f, false, "Empty message"),
                ruleScore = 0f,
                mlProbability = 0.5f,
                detectedPatterns = emptyList(),
                matchedCustomWords = emptyList(),
                otpCode = null
            )
        }

        val matchedSafe = customRules.safeWords
            .map { normalize(it) }
            .filter { it.isNotEmpty() && TermMatcher(it).matches(normText) }
        if (matchedSafe.isNotEmpty()) {
            val ml = mlModel?.predict(sender, rawText)
            return DetailedFilterDecision(
                decision = FilterDecision("PROTECTED", 1f, false, "Custom safe word (${matchedSafe.first()})"),
                ruleScore = 0f,
                mlProbability = ml?.promoProbability ?: 0f,
                detectedPatterns = extracted.structuralPatterns,
                matchedCustomWords = matchedSafe,
                otpCode = otp
            )
        }

        if (protectedMatchers.any { it.matches(normText) }) {
            val ml = mlModel?.predict(sender, rawText)
            return DetailedFilterDecision(
                decision = FilterDecision("PROTECTED", 1f, false, "Transactional / OTP safety rule"),
                ruleScore = 0f,
                mlProbability = ml?.promoProbability ?: 0f,
                detectedPatterns = extracted.structuralPatterns,
                matchedCustomWords = emptyList(),
                otpCode = otp
            )
        }

        val matchedSenderPatterns = customRules.promoSenderPatterns
            .filter { it.isNotBlank() && matchesSenderPattern(normSender, it) }
        val matchedPromoWords = customRules.promoWords
            .map { normalize(it) }
            .filter { it.isNotEmpty() && TermMatcher(it).matches(normText) }

        val base = evaluateBaseRules(sender, rawText)
        val ml = mlModel?.predict(sender, rawText)
        val mlProb = ml?.promoProbability ?: 0.5f
        val hasTrained = ml?.hasTrainedSignal == true

        if (matchedSenderPatterns.isNotEmpty() || matchedPromoWords.isNotEmpty()) {
            val labels = (matchedSenderPatterns.map { "sender:$it" } + matchedPromoWords).take(3)
            return DetailedFilterDecision(
                decision = FilterDecision(
                    category = "PROMOTIONAL",
                    confidence = 0.96f,
                    suppress = true,
                    reason = "Custom rule (${labels.joinToString(", ")})"
                ),
                ruleScore = base.decision.confidence,
                mlProbability = mlProb,
                detectedPatterns = extracted.structuralPatterns,
                matchedCustomWords = matchedPromoWords + matchedSenderPatterns,
                otpCode = null
            )
        }

        val basePoints = base.points
        val promoDocs = mlModel?.promoDocs ?: 0

        val suppressByMlOrSensitivity = when (customRules.sensitivity) {
            FilterSensitivity.CONSERVATIVE ->
                base.decision.suppress ||
                    (hasTrained && promoDocs >= 2 && mlProb >= 0.88f) ||
                    (basePoints >= 45 && hasTrained && mlProb >= 0.78f)
            FilterSensitivity.BALANCED ->
                base.decision.suppress ||
                    (hasTrained && mlProb >= 0.78f) ||
                    (basePoints >= 32 && hasTrained && mlProb >= 0.65f)
            FilterSensitivity.AGGRESSIVE ->
                base.decision.suppress ||
                    basePoints >= 58 ||
                    (hasTrained && mlProb >= 0.65f) ||
                    (basePoints >= 25 && hasTrained && mlProb >= 0.55f)
        }

        val finalDecision = when {
            base.decision.suppress -> base.decision
            suppressByMlOrSensitivity -> {
                val combined = maxOf(base.decision.confidence, mlProb).coerceIn(0.65f, 0.98f)
                val why = buildList {
                    if (hasTrained && mlProb >= 0.55f) add("ML ${(mlProb * 100).toInt()}%")
                    if (basePoints > 0) add("rules $basePoints")
                    ml?.topFeatures?.firstOrNull()?.let { add(it) }
                }.joinToString(" · ")
                FilterDecision(
                    category = "PROMOTIONAL",
                    confidence = combined,
                    suppress = true,
                    reason = if (why.isNotEmpty()) why else "Learned promotional pattern"
                )
            }
            hasTrained && mlProb >= 0.58f && basePoints == 0 ->
                FilterDecision("SUSPICIOUS", mlProb, false, "ML ${(mlProb * 100).toInt()}%; allowed safely")
            else -> base.decision
        }

        return DetailedFilterDecision(
            decision = finalDecision,
            ruleScore = base.decision.confidence,
            mlProbability = mlProb,
            detectedPatterns = extracted.structuralPatterns,
            matchedCustomWords = emptyList(),
            otpCode = null
        )
    }

    private fun matchesSenderPattern(normalizedSender: String, rawPattern: String): Boolean {
        val p = rawPattern.trim()
        if (p.isEmpty() || normalizedSender.isEmpty()) return false
        if (p.startsWith("re:", ignoreCase = true)) {
            return runCatching {
                Regex(p.substring(3).trim(), RegexOption.IGNORE_CASE).containsMatchIn(normalizedSender)
            }.getOrDefault(false)
        }
        val normPattern = normalize(p)
        val regexStr = normPattern.split('*').joinToString(".*") { Regex.escape(it) }
        return runCatching {
            val anchored = if (normPattern.contains('*')) "^$regexStr$" else "^$regexStr.*"
            Regex(anchored).matches(normalizedSender)
        }.getOrDefault(false)
    }

    private data class BaseRuleResult(val decision: FilterDecision, val points: Int)

    private fun evaluateBaseRules(sender: String, rawText: String): BaseRuleResult {
        val text = normalize("$sender $rawText")
        if (text.isBlank()) {
            return BaseRuleResult(FilterDecision("NORMAL", 0f, false, "Empty message"), 0)
        }

        if (protectedMatchers.any { it.matches(text) }) {
            return BaseRuleResult(FilterDecision("PROTECTED", 1f, false, "Transactional / OTP safety rule"), 0)
        }

        var workingText = text
        var promoHits = 0
        for (matcher in promoMatchers) {
            val (hit, masked) = matcher.maskMatches(workingText)
            if (hit) {
                promoHits++
                workingText = masked
            }
        }

        val hasOptOut = optOutMatchers.any { it.matches(text) }
        val ctaHit = callToActionMatchers.any { it.matches(text) }
        val hasUrl = urlRegex.containsMatchIn(text)
        val hasPercentDiscount = percentDiscountRegex.containsMatchIn(text)

        val promoPoints = (promoHits * 32).coerceAtMost(75)
        val optOutPoints = if (hasOptOut) 40 else 0
        val ctaPoints = if (ctaHit) 22 else 0
        val urlPoints = if (hasUrl) 18 else 0
        val percentPoints = if (hasPercentDiscount) 20 else 0
        val totalPoints = (promoPoints + optOutPoints + ctaPoints + urlPoints + percentPoints).coerceAtMost(98)

        val enoughSignals =
            (promoHits >= 2 && (ctaHit || hasUrl || hasPercentDiscount || hasOptOut || promoHits >= 3)) ||
                (promoHits >= 1 && ctaHit && hasUrl) ||
                (hasOptOut && (promoHits >= 1 || hasPercentDiscount || (ctaHit && hasUrl))) ||
                (promoHits >= 1 && hasPercentDiscount && (ctaHit || hasUrl))

        val suppress = totalPoints >= 70 && enoughSignals
        val confidence = totalPoints / 100f

        val decision = when {
            suppress -> {
                val signals = buildList {
                    if (promoHits > 0) add("$promoHits promo")
                    if (hasOptOut) add("opt-out")
                    if (ctaHit) add("CTA")
                    if (hasUrl) add("URL")
                    if (hasPercentDiscount) add("% discount")
                }
                FilterDecision(
                    category = "PROMOTIONAL",
                    confidence = confidence,
                    suppress = true,
                    reason = "Promotional signals (${signals.joinToString(", ")})"
                )
            }
            totalPoints > 0 ->
                FilterDecision("SUSPICIOUS", confidence, false, "Insufficient evidence; allowed safely")
            else ->
                FilterDecision("NORMAL", 0f, false, "No promotional pattern")
        }
        return BaseRuleResult(decision, totalPoints)
    }

    companion object {
        private val stripCharsRegex = Regex("[\\u064B-\\u065F\\u0670\\u0640\\u0307\\u200D\\u200E\\u200F\\uFEFF]")
        private val whitespaceRegex = Regex("\\s+")

        /**
         * Normalizes Persian, Arabic, Turkish, European diacritics, and digits into canonical matching form
         * so ASCII & localized variants match uniformly (e.g. Turkish Ş/ş->s, ğ->g, ü->u, ö->o, ç->c, İ/ı->i).
         */
        internal fun normalize(input: String): String {
            val preLower = StringBuilder(input.length)
            for (ch in input) {
                when (ch) {
                    'İ', 'ı' -> preLower.append('i')
                    'Ğ', 'ğ' -> preLower.append('g')
                    'Ü', 'ü' -> preLower.append('u')
                    'Ş', 'ş' -> preLower.append('s')
                    'Ö', 'ö' -> preLower.append('o')
                    'Ç', 'ç' -> preLower.append('c')
                    'Ä', 'ä' -> preLower.append('a')
                    'Á', 'á', 'À', 'à', 'Â', 'â' -> preLower.append('a')
                    'É', 'é', 'È', 'è', 'Ê', 'ê' -> preLower.append('e')
                    'Í', 'í', 'Î', 'î' -> preLower.append('i')
                    'Ó', 'ó', 'Ô', 'ô' -> preLower.append('o')
                    'Ú', 'ú', 'Û', 'û' -> preLower.append('u')
                    'Ñ', 'ñ' -> preLower.append('n')
                    'ß' -> preLower.append("ss")
                    'Ё', 'ё' -> preLower.append('е')
                    else -> preLower.append(ch.lowercaseChar())
                }
            }
            val stripped = stripCharsRegex.replace(preLower.toString(), "")
            val sb = StringBuilder(stripped.length)
            for (ch in stripped) {
                val mapped = when (ch) {
                    'ي', 'ى' -> 'ی'
                    'ك' -> 'ک'
                    'أ', 'إ', 'آ' -> 'ا'
                    'ة', 'ۀ' -> 'ه'
                    '۰', '٠' -> '0'
                    '۱', '١' -> '1'
                    '۲', '٢' -> '2'
                    '۳', '٣' -> '3'
                    '۴', '٤' -> '4'
                    '۵', '٥' -> '5'
                    '۶', '٦' -> '6'
                    '۷', '٧' -> '7'
                    '۸', '٨' -> '8'
                    '۹', '٩' -> '9'
                    '\u200C' -> ' '
                    else -> ch
                }
                sb.append(mapped)
            }
            return whitespaceRegex.replace(sb.toString(), " ").trim()
        }

        private class TermMatcher(rawTerm: String, forceWordBoundary: Boolean = false) {
            val normalized: String = normalize(rawTerm)
            val isAscii: Boolean = normalized.all { it.code < 128 }
            val useBoundary: Boolean = isAscii || forceWordBoundary
            val regex: Regex? = if (useBoundary) {
                Regex("(?<![\\p{L}\\p{N}])${Regex.escape(normalized)}(?![\\p{L}\\p{N}])")
            } else null

            fun matches(normalizedText: String): Boolean =
                regex?.containsMatchIn(normalizedText) ?: normalizedText.contains(normalized)

            fun maskMatches(normalizedText: String): Pair<Boolean, String> {
                val pattern = regex
                if (pattern != null) {
                    var hit = false
                    val masked = pattern.replace(normalizedText) { m ->
                        hit = true
                        " ".repeat(m.value.length)
                    }
                    return hit to masked
                }
                if (!normalizedText.contains(normalized)) {
                    return false to normalizedText
                }
                return true to normalizedText.replace(normalized, " ".repeat(normalized.length))
            }
        }

        private val protectedMatchers: List<TermMatcher> = listOf(
            // Persian
            "رمز یکبار مصرف", "رمز یک بار مصرف", "کد تایید", "کد تأیید",
            "رمز پویا", "کد ورود", "کد فعال سازی", "کد فعال‌سازی",
            "تراکنش", "برداشت", "واریز", "مانده حساب", "پرداخت موفق",
            "رسید پرداخت", "شماره پیگیری", "سفارش شما", "مرسوله", "رهگیری مرسوله",
            "رمز دوم", "کد امنیتی", "کد احراز", "کد یکبار مصرف", "کد یک بار مصرف",
            "گذرواژه", "کارت به کارت", "انتقال وجه", "موجودی",
            "حساب شما", "برداشت از", "واریز به", "صورتحساب", "قبض",
            "کد رهگیری", "پست پیشتاز", "تیپاکس", "نوبت شما", "نوبت دهی",
            "بیمه نامه", "بلیط شما", "رزرو شما",
            // English
            "verification code", "one time password", "one-time password",
            "your otp", "otp code", "transaction", "delivery",
            "otp", "passcode", "security code", "login code", "auth code", "2fa",
            // Arabic
            "رمز التحقق", "كود التحقق", "رمز التفعيل", "كود التفعيل", "كلمة المرور لمرة واحدة",
            "رمز الدخول", "الرصيد", "رصيدك", "تحويل بنكي", "رقم التتبع", "شحنتك",
            "تم السحب", "تم الايداع", "عملية شراء", "فاتورتك",
            // Turkish
            "dogrulama kodu", "onay kodu", "guvenlik kodu", "tek kullanimlik",
            "giris kodu", "sifre", "bakiye", "harcama", "havale", "eft",
            "kargonuz", "takip no", "gonderiniz", "islem", "odeme alindi",
            // Spanish
            "codigo de verificacion", "codigo de seguridad", "clave temporal",
            "transaccion", "saldo", "su pedido", "numero de seguimiento",
            // French
            "code de verification", "code de securite", "mot de passe a usage unique",
            "transaction", "solde", "votre colis", "numero de suivi", "en cours de livraison",
            // German
            "bestatigungscode", "sicherheitscode", "verifizierungscode", "einmalpasswort",
            "kontostand", "uberweisung", "sendungsverfolgung", "ihre bestellung",
            // Russian
            "код подтверждения", "код безопасности", "одноразовый пароль", "код входа",
            "проверочный код", "баланс", "списание", "зачисление", "перевод", "ваш заказ", "доставка заказа"
        ).map { TermMatcher(it) } + listOf(
            "مانده", "قسط", "شبا", "پایا", "ثنا", "سحب", "ايداع"
        ).map { TermMatcher(it, forceWordBoundary = true) }

        private val promoMatchers: List<TermMatcher> = listOf(
            // Persian
            "تخفیف", "فروش ویژه", "پیشنهاد ویژه", "جشنواره",
            "حراج", "کد تخفیف", "هدیه ویژه", "خرید اقساطی",
            "ارسال رایگان", "فقط امروز", "فرصت محدود",
            "قرعه کشی", "کمپین فروش", "بدون پیش پرداخت", "بلک فرایدی", "قسطی",
            // English
            "discount", "discounts", "special offer", "special offers",
            "sale", "sales", "promo code", "limited offer", "limited offers",
            "free shipping", "deal", "deals", "flash sale", "coupon", "coupons", "black friday",
            // Arabic
            "خصم", "تخفيضات", "تخفيض", "عرض خاص", "عروض خاصة", "كود خصم",
            "شحن مجاني", "توصيل مجاني", "لفترة محدودة", "تصفية", "قسيمة", "كوبون", "الجمعة البيضاء",
            // Turkish
            "indirim", "indirimler", "kampanya", "firsat", "firsatlar",
            "indirim kodu", "kupon", "kuponu", "promosyon", "ucretsiz kargo", "bedava kargo",
            "ozel teklif", "buyuk indirim", "kara cuma", "efsanecuma", "efsane cuma", "cekilis",
            // Spanish
            "descuento", "descuentos", "oferta especial", "ofertas", "codigo promocional",
            "cupon", "envio gratis", "tiempo limitado", "liquidacion", "viernes negro",
            // French
            "reduction", "remise", "offre speciale", "promotions", "code promo",
            "livraison gratuite", "ventes flash", "soldes", "duree limitee", "bon de reduction",
            // German
            "rabatt", "rabatte", "sonderangebot", "angebote", "gutschein", "gutscheincode",
            "kostenloser versand", "gratisversand", "schlussverkauf", "nur heute", "aktion",
            // Russian
            "скидка", "скидки", "акция", "спецпредложение", "распродажа", "промокод",
            "бесплатная доставка", "купон", "выгода", "черная пятница", "ограниченное предложение"
        ).map { TermMatcher(it) }.sortedByDescending { it.normalized.length }

        private val callToActionMatchers: List<TermMatcher> = listOf(
            // Persian
            "خرید کنید", "همین حالا", "کلیک کنید", "ثبت سفارش",
            "مشاهده محصولات", "از دست ندهید", "همین الان",
            // English
            "shop now", "click here", "order now", "claim now", "buy now", "subscribe",
            // Arabic
            "تسوق الان", "اطلب الان", "اضغط هنا", "لا تفوت", "احصل على", "اشتر الان",
            // Turkish
            "hemen al", "simdi al", "alisverise basla", "kacirma", "tikla", "incele", "siparis ver",
            // Spanish
            "compra ahora", "haz clic aqui", "aprovecha", "no te lo pierdas", "ver ofertas",
            // French
            "achetez maintenant", "cliquez ici", "profitez", "commandez maintenant", "decouvrir",
            // German
            "jetzt kaufen", "hier klicken", "jetzt bestellen", "nicht verpassen", "angebote ansehen",
            // Russian
            "купить сейчас", "подробнее", "заказать", "успейте", "перейти к покупкам", "жми"
        ).map { TermMatcher(it) }

        private val optOutMatchers: List<TermMatcher> = listOf(
            // Persian
            "لغو 11", "لغو11", "لغو=11", "لغو ارسال", "ارسال عدد 11",
            // English
            "unsubscribe", "reply stop", "text stop", "opt out",
            // Arabic
            "الغاء الاشتراك", "لايقاف الرسائل", "ارسل 0",
            // Turkish (BTK commercial SMS rules + iptal/ret)
            "sms iptal", "ret yazip", "ret gonder", "b001", "b002", "b003", "b016", "b018", "b021", "b030", "b038", "b040", "b043", "iptal yaz",
            // Spanish / French / German / Russian
            "darse de baja", "responder stop", "arret sms", "stop au", "abmelden", "отписаться", "стоп смс"
        ).map { TermMatcher(it, forceWordBoundary = true) }

        private val urlRegex = Regex(
            "(https?://|www\\.|\\b[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.(ir|com|net|org|co|me|io|ly|shop|app|ink|link|cc|to|host|tr|sa|ae|de|fr|es|ru|uk|eu|xyz|site|store)\\b)"
        )

        private val percentDiscountRegex = Regex(
            "(\\b\\d{1,2}\\s*[%٪]|[%٪]\\s*\\d{1,2}\\b|درصد\\s+(?:تخفیف|خفیف)|\\b\\d{1,2}%\\s*(?:off|indirim|خصم|скидка|rabatt|descuento)\\b)"
        )

        private val otpContextRegex = Regex(
            "(کد|رمز|تایید|ورود|فعال|احراز|امنیتی|تحقق|تفعيل|دخول|dogrulama|onay|guvenlik|sifre|bestatigung|verifizierung|einmalpasswort|codigo|securite|код|пароль|подтвержд|\\bcode\\b|\\botp\\b|\\bpin\\b|\\bpasscode\\b|\\bverification\\b|\\bg-)"
        )

        private val otpCandidateRegex = Regex("(?<![\\d-])\\d{4,8}(?![\\d-])")
        private val phoneLikeRegex = Regex("^(09\\d{9}|0\\d{9,10})$")

        val shared = FilterEngine()
    }
}
