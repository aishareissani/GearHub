package org.umn.gearhub.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.umn.gearhub.data.local.GearDao
import org.umn.gearhub.data.local.RentalDao
import java.util.concurrent.TimeUnit

interface SyncScheduler {
    val syncIndicatorState: StateFlow<SyncIndicatorState>
    val isOnline: StateFlow<Boolean>
    fun enqueueSync()
}

class SyncManager(
    context: Context,
    gearDao: GearDao,
    rentalDao: RentalDao,
    private val connectivityObserver: ConnectivityObserver,
    scope: CoroutineScope
) : SyncScheduler {

    private val workManager = WorkManager.getInstance(context.applicationContext)

    private val isSyncing = MutableStateFlow(false)
    private val lastError = MutableStateFlow<String?>(null)

    override val isOnline: StateFlow<Boolean> = connectivityObserver.isOnline

    private val pendingCount: Flow<Int> = combine(
        gearDao.observePendingCount(),
        rentalDao.observePendingCount()
    ) { pendingGears, pendingRentals ->
        pendingGears + pendingRentals
    }

    override val syncIndicatorState: StateFlow<SyncIndicatorState> = combine(
        connectivityObserver.isOnline,
        pendingCount,
        isSyncing,
        lastError
    ) { online, pending, syncing, error ->
        computeSyncIndicator(
            isOnline = online,
            pendingCount = pending,
            isSyncing = syncing,
            lastError = error
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = SyncIndicatorState.Offline
    )

    init {
        // Trigger automatic sync immediately whenever connectivity returns while app is alive.
        scope.launch {
            connectivityObserver.isOnline
                .drop(1)
                .filter { it }
                .collect { enqueueSync() }
        }
    }

    override fun enqueueSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()

        workManager.enqueueUniqueWork(
            UNIQUE_SYNC_WORK,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }

    internal fun onSyncStarted() {
        isSyncing.value = true
    }

    internal fun onSyncSucceeded() {
        isSyncing.value = false
        lastError.value = null
    }

    internal fun onSyncFailed(message: String) {
        isSyncing.value = false
        lastError.value = message
    }

    companion object {
        const val UNIQUE_SYNC_WORK = "gearhub_offline_sync"
        private const val BACKOFF_SECONDS = 10L
    }
}
