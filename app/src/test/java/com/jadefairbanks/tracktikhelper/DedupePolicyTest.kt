package com.jadefairbanks.tracktikhelper

import com.jadefairbanks.tracktikhelper.domain.DedupePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DedupePolicyTest {

    @Test
    fun keyPostTimeTtl_isExactlySevenDays() {
        assertEquals(7L * 24L * 60L * 60L * 1000L, DedupePolicy.KEY_POST_TIME_TTL_MS)
    }

    @Test
    fun keyPostTimeId_matchesSameKeyAndPostTime() {
        val a = DedupePolicy.keyPostTimeId("0|com.tracktik|1|null|100", 1_700_000_000_000L)
        val b = DedupePolicy.keyPostTimeId("0|com.tracktik|1|null|100", 1_700_000_000_000L)
        val c = DedupePolicy.keyPostTimeId("0|com.tracktik|1|null|100", 1_700_000_005_000L)
        assertEquals(a, b)
        assertNotEquals(a, c)
    }

    @Test
    fun inPlaceContentId_normalizesWhitespaceAndDifferentiatesContent() {
        val a = DedupePolicy.inPlaceContentId("key1", "Shift Changed ", " 06:30 Health Clinic")
        val b = DedupePolicy.inPlaceContentId("key1", "Shift Changed", "06:30 Health Clinic")
        val c = DedupePolicy.inPlaceContentId("key1", "Shift Changed", "12:00 BC Ferries")
        assertEquals(a, b)
        assertNotEquals(a, c)
    }
}
