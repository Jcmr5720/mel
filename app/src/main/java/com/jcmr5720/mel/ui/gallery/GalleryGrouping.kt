package com.jcmr5720.mel.ui.gallery

import com.jcmr5720.mel.media.GalleryFile
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun groupGallery(files: List<GalleryFile>, newestFirst: Boolean, today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault()): List<Pair<String, List<GalleryFile>>> {
    val sorted = if (newestFirst) files.sortedByDescending { it.effectiveDateMillis ?: Long.MIN_VALUE }
        else files.sortedBy { it.effectiveDateMillis ?: Long.MAX_VALUE }
    return sorted.groupBy { file ->
        file.effectiveDateMillis?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
    }.map { (date, entries) ->
        val label = when (date) {
            null -> "Sin fecha"
            today -> "Hoy"
            today.minusDays(1) -> "Ayer"
            else -> date.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("es-CO")))
        }
        label to entries
    }
}

internal fun durationLabel(millis: Long): String {
    val seconds = millis / 1000
    return if (seconds >= 3600) "%d:%02d:%02d".format(Locale.ROOT, seconds/3600, seconds/60%60, seconds%60)
    else "%d:%02d".format(Locale.ROOT, seconds/60, seconds%60)
}
