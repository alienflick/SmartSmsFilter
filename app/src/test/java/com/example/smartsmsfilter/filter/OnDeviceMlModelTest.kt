package com.example.smartsmsfilter.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnDeviceMlModelTest {

    @Test
    fun featureExtractorDetectsStructuralPatternsAndKeywords() {
        val features = SmsFeatureExtractor.extract(
            sender = "9830004567",
            rawText = "کلینیک زیبایی آریا\nتزریق ژل و بوتاکس\nتماس: 09121234567\nb2n.ir/clinic\nلغو11"
        )
        assertTrue(features.structuralPatterns.contains("Shortened URL"))
        assertTrue(features.structuralPatterns.contains("CRA Opt-out (لغو11)"))
        assertTrue(features.structuralPatterns.contains("Phone number in text"))
        assertTrue(features.structuralPatterns.contains("Ad gateway number"))
        assertTrue(features.structuralPatterns.contains("Multi-line template"))
        assertEquals("983000", features.senderPrefix)
        assertTrue(features.candidateKeywords.any { it.contains("کلینیک") || it.contains("بوتاکس") })
    }

    @Test
    fun onlineTrainingLearnsNewPromoPatternAndSuppressesUnseenSender() {
        val model = OnDeviceMlModel()
        val engine = FilterEngine()

        // Train 2 Persian clinic/beauty promos (words not in built-in promoTerms)
        model.train("9830001111", "کلینیک زیبایی رویال بوتاکس و لیزر موهای زائد تماس 09120001111", isPromo = true)
        model.train("9830002222", "مرکز لیزر و بوتاکس تخصصی بانوان رزرو وقت کلینیک زیبایی", isPromo = true)
        model.train("+989121112233", "سلام داداش ساعت چند میای خونه؟", isPromo = false)

        val unseen = engine.classifyDetailed(
            sender = "9850009999",
            rawText = "کلینیک زیبایی بهار لیزر موهای زائد و بوتاکس تماس 09123334455",
            customRules = CustomRules(sensitivity = FilterSensitivity.BALANCED),
            mlModel = model
        )
        assertTrue("Expected ML promoProbability >= 0.78, got ${unseen.mlProbability}", unseen.mlProbability >= 0.78f)
        assertEquals("PROMOTIONAL", unseen.decision.category)
        assertTrue(unseen.decision.suppress)

        // Personal SMS remains personal
        val personal = engine.classifyDetailed(
            sender = "+989129998877",
            rawText = "سلام وقت بخیر فردا ساعت ۱۰ میام",
            customRules = CustomRules(sensitivity = FilterSensitivity.BALANCED),
            mlModel = model
        )
        assertFalse(personal.decision.suppress)
    }

    @Test
    fun customWordsAndSenderPatternsWorkWithSafeOverride() {
        val engine = FilterEngine()
        val rules = CustomRules(
            promoWords = setOf("لیزر مو"),
            safeWords = setOf("نوبت دکتر"),
            promoSenderPatterns = setOf("983000*")
        )

        val byWord = engine.classifyDetailed("Unknown", "خدمات لیزر مو در مرکز ما", rules)
        assertEquals("PROMOTIONAL", byWord.decision.category)
        assertTrue(byWord.decision.suppress)

        val bySender = engine.classifyDetailed("9830004455", "پیام تبلیغاتی", rules)
        assertEquals("PROMOTIONAL", bySender.decision.category)
        assertTrue(bySender.decision.suppress)

        // Safe word overrides promo word & sender pattern
        val safeOverride = engine.classifyDetailed("9830004455", "نوبت دکتر شما برای لیزر مو فردا ثبت شد", rules)
        assertEquals("PROTECTED", safeOverride.decision.category)
        assertFalse(safeOverride.decision.suppress)
    }

    @Test
    fun serializeRoundTripPreservesCountsAndPredictions() {
        val model = OnDeviceMlModel()
        model.train("9830001234", "وام فوری بدون ضامن تماس بگیرید", isPromo = true)
        model.train("Ali", "فردا جلسه داریم یادت نره", isPromo = false)

        val raw = model.serialize()
        val restored = OnDeviceMlModel.deserialize(raw)

        assertEquals(model.promoDocs, restored.promoDocs)
        assertEquals(model.personalDocs, restored.personalDocs)
        assertEquals(model.vocabularySize(), restored.vocabularySize())
        assertEquals(model.history().size, restored.history().size)

        val origPred = model.predict("9850001111", "وام فوری امروز")
        val restPred = restored.predict("9850001111", "وام فوری امروز")
        assertEquals(origPred.promoProbability, restPred.promoProbability, 0.0001f)
    }

    @Test
    fun extractOtpCodeHandlesPersianEnglishAndIgnoresPhones() {
        val engine = FilterEngine()
        assertEquals("482912", engine.extractOtpCode("کد تایید شما: ۴۸۲۹۱۲"))
        assertEquals("739104", engine.extractOtpCode("Your verification code is 739104"))
        assertNull(engine.extractOtpCode("تخفیف ۵۰٪ تماس 09121234567"))
    }
}
