package com.example.smartsmsfilter.data

import android.content.Context
import com.example.smartsmsfilter.filter.AddressNormalizer
import com.example.smartsmsfilter.filter.CustomRules
import com.example.smartsmsfilter.filter.FilterSensitivity
import com.example.smartsmsfilter.filter.SenderOverride
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class AppColorTheme(val label: String) {
    DYNAMIC("Dynamic"),
    OCEAN_BLUE("Ocean Blue"),
    EMERALD("Emerald"),
    ROYAL_PURPLE("Purple"),
    SUNSET_CORAL("Coral"),
    ROSE("Rose"),
    AMOLED("AMOLED")
}

enum class ChatBgStyle(val label: String) {
    NONE("None"),
    DOTS("Dots"),
    WAVES("Waves"),
    DOODLES("Doodles"),
    GRADIENT_GLOW("Glow"),
    STARLIGHT("Starlight"),
    CUSTOM_IMAGE("Photo")
}

enum class FontScaleOption(val label: String, val scale: Float) {
    SMALL("Small", 0.90f),
    NORMAL("Normal", 1.0f),
    LARGE("Large", 1.15f)
}

enum class AppFontFamily(val label: String, val persianLabel: String, val tagline: String) {
    VAZIRMATN("Vazirmatn", "وزیرمتن", "Modern & crisp (Default)"),
    SAHEL("Sahel", "ساحل", "Friendly rounded sans"),
    SHABNAM("Shabnam", "شبنم", "Clean geometric sans"),
    SAMIM("Samim", "صمیم", "Warm & readable"),
    PARASTOO("Parastoo", "پرستو", "Classic literary Naskh"),
    IBM_PLEX_ARABIC("IBM Plex Arabic", "آی‌بی‌ام پلکس", "Sharp modern UI"),
    LALEZAR("Lalezar", "لاله‌زار", "Bold display style"),
    SYSTEM("System", "پیش‌فرض سیستم", "Android default font")
}

enum class AppLanguage(val code: String, val nativeName: String, val englishName: String) {
    SYSTEM("system", "System default", "System default"),
    ENGLISH("en", "English", "English"),
    FARSI("fa", "فارسی", "Persian (Farsi)"),
    ARABIC("ar", "العربية", "Arabic"),
    TURKISH("tr", "Türkçe", "Turkish"),
    SPANISH("es", "Español", "Spanish"),
    FRENCH("fr", "Français", "French"),
    GERMAN("de", "Deutsch", "German"),
    RUSSIAN("ru", "Русский", "Russian")
}

fun resolveEffectiveLanguage(selected: AppLanguage, systemLangCode: String): AppLanguage {
    if (selected != AppLanguage.SYSTEM) return selected
    return when (systemLangCode.lowercase().substringBefore('-').substringBefore('_')) {
        "fa", "per" -> AppLanguage.FARSI
        "ar" -> AppLanguage.ARABIC
        "tr" -> AppLanguage.TURKISH
        "es" -> AppLanguage.SPANISH
        "fr" -> AppLanguage.FRENCH
        "de" -> AppLanguage.GERMAN
        "ru" -> AppLanguage.RUSSIAN
        else -> AppLanguage.ENGLISH
    }
}

object FilterPreferences {
    private const val PREFS = "filter_settings"
    private const val KEY_FILTER = "filter_enabled"
    private const val KEY_DELIVERY = "delivery_reports"
    private const val KEY_ALLOW = "allow_senders"
    private const val KEY_PROMO = "promo_senders"

    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_COLOR_THEME = "color_theme"
    private const val KEY_CHAT_BG = "chat_bg_style"
    private const val KEY_CUSTOM_BG_PATH = "custom_bg_path"
    private const val KEY_BG_DIM = "bg_dim_alpha"
    private const val KEY_FONT_SCALE = "font_scale"
    private const val KEY_UI_ZOOM_SCALE = "ui_zoom_scale"
    private const val KEY_APP_FONT = "app_font_family"
    private const val KEY_APP_LANGUAGE = "app_language"
    private const val KEY_LINK_PREVIEWS = "link_previews_enabled"
    private const val KEY_AUTO_LINK_PREVIEWS = "auto_link_previews"
    private const val KEY_SWIPE_ACTIONS = "swipe_actions_enabled"
    private const val KEY_PINNED = "pinned_threads"
    private const val KEY_DRAFT_IDS = "draft_thread_ids"
    private const val KEY_DRAFT_PREFIX = "draft_text_"

