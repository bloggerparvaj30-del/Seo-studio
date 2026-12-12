package com.example.domain.tools

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.example.domain.model.Article
import com.example.domain.model.ImageInspectionItem
import com.example.domain.model.ImageSeoReport
import dagger.hilt.android.qualifiers.ApplicationContext
import org.jsoup.Jsoup
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ImageSeoAnalyzer @Inject constructor(
    @ApplicationContext private val context: Context
) {

    fun analyzeArticleImages(article: Article): ImageSeoReport {
        val doc = Jsoup.parseBodyFragment(article.htmlContent)
        val items = mutableListOf<ImageInspectionItem>()

        if (article.featuredImageUri.isNotBlank()) {
            items.add(
                inspectImage(
                    src = article.featuredImageUri,
                    alt = article.featuredImageAlt,
                    isFeatured = true
                )
            )
        }

        doc.select("img").forEach { img ->
            val src = img.attr("src").trim()
            val alt = img.attr("alt").trim()
            items.add(inspectImage(src = src, alt = alt, isFeatured = false))
        }

        return ImageSeoReport(
            totalImages = items.size,
            missingAltCount = items.count { !it.hasAlt },
            items = items
        )
    }

    fun inspectImage(src: String, alt: String, isFeatured: Boolean = false): ImageInspectionItem {
        val hasAlt = alt.isNotBlank()
        val format = detectFormat(src)
        val validLink = isLinkValidFormat(src)
        val filenameNote = analyzeFilename(src)
        var widthPx: Int? = null
        var heightPx: Int? = null
        var fileSizeBytes: Long? = null

        if (src.startsWith("content://") || src.startsWith("file://")) {
            val uri = runCatching { Uri.parse(src) }.getOrNull()
            if (uri != null) {
                fileSizeBytes = queryUriSize(uri)
                if (format != "SVG") {
                    val dims = decodeLocalDimensions(uri)
                    widthPx = dims?.first
                    heightPx = dims?.second
                }
            }
        }

        val recommendations = buildList {
            if (!hasAlt) {
                add(if (isFeatured) "Add descriptive ALT text for the featured image." else "Add an alt=\"...\" attribute describing this image.")
            } else if (alt.length < 10) {
                add("ALT text is very short; describe the subject clearly.")
            }
            if (!validLink) {
                add("Image source is not a valid HTTPS URL or local content URI.")
            }
            if (filenameNote.startsWith("Generic")) {
                add("Rename image filename to be descriptive (e.g., bengali-seo-checklist.webp) before uploading.")
            }
            if (fileSizeBytes != null && fileSizeBytes > 250_000L) {
                add("Image size (${fileSizeBytes / 1024} KB) is large; consider compressing or converting to WebP without altering original automatically.")
            }
            if (format == "JPEG" || format == "PNG") {
                add("WebP format can reduce payload size compared to $format for faster mobile loading.")
            }
            if (format == "SVG") {
                add("SVG detected: ensure inline or sanitized delivery since some blog themes restrict untrusted SVG uploads.")
            }
        }

        return ImageInspectionItem(
            src = src,
            altText = alt,
            hasAlt = hasAlt,
            filenameQualityNote = filenameNote,
            format = format,
            widthPx = widthPx,
            heightPx = heightPx,
            fileSizeBytes = fileSizeBytes,
            isLinkValidFormat = validLink,
            recommendations = recommendations
        )
    }

    private fun detectFormat(src: String): String {
        val lower = src.lowercase(Locale.ENGLISH).substringBefore('?')
        return when {
            lower.endsWith(".webp") -> "WebP"
            lower.endsWith(".png") -> "PNG"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "JPEG"
            lower.endsWith(".svg") -> "SVG"
            src.startsWith("content://") -> {
                val mime = runCatching { context.contentResolver.getType(Uri.parse(src)) }.getOrNull().orEmpty()
                when {
                    mime.contains("webp") -> "WebP"
                    mime.contains("png") -> "PNG"
                    mime.contains("jpeg") || mime.contains("jpg") -> "JPEG"
                    mime.contains("svg") -> "SVG"
                    else -> "LOCAL_IMAGE"
                }
            }
            else -> "UNKNOWN"
        }
    }

    private fun isLinkValidFormat(src: String): Boolean {
        return src.startsWith("https://") || src.startsWith("content://") || src.startsWith("file://")
    }

    private fun analyzeFilename(src: String): String {
        val name = src.substringAfterLast('/').substringBefore('?').lowercase(Locale.ENGLISH)
        return when {
            name.isBlank() -> "No filename detected"
            Regex("^(img|image|photo|pic|screenshot|dsc|pxl)[-_]?\\d+.*").matches(name) ->
                "Generic camera/screenshot filename ($name)"
            name.contains(" ") -> "Filename contains spaces ($name)"
            else -> "Descriptive filename ($name)"
        }
    }

    private fun queryUriSize(uri: Uri): Long? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else null
            } else null
        }
    }.getOrNull()

    private fun decodeLocalDimensions(uri: Uri): Pair<Int, Int>? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeStream(stream, null, options)
            if (options.outWidth > 0 && options.outHeight > 0) {
                options.outWidth to options.outHeight
            } else null
        }
    }.getOrNull()
}
