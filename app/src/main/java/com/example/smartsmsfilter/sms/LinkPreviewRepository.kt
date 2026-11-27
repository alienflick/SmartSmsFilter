package com.example.smartsmsfilter.sms

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class LinkPreview(
    val url: String,
    val host: String,
    val title: String?,
    val description: String?,
    val siteName: String?,
    val imagePath: String?,
    val fetched: Boolean,
    val faviconPath: String? = null
)

object LinkPreviewRepository {
    private val cache = LruCache<String, LinkPreview>(100)

    private val metaTagRegex = Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val linkTagRegex = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val titleTagRegex = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val attrPropRegex = Regex("(?:property|name)\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val attrContentRegex = Regex("content\\s*=\\s*[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE)
    private val attrRelRegex = Regex("rel\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val attrHrefRegex = Regex("href\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val numericEntityRegex = Regex("&#(x?[0-9a-fA-F]+);")

    private val genericSubdomains = setOf("www", "m", "mobile", "l", "app", "my", "shop", "go", "link", "dl", "s")

    fun cached(url: String): LinkPreview? = cache.get(url)

    suspend fun cachedOrDisk(context: Context, rawUrl: String): LinkPreview? {
        cache.get(rawUrl)?.let { return it }
        return withContext(Dispatchers.IO) {
            loadDiskMeta(context.applicationContext, rawUrl)?.also { cache.put(rawUrl, it) }
        }
    }

    fun offlinePreview(rawUrl: String): LinkPreview {
        val parsed = runCatching { Uri.parse(rawUrl) }.getOrNull()
        val host = parsed?.host?.removePrefix("www.")?.takeIf { it.isNotBlank() } ?: rawUrl
        return LinkPreview(
            url = rawUrl,
            host = host,
            title = null,
            description = null,
            siteName = null,
            imagePath = null,
            fetched = false,
            faviconPath = null
        )
    }

    internal fun prettyHostTitle(host: String): String {
        val parts = host.lowercase().split('.').filter { it.isNotBlank() }
        if (parts.isEmpty()) return host
        val core = parts.firstOrNull { !genericSubdomains.contains(it) && it.length > 1 }
            ?: parts.first()
        return core.replace('-', ' ')
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { w -> w.replaceFirstChar { it.uppercaseChar() } }
            .ifBlank { host }
    }

    suspend fun fetchPreview(context: Context, rawUrl: String): LinkPreview = withContext(Dispatchers.IO) {
        cache.get(rawUrl)?.let { return@withContext it }
        val app = context.applicationContext
        loadDiskMeta(app, rawUrl)?.let { disk ->
            cache.put(rawUrl, disk)
            return@withContext disk
        }

        val fallback = offlinePreview(rawUrl)
        val result = runCatching {
            val (conn, finalUrl) = openConnectionFollowingRedirects(rawUrl)
            val code = conn.responseCode
            if (code !in 200..399) {
                conn.disconnect()
                return@runCatching fallback.copy(fetched = true)
            }
            val ctype = conn.contentType.orEmpty()
            if (ctype.isNotBlank() && !ctype.contains("html", ignoreCase = true) && !ctype.contains("xml", ignoreCase = true)) {
                conn.disconnect()
                return@runCatching fallback.copy(fetched = true)
            }
            val html = conn.inputStream.use { stream ->
                val buf = ByteArray(4096)
                val out = ByteArrayOutputStream()
                var total = 0
                while (total < 131_072) {
                    val n = stream.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    total += n
                }
                out.toString("UTF-8")
            }
            conn.disconnect()

            var ogTitle: String? = null
            var ogDesc: String? = null
            var ogSite: String? = null
            var ogImage: String? = null
            var iconHref: String? = null

            for (m in metaTagRegex.findAll(html)) {
                val tag = m.value
                val prop = attrPropRegex.find(tag)?.groupValues?.getOrNull(1)?.lowercase() ?: continue
                val content = attrContentRegex.find(tag)?.groupValues?.getOrNull(1)?.let { decodeHtml(it).trim() }
                    ?.takeIf { it.isNotBlank() } ?: continue
                when (prop) {
                    "og:title", "twitter:title" -> if (ogTitle == null) ogTitle = content
                    "og:description", "twitter:description", "description" -> if (ogDesc == null) ogDesc = content
                    "og:site_name" -> if (ogSite == null) ogSite = content
                    "og:image", "og:image:secure_url", "twitter:image", "twitter:image:src" -> if (ogImage == null) ogImage = content
                }
            }

            for (m in linkTagRegex.findAll(html)) {
                val tag = m.value
                val rel = attrRelRegex.find(tag)?.groupValues?.getOrNull(1)?.lowercase() ?: continue
                val href = attrHrefRegex.find(tag)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() } ?: continue
                if (rel.contains("apple-touch-icon")) {
                    iconHref = href
                    break
                }
                if (rel.contains("icon") && iconHref == null) {
                    iconHref = href
                }
            }

            if (ogTitle == null) {
                ogTitle = titleTagRegex.find(html)?.groupValues?.getOrNull(1)
                    ?.let { decodeHtml(it).replace(Regex("\\s+"), " ").trim() }
                    ?.takeIf { it.isNotBlank() }
            }

            val parsedFinal = runCatching { Uri.parse(finalUrl) }.getOrNull()
            val finalHost = parsedFinal?.host?.removePrefix("www.")?.takeIf { it.isNotBlank() } ?: fallback.host
            val resolvedImg = ogImage?.let { resolveUrl(finalUrl, it) }
            val imgPath = resolvedImg?.let { downloadImage(app, "img", rawUrl, it, maxDim = 560) }

            val resolvedIcon = iconHref?.let { resolveUrl(finalUrl, it) }
                ?: parsedFinal?.scheme?.let { scheme ->
                    parsedFinal.authority?.let { auth -> "$scheme://$auth/favicon.ico" }
                }
            val favPath = resolvedIcon?.let { downloadImage(app, "fav", rawUrl, it, maxDim = 128) }

            LinkPreview(
                url = rawUrl,
                host = finalHost,
                title = ogTitle?.take(140),
                description = ogDesc?.take(220),
                siteName = ogSite?.take(60),
                imagePath = imgPath,
                fetched = true,
                faviconPath = favPath
            )
        }.getOrDefault(fallback.copy(fetched = true))

        cache.put(rawUrl, result)
        if (result.title != null || result.description != null || result.imagePath != null || result.faviconPath != null) {
            saveDiskMeta(app, rawUrl, result)
        }
        result
    }

    private fun openConnectionFollowingRedirects(startUrl: String, maxHops: Int = 4): Pair<HttpURLConnection, String> {
        var currentUrl = startUrl
        for (hop in 0..maxHops) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5500
                readTimeout = 5500
                instanceFollowRedirects = false
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                )
                setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                setRequestProperty("Accept-Language", "fa-IR,fa;q=0.9,en-US;q=0.8,en;q=0.7")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) return openTerminalConnection(currentUrl)
                currentUrl = URL(URL(currentUrl), loc).toString()
            } else {
                return conn to currentUrl
            }
        }
        return openTerminalConnection(currentUrl)
    }

    private fun openTerminalConnection(url: String): Pair<HttpURLConnection, String> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5500
            readTimeout = 5500
            instanceFollowRedirects = true
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
            )
        }
        return conn to url
    }

    private fun resolveUrl(baseUrl: String, ref: String): String? = runCatching {
        URL(URL(baseUrl), ref).toString()
    }.getOrNull()

    private fun downloadImage(
        context: Context,
        kind: String,
        keyUrl: String,
        imgUrl: String,
        maxDim: Int
    ): String? = runCatching {
        val hash = keyUrl.hashCode()
        val ext = if (kind == "fav") "png" else "jpg"
        val outFile = File(context.cacheDir, "link_${kind}_$hash.$ext")
        if (outFile.exists() && outFile.length() > 0) return outFile.absolutePath
        val (conn, _) = openConnectionFollowingRedirects(imgUrl, maxHops = 3)
        if (conn.responseCode !in 200..299) {
            conn.disconnect()
            return null
        }
        val bytes = conn.inputStream.use { stream ->
            val buf = ByteArray(4096)
            val out = ByteArrayOutputStream()
            var total = 0
            while (total < 655_360) {
                val n = stream.read(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
                total += n
            }
            out.toByteArray()
        }
        conn.disconnect()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        val format = if (kind == "fav") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val quality = if (kind == "fav") 100 else 85
        FileOutputStream(outFile).use { bmp.compress(format, quality, it) }
        bmp.recycle()
        outFile.absolutePath
    }.getOrNull()

    private fun loadDiskMeta(context: Context, rawUrl: String): LinkPreview? = runCatching {
        val file = File(context.cacheDir, "link_meta_${rawUrl.hashCode()}.txt")
        if (!file.exists()) return null
        // Refresh cached previews older than 7 days
        if (System.currentTimeMillis() - file.lastModified() > 7L * 86_400_000L) return null
        val lines = file.readLines(Charsets.UTF_8)
        if (lines.size < 7 || lines[0] != rawUrl) return null
        val img = lines[5].takeIf { it.isNotBlank() && File(it).exists() }
        val fav = lines[6].takeIf { it.isNotBlank() && File(it).exists() }
        LinkPreview(
            url = rawUrl,
            host = lines[1].ifBlank { offlinePreview(rawUrl).host },
            title = lines[2].takeIf { it.isNotBlank() },
            description = lines[3].takeIf { it.isNotBlank() },
            siteName = lines[4].takeIf { it.isNotBlank() },
            imagePath = img,
            fetched = true,
            faviconPath = fav
        )
    }.getOrNull()

    private fun saveDiskMeta(context: Context, rawUrl: String, p: LinkPreview) {
        runCatching {
            val file = File(context.cacheDir, "link_meta_${rawUrl.hashCode()}.txt")
            val content = listOf(
                p.url.replace('\n', ' '),
                p.host.replace('\n', ' '),
                p.title.orEmpty().replace('\n', ' '),
                p.description.orEmpty().replace('\n', ' '),
                p.siteName.orEmpty().replace('\n', ' '),
                p.imagePath.orEmpty(),
                p.faviconPath.orEmpty()
            ).joinToString("\n")
            file.writeText(content, Charsets.UTF_8)
        }
    }

    internal fun decodeHtml(s: String): String {
        val base = s.replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&zwnj;", "\u200C")
            .replace("&ndash;", "–")
            .replace("&mdash;", "—")
            .replace("&laquo;", "«")
            .replace("&raquo;", "»")
        return numericEntityRegex.replace(base) { m ->
            val raw = m.groupValues[1]
            val code = if (raw.startsWith("x", ignoreCase = true)) {
                raw.substring(1).toIntOrNull(16)
            } else {
                raw.toIntOrNull()
            }
            if (code != null && code in 1..0x10FFFF) {
                String(Character.toChars(code))
            } else {
                m.value
            }
        }
    }
}
