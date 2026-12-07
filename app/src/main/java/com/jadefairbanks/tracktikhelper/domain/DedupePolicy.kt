package com.jadefairbanks.tracktikhelper.domain

import java.security.MessageDigest

/**
 * Deduplication policy for TrackTik notifications (FR5, AC2).
 *
 * 1. Primary key (`kp:<notificationKey>|<postTimeMillis>`): retained for 7 days.
 *    Prevents re-forwarding when the same notification is posted twice or replayed on reconnect.
 * 2. Secondary in-place guard (`kc:<notificationKey>|<sha256(title + NUL + body)>`): retained for
 *    2 minutes. Prevents double-forwarding when TrackTik updates an active notification in place
 *    and bumps postTime with unchanged text, without suppressing a genuinely new terse notification
 *    (e.g. "Your schedule has changed") arriving hours or days later on the same notification ID.
 */
object DedupePolicy {
    const val KEY_POST_TIME_TTL_MS: Long = 7L * 24L * 60L * 60L * 1000L
    const val IN_PLACE_CONTENT_TTL_MS: Long = 2L * 60L * 1000L

    fun keyPostTimeId(notificationKey: String, postTimeMillis: Long): String {
        return "kp:$notificationKey|$postTimeMillis"
    }

    fun inPlaceContentId(notificationKey: String, title: String, body: String): String {
        val hash = sha256Hex("${title.trim()}\u0000${body.trim()}")
        return "kc:$notificationKey|$hash"
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
