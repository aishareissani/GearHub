package org.umn.gearhub.util

import java.io.File

/**
 * Resolves a persisted image source string into a Coil-compatible model:
 * - HTTP/HTTPS URL -> String
 * - Local file path (offline-queued uploads) -> File
 */
fun resolveGearImageSource(source: String): Any? = when {
    source.startsWith("http://") || source.startsWith("https://") -> source
    source.startsWith("/") -> File(source)
    else -> null
}

fun isLocalFilePath(source: String): Boolean =
    source.startsWith("/") && !source.startsWith("http://") && !source.startsWith("https://")
