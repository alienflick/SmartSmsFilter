package com.example.smartsmsfilter.filter

enum class ThreadCategory { PERSONAL, PROMOTIONS, BLOCKED }

enum class SenderOverride { ALWAYS_ALLOW, ALWAYS_PROMO }

object ThreadClassifier {
    fun classify(
        isBlocked: Boolean,
        filterEnabled: Boolean,
        override: SenderOverride?,
        isGroup: Boolean,
        isContact: Boolean,
        hasOutgoing: Boolean,
        latestIncoming: FilterDecision?
    ): ThreadCategory = when {
        isBlocked -> ThreadCategory.BLOCKED
        override == SenderOverride.ALWAYS_PROMO -> ThreadCategory.PROMOTIONS
        override == SenderOverride.ALWAYS_ALLOW -> ThreadCategory.PERSONAL
        !filterEnabled -> ThreadCategory.PERSONAL
        isGroup || isContact || hasOutgoing -> ThreadCategory.PERSONAL
        latestIncoming?.suppress == true -> ThreadCategory.PROMOTIONS
        else -> ThreadCategory.PERSONAL
    }
}
