package org.umn.gearhub.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.TimeSource
import org.umn.gearhub.data.sync.SyncIndicatorState

private const val MIN_REFRESH_MILLIS = 800L
private const val MAX_REFRESH_MILLIS = 10_000L
private const val SYNC_START_TIMEOUT_MILLIS = 1_500L

/**
 * Empty-state wrapper for content inside [GearHubRefreshBox]: a non-scrolling view never receives
 * the pull gesture, so it is placed in a full-height lazy list item that keeps it centered.
 */
@Composable
fun RefreshableEmptyState(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    LazyColumn(modifier.fillMaxSize()) {
        item {
            Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) { content() }
        }
    }
}

/** True once a pull-to-refresh spinner can stop: the sync worker is no longer running. */
internal fun isRefreshSettled(state: SyncIndicatorState): Boolean = state !is SyncIndicatorState.Syncing

/**
 * Pull-down-to-refresh wrapper. Pulling calls [onRefresh] (enqueue a sync) and keeps the
 * spinner visible for at least [MIN_REFRESH_MILLIS], then until [syncState] leaves Syncing
 * or [MAX_REFRESH_MILLIS] passes. Content must be scrollable for the gesture to register.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GearHubRefreshBox(
    syncState: SyncIndicatorState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    var isRefreshing by rememberSaveable { mutableStateOf(false) }
    val currentSyncState by rememberUpdatedState(syncState)
    val pullState = rememberPullToRefreshState()

    LaunchedEffect(isRefreshing) {
        if (!isRefreshing) return@LaunchedEffect
        val started = TimeSource.Monotonic.markNow()
        // enqueueSync flips the state to Syncing asynchronously; wait for it before waiting for the end.
        withTimeoutOrNull(SYNC_START_TIMEOUT_MILLIS) {
            snapshotFlow { currentSyncState }.first { !isRefreshSettled(it) }
        }
        withTimeoutOrNull(MAX_REFRESH_MILLIS) {
            snapshotFlow { currentSyncState }.first(::isRefreshSettled)
        }
        val remaining = MIN_REFRESH_MILLIS - started.elapsedNow().inWholeMilliseconds
        if (remaining > 0) delay(remaining)
        isRefreshing = false
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            isRefreshing = true
            onRefresh()
        },
        modifier = modifier,
        state = pullState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = MaterialTheme.colorScheme.surface,
                color = MaterialTheme.colorScheme.primary
            )
        },
        content = content
    )
}
