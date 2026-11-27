package com.example.smartsmsfilter.ui

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smartsmsfilter.R
import com.example.smartsmsfilter.data.AppColorTheme
import com.example.smartsmsfilter.data.AppFontFamily
import com.example.smartsmsfilter.data.FilterPreferences
import com.example.smartsmsfilter.data.ThemeMode
import com.example.smartsmsfilter.data.resolveEffectiveLanguage
import com.example.smartsmsfilter.sms.SimInfo
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val OceanLight = lightColorScheme(
    primary = Color(0xFF0B57D0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E3FD),
    onPrimaryContainer = Color(0xFF041E49),
    secondary = Color(0xFF00639B),
    secondaryContainer = Color(0xFFC2E7FF),
    surfaceVariant = Color(0xFFEAEFF7)
)

private val OceanDark = darkColorScheme(
    primary = Color(0xFFA8C7FA),
    onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF0842A0),
    onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFF7FCFFF),
    secondaryContainer = Color(0xFF004A77),
    surfaceVariant = Color(0xFF282D35)
)

private val EmeraldLight = lightColorScheme(
    primary = Color(0xFF006C51),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF8EF7D2),
    onPrimaryContainer = Color(0xFF002116),
    secondary = Color(0xFF4C6358),
    secondaryContainer = Color(0xFFCEE9DA),
    surfaceVariant = Color(0xFFE3EBE6)
)

private val EmeraldDark = darkColorScheme(
    primary = Color(0xFF71DAB6),
    onPrimary = Color(0xFF003828),
    primaryContainer = Color(0xFF00513B),
    onPrimaryContainer = Color(0xFF8EF7D2),
    secondary = Color(0xFFB3CCC0),
    secondaryContainer = Color(0xFF354B41),
    surfaceVariant = Color(0xFF232C28)
)

private val PurpleLight = lightColorScheme(
    primary = Color(0xFF6750A4),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEADDFF),
    onPrimaryContainer = Color(0xFF21005D),
    secondary = Color(0xFF625B71),
    secondaryContainer = Color(0xFFE8DEF8),
    surfaceVariant = Color(0xFFEDE7F3)
)

private val PurpleDark = darkColorScheme(
    primary = Color(0xFFD0BCFF),
    onPrimary = Color(0xFF381E72),
    primaryContainer = Color(0xFF4F378B),
    onPrimaryContainer = Color(0xFFEADDFF),
    secondary = Color(0xFFCCC2DC),
    secondaryContainer = Color(0xFF4A4458),
    surfaceVariant = Color(0xFF2D2836)
)

private val CoralLight = lightColorScheme(
    primary = Color(0xFFB3431B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBD0),
    onPrimaryContainer = Color(0xFF3A0B00),
    secondary = Color(0xFF77574D),
    secondaryContainer = Color(0xFFFFDBD0),
    surfaceVariant = Color(0xFFF5E6E1)
)

private val CoralDark = darkColorScheme(
    primary = Color(0xFFFFB59D),
    onPrimary = Color(0xFF601400),
    primaryContainer = Color(0xFF8C2D0A),
    onPrimaryContainer = Color(0xFFFFDBD0),
    secondary = Color(0xFFE7BDB0),
    secondaryContainer = Color(0xFF5D4037),
    surfaceVariant = Color(0xFF332824)
)

private val RoseLight = lightColorScheme(
    primary = Color(0xFF9E2B61),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD8E6),
    onPrimaryContainer = Color(0xFF3D0020),
    secondary = Color(0xFF745662),
    secondaryContainer = Color(0xFFFFD8E6),
    surfaceVariant = Color(0xFFF4E4EB)
)

private val RoseDark = darkColorScheme(
    primary = Color(0xFFFFB0CF),
    onPrimary = Color(0xFF610733),
    primaryContainer = Color(0xFF801249),
    onPrimaryContainer = Color(0xFFFFD8E6),
    secondary = Color(0xFFE2BDC9),
    secondaryContainer = Color(0xFF5A3F4A),
    surfaceVariant = Color(0xFF32252B)
)

private val AmoledDark = darkColorScheme(
    primary = Color(0xFF7CB4FF),
    onPrimary = Color(0xFF00244D),
    primaryContainer = Color(0xFF133A6B),
    onPrimaryContainer = Color(0xFFD6E6FF),
    secondary = Color(0xFF9ECAFF),
    secondaryContainer = Color(0xFF1A2A3D),
    background = Color(0xFF000000),
    surface = Color(0xFF090A0C),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0E1013),
    surfaceContainer = Color(0xFF14171C),
    surfaceContainerHigh = Color(0xFF1C2027),
    surfaceVariant = Color(0xFF1D2229),
    onBackground = Color(0xFFECEEF2),
    onSurface = Color(0xFFECEEF2)
)

