package com.jcmr5720.mel.ui.gallery

import com.jcmr5720.mel.media.GalleryFile
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class GalleryGroupingTest {
    @Test fun groupsAndSortsByActualDate() {
        val zone = ZoneId.of("America/Bogota")
        val today = LocalDate.of(2026, 12, 7)
        val first = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val photo = GalleryFile("a.jpg", 10, "image/jpeg", first)
        val video = GalleryFile("b.mp4", 20, "video/mp4", first - 1000, 18000)
        assertEquals(listOf("Hoy", "Ayer"), groupGallery(listOf(video, photo), true, today, zone).map { it.first })
        assertEquals(listOf("Ayer", "Hoy"), groupGallery(listOf(video, photo), false, today, zone).map { it.first })
        assertEquals("0:18", durationLabel(video.durationMillis!!))
        assertEquals("1:00:01", durationLabel(3601000))
    }

    @Test fun legacyNamesFallbackButUnknownNeverInventsDate() {
        val legacy = GalleryFile("IMG_1796660000000.jpg", 20, "image/jpeg")
        assertEquals(1796660000000L, legacy.effectiveDateMillis!!)
        assertEquals("Sin fecha", groupGallery(listOf(GalleryFile("unknown.jpg", 1, "image/jpeg")), true).single().first)
    }
}
