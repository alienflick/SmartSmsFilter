package com.example.smartsmsfilter.filter

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

enum class VoucherStatus {
    VALID,
    UNKNOWN,
    EXPIRED
}

data class VoucherMatch(
    val code: String,
    val discountSummary: String? = null,
    val brandName: String? = null,
    val validUntilMillis: Long? = null,
    val expiryText: String? = null
)

object VoucherExtractor {
    private val urlExtractRegex = Regex(
        "(?:https?://[^\\s<>\"'\\)\\]]+|www\\.[^\\s<>\"'\\)\\]]+|(?<![\\w@])[a-zA-Z0-9-]+(?:\\.[a-zA-Z0-9-]+)*\\.(?:ir|com|net|org|co|me|io|ly|shop|app|ink|link|cc|to|host|tr|sa|ae|de|fr|es|ru|uk|eu|xyz|site|store)(?:/[^\\s<>\"'\\)\\]]*)?)",
        RegexOption.IGNORE_CASE
    )

    private val otpGuardRegex = Regex(
        "(کد\\s*تایید|کد\\s*تأیید|رمز\\s*یک\\s*بار\\s*مصرف|رمز\\s*یکبار\\s*مصرف|رمز\\s*پویا|کد\\s*ورود|کد\\s*فعال\\s*سازی|رمز\\s*التحقق|کود\\s*التحقق|رمز\\s*التفعیل|doğrulama\\s*kodu|dogrulama\\s*kodu|onay\\s*kodu|güvenlik\\s*kodu|giriş\\s*kodu|tek\\s*kullanımlık|código\\s*de\\s*(?:verificación|seguridad)|code\\s*de\\s*(?:vérification|sécurité)|bestätigungscode|verifizierungscode|sicherheitscode|einmalpasswort|код\\s*(?:подтверждения|безопасности|входа)|одноразовый\\s*пароль|verification\\s*code|one[-\\s]time\\s*password|\\botp\\b)",
        RegexOption.IGNORE_CASE
    )

    private val explicitVoucherCueRegex = Regex(
        "(کد\\s*(?:تخفیف|خفیف|هدیه|خرید)|بن\\s*تخفیف|کود\\s*خصم|رمز\\s*خصم|کوبون|قسیمه|indirim\\s*kodu|kupon\\s*kodu|promosyon\\s*kodu|kampanya\\s*kodu|hediye\\s*çeki|código\\s*(?:promocional|de\\s*descuento)|cupón|code\\s*(?:promo|de\\s*réduction)|gutscheincode|rabattcode|промокод|код\\s*скидки|promo\\s*code|discount\\s*code|coupon\\s*code|coupon|voucher)",
        RegexOption.IGNORE_CASE
    )

    private val voucherCaptureRegex = Regex(
        "(?:کد\\s*(?:تخفیف|خفیف|هدیه|خرید)|بن\\s*تخفیف|با\\s*کد|کد\\s*(?:\\d{1,2}\\s*[%٪])?|کد\\s+[^:\\n]{1,36}[:]|کود\\s*خصم|رمز\\s*خصم|کوبون|قسیمه|indirim\\s*kodu|kupon\\s*kodu|promosyon\\s*kodu|kampanya\\s*kodu|código\\s*(?:promocional|de\\s*descuento)|cupón|code\\s*(?:promo|de\\s*réduction)|gutscheincode|rabattcode|промокод|код\\s*скидки|promo\\s*code|discount\\s*code|coupon\\s*code|coupon|voucher|use\\s*code)\\s*(?:شما)?\\s*[:\\-–=«\"'\\s]{0,6}([A-Za-z0-9][A-Za-z0-9_-]{2,19})",
        RegexOption.IGNORE_CASE
    )

    private val promoContextRegex = Regex(
        "(تخفیف|خفیف|هدیه|فروش\\s*ویژه|حراج|ارسال\\s*رایگان|پیک\\s*رایگان|بلک\\s*فرایدی|جمعه\\s*سیاه|خصم|تخفیض|عرض|شحن\\s*مجانی|indirim|kampanya|fırsat|firsat|ücretsiz\\s*kargo|bedava|descuento|oferta|envío\\s*gratis|réduction|remise|livraison\\s*gratuite|rabatt|sonderangebot|kostenloser\\s*versand|скидка|акция|бесплатная\\s*доставка|discount|special\\s*offer|%\\s*off|٪|off\\b)",
        RegexOption.IGNORE_CASE
    )

    private val alphaNumVoucherRegex = Regex(
        "(?<![A-Za-z0-9_-])(?=[A-Za-z0-9_-]*[A-Za-z])(?=[A-Za-z0-9_-]*\\d)[A-Za-z0-9][A-Za-z0-9_-]{3,17}(?![A-Za-z0-9_-])"
    )

    private val pureDigitsRegex = Regex("^\\d+$")
    private val phoneLikeRegex = Regex("^09\\d{9}$")
    private val unitOrSizeTokenRegex = Regex(
        "^\\d+(?:gb|mb|kb|tb|mg|kg|gr|cm|mm|ml|am|pm|hr|hrs|h|m|k|t|x|st|nd|rd|th)$",
        RegexOption.IGNORE_CASE
    )

    private val stopTokens = setOf(
        "code", "promo", "coupon", "voucher", "sms", "otp", "off", "sale",
        "http", "https", "www", "irancell", "mci", "rightel", "gprs", "lte", "5g", "4g", "3g", "td",
        "black", "friday", "day", "hour", "hours", "today"
    )

    // Discount & money context patterns (avoid \b next to Persian chars; use (?<!\d) lookbehind)
    private val percentRegex = Regex(
        "(تا\\s*)?(?:(?<!\\d)(\\d{1,2})\\s*([%٪]|درصد)|([%٪])\\s*(\\d{1,2})(?!\\d))(?:\\s*(?:تخفیف|خفیف|تخفبف|indirim|خصم|rabatt|descuento|скидка|off\\b))?",
        RegexOption.IGNORE_CASE
    )
    private val currencyScaledRegex = Regex(
        "(?<!\\d)(\\d[\\d,\\.]*)\\s*(میلیون|هزار|م)\\s*(تومان(?:ی)?|تومن(?:ی)?|ت(?![\\u0600-\\u06FFa-zA-Z]))"
    )
    private val currencyPlainTomanRegex = Regex(
        "(?<!\\d)(\\d[\\d,]{1,10})\\s*(تومان(?:ی)?|تومن(?:ی)?)"
    )
    private val currencyCeilingRegex = Regex(
        "تا\\s*سقف\\s*(\\d[\\d,\\.]*)\\s*(میلیون|هزار|م)(?:\\s*(?:تومان(?:ی)?|تومن(?:ی)?|ت(?![\\u0600-\\u06FFa-zA-Z])))?"
    )
    private val currencyRialRegex = Regex(
        "(?<!\\d)(\\d[\\d,]{3,12})\\s*ریال"
    )
    private val currencyUsdRegex = Regex(
        "([\\$€£₽]\\s*\\d[\\d,\\.]*|(?<!\\d)\\d[\\d,\\.]*\\s*(?:USD|EUR|GBP|TL|TRY|SAR|AED|RUB|руб|ر\\.س|د\\.إ|₺|€|£|₽|\\$))(?:\\s*(?:off|indirim|خصم|rabatt|descuento|скидка))?",
        RegexOption.IGNORE_CASE
    )
    private val freeShippingRegex = Regex(
        "(ارسال\\s*رایگان|پیک\\s*رایگان|شحن\\s*مجانی|توصیل\\s*مجانی|ücretsiz\\s*kargo|bedava\\s*kargo|envío\\s*gratis|livraison\\s*gratuite|kostenloser\\s*versand|бесплатная\\s*доставка|free\\s*(?:shipping|delivery))",
        RegexOption.IGNORE_CASE
    )

    private val negativeMoneyPrefixRegex = Regex(
        "(سبد|حداقل|کف\\s*خرید|کف\\s*سفارش|سفارش\\s*بالای|خرید\\s*بالای|خرید\\s*بیش\\s*از|خرید\\s*از|مبلغ\\s*خرید|مبلغ\\s*سفارش|بالای|بیش\\s*از|به\\s*ارزش|ارزش|قیمت|مانده|موجودی|حساب|واریز|برداشت|از\\s*مبلغ|alt\\s*limit|en\\s*az|mindestbestellwert|от|min\\.?\\s*spend|الحد\\s*الادنى)\\s*[:\\-–]?\\s*$",
        RegexOption.IGNORE_CASE
    )
    private val discountCueWordRegex = Regex("(تخفیف|خفیف|هدیه|بن|کد|خصم|indirim|kupon|descuento|remise|rabatt|скидка|discount|off\\b)", RegexOption.IGNORE_CASE)