fun themePreviewColor(theme: AppColorTheme): Color = when (theme) {
    AppColorTheme.DYNAMIC -> Color(0xFF4285F4)
    AppColorTheme.OCEAN_BLUE -> Color(0xFF0B57D0)
    AppColorTheme.EMERALD -> Color(0xFF006C51)
    AppColorTheme.ROYAL_PURPLE -> Color(0xFF6750A4)
    AppColorTheme.SUNSET_CORAL -> Color(0xFFB3431B)
    AppColorTheme.ROSE -> Color(0xFF9E2B61)
    AppColorTheme.AMOLED -> Color(0xFF121212)
}

private val VazirmatnFont = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_medium, FontWeight.SemiBold),
    Font(R.font.vazirmatn_bold, FontWeight.Bold)
)

private val SahelFont = FontFamily(
    Font(R.font.sahel_regular, FontWeight.Normal),
    Font(R.font.sahel_regular, FontWeight.Medium),
    Font(R.font.sahel_bold, FontWeight.SemiBold),
    Font(R.font.sahel_bold, FontWeight.Bold)
)

private val ShabnamFont = FontFamily(
    Font(R.font.shabnam_regular, FontWeight.Normal),
    Font(R.font.shabnam_medium, FontWeight.Medium),
    Font(R.font.shabnam_medium, FontWeight.SemiBold),
    Font(R.font.shabnam_bold, FontWeight.Bold)
)

private val SamimFont = FontFamily(
    Font(R.font.samim_regular, FontWeight.Normal),
    Font(R.font.samim_regular, FontWeight.Medium),
    Font(R.font.samim_bold, FontWeight.SemiBold),
    Font(R.font.samim_bold, FontWeight.Bold)
)

private val ParastooFont = FontFamily(
    Font(R.font.parastoo_regular, FontWeight.Normal),
    Font(R.font.parastoo_regular, FontWeight.Medium),
    Font(R.font.parastoo_bold, FontWeight.SemiBold),
    Font(R.font.parastoo_bold, FontWeight.Bold)
)

private val IbmPlexArabicFont = FontFamily(
    Font(R.font.ibm_plex_arabic_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_arabic_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_arabic_medium, FontWeight.SemiBold),
    Font(R.font.ibm_plex_arabic_bold, FontWeight.Bold)
)

private val LalezarFont = FontFamily(
    Font(R.font.lalezar_regular, FontWeight.Normal),
    Font(R.font.lalezar_regular, FontWeight.Medium),
    Font(R.font.lalezar_regular, FontWeight.SemiBold),
    Font(R.font.lalezar_regular, FontWeight.Bold)
)

fun resolveFontFamily(font: AppFontFamily): FontFamily = when (font) {
    AppFontFamily.VAZIRMATN -> VazirmatnFont
    AppFontFamily.SAHEL -> SahelFont
    AppFontFamily.SHABNAM -> ShabnamFont
    AppFontFamily.SAMIM -> SamimFont
    AppFontFamily.PARASTOO -> ParastooFont
    AppFontFamily.IBM_PLEX_ARABIC -> IbmPlexArabicFont
    AppFontFamily.LALEZAR -> LalezarFont
    AppFontFamily.SYSTEM -> FontFamily.Default
}

private fun buildTypography(fontFamily: FontFamily): Typography {
    if (fontFamily == FontFamily.Default) return Typography()
    val base = Typography()
    return Typography(
        displayLarge = base.displayLarge.copy(fontFamily = fontFamily),
        displayMedium = base.displayMedium.copy(fontFamily = fontFamily),
        displaySmall = base.displaySmall.copy(fontFamily = fontFamily),
        headlineLarge = base.headlineLarge.copy(fontFamily = fontFamily),
        headlineMedium = base.headlineMedium.copy(fontFamily = fontFamily),
        headlineSmall = base.headlineSmall.copy(fontFamily = fontFamily),
        titleLarge = base.titleLarge.copy(fontFamily = fontFamily),
        titleMedium = base.titleMedium.copy(fontFamily = fontFamily),
        titleSmall = base.titleSmall.copy(fontFamily = fontFamily),
        bodyLarge = base.bodyLarge.copy(fontFamily = fontFamily),
        bodyMedium = base.bodyMedium.copy(fontFamily = fontFamily),
        bodySmall = base.bodySmall.copy(fontFamily = fontFamily),
        labelLarge = base.labelLarge.copy(fontFamily = fontFamily),
        labelMedium = base.labelMedium.copy(fontFamily = fontFamily),
        labelSmall = base.labelSmall.copy(fontFamily = fontFamily)
    )
}

