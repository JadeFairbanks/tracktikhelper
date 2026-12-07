package com.jadefairbanks.tracktikhelper.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.jadefairbanks.tracktikhelper.TrackTikForwarderApp
import com.jadefairbanks.tracktikhelper.data.prefs.EmailTransport
import com.jadefairbanks.tracktikhelper.email.EmailMessage
import com.jadefairbanks.tracktikhelper.email.SendResult

class ForwardEmailWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as TrackTikForwarderApp
        val repository = app.repository
        val settings = app.preferences.getSettings()
        val pending = repository.getPendingRecords()
        if (pending.isEmpty()) {
            return Result.success()
        }

        val fromAddress = when (settings.emailTransport) {
            EmailTransport.GMAIL_OAUTH -> settings.gmailAccountEmail
            EmailTransport.SMTP_FALLBACK -> settings.smtpUsername
        }

        var needsRetry = false
        for (record in pending) {
            val nextAttempt = record.attemptCount + 1
            repository.markSending(record.id, nextAttempt)

            val result = app.emailSender.send(
                EmailMessage(
                    to = record.destinationEmail,
                    from = fromAddress,
                    subject = record.subject,
                    body = record.emailBody
                )
            )

            when (result) {
                is SendResult.Success -> {
                    repository.markSent(record.id)
                }
                is SendResult.TransientError -> {
                    repository.markRetryPending(record.id, nextAttempt, result.message)
                    needsRetry = true
                    // Stop draining on transient/offline error; WorkManager will retry with backoff.
                    break
                }
                is SendResult.PermanentError -> {
                    repository.markFailed(record.id, nextAttempt, result.message)
                }
            }
        }

        return if (needsRetry) Result.retry() else Result.success()
    }
}
