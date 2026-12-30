package de.maulmann.cardcollection.dto

import java.time.Instant

data class SyncedFileStatus(
    val code: String,
    val filename: String,
    val syncedFile: String,
    val cardCount: Int,
    val fileSizeBytes: Long
)

data class SyncStatusResponse(
    val status: String,
    val syncedFile: String,
    val exists: Boolean,
    val fileSizeBytes: Long,
    val cardCount: Int,
    val timestamp: Instant = Instant.now(),
    val files: List<SyncedFileStatus> = emptyList()
)
