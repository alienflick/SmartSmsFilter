package com.example.smartsmsfilter.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smartsmsfilter.data.AppColorTheme
import com.example.smartsmsfilter.data.AppFontFamily
import com.example.smartsmsfilter.data.ChatBgStyle
import com.example.smartsmsfilter.data.FilterPreferences
import com.example.smartsmsfilter.data.FontScaleOption
import com.example.smartsmsfilter.data.MlRepository
import com.example.smartsmsfilter.data.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppearanceScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val scope = rememberCoroutineScope()

    val themeMode by FilterPreferences.themeMode.collectAsState()
    val colorTheme by FilterPreferences.colorTheme.collectAsState()
    val bgStyle by FilterPreferences.chatBgStyle.collectAsState()
    val customBgPath by FilterPreferences.customBgPath.collectAsState()
    val dimAlpha by FilterPreferences.bgDimAlpha.collectAsState()
    val uiZoomScale by FilterPreferences.uiZoomScale.collectAsState()
    val appFont by FilterPreferences.appFont.collectAsState()

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    MlRepository.saveCustomBackground(context, uri)
                }
                if (saved == null) {
                    Toast.makeText(context, "Couldn't load selected image", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(s.appearanceScreenTitle) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.back)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Live miniature preview
            Card(
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().height(176.dp)
            ) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    ChatBackgroundLayer(
                        bgStyle = bgStyle,
                        customBgPath = customBgPath,
                        dimAlpha = dimAlpha,
                        modifier = Modifier.fillMaxSize()
                    )
                    Column(
                        Modifier.fillMaxSize().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
                    ) {
                        // Incoming Persian RTL preview bubble
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)
                            ) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                    Text(
                                        "سلام! فردا ساعت ۱۰ خوبی؟",
                                        fontSize = (15f * uiZoomScale).sp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                            Text(
                                "10:15 · SIM 1",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                            )
                        }
                        // Outgoing English LTR preview bubble
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp)
                            ) {
                                Text(
                                    "All set! See you then.",
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontSize = (15f * uiZoomScale).sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                            Text(
                                "10:16 · SIM 1 · Delivered",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 4.dp, top = 2.dp)
                            )
                        }
                    }
                }
            }

            // Persian & English App Font (Free SIL OFL bundled fonts)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.fontSectionTitle, style = MaterialTheme.typography.titleMedium)
                    Text(
                        s.freeSilOfl,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val rows = AppFontFamily.entries.chunked(2)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEach { pair ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { fontOpt ->
                                val selected = appFont == fontOpt
                                val optFamily = resolveFontFamily(fontOpt)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                    else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { FilterPreferences.setAppFont(fontOpt) }
                                ) {
                                    Column(
                                        Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = fontOpt.persianLabel,
                                                fontFamily = optFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                                else MaterialTheme.colorScheme.onSurface,
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    textDirection = TextDirection.Rtl
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (selected) {
                                                Icon(
                                                    Icons.Filled.Check,
                                                    contentDescription = "Selected",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = fontOpt.label,
                                            fontFamily = optFamily,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 12.sp,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "سلام! پیام نمونه ۱۲۳",
                                            fontFamily = optFamily,
                                            fontSize = 12.sp,
                                            color = if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                textDirection = TextDirection.Rtl
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Theme Mode
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(s.themeModeTitle, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        val label = when (mode) {
                            ThemeMode.SYSTEM -> s.themeSystem
                            ThemeMode.LIGHT -> s.themeLight
                            ThemeMode.DARK -> s.themeDark
                        }
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { FilterPreferences.setThemeMode(mode) },
                            label = { Text(label) }
                        )
                    }
                }
            }

            // Color Palette Swatches
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(s.colorThemeTitle, style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AppColorTheme.entries.forEach { theme ->
                        val selected = colorTheme == theme
                        val swatchColor = themePreviewColor(theme)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { FilterPreferences.setColorTheme(theme) }
                                .padding(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .then(
                                        if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                        else Modifier
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White)
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(theme.label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // Chat Wallpaper
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(s.chatWallpaperTitle, style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ChatBgStyle.entries.forEach { style ->
                        FilterChip(
                            selected = bgStyle == style,
                            onClick = {
                                if (style == ChatBgStyle.CUSTOM_IMAGE && customBgPath.isNullOrBlank()) {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                } else {
                                    FilterPreferences.setChatBgStyle(style)
                                }
                            },
                            label = { Text(style.label) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    ) {
                        Text(if (customBgPath.isNullOrBlank()) s.choosePhotoGallery else s.changePhoto)
                    }
                    if (!customBgPath.isNullOrBlank()) {
                        TextButton(onClick = { MlRepository.clearCustomBackground(context) }) {
                            Text(s.removePhoto)
                        }
                    }
                }

                if (bgStyle == ChatBgStyle.CUSTOM_IMAGE && !customBgPath.isNullOrBlank()) {
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(s.bgDimLabel, style = MaterialTheme.typography.bodySmall)
                            Text("${(dimAlpha * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                        }
                        Slider(
                            value = dimAlpha,
                            onValueChange = { FilterPreferences.setBgDimAlpha(it) },
                            valueRange = 0.10f..0.75f
                        )
                    }
                }
            }

            // Message font size & pinch zoom
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${s.textZoomLabel} (${(uiZoomScale * 100).toInt()}%)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (kotlin.math.abs(uiZoomScale - 1.0f) > 0.02f) {
                        TextButton(onClick = { FilterPreferences.setFontScale(FontScaleOption.NORMAL) }) {
                            Text(s.reset)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FontScaleOption.entries.forEach { opt ->
                        FilterChip(
                            selected = kotlin.math.abs(uiZoomScale - opt.scale) < 0.03f,
                            onClick = { FilterPreferences.setFontScale(opt) },
                            label = { Text(opt.label) }
                        )
                    }
                }
                Text(
                    s.pinchTip,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
