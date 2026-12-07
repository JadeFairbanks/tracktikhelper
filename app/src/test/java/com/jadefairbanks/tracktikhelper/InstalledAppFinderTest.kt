package com.jadefairbanks.tracktikhelper

import com.jadefairbanks.tracktikhelper.domain.InstalledAppFinder
import com.jadefairbanks.tracktikhelper.domain.InstalledAppInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstalledAppFinderTest {

    @Test
    fun isTrackTikCandidate_matchesPackageOrAppNameCaseInsensitively() {
        assertTrue(InstalledAppFinder.isTrackTikCandidate("com.tracktik.guardtour", "GuardTour"))
        assertTrue(InstalledAppFinder.isTrackTikCandidate("com.example.shiftapp", "TrackTik Shift"))
        assertTrue(InstalledAppFinder.isTrackTikCandidate("com.vendor.TRACKTIK.mobile", "Mobile"))
        assertFalse(InstalledAppFinder.isTrackTikCandidate("com.google.android.gm", "Gmail"))
    }

    @Test
    fun rankCandidates_placesTrackTikMatchesFirstThenAlphabetical() {
        val apps = listOf(
            InstalledAppInfo("com.alpha.app", "Alpha", false),
            InstalledAppInfo("com.tracktik.shift", "TrackTik Shift", true),
            InstalledAppInfo("com.beta.app", "Beta", false),
            InstalledAppInfo("com.tracktik.guard", "GuardTour TrackTik", true)
        )

        val ranked = InstalledAppFinder.rankCandidates(apps)
        assertEquals(
            listOf(
                "com.tracktik.guard",
                "com.tracktik.shift",
                "com.alpha.app",
                "com.beta.app"
            ),
            ranked.map { it.packageName }
        )
    }
}
