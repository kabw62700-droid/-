package com.example.core

import java.net.URI

object UrlValidator {
    fun isSafeHttpUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase() ?: return false
            (scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun normalizeHttpsUrlOrNull(raw: String): String? {
        val trimmed = raw.trim()
        return if (isSafeHttpUrl(trimmed)) trimmed else null
    }
}
