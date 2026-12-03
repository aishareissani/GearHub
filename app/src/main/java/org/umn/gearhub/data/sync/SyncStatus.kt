package org.umn.gearhub.data.sync

sealed interface SyncIndicatorState {
    data object Synced : SyncIndicatorState
    data class Syncing(val pendingCount: Int) : SyncIndicatorState
    data class Pending(val count: Int, val isOnline: Boolean) : SyncIndicatorState
    data object Offline : SyncIndicatorState
    data class Error(val message: String, val pendingCount: Int) : SyncIndicatorState
}

fun computeSyncIndicator(
    isOnline: Boolean,
    pendingCount: Int,
    isSyncing: Boolean,
    lastError: String?
): SyncIndicatorState = when {
    isSyncing -> SyncIndicatorState.Syncing(pendingCount)
    !isOnline && pendingCount > 0 -> SyncIndicatorState.Pending(count = pendingCount, isOnline = false)
    !isOnline -> SyncIndicatorState.Offline
    !lastError.isNullOrBlank() -> SyncIndicatorState.Error(message = lastError, pendingCount = pendingCount)
    pendingCount > 0 -> SyncIndicatorState.Pending(count = pendingCount, isOnline = true)
    else -> SyncIndicatorState.Synced
}
