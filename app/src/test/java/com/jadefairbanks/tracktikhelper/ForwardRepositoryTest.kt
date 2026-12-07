package com.jadefairbanks.tracktikhelper

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jadefairbanks.tracktikhelper.data.db.AppDatabase
import com.jadefairbanks.tracktikhelper.data.db.ForwardStatus
import com.jadefairbanks.tracktikhelper.data.repo.EnqueueResult
import com.jadefairbanks.tracktikhelper.data.repo.ForwardRepository
import com.jadefairbanks.tracktikhelper.domain.CapturedNotification
import com.jadefairbanks.tracktikhelper.domain.DedupePolicy
import com.jadefairbanks.tracktikhelper.domain.EmailFormatter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ForwardRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: ForwardRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        repo = ForwardRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun duplicateKeyAndPostTime_isForwardedOnceAndLoggedAsSkipped() = runTest {
        val now = 1_700_000_000_000L
        val notif = CapturedNotification(
            notificationKey = "0|com.tracktik.shift|42|null|10123",
            title = "Shift Changed",
            body = "Your shift on Fri Jan 22 changed.",
            postTimeMillis = now,
            packageName = "com.tracktik.shift",
            appName = "SHIFT"
        )

        val first = repo.enqueueIfNew(notif, EmailFormatter.DEFAULT_DESTINATION_EMAIL, now)
        val second = repo.enqueueIfNew(notif, EmailFormatter.DEFAULT_DESTINATION_EMAIL, now + 5_000L)

        assertTrue(first is EnqueueResult.Enqueued)
        assertTrue(second is EnqueueResult.Duplicate)
        assertEquals(1, repo.getPendingRecords().size)

        val dup = second as EnqueueResult.Duplicate
        val skippedRecord = repo.getById(dup.recordId)
        assertEquals(ForwardStatus.SKIPPED, skippedRecord?.status)
        assertTrue(skippedRecord?.lastError?.contains("Duplicate") == true)
    }

    @Test
    fun inPlaceUpdateWithBumpedPostTimeAndSameContent_isDeduped() = runTest {
        val now = 1_700_000_000_000L
        val original = CapturedNotification(
            notificationKey = "0|com.tracktik.shift|42|null|10123",
            title = "Schedule Update",
            body = "Your schedule changed",
            postTimeMillis = now,
            packageName = "com.tracktik.shift",
            appName = "SHIFT"
        )
        val inPlaceUpdate = original.copy(postTimeMillis = now + 30_000L)

        val first = repo.enqueueIfNew(original, EmailFormatter.DEFAULT_DESTINATION_EMAIL, now)
        val second = repo.enqueueIfNew(inPlaceUpdate, EmailFormatter.DEFAULT_DESTINATION_EMAIL, now + 30_000L)

        assertTrue(first is EnqueueResult.Enqueued)
        assertTrue(second is EnqueueResult.Duplicate)
        assertEquals(1, repo.getPendingRecords().size)
    }

    @Test
    fun terseNotificationHoursLaterOnSameId_isNotSuppressed() = runTest {
        val now = 1_700_000_000_000L
        val threeHoursLater = now + 3L * 60L * 60L * 1000L
        val firstNotif = CapturedNotification(
            notificationKey = "0|com.tracktik.shift|0|null|10123",
            title = "SHIFT",
            body = "Your schedule changed",
            postTimeMillis = now,
            packageName = "com.tracktik.shift",
            appName = "SHIFT"
        )
        val laterNotif = firstNotif.copy(postTimeMillis = threeHoursLater)

        val first = repo.enqueueIfNew(firstNotif, EmailFormatter.DEFAULT_DESTINATION_EMAIL, now)
        val second = repo.enqueueIfNew(laterNotif, EmailFormatter.DEFAULT_DESTINATION_EMAIL, threeHoursLater)

        assertTrue(first is EnqueueResult.Enqueued)
        assertTrue(second is EnqueueResult.Enqueued)
        assertEquals(2, repo.getPendingRecords().size)
    }

    @Test
    fun dedupeKeyExpiresAfterSevenDays() = runTest {
        val now = 1_700_000_000_000L
        val notif = CapturedNotification(
            notificationKey = "0|com.tracktik.shift|99|null|10123",
            title = "Shift Alert",
            body = "Check your schedule",
            postTimeMillis = now,
            packageName = "com.tracktik.shift",
            appName = "SHIFT"
        )

        assertTrue(repo.enqueueIfNew(notif, EmailFormatter.DEFAULT_DESTINATION_EMAIL, now) is EnqueueResult.Enqueued)
        val day6 = now + 6L * 24L * 60L * 60L * 1000L
        assertTrue(repo.enqueueIfNew(notif, EmailFormatter.DEFAULT_DESTINATION_EMAIL, day6) is EnqueueResult.Duplicate)
        val after7Days = now + DedupePolicy.KEY_POST_TIME_TTL_MS + 1_000L
        assertTrue(repo.enqueueIfNew(notif, EmailFormatter.DEFAULT_DESTINATION_EMAIL, after7Days) is EnqueueResult.Enqueued)
    }

    @Test
    fun recordSkipped_logsReasonAndDiagnosticsWithoutAffectingQueueCounts() = runTest {
        val now = 1_700_000_000_000L
        val skippedId = repo.recordSkipped(
            notificationKey = "0|com.tracktik.shift|5|null|10123",
            title = "",
            body = "",
            postTimeMillis = now,
            packageName = "com.tracktik.shift",
            appName = "SHIFT",
            destinationEmail = EmailFormatter.DEFAULT_DESTINATION_EMAIL,
            reason = "Empty notification (no title, text, or custom layout)",
            diagnosticInfo = "flags=0x10 summary=false extras=[]",
            nowMillis = now
        )

        assertEquals(0, repo.pendingCount.first())
        assertNull(repo.lastSent.first())
        val history = repo.recentHistory.first()
        assertEquals(1, history.size)
        assertEquals(skippedId, history[0].id)
        assertEquals(ForwardStatus.SKIPPED, history[0].status)
        assertEquals("(Empty title)", history[0].title)
        assertEquals("Empty notification (no title, text, or custom layout)", history[0].lastError)
        assertEquals("flags=0x10 summary=false extras=[]", history[0].diagnosticInfo)
    }

    @Test
    fun testEmails_bypassDedupeAndUpdateQueueState() = runTest {
        val now = 1_700_000_000_000L
        val test1 = EmailFormatter.createTestNotification(now, "SHIFT", "com.tracktik.shift")
        val test2 = EmailFormatter.createTestNotification(now, "SHIFT", "com.tracktik.shift")

        val r1 = repo.enqueueIfNew(test1, EmailFormatter.DEFAULT_DESTINATION_EMAIL, now) as EnqueueResult.Enqueued
        val r2 = repo.enqueueIfNew(test2, EmailFormatter.DEFAULT_DESTINATION_EMAIL, now) as EnqueueResult.Enqueued

        assertEquals(2, repo.pendingCount.first())

        repo.markSending(r1.recordId, 1)
        repo.markSent(r1.recordId, now + 500L)
        repo.markFailed(r2.recordId, 1, "Auth expired")

        assertEquals(0, repo.pendingCount.first())
        assertEquals(r1.recordId, repo.lastSent.first()?.id)
        assertEquals(ForwardStatus.FAILED, repo.getById(r2.recordId)?.status)

        repo.retryFailedRecord(r2.recordId)
        assertEquals(1, repo.pendingCount.first())
        assertEquals(ForwardStatus.PENDING, repo.getById(r2.recordId)?.status)
    }
}
