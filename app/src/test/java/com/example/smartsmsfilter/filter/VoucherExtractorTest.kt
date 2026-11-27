package com.example.smartsmsfilter.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class VoucherExtractorTest {

    private val tehranTz: TimeZone = TimeZone.getTimeZone("Asia/Tehran")

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int = 10, min: Int = 0): Long {
        return Calendar.getInstance(tehranTz).apply {
            set(year, month - 1, day, hour, min, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun jalaliCalendarConvertsCurrentAndLeapDatesAccurately() {
        // 2026-11-27 == 1405/09/06
        assertEquals(Triple(1405, 9, 6), JalaliCalendar.gregorianToJalali(2026, 11, 27))
        assertEquals(Triple(2026, 11, 27), JalaliCalendar.jalaliToGregorian(1405, 9, 6))

        // Leap year 1403 has 30 Esfand (2025-03-20), 1404 has 29 Esfand (2026-03-20)
        assertTrue(JalaliCalendar.isJalaliLeap(1403))
        assertFalse(JalaliCalendar.isJalaliLeap(1404))
        assertEquals(30, JalaliCalendar.daysInJalaliMonth(1403, 12))
        assertEquals(29, JalaliCalendar.daysInJalaliMonth(1404, 12))
        assertEquals(Triple(2025, 3, 20), JalaliCalendar.jalaliToGregorian(1403, 12, 30))
        assertEquals(Triple(2026, 3, 20), JalaliCalendar.jalaliToGregorian(1404, 12, 29))
    }

    @Test
    fun extractsPersianAlphaNumericVoucherAndDiscount() {
        val match = VoucherExtractor.extract("با کد تخفیف DIGI50 از ۵۰٪ تخفیف در دیجی‌کالا بهره‌مند شوید")
        assertNotNull(match)
        assertEquals("DIGI50", match?.code)
        assertEquals("دیجی‌کالا", match?.brandName)
        assertTrue(match?.discountSummary?.contains("50") == true)
    }

    @Test
    fun extractsPersianGiftVoucherWithHyphenAndColonAndTodayExpiry() {
        val sentAt = utcMillis(2026, 11, 27, 11, 0)
        val match = VoucherExtractor.extract(
            rawText = "کد هدیه: SNAPP-40 ارسال رایگان فقط امروز در اسنپ",
            sender = "+9850003612",
            receivedMillis = sentAt,
            timeZone = tehranTz
        )
        assertNotNull(match)
        assertEquals("SNAPP-40", match?.code)
        assertEquals("اسنپ", match?.brandName)
        assertNotNull(match?.discountSummary)
        assertNotNull(match?.validUntilMillis)
        assertEquals(VoucherStatus.VALID, VoucherExtractor.statusOf(match?.validUntilMillis, sentAt + 3_600_000L))
        assertEquals(VoucherStatus.EXPIRED, VoucherExtractor.statusOf(match?.validUntilMillis, sentAt + 24 * 3_600_000L))
    }

    @Test
    fun extractsRealIranianGatewayVouchersObservedOnDevice() {
        val sentAt = utcMillis(2026, 11, 27, 10, 0)

        // Bazaar + 40%
        val bazaar = VoucherExtractor.extract(
            "مشتري گرامي بازار، بلک فرايدي شروع شد! تا ۴۰٪ تخفیف کد تخفیف شما: bf40k",
            "+985000340885523",
            sentAt,
            tehranTz
        )
        assertNotNull(bazaar)
        assertEquals("bf40k", bazaar?.code)
        assertEquals("بازار", bazaar?.brandName)
        assertTrue(bazaar?.discountSummary?.contains("40") == true)

        // SnappPay + ۸۰۰ هزار تومن تخفیف
        val snappPay = VoucherExtractor.extract(
            "۸۰۰ هزار تومن تخفیف در اسنپ‌پی با کد: PAYCQVQ8",
            "+9850003612",
            sentAt,
            tehranTz
        )
        assertNotNull(snappPay)
        assertEquals("PAYCQVQ8", snappPay?.code)
        assertEquals("اسنپ‌پی", snappPay?.brandName)
        assertTrue(snappPay?.discountSummary?.contains("800 هزار") == true)

        // LimooHost + جمعه 6 آذر تا 12 شب
        val limoo = VoucherExtractor.extract(
            "لیموهاست | بلک فرایدی شروع شد. کد تخفیف BLACK25 جمعه 6 آذر تا 12 شب (یکسره)",
            "+9890000431",
            sentAt,
            tehranTz
        )
        assertNotNull(limoo)
        assertEquals("BLACK25", limoo?.code)
        assertEquals("لیموهاست", limoo?.brandName)
        assertEquals(
            JalaliCalendar.jalaliEndOfDayMillis(1405, 9, 6, tehranTz),
            limoo?.validUntilMillis
        )

        // Spotify + تا 48 ساعت آینده
        val spotify = VoucherExtractor.extract(
            "75% تخفیف اسپاتیفای پرمیوم تا 48 ساعت آینده کد: BLACK75",
            "+9850003401402417",
            sentAt,
            tehranTz
        )
        assertNotNull(spotify)
        assertEquals("BLACK75", spotify?.code)
        assertEquals("Spotify", spotify?.brandName)
        assertTrue(spotify?.discountSummary?.contains("75") == true)
        assertEquals(sentAt + 48 * 3_600_000L, spotify?.validUntilMillis)

        // TapsiFood + کد۴۰٪: NWKr4zBG تا۵۰٪ تخفیف
        val tapsiFood = VoucherExtractor.extract(
            "تپسی فود | کد۴۰٪: NWKr4zBG تا۵۰٪ تخفیف برای سفارش اول",
            "+981000404405",
            sentAt,
            tehranTz
        )
        assertNotNull(tapsiFood)
        assertEquals("NWKr4zBG", tapsiFood?.code)
        assertEquals("تپسی فود", tapsiFood?.brandName)
        assertTrue(
            "Expected 40% or 50%, got: ${tapsiFood?.discountSummary}",
            tapsiFood?.discountSummary?.contains("40") == true || tapsiFood?.discountSummary?.contains("50") == true
        )

        // DigiPay & Digikala
        val digipay = VoucherExtractor.extract("دیجی‌پی | کد تخفیف: DBM9 مهلت تا ۱۵ آذر", "+985000310403", sentAt, tehranTz)
        assertEquals("دیجی‌پی", digipay?.brandName)
        assertEquals("DBM9", digipay?.code)
        assertEquals(JalaliCalendar.jalaliEndOfDayMillis(1405, 9, 15, tehranTz), digipay?.validUntilMillis)
    }

    @Test
    fun extractsRelativeAndExplicitExpiriesAndSortsCorrectly() {
        val sentAt = utcMillis(2026, 11, 27, 9, 0) // 1405/09/06
        val now = utcMillis(2026, 11, 27, 15, 0)

        val tonight = VoucherExtractor.extract("کد تخفیف: NIGHT1 تا امشب ۳۰٪ تخفیف", "ShopA", sentAt, tehranTz)!!
        val tomorrow = VoucherExtractor.extract("کد تخفیف: TOM1 تا فردا ۲۰٪ تخفیف", "ShopB", sentAt, tehranTz)!!
        val fiveDays = VoucherExtractor.extract("کد تخفیف: FIVE5 اعتبار ۵ روز ۱۰٪ تخفیف", "ShopC", sentAt, tehranTz)!!
        val expiredOld = VoucherExtractor.extract(
            "کد تخفیف: OLD1 تا ۵ روز ۵۰٪ تخفیف",
            "ShopD",
            utcMillis(2026, 11, 10, 12, 0),
            tehranTz
        )!!
        val noExpiry = VoucherExtractor.extract("کد تخفیف: OPEN1 ۲۰٪ تخفیف ویژه", "ShopE", sentAt, tehranTz)!!
        val explicitJalali = VoucherExtractor.extract("کد تخفیف: JAL20 مهلت تا 1405/09/20", "ShopF", sentAt, tehranTz)!!
        val engFuture = VoucherExtractor.extract("Use promo code ENG3 for 25% off valid for 3 days", "BrandX", sentAt, tehranTz)!!

        assertEquals(VoucherStatus.VALID, VoucherExtractor.statusOf(tonight.validUntilMillis, now))
        assertEquals(VoucherStatus.VALID, VoucherExtractor.statusOf(tomorrow.validUntilMillis, now))
        assertEquals(VoucherStatus.VALID, VoucherExtractor.statusOf(fiveDays.validUntilMillis, now))
        assertEquals(VoucherStatus.VALID, VoucherExtractor.statusOf(explicitJalali.validUntilMillis, now))
        assertEquals(VoucherStatus.VALID, VoucherExtractor.statusOf(engFuture.validUntilMillis, now))
        assertEquals(VoucherStatus.EXPIRED, VoucherExtractor.statusOf(expiredOld.validUntilMillis, now))
        assertEquals(VoucherStatus.UNKNOWN, VoucherExtractor.statusOf(noExpiry.validUntilMillis, now))

        val list = listOf(expiredOld, noExpiry, fiveDays, tonight)
        val dates = listOf(utcMillis(2026, 11, 10), sentAt, sentAt, sentAt)
        val order = VoucherExtractor.sortForDisplay(list, dates, now)
        assertEquals(listOf(tonight.code, fiveDays.code, noExpiry.code, expiredOld.code), order.map { list[it].code })
    }

    @Test
    fun extractsNumericVoucherAfterExplicitDiscountCodeCue() {
        val match = VoucherExtractor.extract("کد تخفیف شما: 45892 تا ۳۰٪ تخفیف")
        assertNotNull(match)
        assertEquals("45892", match?.code)
    }

    @Test
    fun extractsEnglishPromoCodeAndMonthDate() {
        val sentAt = utcMillis(2026, 11, 27, 12, 0)
        val match = VoucherExtractor.extract(
            "Use promo code SAVE25 for 25% off! Expires Dec 10",
            sender = "MyBrand",
            receivedMillis = sentAt,
            timeZone = tehranTz
        )
        assertNotNull(match)
        assertEquals("SAVE25", match?.code)
        assertEquals("MyBrand", match?.brandName)
        assertTrue(match?.discountSummary?.contains("25%") == true)
        assertEquals(JalaliCalendar.endOfDayMillis(2026, 12, 10, tehranTz), match?.validUntilMillis)
    }

    @Test
    fun ignoresOtpAndVerificationCodes() {
        assertNull(VoucherExtractor.extract("کد تایید شما: 482912"))
        assertNull(VoucherExtractor.extract("Your verification code is 739104"))
        assertNull(VoucherExtractor.extract("Code: 169388"))
    }

    @Test
    fun extractsShortAndFullUrlsAndDoesNotConfusePathWithVoucher() {
        val sms = "تخفیف‌های بلک‌فرایدی l.tpshp.co/SokxGz و https://digikala.com/test."
        val urls = VoucherExtractor.extractUrls(sms)
        assertEquals(2, urls.size)
        assertEquals("https://l.tpshp.co/SokxGz", urls[0])
        assertEquals("https://digikala.com/test", urls[1])
        assertNull(VoucherExtractor.extract(sms))
    }

    @Test
    fun ignoresDeliveryAndSupportDurationsAndRejectsSizeTokens() {
        val sentAt = utcMillis(2026, 11, 27, 10, 0)

        // Delivery duration "با ارسال 3 ساعته" must NOT be flagged as voucher expiry!
        val delivery = VoucherExtractor.extract(
            "خرید از سوپرمارکت با ارسال 3 ساعته! کد تخفیف: FAST10 ۲۰٪ تخفیف",
            sender = "+981000404405",
            receivedMillis = sentAt,
            timeZone = tehranTz
        )
        assertNotNull(delivery)
        assertEquals("FAST10", delivery?.code)
        assertNull(delivery?.validUntilMillis)

        // Delivery duration + real 5-day expiry in the same message -> skips 3h, picks 5 days!
        val mixed = VoucherExtractor.extract(
            "با ارسال 3 ساعته و پشتیبانی 24 ساعته! کد تخفیف FAST20 اعتبار تا 5 روز آینده",
            receivedMillis = sentAt,
            timeZone = tehranTz
        )
        assertNotNull(mixed)
        assertEquals("FAST20", mixed?.code)
        assertEquals(JalaliCalendar.endOfOffsetDaysMillis(sentAt, 5, tehranTz), mixed?.validUntilMillis)

        // Data/time tokens must not be caught as voucher codes
        assertNull(VoucherExtractor.extract("بسته 30GB اینترنت 500MB تا 12PM تخفیف ویژه"))
    }

    @Test
    fun prefersTomanAndHandlesComboAndTypoDiscounts() {
        val sentAt = utcMillis(2026, 11, 27, 10, 0)

        // Combo text with typo "خفیف": Toman shown first + % kept when ambiguous
        val combo = VoucherExtractor.extract(
            "تا 90% خفیف 200 تومن کد: SAVE200",
            receivedMillis = sentAt,
            timeZone = tehranTz
        )
        assertNotNull(combo)
        assertEquals("SAVE200", combo?.code)
        assertTrue("Expected Toman-first discount, got: ${combo?.discountSummary}", combo?.discountSummary?.startsWith("200 تومان") == true)
        assertTrue("Expected combo to include 90%, got: ${combo?.discountSummary}", combo?.discountSummary?.contains("90") == true)

        // TapsiFood with minimum basket "سبد: ۴م ت" -> must NOT pick ۴م ت as discount; shows 500 هزار ت!
        val tapsiCombo = VoucherExtractor.extract(
            "تا۳۵٪ تخفیف سرماه تپسی فود · میوه، گوشت و ۵۰۰ هزار ت تخفیف بیشتر با کد: cNHXrSt8 · سبد: ۴م ت · تا ۷ روز",
            sender = "+981000404405",
            receivedMillis = sentAt,
            timeZone = tehranTz
        )
        assertNotNull(tapsiCombo)
        assertEquals("cNHXrSt8", tapsiCombo?.code)
        assertFalse(tapsiCombo?.discountSummary?.contains("4 م") == true)
        assertTrue(tapsiCombo?.discountSummary?.contains("500 هزار") == true)
        assertEquals(JalaliCalendar.endOfOffsetDaysMillis(sentAt, 7, tehranTz), tapsiCombo?.validUntilMillis)

        // Snapp breakfast: picks 100 هزار تومان closest to code + ignores "از ساعت 7 تا 11 صبح"
        val snapp = VoucherExtractor.extract(
            "۳۰۰ هزار تومن تخفیف سفارش صبحانه با اسنپ! کد تخفیف ۱۰۰ هزارتومنی (۳بار مصرف): GOODMORNING40J تا ۹ آذر از ساعت ۷ تا ۱۱ صبح",
            sender = "Snapp",
            receivedMillis = sentAt,
            timeZone = tehranTz
        )
        assertNotNull(snapp)
        assertEquals("GOODMORNING40J", snapp?.code)
        assertEquals("اسنپ", snapp?.brandName)
        assertTrue(snapp?.discountSummary?.contains("100 هزار") == true)
        assertEquals(JalaliCalendar.jalaliEndOfDayMillis(1405, 9, 9, tehranTz), snapp?.validUntilMillis)
    }

    @Test
    fun picksEndDateInRangeExtractsMultiCodesAndResolvesCinemaTicket() {
        val sentAt = utcMillis(2026, 11, 27, 10, 0)

        // Date range "از ۵ آذر تا ۱۰ آذر" -> picks 10 Azar
        val ranged = VoucherExtractor.extract(
            "جشنواره پاییزی از ۵ آذر تا ۱۰ آذر با کد RANGE10 و ۳۰٪ تخفیف",
            receivedMillis = sentAt,
            timeZone = tehranTz
        )
        assertEquals(JalaliCalendar.jalaliEndOfDayMillis(1405, 9, 10, tehranTz), ranged?.validUntilMillis)

        // Multi-code SMS + CinemaTicket brand
        val multi = VoucherExtractor.extractAll(
            "پردیس سینمایی معین‌مال! کد تخفیف اول: MOVA20 تا ۵۰٪ تخفیف · کد هدیه دوم: MOVB30 مبلغ ۱۵۰ هزار تومان ctkt.ir/1db7e9",
            sender = "+982170007539",
            receivedMillis = sentAt,
            timeZone = tehranTz
        )
        assertEquals(2, multi.size)
        assertEquals("MOVA20", multi[0].code)
        assertEquals("MOVB30", multi[1].code)
        assertEquals("سینماتیکت", multi[0].brandName)
        assertTrue(multi[1].discountSummary?.contains("150 هزار") == true)
    }

    @Test
    fun extractsArabicTurkishRussianEuropeanVouchersAndGuardsDelivery() {
        val sentAt = utcMillis(2026, 11, 27, 10, 0)

        // Turkish %50 + TL + kargo guard ("Hızlı kargo 2 saat" must NOT be voucher expiry!)
        val tr = VoucherExtractor.extract(
            "Hepsiburada | Hızlı kargo 2 saat! Kupon kodu: SEPET250 ile 250 TL indirim (%50'ye varan)",
            sender = "Hepsiburada",
            receivedMillis = sentAt,
            timeZone = tehranTz
        )
        assertNotNull(tr)
        assertEquals("SEPET250", tr?.code)
        assertTrue(tr?.discountSummary?.contains("250 TL") == true)
        assertNull(tr?.validUntilMillis)

        // Arabic coupon with 50 SAR + valid for 3 days
        val ar = VoucherExtractor.extract(
            "كود خصم: SAVE50 خصم 50 SAR خلال 3 أيام",
            sender = "StoreAR",
            receivedMillis = sentAt,
            timeZone = tehranTz
        )
        assertNotNull(ar)
        assertEquals("SAVE50", ar?.code)
        assertTrue(ar?.discountSummary?.contains("50 SAR") == true)
        assertEquals(JalaliCalendar.endOfOffsetDaysMillis(sentAt, 3, tehranTz), ar?.validUntilMillis)

        // Russian promo code
        val ru = VoucherExtractor.extract("Промокод: ZIMA20 скидка 20% сегодня вечером", sender = "Ozon", receivedMillis = sentAt, timeZone = tehranTz)
        assertNotNull(ru)
        assertEquals("ZIMA20", ru?.code)
        assertNotNull(ru?.validUntilMillis)

        // French / German / Spanish
        assertEquals("PROMO15", VoucherExtractor.extract("Code promo: PROMO15 livraison gratuite")?.code)
        assertEquals("SPAR20", VoucherExtractor.extract("Gutscheincode: SPAR20 mit 20 EUR Rabatt")?.code)
        assertEquals("AHORRA10", VoucherExtractor.extract("Código promocional: AHORRA10 envío gratis")?.code)

        // Arabic / Turkish / Russian OTPs must stay rejected
        assertNull(VoucherExtractor.extract("رمز التحقق: 482910"))
        assertNull(VoucherExtractor.extract("Doğrulama kodunuz: 739152"))
        assertNull(VoucherExtractor.extract("Код подтверждения: 618294"))
    }

    @Test
    fun offerSortKeyOrdersMonetaryPercentageRialAndShipping() {
        val ordered = listOf(
            "2 میلیون تومان",
            "90%",
            "500 هزار تومان",
            "50%",
            "200 هزار ت · تا 90٪",
            "200 هزار تومان",
            "10%",
            "ارسال رایگان",
            null
        )
        val keys = ordered.map { VoucherExtractor.offerSortKey(it) }
        for (i in 0 until keys.lastIndex) {
            assertTrue(
                "Expected '${ordered[i]}' (${keys[i]}) > '${ordered[i + 1]}' (${keys[i + 1]})",
                keys[i] > keys[i + 1]
            )
        }
        assertTrue(VoucherExtractor.offerSortKey("\$25") > VoucherExtractor.offerSortKey("500 هزار تومان"))
        assertTrue(VoucherExtractor.offerSortKey("250 TL") == VoucherExtractor.offerSortKey("500 هزار تومان"))
        assertTrue(VoucherExtractor.offerSortKey("500,000 ریال") > VoucherExtractor.offerSortKey("ارسال رایگان"))
        assertTrue(VoucherExtractor.offerSortKey("500,000 ریال") < VoucherExtractor.offerSortKey("200 هزار تومان"))
        assertEquals(VoucherExtractor.offerSortKey("200 تومن"), VoucherExtractor.offerSortKey("200 هزار تومان"), 0.01)
    }
}
