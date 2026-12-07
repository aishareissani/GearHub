package org.umn.gearhub.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.umn.gearhub.data.sync.SyncIndicatorState

class SkeletonTest {

    @Test
    fun firstFrameBeforeDataArrivesIsLoading() {
        assertTrue(isStillLoading(isLoading = true, syncState = SyncIndicatorState.Synced))
    }

    @Test
    fun runningSyncIsLoading() {
        assertTrue(isStillLoading(isLoading = false, syncState = SyncIndicatorState.Syncing(pendingCount = 0)))
    }

    @Test
    fun syncedWithDataLoadedIsNotLoading() {
        assertFalse(isStillLoading(isLoading = false, syncState = SyncIndicatorState.Synced))
    }

    @Test
    fun offlineAfterLoadShowsEmptyStateNotSkeleton() {
        assertFalse(isStillLoading(isLoading = false, syncState = SyncIndicatorState.Offline))
    }
}
