package com.jadefairbanks.tracktikhelper.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "dedupe_entries")
data class DedupeEntryEntity(
    @PrimaryKey
    val dedupeId: String,
    val expiresAtMillis: Long
)