@Composable
fun SmartSmsFilterTheme(content: @Composable () -> Unit) {
    val themeMode by FilterPreferences.themeMode.collectAsState()
    val colorTheme by FilterPreferences.colorTheme.collectAsState()
    val appFont by FilterPreferences.appFont.collectAsState()
    val appLanguage by FilterPreferences.appLanguage.collectAsState()
    val systemDark = isSystemInDarkTheme()
    val dark = when {
        colorTheme == AppColorTheme.AMOLED -> true
        themeMode == ThemeMode.DARK -> true
        themeMode == ThemeMode.LIGHT -> false
        else -> systemDark
    }
    val context = LocalContext.current
    val scheme: ColorScheme = when (colorTheme) {
        AppColorTheme.DYNAMIC -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (dark) OceanDark else OceanLight
            }
        }
        AppColorTheme.OCEAN_BLUE -> if (dark) OceanDark else OceanLight
        AppColorTheme.EMERALD -> if (dark) EmeraldDark else EmeraldLight
        AppColorTheme.ROYAL_PURPLE -> if (dark) PurpleDark else PurpleLight
        AppColorTheme.SUNSET_CORAL -> if (dark) CoralDark else CoralLight
        AppColorTheme.ROSE -> if (dark) RoseDark else RoseLight
        AppColorTheme.AMOLED -> AmoledDark
    }
    val typography = remember(appFont) { buildTypography(resolveFontFamily(appFont)) }
    val systemLang = remember(appLanguage) { Locale.getDefault().language }
    val effectiveLang = remember(appLanguage, systemLang) { resolveEffectiveLanguage(appLanguage, systemLang) }
    val localizedStrings = remember(effectiveLang) { stringsFor(effectiveLang) }
    val layoutDir = if (isRtlLanguage(effectiveLang)) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalAppStrings provides localizedStrings,
        LocalEffectiveLanguage provides effectiveLang,
        LocalLayoutDirection provides layoutDir
    ) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}

private val googleAvatarColors = listOf(
    Color(0xFFEC6D59),
    Color(0xFFF58B2E),
    Color(0xFF53C5E8),
    Color(0xFFF062A6),
    Color(0xFF57B96B),
    Color(0xFFB469FF),
    Color(0xFF9575CD),
    Color(0xFFFFB74D),
    Color(0xFF4DB6AC)
)

@Composable
fun VoucherTicketIcon(tint: Color, modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.10f, h * 0.22f),
            size = Size(w * 0.80f, h * 0.56f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
            style = stroke
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.36f, h * 0.64f),
            end = Offset(w * 0.64f, h * 0.36f),
            strokeWidth = w * 0.085f,
            cap = StrokeCap.Round
        )
        drawCircle(color = tint, radius = w * 0.055f, center = Offset(w * 0.37f, h * 0.39f))
        drawCircle(color = tint, radius = w * 0.055f, center = Offset(w * 0.63f, h * 0.61f))
    }
}

@Composable
fun ChatBubbleFabIcon(tint: Color, modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(w * 0.22f, h * 0.16f)
            lineTo(w * 0.78f, h * 0.16f)
            quadraticTo(w * 0.90f, h * 0.16f, w * 0.90f, h * 0.28f)
            lineTo(w * 0.90f, h * 0.64f)
            quadraticTo(w * 0.90f, h * 0.76f, w * 0.78f, h * 0.76f)
            lineTo(w * 0.32f, h * 0.76f)
            lineTo(w * 0.12f, h * 0.90f)
            lineTo(w * 0.12f, h * 0.28f)
            quadraticTo(w * 0.12f, h * 0.16f, w * 0.22f, h * 0.16f)
            close()
        }
        drawPath(path = path, color = tint, style = stroke)
        drawLine(tint, Offset(w * 0.32f, h * 0.39f), Offset(w * 0.70f, h * 0.39f), w * 0.085f, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.32f, h * 0.55f), Offset(w * 0.56f, h * 0.55f), w * 0.085f, StrokeCap.Round)
    }
}

