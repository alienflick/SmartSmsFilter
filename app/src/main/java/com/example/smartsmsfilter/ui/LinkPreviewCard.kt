package com.example.smartsmsfilter.ui

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smartsmsfilter.data.FilterPreferences
import com.example.smartsmsfilter.sms.LinkPreviewRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val decodedBitmapCache = LruCache<String, ImageBitmap>(48)

@Composable
fun LinkPreviewSection(
    urls: List<String>,
    allowNetworkFetch: Boolean,
    autoPreview: Boolean = FilterPreferences.linkPreviewsEnabled.value,
    isOutgoing: Boolean = false,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (urls.isEmpty()) return
    if (urls.size == 1) {
        LinkPreviewCard(
            rawUrl = urls[0],
            allowNetworkFetch = allowNetworkFetch,
            autoPreview = autoPreview,
            isOutgoing = isOutgoing,
            onOpenUrl = onOpenUrl,
            modifier = modifier.fillMaxWidth()
        )
        return
    }

    val pagerState = rememberPagerState(pageCount = { urls.size })
    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            pageSpacing = 8.dp,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            LinkPreviewCard(
                rawUrl = urls[page],
                allowNetworkFetch = allowNetworkFetch,
                autoPreview = autoPreview,
                isOutgoing = isOutgoing,
                onOpenUrl = onOpenUrl,
                modifier = Modifier.fillMaxWidth()
            )
        }
        val s = LocalAppStrings.current
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 5.dp, start = 4.dp, end = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(urls.size) { index ->
                    val selected = pagerState.currentPage == index
                    val dotWidth by animateDpAsState(if (selected) 16.dp else 5.dp, label = "dotW")
                    val dotColor by animateColorAsState(
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                        label = "dotC"
                    )
                    Box(
                        modifier = Modifier
                            .height(5.dp)
                            .width(dotWidth)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
            }
            Text(
                text = "${pagerState.currentPage + 1}/${urls.size} · ${s.swipeLabel}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
    }
}

