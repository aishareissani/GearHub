package org.umn.gearhub.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.umn.gearhub.data.model.SyncState

class SyncConflictResolverTest {

    @Test
    fun syncedLocalRowAlwaysAcceptsRemote() {
        val winner = SyncConflictResolver.resolveLww(
            localUpdatedAtMillis = 5_000L,
            remoteUpdatedAtMillis = 1_000L,
            localSyncState = SyncState.SYNCED
        )
        assertEquals(MergeWinner.REMOTE, winner)
    }

    @Test
    fun pendingUpsertWithNewerLocalTimestampWins() {
        val winner = SyncConflictResolver.resolveLww(
            localUpdatedAtMillis = 2_000L,
            remoteUpdatedAtMillis = 1_500L,
            localSyncState = SyncState.PENDING_UPSERT
        )
        assertEquals(MergeWinner.LOCAL, winner)
    }

    @Test
    fun pendingUpsertWithNewerOrEqualRemoteTimestampConvergesToRemote() {
        assertEquals(
            MergeWinner.REMOTE,
            SyncConflictResolver.resolveLww(1_000L, 2_000L, SyncState.PENDING_UPSERT)
        )
        assertEquals(
            MergeWinner.REMOTE,
            SyncConflictResolver.resolveLww(2_000L, 2_000L, SyncState.PENDING_UPSERT)
        )
    }

    @Test
    fun pendingDeleteIsNotResurrectedByOlderOrEqualRemoteRow() {
        assertEquals(
            MergeWinner.LOCAL,
            SyncConflictResolver.resolveLww(3_000L, 2_000L, SyncState.PENDING_DELETE)
        )
        assertEquals(
            MergeWinner.LOCAL,
            SyncConflictResolver.resolveLww(3_000L, 3_000L, SyncState.PENDING_DELETE)
        )
        assertEquals(
            MergeWinner.REMOTE,
            SyncConflictResolver.resolveLww(3_000L, 4_000L, SyncState.PENDING_DELETE)
        )
    }

    @Test
    fun deleteActionUsesTombstoneOnlyWhenRowExistsOnServer() {
        assertEquals(DeleteAction.MARK_TOMBSTONE, SyncConflictResolver.deleteAction(serverId = 42))
        assertEquals(DeleteAction.HARD_DELETE_LOCAL, SyncConflictResolver.deleteAction(serverId = null))
    }

    @Test
    fun planPushMapsSyncStatesCorrectly() {
        assertEquals(PushOperation.SKIP, SyncConflictResolver.planPush(SyncState.SYNCED, 1, false))
        assertEquals(PushOperation.UPSERT, SyncConflictResolver.planPush(SyncState.PENDING_UPSERT, null, false))
        assertEquals(PushOperation.UPSERT, SyncConflictResolver.planPush(SyncState.PENDING_UPSERT, 7, false))
        assertEquals(PushOperation.DELETE_REMOTE, SyncConflictResolver.planPush(SyncState.PENDING_DELETE, 7, true))
        assertEquals(PushOperation.PURGE_LOCAL_ONLY, SyncConflictResolver.planPush(SyncState.PENDING_DELETE, null, true))
    }

    @Test
    fun shouldDeleteSyncedLocalRowOnlyWhenSyncedAndMissingRemotely() {
        assertTrue(SyncConflictResolver.shouldDeleteSyncedLocalRow(SyncState.SYNCED, existsInRemote = false))
        assertFalse(SyncConflictResolver.shouldDeleteSyncedLocalRow(SyncState.SYNCED, existsInRemote = true))
        assertFalse(SyncConflictResolver.shouldDeleteSyncedLocalRow(SyncState.PENDING_UPSERT, existsInRemote = false))
        assertFalse(SyncConflictResolver.shouldDeleteSyncedLocalRow(SyncState.PENDING_DELETE, existsInRemote = false))
    }

    @Test
    fun isoTimestampRoundTripsAndHandlesOffsetFormat() {
        val millis = 1_764_756_000_000L
        val formatted = SyncConflictResolver.formatIsoInstant(millis)
        assertEquals(millis, SyncConflictResolver.parseIsoInstantMillis(formatted))
        assertTrue(SyncConflictResolver.parseIsoInstantMillis("2026-12-03T10:00:00+00:00") > 0L)
        assertEquals(0L, SyncConflictResolver.parseIsoInstantMillis(null))
        assertEquals(0L, SyncConflictResolver.parseIsoInstantMillis("invalid"))
    }

    @Test
    fun fallbackClientIdIsDeterministicPerEntityAndId() {
        val a = SyncConflictResolver.fallbackClientId("gear", 10)
        val b = SyncConflictResolver.fallbackClientId("gear", 10)
        val c = SyncConflictResolver.fallbackClientId("rental", 10)
        assertEquals(a, b)
        assertTrue(a != c)
    }

    @Test
    fun isPermanentRentalRejection_matchesBusinessErrorsAndIgnoresTransientNetworkErrors() {
        assertTrue(SyncConflictResolver.isPermanentRentalRejection("Gear sudah dibooking pada tanggal tersebut"))
        assertTrue(SyncConflictResolver.isPermanentRentalRejection("Kamu tidak bisa menyewa gear milikmu sendiri"))
        assertTrue(SyncConflictResolver.isPermanentRentalRejection("Tanggal sewa di luar jadwal ketersediaan gear"))
        assertTrue(SyncConflictResolver.isPermanentRentalRejection("Transisi status sewa dari MENUNGGU ke SELESAI tidak diizinkan"))
        assertTrue(SyncConflictResolver.isPermanentRentalRejection("Sewa yang sedang berlangsung hanya bisa ditandai selesai"))
        assertTrue(SyncConflictResolver.isPermanentRentalRejection("Saldo GearHub tidak cukup untuk menyewa gear ini"))
        assertTrue(SyncConflictResolver.isPermanentRentalRejection("Sewa ini tidak dalam status menunggu pengambilan"))
        assertFalse(SyncConflictResolver.isPermanentRentalRejection("Unable to resolve host"))
        assertFalse(SyncConflictResolver.isPermanentRentalRejection("SocketTimeoutException"))
        assertFalse(SyncConflictResolver.isPermanentRentalRejection(null))
    }
}
