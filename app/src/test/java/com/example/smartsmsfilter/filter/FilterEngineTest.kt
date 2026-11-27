package com.example.smartsmsfilter.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterEngineTest {

    private val engine = FilterEngine()

    @Test
    fun protectedPersianOtpIsAllowed() {
        val decision = engine.classify("Bank", "کد تایید شما: ۴۸۲۹۱۲")
        assertEquals("PROTECTED", decision.category)
        assertFalse(decision.suppress)
    }

    @Test
    fun protectedPersianOtpWithTatweelAndHamzaIsAllowed() {
        val decision = engine.classify("Service", "کــد تَأیِيد ورود شما به حساب")
        assertEquals("PROTECTED", decision.category)
        assertFalse(decision.suppress)
    }

    @Test
    fun protectedBankingTransactionIsAllowed() {
        val decision = engine.classify("BankMelli", "برداشت مبلغ ۵۰۰۰۰۰ ریال مانده حساب ۱۲۰۰۰۰۰ ریال")
        assertEquals("PROTECTED", decision.category)
        assertFalse(decision.suppress)
    }

    @Test
    fun protectedDeliveryMessageIsAllowed() {
        val decision = engine.classify("Post", "مرسوله شما ارسال شد")
        assertEquals("PROTECTED", decision.category)
        assertFalse(decision.suppress)
    }

    @Test
    fun protectedTermOverridesPromoAndOptOut() {
        val decision = engine.classify("Shop", "تراکنش موفق با تخفیف ۵۰ درصد لغو11")
        assertEquals("PROTECTED", decision.category)
        assertFalse(decision.suppress)
    }

    @Test
    fun englishWordBoundariesAvoidFalsePositives() {
        val ideal = engine.classify("Alex", "That sounds ideal for our meeting")
        assertEquals("NORMAL", ideal.category)
        assertFalse(ideal.suppress)

        val wholesale = engine.classify("Ops", "Wholesale inventory check at 5pm")
        assertEquals("NORMAL", wholesale.category)
        assertFalse(wholesale.suppress)
    }

    @Test
    fun singlePromoSignalIsAllowedSafely() {
        val decision = engine.classify("Friend", "کد تخفیف داری؟")
        assertEquals("SUSPICIOUS", decision.category)
        assertFalse(decision.suppress)
    }

    @Test
    fun promoWithCtaAndUrlIsSuppressed() {
        val decision = engine.classify("Store", "تخفیف بهاره همین حالا خرید کنید https://shop.ir")
        assertEquals("PROMOTIONAL", decision.category)
        assertTrue(decision.suppress)
    }

    @Test
    fun iranianBulkPromoWithOptOutAndPercentIsSuppressed() {
        val decision = engine.classify("983000", "تخفیف ۵۰٪ پوشاک بهاره فقط برای شما لغو11")
        assertEquals("PROMOTIONAL", decision.category)
        assertTrue(decision.suppress)
    }

    @Test
    fun twoPromoTermsWithShortUrlIsSuppressed() {
        val decision = engine.classify("982000", "فروش ویژه و ارسال رایگان bit.ly/abc")
        assertEquals("PROMOTIONAL", decision.category)
        assertTrue(decision.suppress)
    }

    @Test
    fun threePromoTermsAreSuppressed() {
        val decision = engine.classify("981000", "جشنواره فروش ویژه با حراج بزرگ و ارسال رایگان")
        assertEquals("PROMOTIONAL", decision.category)
        assertTrue(decision.suppress)
    }

    @Test
    fun optOutWithoutPromoSignalsIsNotSuppressed() {
        val decision = engine.classify("Utility", "اطلاعیه قطع برق منطقه ۳ لغو11")
        assertEquals("SUSPICIOUS", decision.category)
        assertFalse(decision.suppress)
    }

    @Test
    fun overlappingPromoPhraseDoesNotDoubleCount() {
        // "کد تخفیف" should not also count "تخفیف" as a second hit
        val decision = engine.classify("Brand", "کد تخفیف هدیه به شما")
        assertEquals("SUSPICIOUS", decision.category)
        assertFalse(decision.suppress)
    }

    @Test
    fun persianSuffixWordsDoNotTriggerShortProtectedTerms() {
        // "استثنایی" contains "ثنا" and "پایان" contains "پایا"; promo must still be suppressed
        val decision = engine.classify("Brand", "تخفیف استثنایی تا پایان هفته همین حالا خرید کنید https://shop.ir")
        assertEquals("PROMOTIONAL", decision.category)
        assertTrue(decision.suppress)
    }

    @Test
    fun multilingualPromoDetectionWorksAcrossArabicTurkishAndEuLanguages() {
        // Arabic promo + CTA + URL
        val ar = engine.classify("Noon", "خصم خاص 50% تسوق الان https://shop.sa")
        assertTrue(ar.suppress)
        assertEquals("PROMOTIONAL", ar.category)

        // Turkish promo + %50 + BTK opt-out B002
        val tr = engine.classify("Trendyol", "Büyük İndirim! Seçili ürünlerde %50 indirim fırsatı hemen al B002")
        assertTrue(tr.suppress)
        assertEquals("PROMOTIONAL", tr.category)

        // Spanish, French, German, Russian promos
        assertTrue(engine.classify("Tienda", "Descuento 40% oferta especial compra ahora https://tienda.es").suppress)
        assertTrue(engine.classify("Boutique", "Réduction 30% livraison gratuite cliquez ici https://shop.fr").suppress)
        assertTrue(engine.classify("Markt", "Sonderangebot 25% Rabatt kostenloser Versand jetzt kaufen https://shop.de").suppress)
        assertTrue(engine.classify("ShopRU", "Скидка 50% распродажа бесплатная доставка подробнее https://shop.ru").suppress)
    }

    @Test
    fun multilingualOtpAndBankingAreProtectedAndOtpExtracted() {
        val arOtp = engine.classify("BankAR", "رمز التحقق الخاص بك هو 482910")
        assertEquals("PROTECTED", arOtp.category)
        assertFalse(arOtp.suppress)
        assertEquals("482910", engine.extractOtpCode("رمز التحقق الخاص بك هو 482910"))

        val trOtp = engine.classify("BankTR", "Doğrulama kodunuz: 739152. Kargonuz yolda.")
        assertEquals("PROTECTED", trOtp.category)
        assertFalse(trOtp.suppress)
        assertEquals("739152", engine.extractOtpCode("Doğrulama kodunuz: 739152"))

        val ruOtp = engine.classify("BankRU", "Код подтверждения: 618294. Никому не сообщайте.")
        assertEquals("PROTECTED", ruOtp.category)
        assertFalse(ruOtp.suppress)
        assertEquals("618294", engine.extractOtpCode("Код подтверждения: 618294"))

        assertEquals("PROTECTED", engine.classify("BankDE", "Ihr Bestätigungscode lautet 591024").category)
        assertEquals("PROTECTED", engine.classify("BankFR", "Votre code de vérification est 810492").category)
        assertEquals("PROTECTED", engine.classify("BankES", "Tu código de verificación es 339104").category)
    }

    @Test
    fun `shared FilterEngine classifies and extracts OTP without per-instance compilation`() {
        val t0 = System.nanoTime()
        repeat(500) { i ->
            val otp = FilterEngine.shared.extractOtpCode("کد ورود شما: ${10000 + i}")
            assertEquals("${10000 + i}", otp)
        }
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        assertTrue("Expected shared FilterEngine OTP extraction to be fast, took ${elapsedMs}ms", elapsedMs < 2000L)
    }
}
