package org.umn.gearhub.ui.screens.addgear

import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class SpecRow(val name: String, val desc: String)

internal const val DAY_MS = 86_400_000L
internal val DateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale("id", "ID"))