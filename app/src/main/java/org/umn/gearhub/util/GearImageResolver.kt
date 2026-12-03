package org.umn.gearhub.util

import org.umn.gearhub.R
import java.io.File

/**
 * Resolves a persisted image source string into a Coil-compatible model:
 * - HTTP/HTTPS URL -> String
 * - Local file path (offline-queued uploads) -> File
 * - Seeded drawable resource name -> Int resource ID
 */
fun resolveGearImageSource(source: String): Any? = when {
    source.startsWith("http://") || source.startsWith("https://") -> source
    source.startsWith("/") -> File(source)
    else -> runCatching { R.drawable::class.java.getField(source).getInt(null) }.getOrNull()
}

fun isLocalFilePath(source: String): Boolean =
    source.startsWith("/") && !source.startsWith("http://") && !source.startsWith("https://")
