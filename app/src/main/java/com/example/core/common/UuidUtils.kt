package com.example.core.common

import java.text.Normalizer
import java.util.Locale
import java.util.UUID

object UuidUtils {
    fun newId(): String = UUID.randomUUID().toString()
}

object SlugUtils {
    fun toSlug(input: String): String {
        val normalized = Normalizer.normalize(input.trim(), Normalizer.Form.NFC)
            .lowercase(Locale.ENGLISH)
        return normalized
            .replace(Regex("[^\\p{L}\\p{Nd}\\s-]"), "")
            .replace(Regex("\\s+"), "-")
            .replace(Regex("-+"), "-")
            .trim('-')
            .take(90)
    }
}
