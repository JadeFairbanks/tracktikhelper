package com.jadefairbanks.tracktikhelper.email

data class EmailMessage(
    val to: String,
    val from: String?,
    val subject: String,
    val body: String
)

sealed interface SendResult {
    data object Success : SendResult
    data class TransientError(val message: String) : SendResult
    data class PermanentError(val message: String) : SendResult
}

interface EmailSender {
    suspend fun send(message: EmailMessage): SendResult
}
