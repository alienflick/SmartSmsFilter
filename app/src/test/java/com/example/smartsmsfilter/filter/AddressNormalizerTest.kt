package com.example.smartsmsfilter.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressNormalizerTest {
    @Test fun plus98BecomesLocal() = assertEquals("09121234567", AddressNormalizer.normalize("+989121234567"))
    @Test fun doubleZero98BecomesLocal() = assertEquals("09121234567", AddressNormalizer.normalize("00989121234567"))
    @Test fun bare98BecomesLocal() = assertEquals("09121234567", AddressNormalizer.normalize("989121234567"))
    @Test fun persianDigits() = assertEquals("09121234567", AddressNormalizer.normalize("۰۹۱۲۱۲۳۴۵۶۷"))
    @Test fun spacesAndDashes() = assertEquals("09121234567", AddressNormalizer.normalize("0912-123 4567"))
    @Test fun alphanumericSender() = assertEquals("digikala", AddressNormalizer.normalize(" DigiKala "))
    @Test fun otherInternationalKeepsPlus() = assertEquals("+14155550100", AddressNormalizer.normalize("+1 (415) 555-0100"))
    @Test fun shortCodeKept() = assertEquals("983000", AddressNormalizer.normalize("983000"))
    @Test fun sameWorks() {
        assertTrue(AddressNormalizer.same("+989121234567", "0912 123 4567"))
        assertFalse(AddressNormalizer.same("0912", "0913"))
    }
}