    // Non-expiry duration guard (delivery, support, plan validity, installments, warranty)
    private val nonExpiryBeforeRegex = Regex(
        "(ارسال|تحویل|پیک|رسیدن|پست|اکسپرس|آماده\\s*سازی|حمل|بسته|اشتراک|پکیج|پشتیبانی|پاسخگویی|گارانتی|ضمانت|اقساط|قسط|بازپرداخت|تضمین|شبانه\\s*روزی|ساعت\\s*کاری|ساعت\\s*فعالیت|توصیل|شحن|kargo|teslimat|destek|taksit|envío|entrega|livraison|lieferung|versand|доставка)",
        RegexOption.IGNORE_CASE
    )
    private val positiveExpiryCueInPrefixRegex = Regex(
        "(تا|مهلت|اعتبار|معتبر|فرصت|انقضا|لغایت|به\\s*مدت|بمدت|ظرف|حداکثر|فعال\\s*تا|صالح|حتى|geçerli|kadar|süreyle|valid|until|expires?|gültig|valable|действ)",
        RegexOption.IGNORE_CASE
    )
    private val nonExpiryAfterRegex = Regex(
        "^\\s*(?:هفته|در\\s*هفته|در\\s*ماه|تضمین|گارانتی|پشتیبانی|اقساط|تحویل|ارسال|رایگان|teslimat|kargo|iade|доставка)",
        RegexOption.IGNORE_CASE
    )

    // Brand detection data
    private data class BrandAlias(val alias: String, val display: String, val strictBounds: Boolean)

    private val brandAliases: List<BrandAlias> by lazy {
        val raw = listOf(
            BrandAlias("سوپرمارکت دیجی کالا", "دیجی‌کالا", false),
            BrandAlias("دیجی کالا جت", "دیجی‌کالا جت", false),
            BrandAlias("digikala jet", "دیجی‌کالا جت", false),
            BrandAlias("دیجی استایل", "دیجی‌استایل", false),
            BrandAlias("دیجیاستایل", "دیجی‌استایل", false),
            BrandAlias("digistyle", "دیجی‌استایل", false),
            BrandAlias("دیجی پلاس", "دیجی‌پلاس", false),
            BrandAlias("digiplus", "دیجی‌پلاس", false),
            BrandAlias("دیجی پی", "دیجی‌پی", false),
            BrandAlias("دیجیپی", "دیجی‌پی", false),
            BrandAlias("digipay", "دیجی‌پی", false),
            BrandAlias("دیجی کالا", "دیجی‌کالا", false),
            BrandAlias("دیجیکالا", "دیجی‌کالا", false),
            BrandAlias("digikala", "دیجی‌کالا", false),
            BrandAlias("دیجی جت", "دیجی‌جت", false),
            BrandAlias("تپسی فود", "تپسی فود", false),
            BrandAlias("تپسیفود", "تپسی فود", false),
            BrandAlias("tapsifood", "تپسی فود", false),
            BrandAlias("تپسی شاپ", "تپسی‌شاپ", false),
            BrandAlias("تپسیشاپ", "تپسی‌شاپ", false),
            BrandAlias("tapsishop", "تپسی‌شاپ", false),
            BrandAlias("اسنپ اکسپرس", "اسنپ اکسپرس", false),
            BrandAlias("snappexpress", "اسنپ اکسپرس", false),
            BrandAlias("اسنپ مارکت", "اسنپ مارکت", false),
            BrandAlias("snappmarket", "اسنپ مارکت", false),
            BrandAlias("اسنپ فود", "اسنپ‌فود", false),
            BrandAlias("اسنپفود", "اسنپ‌فود", false),
            BrandAlias("snappfood", "اسنپ‌فود", false),
            BrandAlias("اسنپ پی", "اسنپ‌پی", false),
            BrandAlias("اسنپپی", "اسنپ‌پی", false),
            BrandAlias("snapppay", "اسنپ‌پی", false),
            BrandAlias("اسنپ شاپ", "اسنپ‌شاپ", false),
            BrandAlias("snappshop", "اسنپ‌شاپ", false),
            BrandAlias("اسنپ باکس", "اسنپ باکس", false),
            BrandAlias("snappbox", "اسنپ باکس", false),
            BrandAlias("اسنپ تریپ", "اسنپ‌تریپ", false),
            BrandAlias("snapptrip", "اسنپ‌تریپ", false),
            BrandAlias("اسنپ دکتر", "اسنپ‌دکتر", false),
            BrandAlias("اسنپ کیو", "اسنپ کیو", false),
            BrandAlias("اسنپ کلاب", "اسنپ کلاب", false),
            BrandAlias("اسنپ", "اسنپ", false),
            BrandAlias("snapp", "اسنپ", false),
            BrandAlias("تپسی", "تپسی", false),
            BrandAlias("tapsi", "تپسی", false),
            BrandAlias("کافه بازار", "بازار", false),
            BrandAlias("کافهبازار", "بازار", false),
            BrandAlias("cafebazaar", "بازار", false),
            BrandAlias("بیمه بازار", "بیمه‌بازار", false),
            BrandAlias("بیمهبازار", "بیمه‌بازار", false),
            BrandAlias("بازار", "بازار", true),
            BrandAlias("اسپاتیفای", "Spotify", false),
            BrandAlias("spotify", "Spotify", false),
            BrandAlias("لیموهاست", "لیموهاست", false),
            BrandAlias("لیمو هاست", "لیموهاست", false),
            BrandAlias("limoohost", "لیموهاست", false),
            BrandAlias("سینماتیکت", "سینماتیکت", false),
            BrandAlias("سینما تیکت", "سینماتیکت", false),
            BrandAlias("cinematicket", "سینماتیکت", false),
            BrandAlias("مستر بلیط", "مستربلیط", false),
            BrandAlias("مستربلیط", "مستربلیط", false),
            BrandAlias("mrbilit", "مستربلیط", false),
            BrandAlias("علی بابا", "علی‌بابا", false),
            BrandAlias("علیبابا", "علی‌بابا", false),
            BrandAlias("alibaba", "علی‌بابا", false),
            BrandAlias("بانی مد", "بانی‌مد", false),
            BrandAlias("بانیمد", "بانی‌مد", false),
            BrandAlias("banimode", "بانی‌مد", false),
            BrandAlias("راست چین", "راست‌چین", false),
            BrandAlias("راستچین", "راست‌چین", false),
            BrandAlias("rtltheme", "راست‌چین", false),
            BrandAlias("همراه اول", "همراه اول", false),
            BrandAlias("مبین نت", "مبین‌نت", false),
            BrandAlias("mobinnet", "مبین‌نت", false),
            BrandAlias("ایران سرور", "ایران‌سرور", false),
            BrandAlias("iranserver", "ایران‌سرور", false),
            BrandAlias("نت افراز", "نت‌افراز", false),
            BrandAlias("netafraz", "نت‌افراز", false),
            BrandAlias("پارس پک", "پارس‌پک", false),
            BrandAlias("parspack", "پارس‌پک", false),
            BrandAlias("نت برگ", "نت‌برگ", false),
            BrandAlias("netbarg", "نت‌برگ", false),
            BrandAlias("فیلم نت", "فیلم‌نت", false),
            BrandAlias("filmnet", "فیلم‌نت", false),
            BrandAlias("مثبت سبز", "مثبت سبز", false),
            BrandAlias("مکتب خونه", "مکتب‌خونه", false),
            BrandAlias("اکالا", "اکالا", true),
            BrandAlias("okala", "اکالا", false),
            BrandAlias("باسلام", "باسلام", false),
            BrandAlias("basalam", "باسلام", false),
            BrandAlias("تخفیفان", "تخفیفان", false),
            BrandAlias("takhfifan", "تخفیفان", false),
            BrandAlias("خانومی", "خانومی", false),
            BrandAlias("khanoumi", "خانومی", false),
            BrandAlias("روژا", "روژا", true),
            BrandAlias("rojashop", "روژا", false),
            BrandAlias("فیلیمو", "فیلیمو", false),
            BrandAlias("filimo", "فیلیمو", false),
            BrandAlias("نماوا", "نماوا", false),
            BrandAlias("namava", "نماوا", false),
            BrandAlias("فیدیبو", "فیدیبو", false),
            BrandAlias("fidibo", "فیدیبو", false),
            BrandAlias("طاقچه", "طاقچه", false),
            BrandAlias("taaghche", "طاقچه", false),
            BrandAlias("تکنولایف", "تکنولایف", false),
            BrandAlias("technolife", "تکنولایف", false),
            BrandAlias("زنبیل", "زنبیل", true),
            BrandAlias("zanbil", "زنبیل", false),
            BrandAlias("مالتینا", "مالتینا", false),
            BrandAlias("malltina", "مالتینا", false),
            BrandAlias("آمازون", "آمازون", false),
            BrandAlias("امازون", "آمازون", false),
            BrandAlias("amazon", "Amazon", false),
            BrandAlias("پیندو", "پیندو", false),
            BrandAlias("pindo", "پیندو", false),
            BrandAlias("مدیسه", "مدیسه", false),
            BrandAlias("modiseh", "مدیسه", false),
            BrandAlias("مایکت", "مایکت", false),
            BrandAlias("myket", "مایکت", false),
            BrandAlias("دیوار", "دیوار", true),
            BrandAlias("شیپور", "شیپور", true),
            BrandAlias("جاباما", "جاباما", false),
            BrandAlias("jabama", "جاباما", false),
            BrandAlias("جاجیگا", "جاجیگا", false),
            BrandAlias("jajiga", "جاجیگا", false),
            BrandAlias("اتاقک", "اتاقک", true),
            BrandAlias("otaghak", "اتاقک", false),
            BrandAlias("فلایتیو", "فلایتیو", false),
            BrandAlias("flightio", "فلایتیو", false),
            BrandAlias("ازکی", "ازکی", true),
            BrandAlias("azki", "ازکی", false),
            BrandAlias("بیمیتو", "بیمیتو", false),
            BrandAlias("bimito", "بیمیتو", false),
            BrandAlias("ایرانسل", "ایرانسل", false),
            BrandAlias("irancell", "ایرانسل", false),
            BrandAlias("رایتل", "رایتل", false),
            BrandAlias("rightel", "رایتل", false),
            BrandAlias("شاتل", "شاتل", true),
            BrandAlias("shatel", "شاتل", false),
            BrandAlias("اسیاتیك", "آسیاتک", false),
            BrandAlias("اسیاتک", "آسیاتک", false),
            BrandAlias("آسیاتک", "آسیاتک", false),
            BrandAlias("asiatech", "آسیاتک", false),
            BrandAlias("ژاکت", "ژاکت", true),
            BrandAlias("zhaket", "ژاکت", false),
            BrandAlias("فرادرس", "فرادرس", false),
            BrandAlias("faradars", "فرادرس", false),
            BrandAlias("الوپیک", "الوپیک", false),
            BrandAlias("آلوپیک", "الوپیک", false),
            BrandAlias("alopeyk", "الوپیک", false),
            BrandAlias("میاره", "میاره", true),
            BrandAlias("miare", "میاره", false),
            BrandAlias("بلوبانک", "بلوبانک", false),
            BrandAlias("بلو بانک", "بلوبانک", false),
            BrandAlias("blubank", "بلوبانک", false),
            BrandAlias("ویپاد", "ویپاد", false),
            BrandAlias("wepod", "ویپاد", false),
            BrandAlias("نوبیتکس", "نوبیتکس", false),
            BrandAlias("nobitex", "نوبیتکس", false),
            BrandAlias("ترب", "ترب", true),
            BrandAlias("torob", "ترب", false),
            BrandAlias("تارا", "تارا", true),
            BrandAlias("داروکده", "داروکده", false),
            BrandAlias("جانبی", "جانبی", true),
            BrandAlias("janebi", "جانبی", false)
        )
        raw.sortedByDescending { it.alias.length }
    }