@Composable
fun Avatar(name: String, isNumber: Boolean, size: Dp = 48.dp) {
    val bgColor = googleAvatarColors[abs(name.hashCode()) % googleAvatarColors.size]
    val fgColor = Color(0xFF1C1E22)
    Box(
        modifier = Modifier.size(size).clip(CircleShape).background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        if (isNumber || name.isBlank()) {
            Icon(
                Icons.Filled.Person,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(size * 0.56f)
            )
        } else {
            Text(
                name.first().uppercaseChar().toString(),
                color = fgColor,
                fontWeight = FontWeight.SemiBold,
                fontSize = (size.value * 0.42f).sp
            )
        }
    }
}

fun looksLikeNumber(s: String): Boolean = s.isNotBlank() && s.all { it.isDigit() || it in "+-() " }

fun isRtlText(text: String): Boolean {
    for (ch in text) {
        when (Character.getDirectionality(ch)) {
            Character.DIRECTIONALITY_RIGHT_TO_LEFT,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_EMBEDDING,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_OVERRIDE -> return true
            Character.DIRECTIONALITY_LEFT_TO_RIGHT,
            Character.DIRECTIONALITY_LEFT_TO_RIGHT_EMBEDDING,
            Character.DIRECTIONALITY_LEFT_TO_RIGHT_OVERRIDE -> return false
        }
    }
    return false
}

fun simSlotNumber(subId: Int, sims: List<SimInfo>): Int? {
    if (subId < 0) return null
    val match = sims.firstOrNull { it.subId == subId }
    if (match != null) return match.slot + 1
    return if (sims.isEmpty() && subId in 1..2) subId else null
}

fun simBadgeLabel(subId: Int, sims: List<SimInfo>): String? =
    simSlotNumber(subId, sims)?.let { "SIM $it" }

fun simOperatorLabel(subId: Int, sims: List<SimInfo>): String? {
    if (subId < 0) return null
    val match = sims.firstOrNull { it.subId == subId }
    if (match != null) return match.operatorName
    return if (sims.isEmpty() && subId in 1..2) "SIM $subId" else null
}

fun simSlotColor(slot: Int): Color = when (slot) {
    0 -> Color(0xFF1976D2)
    1 -> Color(0xFF00897B)
    else -> Color(0xFF5E35B1)
}

private val TIME_12H_FORMATTER = DateTimeFormatter.ofPattern("h:mma", Locale.ENGLISH)
private val DAY_ABBR_FORMATTER = DateTimeFormatter.ofPattern("EEE")
private val MONTH_DAY_FORMATTER = DateTimeFormatter.ofPattern("MMM d")
private val DAY_HEADER_FORMATTER = DateTimeFormatter.ofPattern("EEE, MMM d")
private val CLOCK_24H_FORMATTER = DateTimeFormatter.ofPattern("HH:mm")
private val FULL_TS_FORMATTER = DateTimeFormatter.ofPattern("MMM d, yyyy · HH:mm:ss")

private fun sameDay(a: Long, b: Long): Boolean {
    val zone = ZoneId.systemDefault()
    return Instant.ofEpochMilli(a).atZone(zone).toLocalDate() ==
        Instant.ofEpochMilli(b).atZone(zone).toLocalDate()
}

fun formatThreadTime(date: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - date
    if (diff in 0 until 60_000L) return "Now"
    if (diff in 60_000L until 3_600_000L) return "${diff / 60_000L} min"
    val zone = ZoneId.systemDefault()
    val dt = Instant.ofEpochMilli(date).atZone(zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    if (dt.toLocalDate() == today) return dt.format(TIME_12H_FORMATTER)
    if (diff in 0 until 6L * 86_400_000L) return dt.format(DAY_ABBR_FORMATTER)
    return dt.format(MONTH_DAY_FORMATTER)
}

fun formatDayHeader(date: Long): String {
    val now = System.currentTimeMillis()
    val zone = ZoneId.systemDefault()
    val dt = Instant.ofEpochMilli(date).atZone(zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return when (dt.toLocalDate()) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> dt.format(DAY_HEADER_FORMATTER)
    }
}

fun formatClock(date: Long): String =
    Instant.ofEpochMilli(date).atZone(ZoneId.systemDefault()).format(CLOCK_24H_FORMATTER)

fun formatFullTimestamp(date: Long): String =
    Instant.ofEpochMilli(date).atZone(ZoneId.systemDefault()).format(FULL_TS_FORMATTER)

fun sameDayPublic(a: Long, b: Long) = sameDay(a, b)