    private const val KEY_CUSTOM_PROMO_WORDS = "custom_promo_words"
    private const val KEY_CUSTOM_SAFE_WORDS = "custom_safe_words"
    private const val KEY_CUSTOM_SENDER_PATTERNS = "custom_sender_patterns"
    private const val KEY_SENSITIVITY = "filter_sensitivity"

    private lateinit var appContext: Context

    private val _filterEnabled = MutableStateFlow(true)
    val filterEnabled: StateFlow<Boolean> = _filterEnabled.asStateFlow()

    private val _deliveryReports = MutableStateFlow(false)
    val deliveryReports: StateFlow<Boolean> = _deliveryReports.asStateFlow()

    private val _overrides = MutableStateFlow<Map<String, SenderOverride>>(emptyMap())
    val overrides: StateFlow<Map<String, SenderOverride>> = _overrides.asStateFlow()

    private val _themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _colorTheme = MutableStateFlow(AppColorTheme.DYNAMIC)
    val colorTheme: StateFlow<AppColorTheme> = _colorTheme.asStateFlow()

    private val _chatBgStyle = MutableStateFlow(ChatBgStyle.NONE)
    val chatBgStyle: StateFlow<ChatBgStyle> = _chatBgStyle.asStateFlow()

    private val _customBgPath = MutableStateFlow<String?>(null)
    val customBgPath: StateFlow<String?> = _customBgPath.asStateFlow()

    private val _bgDimAlpha = MutableStateFlow(0.35f)
    val bgDimAlpha: StateFlow<Float> = _bgDimAlpha.asStateFlow()

    private val _fontScale = MutableStateFlow(FontScaleOption.NORMAL)
    val fontScale: StateFlow<FontScaleOption> = _fontScale.asStateFlow()

    private val _uiZoomScale = MutableStateFlow(1.0f)
    val uiZoomScale: StateFlow<Float> = _uiZoomScale.asStateFlow()

    private val _appFont = MutableStateFlow(AppFontFamily.VAZIRMATN)
    val appFont: StateFlow<AppFontFamily> = _appFont.asStateFlow()

    private val _appLanguage = MutableStateFlow(AppLanguage.SYSTEM)
    val appLanguage: StateFlow<AppLanguage> = _appLanguage.asStateFlow()

    private val _linkPreviewsEnabled = MutableStateFlow(false)
    val linkPreviewsEnabled: StateFlow<Boolean> = _linkPreviewsEnabled.asStateFlow()

    private val _swipeActionsEnabled = MutableStateFlow(true)
    val swipeActionsEnabled: StateFlow<Boolean> = _swipeActionsEnabled.asStateFlow()

    private val _pinnedThreads = MutableStateFlow<Set<Long>>(emptySet())
    val pinnedThreads: StateFlow<Set<Long>> = _pinnedThreads.asStateFlow()

    private val _drafts = MutableStateFlow<Map<Long, String>>(emptyMap())
    val drafts: StateFlow<Map<Long, String>> = _drafts.asStateFlow()

    private val _customRules = MutableStateFlow(CustomRules())
    val customRules: StateFlow<CustomRules> = _customRules.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        val p = prefs()
        _filterEnabled.value = p.getBoolean(KEY_FILTER, true)
        _deliveryReports.value = p.getBoolean(KEY_DELIVERY, false)

        val map = HashMap<String, SenderOverride>()
        p.getStringSet(KEY_ALLOW, emptySet())?.forEach { map[it] = SenderOverride.ALWAYS_ALLOW }
        p.getStringSet(KEY_PROMO, emptySet())?.forEach { map[it] = SenderOverride.ALWAYS_PROMO }
        _overrides.value = map

        _themeMode.value = enumByName(p.getString(KEY_THEME_MODE, null), ThemeMode.SYSTEM)
        _colorTheme.value = enumByName(p.getString(KEY_COLOR_THEME, null), AppColorTheme.DYNAMIC)
        _chatBgStyle.value = enumByName(p.getString(KEY_CHAT_BG, null), ChatBgStyle.NONE)
        _customBgPath.value = p.getString(KEY_CUSTOM_BG_PATH, null)
        _bgDimAlpha.value = p.getFloat(KEY_BG_DIM, 0.35f).coerceIn(0.05f, 0.80f)
        val loadedFont = enumByName(p.getString(KEY_FONT_SCALE, null), FontScaleOption.NORMAL)
        _fontScale.value = loadedFont
        _uiZoomScale.value = p.getFloat(KEY_UI_ZOOM_SCALE, loadedFont.scale).coerceIn(0.80f, 1.60f)
        _appFont.value = enumByName(p.getString(KEY_APP_FONT, null), AppFontFamily.VAZIRMATN)
        _appLanguage.value = enumByName(p.getString(KEY_APP_LANGUAGE, null), AppLanguage.SYSTEM)
        _linkPreviewsEnabled.value = p.getBoolean(KEY_AUTO_LINK_PREVIEWS, false)
        _swipeActionsEnabled.value = p.getBoolean(KEY_SWIPE_ACTIONS, true)