    private val domainBrandMap = mapOf(
        "tpshp.co" to "تپسی‌شاپ",
        "tapsi.shop" to "تپسی‌شاپ",
        "tpsfd.ir" to "تپسی فود",
        "tapfod.ir" to "تپسی فود",
        "tapsi.food" to "تپسی فود",
        "limoo.host" to "لیموهاست",
        "ctkt.ir" to "سینماتیکت",
        "cinematicket.org" to "سینماتیکت",
        "snpp.ir" to "اسنپ",
        "snpp.link" to "اسنپ",
        "snapp.ir" to "اسنپ",
        "i.snpf.ir" to "اسنپ‌فود",
        "snapp.food" to "اسنپ‌فود",
        "snappfood.ir" to "اسنپ‌فود",
        "snapppay.ir" to "اسنپ‌پی",
        "dgk.la" to "دیجی‌کالا",
        "digikala.com" to "دیجی‌کالا",
        "mydigipay.com" to "دیجی‌پی",
        "dgpay.ir" to "دیجی‌پی",
        "cafebazaar.ir" to "بازار",
        "bazaar.ir" to "بازار",
        "basalam.com" to "باسلام",
        "okala.com" to "اکالا",
        "okala.ir" to "اکالا",
        "takhfifan.com" to "تخفیفان",
        "alibaba.ir" to "علی‌بابا",
        "filimo.com" to "فیلیمو",
        "namava.ir" to "نماوا",
        "khanoumi.com" to "خانومی",
        "banimode.com" to "بانی‌مد",
        "technolife.ir" to "تکنولایف",
        "rtl-theme.com" to "راست‌چین"
    )

    private val shortenerDomains = setOf(
        "b2n.ir", "yun.ir", "bit.ly", "zil.ink", "t.me", "wa.me", "goo.gl",
        "rb.gy", "tinyurl.com", "is.gd", "s.id", "linktr.ee", "rebrand.ly",
        "shorturl.at", "tr.im", "u.to", "cutt.ly", "dgfy.link"
    )

    private val genericBrandHeaders = setOf(
        "کد تخفیف", "کد هدیه", "بن تخفیف", "سلام", "کاربر", "کاربر گرامی", "مشترک",
        "مشترک گرامی", "مشتری گرامی", "همراه گرامی", "دوست عزیز", "توجه", "اطلاعیه",
        "فروش ویژه", "بلک فرایدی", "جمعه سیاه", "حراج", "تخفیف", "هدیه", "پیشنهاد ویژه",
        "کد", "اعلان", "هشدار", "خرید", "سفارش", "گزارش"
    )

    private val brandCueRegex = Regex(
        "(?:فروشگاه|اپلیکیشن|اپ|سایت|وبسایت|وب‌سایت|درگاه|سوپرمارکت|کلاب|تیم)\\s+(?:آنلاین\\s+|اینترنتی\\s+)?([\\u0600-\\u06FFA-Za-z0-9]{2,20}(?:\\s+[\\u0600-\\u06FFA-Za-z0-9]{2,15})?)"
    )

    private val genericCueStopWords = setOf(
        "اینترنتی", "آنلاین", "ما", "شما", "خود", "جدید", "ویژه", "همه", "سریع", "معتبر", "رسمی"
    )

    // Jalali & Gregorian expiry patterns
    private val jalaliMonthMap = mapOf(
        "فروردین" to 1,
        "اردیبهشت" to 2,
        "خرداد" to 3,
        "تیر" to 4,
        "مرداد" to 5,
        "شهریور" to 6,
        "مهر" to 7,
        "آبان" to 8,
        "ابان" to 8,
        "آذر" to 9,
        "اذر" to 9,
        "دی" to 10,
        "بهمن" to 11,
        "اسفند" to 12
    )

    private val englishMonthMap = mapOf(
        "jan" to 1, "january" to 1,
        "feb" to 2, "february" to 2,
        "mar" to 3, "march" to 3,
        "apr" to 4, "april" to 4,
        "may" to 5,
        "jun" to 6, "june" to 6,
        "jul" to 7, "july" to 7,
        "aug" to 8, "august" to 8,
        "sep" to 9, "sept" to 9, "september" to 9,
        "oct" to 10, "october" to 10,
        "nov" to 11, "november" to 11,
        "dec" to 12, "december" to 12
    )

    private val jalaliMonthAlternation = jalaliMonthMap.keys.sortedByDescending { it.length }.joinToString("|")
    private val engMonthAlternation = englishMonthMap.keys.sortedByDescending { it.length }.joinToString("|")
    private val persianNumAlternation = "یک|دو|سه|چهار|پنج|شش|هفت|هشت|نه|ده|یازده|دوازده|پانزده|بیست\\s*و\\s*چهار|بیست|سی|چهل\\s*و\\s*هشت|هفتاد\\s*و\\s*دو"