@Composable
fun LinkPreviewCard(
    rawUrl: String,
    allowNetworkFetch: Boolean,
    autoPreview: Boolean = FilterPreferences.linkPreviewsEnabled.value,
    isOutgoing: Boolean = false,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    var preview by remember(rawUrl) {
        mutableStateOf(LinkPreviewRepository.cached(rawUrl) ?: LinkPreviewRepository.offlinePreview(rawUrl))
    }
    var loadRequested by remember(rawUrl) { mutableStateOf(false) }
    var loading by remember(rawUrl) { mutableStateOf(false) }

    LaunchedEffect(rawUrl, allowNetworkFetch, autoPreview, loadRequested) {
        if (!preview.fetched) {
            if (!loadRequested) delay(80)
            LinkPreviewRepository.cachedOrDisk(context, rawUrl)?.let {
                preview = it
                return@LaunchedEffect
            }
        }
        if (allowNetworkFetch && !preview.fetched && (autoPreview || loadRequested)) {
            if (!loadRequested) delay(220)
            loading = true
            preview = LinkPreviewRepository.fetchPreview(context, rawUrl)
            loading = false
        }
    }

    var thumb by remember(preview.imagePath) {
        mutableStateOf(preview.imagePath?.let { decodedBitmapCache.get("t:$it") })
    }
    LaunchedEffect(preview.imagePath) {
        val path = preview.imagePath
        if (path == null) {
            thumb = null
        } else {
            decodedBitmapCache.get("t:$path")?.let {
                thumb = it
                return@LaunchedEffect
            }
            val decoded = withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
            }
            if (decoded != null) decodedBitmapCache.put("t:$path", decoded)
            thumb = decoded
        }
    }

    var favicon by remember(preview.faviconPath) {
        mutableStateOf(preview.faviconPath?.let { decodedBitmapCache.get("f:$it") })
    }
    LaunchedEffect(preview.faviconPath) {
        val path = preview.faviconPath
        if (path == null) {
            favicon = null
        } else {
            decodedBitmapCache.get("f:$path")?.let {
                favicon = it
                return@LaunchedEffect
            }
            val decoded = withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
            }
            if (decoded != null) decodedBitmapCache.put("f:$path", decoded)
            favicon = decoded
        }
    }

    val attachedShape = RoundedCornerShape(
        topStart = if (isOutgoing) 18.dp else 4.dp,
        topEnd = if (isOutgoing) 4.dp else 18.dp,
        bottomStart = 18.dp,
        bottomEnd = 18.dp
    )
    val containerColor = if (isOutgoing) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val subHostLine = remember(preview.url, preview.host, preview.siteName, preview.title) {
        val path = runCatching { Uri.parse(preview.url).path?.trim('/') }.getOrNull()
        val query = runCatching { Uri.parse(preview.url).query }.getOrNull()
        when {
            !preview.title.isNullOrBlank() ->
                preview.siteName?.takeIf { it.isNotBlank() && !it.equals(preview.host, true) }
                    ?.let { "$it · ${preview.host}" } ?: preview.host
            !path.isNullOrBlank() -> {
                val suffix = if (!query.isNullOrBlank()) "$path?$query" else path
                "${preview.host}/$suffix"
            }
            else -> preview.host
        }
    }

    val canTapToLoad = allowNetworkFetch && !preview.fetched && !loading

    Surface(
        shape = attachedShape,
        color = containerColor,
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 2.dp)
            .clip(attachedShape)
            .clickable {
                if (canTapToLoad) {
                    loadRequested = true
                } else if (!loading) {
                    onOpenUrl(preview.url)
                }
            }
    ) {
        if (preview.fetched && thumb != null) {
            // Rich Hero Card (loaded og:image + title + description + favicon footer)
            Column(Modifier.fillMaxWidth()) {
                Image(
                    bitmap = thumb!!,
                    contentDescription = preview.title ?: preview.host,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(146.dp)
                )
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    val headline = preview.title ?: LinkPreviewRepository.prettyHostTitle(preview.host)
                    val rtlTitle = remember(headline) { isRtlText(headline) }
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.titleSmall.copy(
                            textDirection = TextDirection.Content
                        ),
                        fontWeight = FontWeight.SemiBold,
                        textAlign = if (rtlTitle) TextAlign.Right else TextAlign.Left,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!preview.description.isNullOrBlank()) {
                        val desc = preview.description!!
                        val rtlDesc = remember(desc) { isRtlText(desc) }
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall.copy(
                                textDirection = TextDirection.Content
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = if (rtlDesc) TextAlign.Right else TextAlign.Left,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (favicon != null) {
                            Image(
                                bitmap = favicon!!,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(14.dp).clip(CircleShape)
                            )
                        } else {
                            LinkGlobeIcon(
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = subHostLine,
                            style = MaterialTheme.typography.labelSmall.copy(
                                textDirection = TextDirection.Ltr
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        } else {
            // Compact Horizontal Google Messages Card (Tap-to-load / Loading / Loaded compact)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (favicon != null) {
                        Image(
                            bitmap = favicon!!,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(24.dp).clip(RoundedCornerShape(6.dp))
                        )
                    } else {
                        LinkGlobeIcon(
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (loading) {
                        val pulse by rememberInfiniteTransition(label = "lp_pulse").animateFloat(
                            initialValue = 0.25f,
                            targetValue = 0.60f,
                            animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
                            label = "alpha"
                        )
                        Box(
                            Modifier
                                .fillMaxWidth(0.75f)
                                .height(13.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = pulse))
                        )
                    } else if (!preview.fetched && allowNetworkFetch) {
                        Text(
                            text = s.tapToLoadPreview,
                            style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        val headline = preview.title ?: LinkPreviewRepository.prettyHostTitle(preview.host)
                        val rtlTitle = remember(headline) { isRtlText(headline) }
                        Text(
                            text = headline,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 14.sp,
                                textDirection = TextDirection.Content
                            ),
                            fontWeight = FontWeight.SemiBold,
                            textAlign = if (rtlTitle) TextAlign.Right else TextAlign.Left,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (preview.fetched && !preview.description.isNullOrBlank()) {
                        val desc = preview.description!!
                        val rtlDesc = remember(desc) { isRtlText(desc) }
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                textDirection = TextDirection.Content
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = if (rtlDesc) TextAlign.Right else TextAlign.Left,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Text(
                        text = if (loading) s.loadingHostFmt.format(preview.host) else subHostLine,
                        style = MaterialTheme.typography.labelSmall.copy(
                            textDirection = TextDirection.Ltr
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .clickable { onOpenUrl(preview.url) },
                    contentAlignment = Alignment.Center
                ) {
                    ExternalOpenArrowIcon(
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LinkGlobeIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val r = w.coerceAtMost(h) * 0.42f
        val c = Offset(w / 2f, h / 2f)
        val stroke = Stroke(width = w * 0.085f, cap = StrokeCap.Round)
        drawCircle(color = tint, radius = r, center = c, style = stroke)
        drawLine(tint, Offset(c.x - r, c.y), Offset(c.x + r, c.y), w * 0.07f)
        drawLine(tint, Offset(c.x, c.y - r), Offset(c.x, c.y + r), w * 0.07f)
        drawOval(
            color = tint,
            topLeft = Offset(c.x - r * 0.48f, c.y - r),
            size = androidx.compose.ui.geometry.Size(r * 0.96f, r * 2f),
            style = Stroke(width = w * 0.065f)
        )
    }
}

@Composable
private fun ExternalOpenArrowIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val strokeW = w * 0.12f
        drawLine(tint, Offset(w * 0.25f, h * 0.75f), Offset(w * 0.78f, h * 0.22f), strokeW, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.42f, h * 0.22f), Offset(w * 0.78f, h * 0.22f), strokeW, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.78f, h * 0.22f), Offset(w * 0.78f, h * 0.58f), strokeW, StrokeCap.Round)
    }
}