        _pinnedThreads.value = p.getStringSet(KEY_PINNED, emptySet())
            ?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()

        val draftMap = HashMap<Long, String>()
        p.getStringSet(KEY_DRAFT_IDS, emptySet())?.forEach { idStr ->
            val tid = idStr.toLongOrNull() ?: return@forEach
            val txt = p.getString("$KEY_DRAFT_PREFIX$tid", null)
            if (!txt.isNullOrBlank()) draftMap[tid] = txt
        }
        _drafts.value = draftMap

        val promoWords = p.getStringSet(KEY_CUSTOM_PROMO_WORDS, emptySet())?.toSet() ?: emptySet()
        val safeWords = p.getStringSet(KEY_CUSTOM_SAFE_WORDS, emptySet())?.toSet() ?: emptySet()
        val patterns = p.getStringSet(KEY_CUSTOM_SENDER_PATTERNS, emptySet())?.toSet() ?: emptySet()
        val sens = enumByName(p.getString(KEY_SENSITIVITY, null), FilterSensitivity.BALANCED)
        _customRules.value = CustomRules(promoWords, safeWords, patterns, sens)
    }

    private inline fun <reified T : Enum<T>> enumByName(name: String?, fallback: T): T =
        if (name == null) fallback else enumValues<T>().firstOrNull { it.name == name } ?: fallback

    fun isFilterEnabled(): Boolean = _filterEnabled.value
    fun isDeliveryReports(): Boolean = _deliveryReports.value
    fun currentCustomRules(): CustomRules = _customRules.value

    fun setFilterEnabled(value: Boolean) {
        _filterEnabled.value = value
        if (::appContext.isInitialized) prefs().edit().putBoolean(KEY_FILTER, value).apply()
    }

    fun setDeliveryReports(value: Boolean) {
        _deliveryReports.value = value
        if (::appContext.isInitialized) prefs().edit().putBoolean(KEY_DELIVERY, value).apply()
    }

    fun overrideFor(address: String): SenderOverride? =
        _overrides.value[AddressNormalizer.normalize(address)]

    @Synchronized
    fun setOverride(address: String, override: SenderOverride?) {
        val key = AddressNormalizer.normalize(address)
        if (key.isEmpty()) return
        val map = HashMap(_overrides.value)
        if (override == null) map.remove(key) else map[key] = override
        _overrides.value = map
        if (::appContext.isInitialized) {
            prefs().edit()
                .putStringSet(KEY_ALLOW, HashSet(map.filterValues { it == SenderOverride.ALWAYS_ALLOW }.keys))
                .putStringSet(KEY_PROMO, HashSet(map.filterValues { it == SenderOverride.ALWAYS_PROMO }.keys))
                .apply()
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        if (::appContext.isInitialized) prefs().edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun setColorTheme(theme: AppColorTheme) {
        _colorTheme.value = theme
        if (::appContext.isInitialized) prefs().edit().putString(KEY_COLOR_THEME, theme.name).apply()
    }

    fun setChatBgStyle(style: ChatBgStyle) {
        _chatBgStyle.value = style
        if (::appContext.isInitialized) prefs().edit().putString(KEY_CHAT_BG, style.name).apply()
    }

    fun setCustomBgPath(path: String?) {
        _customBgPath.value = path
        if (::appContext.isInitialized) {
            prefs().edit().apply {
                if (path == null) remove(KEY_CUSTOM_BG_PATH) else putString(KEY_CUSTOM_BG_PATH, path)
            }.apply()
        }
    }

    fun setBgDimAlpha(alpha: Float) {
        val clamped = alpha.coerceIn(0.05f, 0.80f)
        _bgDimAlpha.value = clamped
        if (::appContext.isInitialized) prefs().edit().putFloat(KEY_BG_DIM, clamped).apply()
    }

    fun setFontScale(option: FontScaleOption) {
        _fontScale.value = option
        if (::appContext.isInitialized) prefs().edit().putString(KEY_FONT_SCALE, option.name).apply()
        setUiZoomScale(option.scale)
    }

    fun setUiZoomScale(scale: Float) {
        val clamped = scale.coerceIn(0.80f, 1.60f)
        _uiZoomScale.value = clamped
        if (::appContext.isInitialized) prefs().edit().putFloat(KEY_UI_ZOOM_SCALE, clamped).apply()
    }

    fun setAppFont(font: AppFontFamily) {
        _appFont.value = font
        if (::appContext.isInitialized) prefs().edit().putString(KEY_APP_FONT, font.name).apply()
    }

    fun setAppLanguage(lang: AppLanguage) {
        _appLanguage.value = lang
        if (::appContext.isInitialized) prefs().edit().putString(KEY_APP_LANGUAGE, lang.name).apply()
    }

    fun setLinkPreviewsEnabled(value: Boolean) {
        _linkPreviewsEnabled.value = value
        if (::appContext.isInitialized) prefs().edit().putBoolean(KEY_AUTO_LINK_PREVIEWS, value).apply()
    }

    fun setSwipeActionsEnabled(value: Boolean) {
        _swipeActionsEnabled.value = value
        if (::appContext.isInitialized) prefs().edit().putBoolean(KEY_SWIPE_ACTIONS, value).apply()
    }

    @Synchronized
    fun setDraft(threadId: Long, text: String) {
        if (threadId <= 0) return
        val next = HashMap(_drafts.value)
        val trimmed = text.trimEnd()
        if (trimmed.isBlank()) next.remove(threadId) else next[threadId] = text
        _drafts.value = next
        if (::appContext.isInitialized) {
            prefs().edit().apply {
                if (trimmed.isBlank()) remove("$KEY_DRAFT_PREFIX$threadId")
                else putString("$KEY_DRAFT_PREFIX$threadId", text)
                putStringSet(KEY_DRAFT_IDS, HashSet(next.keys.map { it.toString() }))
            }.apply()
        }
    }

    @Synchronized
    fun togglePin(threadId: Long): Boolean {
        val next = HashSet(_pinnedThreads.value)
        val pinned = if (next.contains(threadId)) {
            next.remove(threadId)
            false
        } else {
            next.add(threadId)
            true
        }
        _pinnedThreads.value = next
        if (::appContext.isInitialized) {
            prefs().edit().putStringSet(KEY_PINNED, next.map { it.toString() }.toSet()).apply()
        }
        return pinned
    }

    @Synchronized
    fun addPromoWord(word: String) {
        val w = word.trim()
        if (w.isEmpty()) return
        val cur = _customRules.value
        val updated = cur.copy(promoWords = cur.promoWords + w)
        saveCustomRules(updated)
    }

    @Synchronized
    fun removePromoWord(word: String) {
        val cur = _customRules.value
        saveCustomRules(cur.copy(promoWords = cur.promoWords - word))
    }

    @Synchronized
    fun addSafeWord(word: String) {
        val w = word.trim()
        if (w.isEmpty()) return
        val cur = _customRules.value
        saveCustomRules(cur.copy(safeWords = cur.safeWords + w))
    }

    @Synchronized
    fun removeSafeWord(word: String) {
        val cur = _customRules.value
        saveCustomRules(cur.copy(safeWords = cur.safeWords - word))
    }

    @Synchronized
    fun addSenderPattern(pattern: String) {
        val p = pattern.trim()
        if (p.isEmpty()) return
        val cur = _customRules.value
        saveCustomRules(cur.copy(promoSenderPatterns = cur.promoSenderPatterns + p))
    }

    @Synchronized
    fun removeSenderPattern(pattern: String) {
        val cur = _customRules.value
        saveCustomRules(cur.copy(promoSenderPatterns = cur.promoSenderPatterns - pattern))
    }

    @Synchronized
    fun setSensitivity(sensitivity: FilterSensitivity) {
        val cur = _customRules.value
        saveCustomRules(cur.copy(sensitivity = sensitivity))
    }

    private fun saveCustomRules(updated: CustomRules) {
        _customRules.value = updated
        if (::appContext.isInitialized) {
            prefs().edit()
                .putStringSet(KEY_CUSTOM_PROMO_WORDS, HashSet(updated.promoWords))
                .putStringSet(KEY_CUSTOM_SAFE_WORDS, HashSet(updated.safeWords))
                .putStringSet(KEY_CUSTOM_SENDER_PATTERNS, HashSet(updated.promoSenderPatterns))
                .putString(KEY_SENSITIVITY, updated.sensitivity.name)
                .apply()
        }
    }

    private fun prefs() = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
