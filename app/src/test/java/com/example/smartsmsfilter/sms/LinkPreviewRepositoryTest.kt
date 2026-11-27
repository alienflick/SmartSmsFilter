package com.example.smartsmsfilter.sms

import org.junit.Assert.assertEquals
import org.junit.Test

class LinkPreviewRepositoryTest {

    @Test
    fun prettyHostTitleFormatsKnownAndGenericSubdomains() {
        assertEquals("Wilibo", LinkPreviewRepository.prettyHostTitle("wilibo.com"))
        assertEquals("Irancell", LinkPreviewRepository.prettyHostTitle("my.irancell.ir"))
        assertEquals("Digikala", LinkPreviewRepository.prettyHostTitle("shop.digikala.com"))
        assertEquals("Snapp Food", LinkPreviewRepository.prettyHostTitle("snapp-food.ir"))
    }

    @Test
    fun decodeHtmlDecodesNamedAndNumericEntities() {
        val decoded = LinkPreviewRepository.decodeHtml("ویلیبو &laquo;تخفیف&raquo; &amp; &#1587;&#x0644;&#x0627;&#x0645;&zwnj;ها")
        assertEquals("ویلیبو «تخفیف» & سلام\u200Cها", decoded)
    }
}
