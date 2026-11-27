package com.example.smartsmsfilter.filter

import java.util.Calendar
import java.util.TimeZone

/**
 * Pure-Kotlin Borkowski Jalali (Shamsi) <-> Gregorian calendar conversion helpers.
 */
object JalaliCalendar {

    private fun cumulativeLeapDaysFrom979(jy: Int): Int {
        val y = jy - 979
        return if (y >= 0) {
            (y / 33) * 8 + ((y % 33) + 3) / 4
        } else {
            val (gy, gm, gd) = jalaliToGregorian(jy + 1, 1, 1)
            val (gy0, gm0, gd0) = jalaliToGregorian(jy, 1, 1)
            if (gy == gy0) 0 else ((gy - gy0) * 365 + gm - gm0 + gd - gd0) - 365
        }
    }

    fun isJalaliLeap(jy: Int): Boolean {
        val y = jy - 979
        if (y >= 0) {
            return cumulativeLeapDaysFrom979(jy + 1) - cumulativeLeapDaysFrom979(jy) == 1
        }
        val (g1, m1, d1) = jalaliToGregorian(jy, 12, 30)
        val (j1, jm1, jd1) = gregorianToJalali(g1, m1, d1)
        return j1 == jy && jm1 == 12 && jd1 == 30
    }

    fun daysInJalaliMonth(jy: Int, jm: Int): Int = when {
        jm in 1..6 -> 31
        jm in 7..11 -> 30
        jm == 12 -> if (isJalaliLeap(jy)) 30 else 29
        else -> 30
    }

    /** Converts Jalali (year, 1-based month, 1-based day) -> Gregorian (year, 1-based month, 1-based day). */
    fun jalaliToGregorian(jy: Int, jm: Int, jd: Int): Triple<Int, Int, Int> {
        val gy0 = if (jy > 979) 1600 else 621
        var y = if (jy > 979) jy - 979 else jy
        var days = (365 * y) + ((y / 33) * 8) + (((y % 33) + 3) / 4) + 78 + jd +
            if (jm < 7) (jm - 1) * 31 else ((jm - 7) * 30) + 186
        var gy = gy0 + 400 * (days / 146097)
        days %= 146097
        if (days > 36524) {
            days--
            gy += 100 * (days / 36524)
            days %= 36524
            if (days >= 365) days++
        }
        gy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            gy += (days - 1) / 365
            days = (days - 1) % 365
        }
        var gd = days + 1
        val isGregLeap = (gy % 4 == 0 && gy % 100 != 0) || (gy % 400 == 0)
        val salA = intArrayOf(0, 31, if (isGregLeap) 29 else 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
        var gm = 0
        while (gm < 13 && gd > salA[gm]) {
            gd -= salA[gm]
            gm++
        }
        return Triple(gy, gm, gd)
    }

    /** Converts Gregorian (year, 1-based month, 1-based day) -> Jalali (year, 1-based month, 1-based day). */
    fun gregorianToJalali(gy: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
        val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val jy0 = if (gy > 1600) 979 else 0
        val y = if (gy > 1600) gy - 1600 else gy - 621
        val gy2 = if (gm > 2) y + 1 else y
        var days = (365 * y) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) - 80 + gd + gdm[gm - 1]
        var jy = jy0 + 33 * (days / 12053)
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm: Int
        val jd: Int
        if (days < 186) {
            jm = 1 + days / 31
            jd = 1 + (days % 31)
        } else {
            jm = 7 + (days - 186) / 30
            jd = 1 + ((days - 186) % 30)
        }
        return Triple(jy, jm, jd)
    }

    fun endOfDayMillis(gy: Int, gm: Int, gd: Int, tz: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(tz).apply {
            set(Calendar.YEAR, gy)
            set(Calendar.MONTH, gm - 1)
            set(Calendar.DAY_OF_MONTH, gd)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    fun jalaliEndOfDayMillis(jy: Int, jm: Int, jd: Int, tz: TimeZone = TimeZone.getDefault()): Long {
        val clampedDay = jd.coerceIn(1, daysInJalaliMonth(jy, jm))
        val (gy, gm, gd) = jalaliToGregorian(jy, jm, clampedDay)
        return endOfDayMillis(gy, gm, gd, tz)
    }

    fun jalaliAtTimeMillis(
        jy: Int,
        jm: Int,
        jd: Int,
        hour: Int,
        minute: Int,
        tz: TimeZone = TimeZone.getDefault()
    ): Long {
        if (hour >= 24) return jalaliEndOfDayMillis(jy, jm, jd, tz)
        val clampedDay = jd.coerceIn(1, daysInJalaliMonth(jy, jm))
        val (gy, gm, gd) = jalaliToGregorian(jy, jm, clampedDay)
        val cal = Calendar.getInstance(tz).apply {
            set(Calendar.YEAR, gy)
            set(Calendar.MONTH, gm - 1)
            set(Calendar.DAY_OF_MONTH, gd)
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, if (hour == 23 && minute == 59) 59 else 0)
            set(Calendar.MILLISECOND, if (hour == 23 && minute == 59) 999 else 0)
        }
        return cal.timeInMillis
    }

    fun endOfOffsetDaysMillis(
        baseMillis: Long,
        addDays: Int,
        tz: TimeZone = TimeZone.getDefault()
    ): Long {
        val cal = Calendar.getInstance(tz).apply {
            timeInMillis = baseMillis
            add(Calendar.DAY_OF_YEAR, addDays)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    fun jalaliFromMillis(millis: Long, tz: TimeZone = TimeZone.getDefault()): Triple<Int, Int, Int> {
        val cal = Calendar.getInstance(tz).apply { timeInMillis = millis }
        return gregorianToJalali(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun formatJalaliDate(millis: Long, tz: TimeZone = TimeZone.getDefault()): String {
        val (jy, jm, jd) = jalaliFromMillis(millis, tz)
        return "%04d/%02d/%02d".format(jy, jm, jd)
    }
}
