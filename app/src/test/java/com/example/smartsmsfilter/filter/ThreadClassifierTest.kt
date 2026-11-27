package com.example.smartsmsfilter.filter

import org.junit.Assert.assertEquals
import org.junit.Test

class ThreadClassifierTest {
    private val promo = FilterDecision("PROMOTIONAL", 0.9f, true, "x")
    private val normal = FilterDecision("NORMAL", 0f, false, "x")

    private fun c(
        blocked: Boolean = false,
        enabled: Boolean = true,
        override: SenderOverride? = null,
        group: Boolean = false,
        contact: Boolean = false,
        outgoing: Boolean = false,
        decision: FilterDecision? = promo
    ) = ThreadClassifier.classify(blocked, enabled, override, group, contact, outgoing, decision)

    @Test fun blockedWins() =
        assertEquals(ThreadCategory.BLOCKED, c(blocked = true, override = SenderOverride.ALWAYS_ALLOW))

    @Test fun alwaysPromoBeatsContact() =
        assertEquals(ThreadCategory.PROMOTIONS, c(override = SenderOverride.ALWAYS_PROMO, contact = true, decision = normal))

    @Test fun alwaysAllowBeatsPromo() =
        assertEquals(ThreadCategory.PERSONAL, c(override = SenderOverride.ALWAYS_ALLOW))

    @Test fun filterDisabled() = assertEquals(ThreadCategory.PERSONAL, c(enabled = false))
    @Test fun groupPersonal() = assertEquals(ThreadCategory.PERSONAL, c(group = true))
    @Test fun contactPersonal() = assertEquals(ThreadCategory.PERSONAL, c(contact = true))
    @Test fun outgoingPersonal() = assertEquals(ThreadCategory.PERSONAL, c(outgoing = true))
    @Test fun promoSuppressed() = assertEquals(ThreadCategory.PROMOTIONS, c())
    @Test fun normalPersonal() = assertEquals(ThreadCategory.PERSONAL, c(decision = normal))
    @Test fun noDecisionPersonal() = assertEquals(ThreadCategory.PERSONAL, c(decision = null))
}
