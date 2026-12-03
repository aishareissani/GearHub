package org.umn.gearhub.data.sync

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncStatusTest {

    @Test
    fun onlineWithNoPendingOrErrorIsSynced() {
        assertEquals(
            SyncIndicatorState.Synced,
            computeSyncIndicator(isOnline = true, pendingCount = 0, isSyncing = false, lastError = null)
        )
    }

    @Test
    fun syncingTakesPrecedence() {
        assertEquals(
            SyncIndicatorState.Syncing(pendingCount = 2),
            computeSyncIndicator(isOnline = true, pendingCount = 2, isSyncing = true, lastError = "old")
        )
    }

    @Test
    fun offlineWithoutPendingShowsOffline() {
        assertEquals(
            SyncIndicatorState.Offline,
            computeSyncIndicator(isOnline = false, pendingCount = 0, isSyncing = false, lastError = null)
        )
    }

    @Test
    fun offlineWithPendingShowsPendingOffline() {
        assertEquals(
            SyncIndicatorState.Pending(count = 3, isOnline = false),
            computeSyncIndicator(isOnline = false, pendingCount = 3, isSyncing = false, lastError = null)
        )
    }

    @Test
    fun onlineWithPendingShowsPendingOnline() {
        assertEquals(
            SyncIndicatorState.Pending(count = 1, isOnline = true),
            computeSyncIndicator(isOnline = true, pendingCount = 1, isSyncing = false, lastError = null)
        )
    }

    @Test
    fun onlineWithErrorShowsErrorState() {
        assertEquals(
            SyncIndicatorState.Error(message = "Timeout", pendingCount = 2),
            computeSyncIndicator(isOnline = true, pendingCount = 2, isSyncing = false, lastError = "Timeout")
        )
    }
}