    private val explicitJalaliFullDateRegex = Regex(
        "(?<!\\d)(1[34]\\d{2})[/\\-.](\\d{1,2})[/\\-.](\\d{1,2})(?!\\d)"
    )
    private val explicitJalaliShortYearRegex = Regex(
        "(?:تا|اعتبار|مهلت|لغایت|تاریخ)\\s*(0\\d|1\\d)[/\\-.](\\d{1,2})[/\\-.](\\d{1,2})(?!\\d)"
    )
    private val jalaliNamedDayMonthRegex = Regex(
        "(?<!\\d)(\\d{1,2})\\s+($jalaliMonthAlternation)(?:\\s+(1[34]\\d{2}))?(?:\\s*(?:تا\\s*)?(?:ساعت\\s*(\\d{1,2})(?:\\s*(شب|عصر|صبح|ظهر))?|(\\d{1,2})\\s*(شب|عصر|صبح|ظهر)))?"
    )
    private val jalaliEndOfMonthRegex = Regex(
        "(?:تا|لغایت|قبل از)?\\s*(?:پایان|آخر|اخر)\\s+(?:ماه\\s+)?($jalaliMonthAlternation)(?:\\s+(1[34]\\d{2}))?"
    )
    private val explicitGregFullDateRegex = Regex(
        "(?<!\\d)(20\\d{2})[/\\-.](\\d{1,2})[/\\-.](\\d{1,2})(?!\\d)"
    )
    private val engDayMonthRegex = Regex(
        "(?:until|valid\\s*(?:through|till|until)?|expires?|exp\\.?|by)\\s+(?:($engMonthAlternation)\\s+(\\d{1,2})|(\\d{1,2})\\s+($engMonthAlternation))(?:[,\\s]+(20\\d{2}))?",
        RegexOption.IGNORE_CASE
    )
    // Require explicit cue before or expiry suffix after hour/day/week/month durations!
    private val relativeHoursPersianCuedRegex = Regex(
        "(?:تا|به\\s*مدت|مهلت|فقط\\s*(?:تا|به\\s*مدت)?|اعتبار|معتبر\\s*(?:تا|به\\s*مدت)?|انقضا|لغایت|فرصت|ظرف|حداکثر|بمدت)\\s*(\\d{1,3}|$persianNumAlternation)\\s*ساعت(?:ه|\\s*(?:آینده|اینده|دیگر|دیگه|بعد))?"
    )
    private val relativeHoursPersianSuffixRegex = Regex(
        "(?<!\\d)(\\d{1,3}|$persianNumAlternation)\\s*ساعت(?:ه)?\\s*(?:آینده|اینده|دیگر|دیگه|بعد|مهلت|اعتبار|فرصت|باقی|مانده|(?:پس|بعد)\\s*از\\s*دریافت)"
    )
    private val relativeHoursEngRegex = Regex(
        "(?:valid\\s*for|expires?\\s*in|for\\s*(?:the\\s*)?next|within|خلال|لمده|geçerli|süreyle|durante|pendant|für|в\\s*течение)\\s+(\\d{1,3})\\s*(?:hours?|hrs?|h\\b|ساعه|ساعات|saat|horas?|heures?|stunden?|часов|часа|час)",
        RegexOption.IGNORE_CASE
    )
    private val relativeDaysPersianCuedRegex = Regex(
        "(?:تا|به\\s*مدت|مهلت|اعتبار|معتبر\\s*(?:تا|به\\s*مدت)?|فرصت|فقط|بمدت|ظرف|حداکثر|لغایت)\\s*(\\d{1,3}|$persianNumAlternation)\\s*روز(?:ه|\\s*(?:آینده|اینده|دیگر|دیگه|کاری|بعد))?"
    )
    private val relativeDaysPersianSuffixRegex = Regex(
        "(?<!\\d)(\\d{1,3}|$persianNumAlternation)\\s*روز(?:ه)?\\s*(?:آینده|اینده|دیگر|دیگه|بعد|مهلت|اعتبار|فرصت|باقی|مانده|(?:پس|بعد)\\s*از\\s*دریافت)"
    )
    private val relativeDaysEngRegex = Regex(
        "(?:for|valid\\s+for|in|within|next|expires\\s+in|خلال|لمده|geçerli|durante|pendant|für|в\\s*течение|на)\\s+(\\d{1,3})\\s*(?:days?|یوم|ایام|gün|días|dias|jours?|tage?|дней|дня|день)",
        RegexOption.IGNORE_CASE
    )
    private val relativeWeeksRegex = Regex(
        "(?:تا|به\\s*مدت|مهلت|اعتبار|فقط|valid\\s*for|for|next)\\s*(\\d{1,2}|$persianNumAlternation)\\s*(?:هفته(?:\\s*(?:آینده|اینده|دیگر|دیگه))?|weeks?|hafta|اسابیع)",
        RegexOption.IGNORE_CASE
    )
    private val endOfWeekRegex = Regex(
        "(?:تا\\s*)?(?:پایان|آخر|اخر)\\s*(?:این\\s*)?هفته"
    )
    private val relativeMonthsRegex = Regex(
        "(?:تا|به\\s*مدت|مهلت|اعتبار|فقط|valid\\s*for|for|next)\\s*(\\d{1,2}|$persianNumAlternation)\\s*(?:ماه(?:\\s*(?:آینده|اینده|دیگر|دیگه))?|months?|ay|اشهر)",
        RegexOption.IGNORE_CASE
    )
    private val endOfCurrentMonthRegex = Regex(
        "(?:تا\\s*)?(?:پایان|آخر|اخر)\\s*(?:این\\s*)?(?:ماه|ماه\\s*جاری)"
    )
    private val dayAfterTomorrowRegex = Regex("(?:تا\\s*)?پس\\s*فردا")
    private val tomorrowRegex = Regex(
        "(?:تا\\s*|فقط\\s*)?فردا(?:\\s*شب)?|\\btomorrow\\b|غدا|غداً|yarına\\s*kadar|yarın|hasta\\s*mañana|demain|morgen\\b|до\\s*завтра",
        RegexOption.IGNORE_CASE
    )
    private val tonightRegex = Regex(
        "(?:تا\\s*(?:آخر|ساعت)?\\s*)?(?:امشب|۱۲\\s*شب|12\\s*شب|ساعت\\s*24|ساعت\\s*۲۴|نیمه\\s*شب|شب\\s*امروز)|\\btonight\\b|اللیله|bu\\s*gece|esta\\s*noche|ce\\s*soir|heute\\s*abend|сегодня\\s*вечером",
        RegexOption.IGNORE_CASE
    )
    private val todayRegex = Regex(
        "(?:فقط\\s*|تا\\s*(?:پایان|آخر)?\\s*)?امروز|آخرین\\s*فرصت|\\btoday\\s*only\\b|\\bends?\\s*today\\b|الیوم\\s*فقط|sadece\\s*bugün|bugün\\s*son|solo\\s*hoy|aujourd'hui\\s*seulement|nur\\s*heute|только\\s*сегодня",
        RegexOption.IGNORE_CASE
    )
    private val todayHourRegex = Regex(
        "(?:تا|لغایت)\\s*ساعت\\s*(\\d{1,2})(?:[:.](\\d{2}))?"
    )

