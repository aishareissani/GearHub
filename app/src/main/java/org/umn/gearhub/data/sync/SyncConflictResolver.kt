package org.umn.gearhub.data.sync

import org.umn.gearhub.data.model.SyncState
import java.time.Instant
import java.time.OffsetDateTime

enum class MergeWinner {
    LOCAL,
    REMOTE
}

enum class DeleteAction {
    /** Row exists on server: keep soft-deleted tombstone locally until remote delete syncs. */
    MARK_TOMBSTONE,

    /** Row was created offline and never synced to server: remove immediately from local DB. */
    HARD_DELETE_LOCAL
}

enum class PushOperation {
    UPSERT,
    DELETE_REMOTE,
    PURGE_LOCAL_ONLY,
    SKIP
}

/**
 * Pure conflict-resolution and pending-operation planning rules for offline-first sync.
 *
 * Strategy:
 * - Last-Write-Wins (LWW) by `updated_at` epoch milliseconds.
 * - Pending local deletes (tombstones) are never resurrected by stale remote rows.
 * - Unsynced rows without a server ID are hard-deleted locally without touching remote.
 */
object SyncConflictResolver {

    fun resolveLww(
        localUpdatedAtMillis: Long,
        remoteUpdatedAtMillis: Long,
        localSyncState: SyncState
    ): MergeWinner {
        if (localSyncState == SyncState.SYNCED) return MergeWinner.REMOTE
        if (localSyncState == SyncState.PENDING_DELETE) {
            // Preserve local delete intent unless a strictly newer remote update supersedes it.
            return if (remoteUpdatedAtMillis > localUpdatedAtMillis) MergeWinner.REMOTE else MergeWinner.LOCAL
        }
        return if (localUpdatedAtMillis > remoteUpdatedAtMillis) MergeWinner.LOCAL else MergeWinner.REMOTE
    }

    fun deleteAction(serverId: Int?): DeleteAction =
        if (serverId != null) DeleteAction.MARK_TOMBSTONE else DeleteAction.HARD_DELETE_LOCAL

    fun planPush(syncState: SyncState, serverId: Int?, deleted: Boolean): PushOperation = when (syncState) {
        SyncState.SYNCED -> PushOperation.SKIP
        SyncState.PENDING_UPSERT -> PushOperation.UPSERT
        SyncState.PENDING_DELETE -> when {
            serverId != null -> PushOperation.DELETE_REMOTE
            deleted -> PushOperation.PURGE_LOCAL_ONLY
            else -> PushOperation.SKIP
        }
    }

    fun shouldDeleteSyncedLocalRow(
        localSyncState: SyncState,
        existsInRemote: Boolean
    ): Boolean = localSyncState == SyncState.SYNCED && !existsInRemote

    /**
     * Identifies deterministic server-side business rejections (booking overlap, self-rental,
     * out-of-window dates, illegal state transition) where retrying will never succeed and a local
     * compensating action is required instead.
     */
    fun isPermanentRentalRejection(errorMessage: String?): Boolean {
        if (errorMessage.isNullOrBlank()) return false
        val lower = errorMessage.lowercase()
        return PERMANENT_REJECTION_PATTERNS.any { lower.contains(it) }
    }

    private val PERMANENT_REJECTION_PATTERNS = listOf(
        "sudah dibooking",
        "milikmu sendiri",
        "di luar jadwal ketersediaan",
        "gear tidak ditemukan",
        "transisi status sewa",
        "hanya bisa ditandai selesai",
        "tidak bisa diubah",
        "saldo gearhub tidak cukup",
        "tidak dalam status menunggu pengambilan"
    )

    fun parseIsoInstantMillis(isoTimestamp: String?): Long {
        if (isoTimestamp.isNullOrBlank()) return 0L
        return runCatching { Instant.parse(isoTimestamp).toEpochMilli() }
            .recoverCatching { OffsetDateTime.parse(isoTimestamp).toInstant().toEpochMilli() }
            .getOrDefault(0L)
    }

    fun formatIsoInstant(millis: Long): String = Instant.ofEpochMilli(millis).toString()

    fun fallbackClientId(entityPrefix: String, serverId: Int): String =
        java.util.UUID.nameUUIDFromBytes("$entityPrefix-$serverId".toByteArray()).toString()
}
