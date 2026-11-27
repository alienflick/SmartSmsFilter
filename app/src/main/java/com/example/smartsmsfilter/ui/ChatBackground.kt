package com.example.smartsmsfilter.ui

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import com.example.smartsmsfilter.data.ChatBgStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.sin

private val wallpaperCache = LruCache<String, ImageBitmap>(2)

private fun decodeSampledWallpaper(path: String, maxDim: Int = 1280): ImageBitmap? {
    wallpaperCache.get(path)?.let { return it }
    val f = File(path)
    if (!f.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.absolutePath, bounds)
    var sample = 1
    while ((bounds.outWidth / sample) > maxDim || (bounds.outHeight / sample) > maxDim) {
        sample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeFile(f.absolutePath, opts)?.asImageBitmap()?.also {
        wallpaperCache.put(path, it)
    }
}

@Composable
fun ChatBackgroundLayer(
    bgStyle: ChatBgStyle,
    customBgPath: String?,
    dimAlpha: Float,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val bg = MaterialTheme.colorScheme.background

    when (bgStyle) {
        ChatBgStyle.NONE -> Unit

        ChatBgStyle.CUSTOM_IMAGE -> {
            var bitmap by remember(customBgPath) {
                mutableStateOf(customBgPath?.let { wallpaperCache.get(it) })
            }
            LaunchedEffect(customBgPath) {
                val path = customBgPath
                bitmap = if (path.isNullOrBlank()) null
                else wallpaperCache.get(path) ?: withContext(Dispatchers.IO) {
                    runCatching { decodeSampledWallpaper(path) }.getOrNull()
                }
            }
            Box(modifier) {
                bitmap?.let { img ->
                    Image(
                        bitmap = img,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(Modifier.fillMaxSize().background(bg.copy(alpha = dimAlpha)))
                }
            }
        }

        ChatBgStyle.DOTS -> {
            val dotColor = primary.copy(alpha = 0.10f)
            Box(
                modifier.drawWithCache {
                    val step = 52f
                    val points = ArrayList<Offset>()
                    var row = 0
                    var y = 24f
                    while (y < size.height + step) {
                        val xOffset = if (row % 2 == 0) 0f else step / 2f
                        var x = 16f + xOffset
                        while (x < size.width + step) {
                            points.add(Offset(x, y))
                            x += step
                        }
                        y += step
                        row++
                    }
                    onDrawBehind {
                        for (pt in points) {
                            drawCircle(color = dotColor, radius = 3.2f, center = pt)
                        }
                    }
                }
            )
        }

        ChatBgStyle.WAVES -> {
            val cEven = primary.copy(alpha = 0.08f)
            val cOdd = secondary.copy(alpha = 0.08f)
            Box(
                modifier.drawWithCache {
                    val stroke = Stroke(width = 3f)
                    val waveCount = 7
                    val spacing = size.height / (waveCount + 1)
                    val paths = List(waveCount) { idx ->
                        val i = idx + 1
                        val baseY = i * spacing
                        Path().apply {
                            var x = 0f
                            moveTo(0f, baseY)
                            while (x <= size.width + 24f) {
                                val y = baseY + sin((x / 180f) + i * 0.9f) * 28f
                                lineTo(x, y)
                                x += 24f
                            }
                        } to (if (i % 2 == 0) cEven else cOdd)
                    }
                    onDrawBehind {
                        for ((path, color) in paths) {
                            drawPath(path = path, color = color, style = stroke)
                        }
                    }
                }
            )
        }

        ChatBgStyle.DOODLES -> {
            val c1 = primary.copy(alpha = 0.09f)
            val c2 = secondary.copy(alpha = 0.09f)
            Box(
                modifier.drawWithCache {
                    val stepX = 150f
                    val stepY = 150f
                    val stroke = Stroke(width = 2.5f)
                    val rectSize = Size(44f, 30f)
                    val corner = CornerRadius(12f, 12f)
                    val rects = ArrayList<Offset>()
                    val circles = ArrayList<Offset>()
                    val crosses = ArrayList<Offset>()
                    var row = 0
                    var y = 36f
                    while (y < size.height + stepY) {
                        var col = 0
                        var x = 28f + if (row % 2 == 1) stepX * 0.45f else 0f
                        while (x < size.width + stepX) {
                            when ((row + col) % 3) {
                                0 -> rects.add(Offset(x, y))
                                1 -> circles.add(Offset(x + 20f, y + 16f))
                                else -> crosses.add(Offset(x + 20f, y + 16f))
                            }
                            x += stepX
                            col++
                        }
                        y += stepY
                        row++
                    }
                    onDrawBehind {
                        for (tl in rects) {
                            drawRoundRect(color = c1, topLeft = tl, size = rectSize, cornerRadius = corner, style = stroke)
                        }
                        for (c in circles) {
                            drawCircle(color = c2, radius = 16f, center = c, style = stroke)
                        }
                        for (c in crosses) {
                            drawLine(c1, Offset(c.x - 12f, c.y), Offset(c.x + 12f, c.y), strokeWidth = 2.5f)
                            drawLine(c1, Offset(c.x, c.y - 12f), Offset(c.x, c.y + 12f), strokeWidth = 2.5f)
                        }
                    }
                }
            )
        }

        ChatBgStyle.GRADIENT_GLOW -> {
            Box(
                modifier.drawWithCache {
                    val verticalBrush = Brush.verticalGradient(
                        colors = listOf(primary.copy(alpha = 0.12f), bg, tertiary.copy(alpha = 0.11f))
                    )
                    val center1 = Offset(size.width * 0.85f, size.height * 0.18f)
                    val radius1 = size.minDimension * 0.65f
                    val radial1 = Brush.radialGradient(
                        colors = listOf(primary.copy(alpha = 0.16f), Color.Transparent),
                        center = center1,
                        radius = radius1
                    )
                    val center2 = Offset(size.width * 0.15f, size.height * 0.82f)
                    val radius2 = size.minDimension * 0.60f
                    val radial2 = Brush.radialGradient(
                        colors = listOf(secondary.copy(alpha = 0.14f), Color.Transparent),
                        center = center2,
                        radius = radius2
                    )
                    onDrawBehind {
                        drawRect(brush = verticalBrush)
                        drawCircle(brush = radial1, center = center1, radius = radius1)
                        drawCircle(brush = radial2, center = center2, radius = radius2)
                    }
                }
            )
        }

        ChatBgStyle.STARLIGHT -> {
            val c1 = primary.copy(alpha = 0.14f)
            val c2 = secondary.copy(alpha = 0.10f)
            Box(
                modifier.drawWithCache {
                    val step = 120f
                    val stars = ArrayList<Triple<Offset, Float, Color>>()
                    val dots = ArrayList<Triple<Offset, Float, Color>>()
                    var row = 0
                    var y = 32f
                    while (y < size.height + step) {
                        var col = 0
                        var x = 28f + if (row % 2 == 1) step * 0.5f else 0f
                        while (x < size.width + step) {
                            val r = if ((row + col) % 2 == 0) 8f else 4f
                            val c = if ((row + col) % 3 == 0) c1 else c2
                            if ((row + col) % 2 == 0) {
                                stars.add(Triple(Offset(x, y), r, c))
                            } else {
                                dots.add(Triple(Offset(x, y), r * 0.6f, c))
                            }
                            x += step
                            col++
                        }
                        y += step
                        row++
                    }
                    onDrawBehind {
                        for ((pt, r, c) in stars) {
                            drawLine(c, Offset(pt.x - r, pt.y), Offset(pt.x + r, pt.y), strokeWidth = 2f)
                            drawLine(c, Offset(pt.x, pt.y - r), Offset(pt.x, pt.y + r), strokeWidth = 2f)
                        }
                        for ((pt, r, c) in dots) {
                            drawCircle(c, radius = r, center = pt)
                        }
                    }
                }
            )
        }
    }
}