    private fun normalizeKeepingCase(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val mapped = when (ch) {
                'ي' -> 'ی'
                'ك' -> 'ک'
                'أ', 'إ' -> 'ا'
                'ة' -> 'ه'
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
                '\u200D', '\u200E', '\u200F', '\uFEFF' -> continue
                else -> ch
            }
            sb.append(mapped)
        }
        return sb.toString()
    }

    fun extractUrls(rawText: String): List<String> {
        if (rawText.isBlank()) return emptyList()
        val seen = LinkedHashSet<String>()
        for (match in urlExtractRegex.findAll(rawText)) {
            val cleaned = match.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '"', '\'', '»', '،')
            if (cleaned.length < 4) continue
            val normalized = if (cleaned.startsWith("http://", ignoreCase = true) ||
                cleaned.startsWith("https://", ignoreCase = true)
            ) {
                cleaned
            } else {
                "https://$cleaned"
            }
            seen.add(normalized)
            if (seen.size >= 4) break
        }
        return seen.toList()
    }

    fun extractBrand(sender: String, rawText: String): String? {
        val text = normalizeKeepingCase(rawText)
        val lowerText = text.lowercase()

        // 1. Dictionary lookup (longest alias first)
        for (entry in brandAliases) {
            if (matchesBrandAlias(lowerText, entry.alias, entry.strictBounds)) {
                return entry.display
            }
        }

        // 2. Known brand URLs inside SMS text
        val urls = extractUrls(rawText)
        for (url in urls) {
            val host = extractHost(url) ?: continue
            domainBrandMap[host]?.let { return it }
            for ((domain, brand) in domainBrandMap) {
                if (host.endsWith(".$domain")) return brand
            }
        }

        // 3. Alphanumeric sender ID (e.g. TapsiShop, DIGIPAY, Irancell)
        val cleanSender = sender.trim()
        if (cleanSender.count { it.isLetter() } >= 2 &&
            !cleanSender.equals("Unknown", ignoreCase = true) &&
            !cleanSender.equals("SMS", ignoreCase = true)
        ) {
            for (entry in brandAliases) {
                if (cleanSender.lowercase().contains(entry.alias)) return entry.display
            }
            return cleanSender
        }

        // 4. Structured header before "|" or ":" on first line, or «Brand»
        val firstLine = text.lineSequence().firstOrNull()?.trim().orEmpty()
        val pipeParts = firstLine.split('|', limit = 2)
        if (pipeParts.size == 2) {
            val candidate = pipeParts[0].trim(' ', ':', '-', '•', '«', '»', '"', '\'')
            if (isCleanBrandCandidate(candidate)) return candidate
        }

        val guillemetMatch = Regex("«([^»]{2,22})»").find(firstLine)
        if (guillemetMatch != null) {
            val candidate = guillemetMatch.groupValues[1].trim()
            if (isCleanBrandCandidate(candidate) && candidate.none { it.isDigit() }) {
                return candidate
            }
        }

        // 5. Explicit store/app cue ("فروشگاه ...", "سوپرمارکت ...")
        val cueMatch = brandCueRegex.find(text)
        if (cueMatch != null) {
            val rawCandidate = cueMatch.groupValues[1].trim()
            val firstWord = rawCandidate.substringBefore(' ').trim()
            val chosen = if (firstWord.isNotEmpty() && !genericCueStopWords.contains(firstWord)) {
                val twoWords = rawCandidate.trim()
                if (twoWords.split(' ').all { !genericCueStopWords.contains(it) }) twoWords else firstWord
            } else ""
            if (isCleanBrandCandidate(chosen)) return chosen
        }

        // 6. Non-shortener URL host fallback
        for (url in urls) {
            val host = extractHost(url) ?: continue
            if (shortenerDomains.contains(host)) continue
            val bare = host.removePrefix("www.").removePrefix("m.").removePrefix("l.").removePrefix("app.")
            val main = bare.substringBefore('.')
            if (main.length >= 3 && !shortenerDomains.contains(bare)) {
                return main.replaceFirstChar { it.uppercaseChar() }
            }
        }

        return null
    }

    private fun isWordChar(c: Char): Boolean = c.isLetter()

    private fun matchesBrandAlias(lowerText: String, alias: String, strictBounds: Boolean): Boolean {
        var idx = lowerText.indexOf(alias)
        while (idx >= 0) {
            val beforeOk = idx == 0 || !isWordChar(lowerText[idx - 1])
            val end = idx + alias.length
            val afterOk = if (strictBounds) {
                end >= lowerText.length || !isWordChar(lowerText[end])
            } else {
                if (alias.all { it.code < 128 }) {
                    end >= lowerText.length || !lowerText[end].isLetterOrDigit()
                } else {
                    true
                }
            }
            if (beforeOk && afterOk) return true
            idx = lowerText.indexOf(alias, idx + 1)
        }
        return false
    }

    private fun isCleanBrandCandidate(candidate: String): Boolean {
        if (candidate.length !in 2..24) return false
        val lower = candidate.lowercase()
        if (genericBrandHeaders.contains(lower)) return false
        if (candidate.all { !it.isLetter() }) return false
        if (lower.startsWith("کد ") || lower.contains("تخفیف") || lower.contains("http")) return false
        return true
    }

    private fun extractHost(url: String): String? {
        val afterProto = url.substringAfter("://", url)
        val host = afterProto.substringBefore('/').substringBefore('?').substringBefore('#')
            .lowercase().removePrefix("www.")
        return host.takeIf { it.contains('.') && it.length >= 4 }
    }

    private data class ScoredDiscount(
        val fullLabel: String,
        val compactLabel: String,
        val start: Int,
        val end: Int,
        val distance: Int,
        val hasCue: Boolean
    )

    private fun hasNegativeMoneyContext(text: String, start: Int): Boolean {
        val before = text.substring(maxOf(0, start - 26), start)
        return negativeMoneyPrefixRegex.containsMatchIn(before)
    }

    private fun hasNearDiscountCue(text: String, start: Int, end: Int): Boolean {
        val window = text.substring(maxOf(0, start - 20), minOf(text.length, end + 24))
        return discountCueWordRegex.containsMatchIn(window)
    }

    private fun distanceToCode(start: Int, end: Int, codeOffset: Int): Int {
        if (codeOffset < 0) return 0
        return when {
            codeOffset in start..end -> 0
            end < codeOffset -> codeOffset - end
            else -> start - codeOffset
        }
    }

    fun extractDiscountSummary(rawText: String, codeOffset: Int = -1): String? {
        val text = normalizeKeepingCase(rawText)

        // Collect valid money candidates (Toman > Rial > USD/EUR), ignoring minimum-cart / bank balance figures
        val moneyCandidates = ArrayList<ScoredDiscount>()
        for (m in currencyScaledRegex.findAll(text)) {
            if (hasNegativeMoneyContext(text, m.range.first)) continue
            // Skip if directly part of "تا سقف ..." (tracked separately as ceiling)
            val beforeCeiling = text.substring(maxOf(0, m.range.first - 10), m.range.first)
            if (beforeCeiling.contains("سقف")) continue
            val num = m.groupValues[1]
            val unit = if (m.groupValues[2] == "م") "میلیون" else m.groupValues[2]
            val full = "$num $unit تومان"
            val compact = if (unit == "میلیون") "$num م" else "$num $unit ت"
            val s = m.range.first
            val e = m.range.last + 1
            moneyCandidates.add(
                ScoredDiscount(full, compact, s, e, distanceToCode(s, e, codeOffset), hasNearDiscountCue(text, s, e))
            )
        }
        for (m in currencyPlainTomanRegex.findAll(text)) {
            if (hasNegativeMoneyContext(text, m.range.first)) continue
            val beforeCeiling = text.substring(maxOf(0, m.range.first - 10), m.range.first)
            if (beforeCeiling.contains("سقف")) continue
            val s = m.range.first
            val e = m.range.last + 1
            if (moneyCandidates.any { s in it.start until it.end }) continue
            val full = "${m.groupValues[1]} تومان"
            moneyCandidates.add(
                ScoredDiscount(full, full, s, e, distanceToCode(s, e, codeOffset), hasNearDiscountCue(text, s, e))
            )
        }
        for (m in currencyRialRegex.findAll(text)) {
            if (hasNegativeMoneyContext(text, m.range.first)) continue
            val s = m.range.first
            val e = m.range.last + 1
            val full = "${m.groupValues[1]} ریال"
            moneyCandidates.add(
                ScoredDiscount(full, full, s, e, distanceToCode(s, e, codeOffset), hasNearDiscountCue(text, s, e))
            )
        }
        for (m in currencyUsdRegex.findAll(text)) {
            if (hasNegativeMoneyContext(text, m.range.first)) continue
            val s = m.range.first
            val e = m.range.last + 1
            val full = m.value.replace(Regex("\\s+"), " ").trim()
            moneyCandidates.add(
                ScoredDiscount(full, full, s, e, distanceToCode(s, e, codeOffset), hasNearDiscountCue(text, s, e))
            )
        }

        // Collect percentage candidates (handles both "50%" / "50٪" and prefix "%50")
        val percentCandidates = ArrayList<ScoredDiscount>()
        for (m in percentRegex.findAll(text)) {
            val s = m.range.first
            val e = m.range.last + 1
            val nearCue = hasNearDiscountCue(text, s, e) || m.value.contains("off", ignoreCase = true) ||
                m.value.contains("تخفیف") || m.value.contains("خفیف") ||
                m.value.contains("indirim", ignoreCase = true) || m.value.contains("خصم")
            val upTo = m.groupValues[1].isNotBlank()
            val num = m.groupValues[2].ifEmpty { m.groupValues[5] }
            val hasRtlWord = m.value.any { it in '\u0600'..'\u06FF' }
            val hasEngWord = m.value.contains("off", ignoreCase = true)
            val full = when {
                hasRtlWord && upTo -> "تا $num٪ تخفیف"
                hasRtlWord -> "$num٪ تخفیف"
                upTo -> "Up to $num% off"
                hasEngWord -> "$num% off"
                else -> "$num%"
            }
            val compact = when {
                hasRtlWord && upTo -> "تا $num٪"
                hasRtlWord -> "$num٪"
                upTo -> "Up to $num%"
                else -> "$num%"
            }
            percentCandidates.add(
                ScoredDiscount(full, compact, s, e, distanceToCode(s, e, codeOffset), nearCue)
            )
        }

        val bestMoney = moneyCandidates.minWithOrNull(
            compareBy<ScoredDiscount> { !it.hasCue }.thenBy { it.distance }
        )
        val bestPercent = percentCandidates.minWithOrNull(
            compareBy<ScoredDiscount> { !it.hasCue }.thenBy { it.distance }
        )
        val bestCap = currencyCeilingRegex.find(text)?.let { m ->
            val num = m.groupValues[1]
            val unit = if (m.groupValues[2] == "م") "میلیون" else m.groupValues[2]
            "سقف $num $unit تومان" to "سقف ${if (unit == "میلیون") "$num م" else "$num $unit"}"
        }

        // Priority & combo resolution: prefer Toman value over %, or show Toman-first combo when ambiguous!
        if (bestMoney != null && bestPercent != null) {
            return if (codeOffset >= 0 && (bestMoney.distance + 25 < bestPercent.distance || bestPercent.distance > 75)) {
                bestMoney.fullLabel
            } else {
                "${bestMoney.compactLabel} · ${bestPercent.compactLabel}"
            }
        }
        if (bestMoney != null) return bestMoney.fullLabel
        if (bestPercent != null) {
            return if (bestCap != null) {
                "${bestPercent.compactLabel} · ${bestCap.second}"
            } else {
                bestPercent.fullLabel
            }
        }
        if (bestCap != null) return "تا ${bestCap.first}"

        freeShippingRegex.find(text)?.let { m ->
            return if (m.value.contains("free", ignoreCase = true)) "Free shipping" else "ارسال رایگان"
        }

        return null
    }

    private fun hasNegativeDurationContext(text: String, start: Int, end: Int): Boolean {
        val beforeWindow = text.substring(maxOf(0, start - 28), start)
        val lastNeg = nonExpiryBeforeRegex.findAll(beforeWindow).lastOrNull()
        if (lastNeg != null) {
            val tailAfterNeg = beforeWindow.substring(lastNeg.range.last + 1)
            // Only forgive if a strong explicit expiry cue appears AFTER the negative noun ("ارسال رایگان ... اعتبار تا ۵ روز")
            if (!positiveExpiryCueInPrefixRegex.containsMatchIn(tailAfterNeg)) {
                return true
            }
        }
        val afterWindow = text.substring(end, minOf(text.length, end + 20))
        return nonExpiryAfterRegex.containsMatchIn(afterWindow)
    }

    private data class ScoredExpiry(val ts: Long, val label: String, val score: Int)

    fun extractExpiry(
        rawText: String,
        receivedMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<Long, String>? {
        val text = normalizeKeepingCase(rawText)
        val anchor = if (receivedMillis > 0L) receivedMillis else System.currentTimeMillis()
        val (recJy, recJm, _) = JalaliCalendar.jalaliFromMillis(anchor, timeZone)

        // 1. Explicit full & short Jalali dates (score end-dates higher than start-dates in ranges like "از ۵ تا ۱۰ آذر")
        val jalaliCandidates = ArrayList<ScoredExpiry>()
        for (m in explicitJalaliFullDateRegex.findAll(text)) {
            val jy = m.groupValues[1].toIntOrNull()
            val jm = m.groupValues[2].toIntOrNull()
            val jd = m.groupValues[3].toIntOrNull()
            if (jy != null && jm in 1..12 && jd in 1..31) {
                val ts = JalaliCalendar.jalaliEndOfDayMillis(jy, jm!!, jd!!, timeZone)
                val before = text.substring(maxOf(0, m.range.first - 18), m.range.first)
                val score = scoreDatePrefix(before)
                jalaliCandidates.add(ScoredExpiry(ts, "%04d/%02d/%02d".format(jy, jm, jd), score))
            }
        }
        for (m in explicitJalaliShortYearRegex.findAll(text)) {
            val yy = m.groupValues[1].toIntOrNull()
            val jm = m.groupValues[2].toIntOrNull()
            val jd = m.groupValues[3].toIntOrNull()
            if (yy != null && jm in 1..12 && jd in 1..31) {
                val jy = 1400 + yy
                val ts = JalaliCalendar.jalaliEndOfDayMillis(jy, jm!!, jd!!, timeZone)
                jalaliCandidates.add(ScoredExpiry(ts, "%04d/%02d/%02d".format(jy, jm, jd), 20))
            }
        }
        jalaliCandidates.maxWithOrNull(compareBy<ScoredExpiry> { it.score }.thenBy { it.ts })?.let {
            return it.ts to it.label
        }

        // 2. Explicit Persian day + month ("جمعه 6 آذر تا 12 شب", "از ۵ آذر تا ۱۵ آذر")
        val namedJalaliCandidates = ArrayList<ScoredExpiry>()
        for (m in jalaliNamedDayMonthRegex.findAll(text)) {
            val jd = m.groupValues[1].toIntOrNull()
            val jm = jalaliMonthMap[m.groupValues[2]]
            val explicitYear = m.groupValues[3].toIntOrNull()
            val rawHour = (m.groupValues[4].ifEmpty { m.groupValues[6] }).toIntOrNull()
            val amPm = m.groupValues[5].ifEmpty { m.groupValues[7] }
            if (jm != null && jd in 1..31) {
                val jy = explicitYear ?: if (recJm >= 10 && jm <= 3) recJy + 1 else recJy
                val ts = if (rawHour != null && rawHour in 1..24) {
                    val hour24 = when {
                        amPm == "شب" && rawHour == 12 -> 24
                        (amPm == "شب" || amPm == "عصر") && rawHour < 12 -> rawHour + 12
                        else -> rawHour
                    }
                    JalaliCalendar.jalaliAtTimeMillis(jy, jm, jd!!, hour24, 0, timeZone)
                } else {
                    JalaliCalendar.jalaliEndOfDayMillis(jy, jm, jd!!, timeZone)
                }
                val label = "$jd ${m.groupValues[2]}" +
                    if (rawHour != null) " تا $rawHour${if (amPm.isNotEmpty()) " $amPm" else ""}" else ""
                val before = text.substring(maxOf(0, m.range.first - 18), m.range.first)
                namedJalaliCandidates.add(ScoredExpiry(ts, label.trim(), scoreDatePrefix(before)))
            }
        }
        namedJalaliCandidates.maxWithOrNull(compareBy<ScoredExpiry> { it.score }.thenBy { it.ts })?.let {
            return it.ts to it.label
        }

        // 3. End of Persian month ("تا پایان آذر")
        jalaliEndOfMonthRegex.find(text)?.let { m ->
            val jm = jalaliMonthMap[m.groupValues[1]]
            val explicitYear = m.groupValues[2].toIntOrNull()
            if (jm != null) {
                val jy = explicitYear ?: if (recJm >= 10 && jm <= 3) recJy + 1 else recJy
                val lastDay = JalaliCalendar.daysInJalaliMonth(jy, jm)
                val ts = JalaliCalendar.jalaliEndOfDayMillis(jy, jm, lastDay, timeZone)
                return ts to "پایان ${m.groupValues[1]}"
            }
        }

        // 4. Explicit Gregorian dates
        val gregCandidates = ArrayList<ScoredExpiry>()
        for (m in explicitGregFullDateRegex.findAll(text)) {
            val gy = m.groupValues[1].toIntOrNull()
            val gm = m.groupValues[2].toIntOrNull()
            val gd = m.groupValues[3].toIntOrNull()
            if (gy != null && gm in 1..12 && gd in 1..31) {
                val ts = JalaliCalendar.endOfDayMillis(gy, gm!!, gd!!, timeZone)
                val before = text.substring(maxOf(0, m.range.first - 18), m.range.first)
                gregCandidates.add(ScoredExpiry(ts, "%04d-%02d-%02d".format(gy, gm, gd), scoreDatePrefix(before)))
            }
        }
        gregCandidates.maxWithOrNull(compareBy<ScoredExpiry> { it.score }.thenBy { it.ts })?.let {
            return it.ts to it.label
        }

        engDayMonthRegex.findAll(text).lastOrNull()?.let { m ->
            val monthStr = (m.groupValues[1].ifEmpty { m.groupValues[4] }).lowercase()
            val dayStr = m.groupValues[2].ifEmpty { m.groupValues[3] }
            val gm = englishMonthMap[monthStr]
            val gd = dayStr.toIntOrNull()
            val explicitYear = m.groupValues[5].toIntOrNull()
            if (gm != null && gd in 1..31) {
                val cal = Calendar.getInstance(timeZone).apply { timeInMillis = anchor }
                val recGy = cal.get(Calendar.YEAR)
                val recGm = cal.get(Calendar.MONTH) + 1
                val gy = explicitYear ?: if (recGm >= 10 && gm <= 3) recGy + 1 else recGy
                val ts = JalaliCalendar.endOfDayMillis(gy, gm, gd!!, timeZone)
                return ts to m.value.trim()
            }
        }

        // 5. Relative hours (strict cue + negative context guard so "ارسال 3 ساعته" is skipped!)
        val hourMatches = relativeHoursPersianCuedRegex.findAll(text) + relativeHoursPersianSuffixRegex.findAll(text)
        for (m in hourMatches) {
            if (hasNegativeDurationContext(text, m.range.first, m.range.last + 1)) continue
            val hours = parseNumberToken(m.groupValues[1])
            if (hours != null && hours in 1..720) {
                return (anchor + hours * 3_600_000L) to "$hours ساعت"
            }
        }
        for (m in relativeHoursEngRegex.findAll(text)) {
            if (hasNegativeDurationContext(text, m.range.first, m.range.last + 1)) continue
            val hours = m.groupValues[1].toIntOrNull()
            if (hours != null && hours in 1..720) {
                return (anchor + hours * 3_600_000L) to "${hours}h"
            }
        }

        // 6. Relative days (cued or expiry-suffixed, guarded against "بسته 30 روزه" / "ارسال 1 روزه")
        val dayMatches = relativeDaysPersianCuedRegex.findAll(text) + relativeDaysPersianSuffixRegex.findAll(text)
        for (m in dayMatches) {
            if (hasNegativeDurationContext(text, m.range.first, m.range.last + 1)) continue
            val days = parseNumberToken(m.groupValues[1])
            if (days != null && days in 1..365) {
                val ts = JalaliCalendar.endOfOffsetDaysMillis(anchor, days, timeZone)
                return ts to "$days روز"
            }
        }
        for (m in relativeDaysEngRegex.findAll(text)) {
            if (hasNegativeDurationContext(text, m.range.first, m.range.last + 1)) continue
            val days = m.groupValues[1].toIntOrNull()
            if (days != null && days in 1..365) {
                val ts = JalaliCalendar.endOfOffsetDaysMillis(anchor, days, timeZone)
                return ts to "${days}d"
            }
        }

        // 7. Relative weeks & end of week
        for (m in relativeWeeksRegex.findAll(text)) {
            if (hasNegativeDurationContext(text, m.range.first, m.range.last + 1)) continue
            val weeks = parseNumberToken(m.groupValues[1])
            if (weeks != null && weeks in 1..52) {
                val ts = JalaliCalendar.endOfOffsetDaysMillis(anchor, weeks * 7, timeZone)
                return ts to "$weeks هفته"
            }
        }
        if (endOfWeekRegex.containsMatchIn(text)) {
            val cal = Calendar.getInstance(timeZone).apply { timeInMillis = anchor }
            val dow = cal.get(Calendar.DAY_OF_WEEK)
            val daysUntilFriday = ((Calendar.FRIDAY - dow) + 7) % 7
            val ts = JalaliCalendar.endOfOffsetDaysMillis(anchor, daysUntilFriday, timeZone)
            return ts to "پایان هفته"
        }

        // 8. Relative months & end of current Jalali month
        for (m in relativeMonthsRegex.findAll(text)) {
            if (hasNegativeDurationContext(text, m.range.first, m.range.last + 1)) continue
            val months = parseNumberToken(m.groupValues[1])
            if (months != null && months in 1..12) {
                val ts = JalaliCalendar.endOfOffsetDaysMillis(anchor, months * 30, timeZone)
                return ts to "$months ماه"
            }
        }
        if (endOfCurrentMonthRegex.containsMatchIn(text)) {
            val lastDay = JalaliCalendar.daysInJalaliMonth(recJy, recJm)
            val ts = JalaliCalendar.jalaliEndOfDayMillis(recJy, recJm, lastDay, timeZone)
            return ts to "پایان ماه"
        }

        // 9. Relative day words
        if (dayAfterTomorrowRegex.containsMatchIn(text)) {
            return JalaliCalendar.endOfOffsetDaysMillis(anchor, 2, timeZone) to "پس‌فردا"
        }
        if (tomorrowRegex.containsMatchIn(text)) {
            return JalaliCalendar.endOfOffsetDaysMillis(anchor, 1, timeZone) to "تا فردا"
        }
        if (tonightRegex.containsMatchIn(text)) {
            return JalaliCalendar.endOfOffsetDaysMillis(anchor, 0, timeZone) to "امشب"
        }
        if (todayRegex.containsMatchIn(text)) {
            return JalaliCalendar.endOfOffsetDaysMillis(anchor, 0, timeZone) to "امروز"
        }

        // 10. Standalone "تا ساعت 22" (ignore daily time windows like "از ساعت 7 تا ساعت 11")
        for (m in todayHourRegex.findAll(text)) {
            val before = text.substring(maxOf(0, m.range.first - 18), m.range.first)
            if (before.contains("از ساعت") || before.contains("از ")) continue
            val h = m.groupValues[1].toIntOrNull()
            val min = m.groupValues[2].toIntOrNull() ?: 0
            if (h != null && h in 0..24) {
                val (jy, jm, jd) = JalaliCalendar.jalaliFromMillis(anchor, timeZone)
                var ts = JalaliCalendar.jalaliAtTimeMillis(jy, jm, jd, h, min, timeZone)
                if (ts < anchor) {
                    val cal = Calendar.getInstance(timeZone).apply {
                        timeInMillis = anchor
                        add(Calendar.DAY_OF_YEAR, 1)
                    }
                    val (njy, njm, njd) = JalaliCalendar.jalaliFromMillis(cal.timeInMillis, timeZone)
                    ts = JalaliCalendar.jalaliAtTimeMillis(njy, njm, njd, h, min, timeZone)
                }
                return ts to "ساعت $h${if (min > 0) ":%02d".format(min) else ""}"
            }
        }

        return null
    }

    private fun scoreDatePrefix(before: String): Int {
        var score = 0
        if (Regex("(تا|لغایت|مهلت|اعتبار|معتبر|انقضا|until|valid|expires?|exp|to)\\s*$").containsMatchIn(before) ||
            positiveExpiryCueInPrefixRegex.containsMatchIn(before)
        ) {
            score += 20
        }
        if (Regex("(از|مورخ|شروع|from|since)\\s*$").containsMatchIn(before)) {
            score -= 20
        }
        return score
    }

    private fun parseNumberToken(raw: String): Int? {
        val cleaned = raw.replace(Regex("\\s+"), " ").trim()
        cleaned.toIntOrNull()?.let { return it }
        return when (cleaned) {
            "یک" -> 1
            "دو" -> 2
            "سه" -> 3
            "چهار" -> 4
            "پنج" -> 5
            "شش" -> 6
            "هفت" -> 7
            "هشت" -> 8
            "نه" -> 9
            "ده" -> 10
            "یازده" -> 11
            "دوازده" -> 12
            "پانزده" -> 15
            "بیست" -> 20
            "بیست و چهار" -> 24
            "سی" -> 30
            "چهل و هشت" -> 48
            "هفتاد و دو" -> 72
            else -> null
        }
    }

    fun statusOf(validUntilMillis: Long?, nowMillis: Long): VoucherStatus = when {
        validUntilMillis == null -> VoucherStatus.UNKNOWN
        validUntilMillis >= nowMillis -> VoucherStatus.VALID
        else -> VoucherStatus.EXPIRED
    }

    fun formatExpiryBadge(
        validUntilMillis: Long?,
        expiryText: String?,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        if (validUntilMillis == null) return "No expiry date"
        val diff = validUntilMillis - nowMillis
        if (diff >= 0L) {
            val hours = diff / 3_600_000L
            val days = diff / 86_400_000L
            return when {
                expiryText == "امشب" && hours < 24L -> "Valid · Tonight"
                hours < 1L -> {
                    val mins = (diff / 60_000L).coerceAtLeast(1L)
                    "Valid · ${mins}m left"
                }
                hours < 24L -> "Valid · ${hours}h left"
                days <= 14L -> "Valid · ${days}d left"
                else -> "Valid · Until ${JalaliCalendar.formatJalaliDate(validUntilMillis, timeZone)}"
            }
        } else {
            val elapsed = abs(diff)
            val hours = elapsed / 3_600_000L
            val days = elapsed / 86_400_000L
            return when {
                hours < 24L -> if (hours < 1L) "Expired · Just now" else "Expired · ${hours}h ago"
                days <= 14L -> "Expired · ${days}d ago"
                else -> "Expired · ${JalaliCalendar.formatJalaliDate(validUntilMillis, timeZone)}"
            }
        }
    }

    fun sortForDisplay(
        items: List<VoucherMatch>,
        receivedDates: List<Long>,
        nowMillis: Long
    ): List<Int> {
        return items.indices.sortedWith { a, b ->
            val va = items[a].validUntilMillis
            val vb = items[b].validUntilMillis
            val sa = statusOf(va, nowMillis)
            val sb = statusOf(vb, nowMillis)
            val ra = statusRank(sa)
            val rb = statusRank(sb)
            if (ra != rb) return@sortedWith ra.compareTo(rb)
            when (sa) {
                VoucherStatus.VALID -> (va ?: Long.MAX_VALUE).compareTo(vb ?: Long.MAX_VALUE)
                VoucherStatus.UNKNOWN -> receivedDates[b].compareTo(receivedDates[a])
                VoucherStatus.EXPIRED -> (vb ?: 0L).compareTo(va ?: 0L)
            }
        }
    }

    fun statusRank(status: VoucherStatus): Int = when (status) {
        VoucherStatus.VALID -> 0
        VoucherStatus.UNKNOWN -> 1
        VoucherStatus.EXPIRED -> 2
    }

    private val offerMillionRegex = Regex("(\\d[\\d,\\.]*)\\s*(?:میلیون|م)(?:\\s|$|ت|·)")
    private val offerThousandRegex = Regex("(\\d[\\d,\\.]*)\\s*هزار")
    private val offerTomanRegex = Regex("(\\d[\\d,]*)\\s*(?:تومان(?:ی)?|تومن(?:ی)?)")
    private val offerRialRegex = Regex("(\\d[\\d,]*)\\s*ریال")
    private val offerUsdPrefixRegex = Regex("([\\$€£₽])\\s*(\\d[\\d,\\.]*)")
    private val offerCurrencySuffixRegex = Regex(
        "(\\d[\\d,\\.]*)\\s*(USD|EUR|GBP|TL|TRY|SAR|AED|RUB|руб|ر\\.س|د\\.إ|₺|€|£|₽|\\$)",
        RegexOption.IGNORE_CASE
    )
    private val offerPercentRegex = Regex("(?:(\\d{1,3})\\s*[%٪]|[%٪]\\s*(\\d{1,3}))")

    private fun parseOfferNumber(raw: String): Double =
        raw.replace(",", "").toDoubleOrNull() ?: 0.0

    /**
     * Converts a formatted discount summary into a comparable numeric score (Toman-equivalent scale)
     * for "Biggest offer" sorting.
     */
    fun offerSortKey(discountSummary: String?): Double {
        if (discountSummary.isNullOrBlank()) return 0.0
        val text = normalizeKeepingCase(discountSummary)

        var moneyScore = 0.0
        val mil = offerMillionRegex.find(text)
        val thou = if (mil == null) offerThousandRegex.find(text) else null
        when {
            mil != null -> moneyScore = parseOfferNumber(mil.groupValues[1]) * 1_000_000.0
            thou != null -> moneyScore = parseOfferNumber(thou.groupValues[1]) * 1_000.0
            else -> {
                val tom = offerTomanRegex.find(text)
                if (tom != null) {
                    val v = parseOfferNumber(tom.groupValues[1])
                    moneyScore = if (v in 5.0..999.0) v * 1_000.0 else v
                }
            }
        }
        if (moneyScore == 0.0) {
            offerRialRegex.find(text)?.let {
                moneyScore = parseOfferNumber(it.groupValues[1]) / 10.0
            }
        }
        if (moneyScore == 0.0) {
            val pre = offerUsdPrefixRegex.find(text)
            if (pre != null) {
                val v = parseOfferNumber(pre.groupValues[2])
                moneyScore = v * if (pre.groupValues[1] == "₽") 700.0 else 65_000.0
            } else {
                offerCurrencySuffixRegex.find(text)?.let { suf ->
                    val v = parseOfferNumber(suf.groupValues[1])
                    val unit = suf.groupValues[2].lowercase()
                    val mult = when (unit) {
                        "usd", "eur", "gbp", "$", "€", "£" -> 65_000.0
                        "sar", "aed", "ر.س", "د.إ" -> 17_000.0
                        "tl", "try", "₺" -> 2_000.0
                        "rub", "руб", "₽" -> 700.0
                        else -> 1_000.0
                    }
                    moneyScore = v * mult
                }
            }
        }

        val pctMatch = offerPercentRegex.find(text)
        val pct = pctMatch?.let { m ->
            val raw = m.groupValues[1].ifEmpty { m.groupValues[2] }
            raw.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
        } ?: 0.0

        return when {
            moneyScore > 0.0 -> moneyScore + pct
            pct > 0.0 -> pct * 8_000.0
            freeShippingRegex.containsMatchIn(text) -> 15_000.0
            else -> 0.0
        }
    }

    fun extractAll(
        rawText: String,
        sender: String = "",
        receivedMillis: Long = 0L,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<VoucherMatch> {
        if (rawText.isBlank()) return emptyList()
        val text = normalizeKeepingCase(rawText)
        val hasExplicitVoucherCue = explicitVoucherCueRegex.containsMatchIn(text)
        if (otpGuardRegex.containsMatchIn(text) && !hasExplicitVoucherCue) {
            return emptyList()
        }

        // Mask URLs so URL path segments (e.g. l.tpshp.co/SokxGz) are never mistaken for voucher codes.
        val masked = urlExtractRegex.replace(text) { " ".repeat(it.value.length) }
        val seenCodes = LinkedHashSet<String>()
        val hits = ArrayList<Pair<String, Int>>()

        for (m in voucherCaptureRegex.findAll(masked)) {
            val candidate = m.groupValues[1].trim('-', '_', '.', ',', ':', ';')
            val after = masked.substring(m.range.last + 1).trimStart()
            if (isValidVoucherCandidate(candidate, allowPureDigits = true, trailingText = after)) {
                if (seenCodes.add(candidate.lowercase())) {
                    hits.add(candidate to m.groups[1]!!.range.first)
                    if (hits.size >= 3) break
                }
            }
        }

        if (hits.isEmpty() && promoContextRegex.containsMatchIn(masked)) {
            for (m in alphaNumVoucherRegex.findAll(masked)) {
                val candidate = m.value.trim('-', '_')
                val after = masked.substring(m.range.last + 1).trimStart()
                if (isValidVoucherCandidate(candidate, allowPureDigits = false, trailingText = after)) {
                    if (seenCodes.add(candidate.lowercase())) {
                        hits.add(candidate to m.range.first)
                        break
                    }
                }
            }
        }

        if (hits.isEmpty()) return emptyList()
        val brand = extractBrand(sender, rawText)
        val expiry = extractExpiry(rawText, receivedMillis, timeZone)

        return hits.map { (code, offset) ->
            VoucherMatch(
                code = code,
                discountSummary = extractDiscountSummary(rawText, codeOffset = offset),
                brandName = brand,
                validUntilMillis = expiry?.first,
                expiryText = expiry?.second
            )
        }
    }

    fun extract(
        rawText: String,
        sender: String = "",
        receivedMillis: Long = 0L,
        timeZone: TimeZone = TimeZone.getDefault()
    ): VoucherMatch? = extractAll(rawText, sender, receivedMillis, timeZone).firstOrNull()

    private fun isValidVoucherCandidate(
        candidate: String,
        allowPureDigits: Boolean,
        trailingText: String
    ): Boolean {
        if (candidate.length < 3 || candidate.length > 20) return false
        val lower = candidate.lowercase()
        if (stopTokens.contains(lower)) return false
        if (phoneLikeRegex.matches(candidate)) return false
        if (unitOrSizeTokenRegex.matches(candidate)) return false
        if (pureDigitsRegex.matches(candidate)) {
            if (!allowPureDigits || candidate.length < 4) return false
            if (trailingText.startsWith("%") ||
                trailingText.startsWith("٪") ||
                trailingText.startsWith("درصد") ||
                trailingText.startsWith("تومان") ||
                trailingText.startsWith("تومن") ||
                trailingText.startsWith("ریال") ||
                trailingText.startsWith("هزار") ||
                trailingText.startsWith("میلیون")
            ) {
                return false
            }
        }
        return true
    }
}
