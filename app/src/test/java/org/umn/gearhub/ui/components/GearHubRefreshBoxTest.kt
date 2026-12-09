package org.umn.gearhub.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.umn.gearhub.data.sync.SyncIndicatorState

class GearHubRefreshBoxTest {

    @Test
    fun spinnerKeepsRunningWhileSyncing() {
        assertFalse(isRefreshSettled(SyncIndicatorState.Syncing(pendingCount = 2)))
    }

    @Test
    fun spinnerStopsOnceSyncFinishesOrCannotRun() {
        assertTrue(isRefreshSettled(SyncIndicatorState.Synced))
        assertTrue(isRefreshSettled(SyncIndicatorState.Offline))
        assertTrue(isRefreshSettled(SyncIndicatorState.Pending(count = 1, isOnline = false)))
        assertTrue(isRefreshSettled(SyncIndicatorState.Error(message = "x", pendingCount = 1)))
    }
}
