package org.umn.gearhub.di

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.umn.gearhub.data.local.GearHubDatabase
import org.umn.gearhub.data.remote.SupabaseRemoteDataSource
import org.umn.gearhub.data.remote.supabase
import org.umn.gearhub.data.repository.AuthRepository
import org.umn.gearhub.data.repository.BookingRepository
import org.umn.gearhub.data.repository.GearRepository
import org.umn.gearhub.data.repository.MediaRepository
import org.umn.gearhub.data.repository.RentalRepository
import org.umn.gearhub.data.repository.ReviewRepository
import org.umn.gearhub.data.repository.WalletRepository
import org.umn.gearhub.data.sync.ConnectivityObserver
import org.umn.gearhub.data.sync.SyncManager
import org.umn.gearhub.util.SaldoStore

/**
 * Simple manual dependency-injection container owned by [org.umn.gearhub.GearHubApp].
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val context: Context get() = appContext
    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: GearHubDatabase = GearHubDatabase.create(appContext)
    val remoteDataSource: SupabaseRemoteDataSource = SupabaseRemoteDataSource(supabase)
    val connectivityObserver: ConnectivityObserver = ConnectivityObserver(appContext, applicationScope)

    val syncManager: SyncManager = SyncManager(
        context = appContext,
        gearDao = database.gearDao(),
        rentalDao = database.rentalDao(),
        connectivityObserver = connectivityObserver,
        scope = applicationScope
    )

    val authRepository: AuthRepository = AuthRepository(appContext, supabase)
    val mediaRepository: MediaRepository = MediaRepository(appContext, remoteDataSource)

    val gearRepository: GearRepository = GearRepository(
        gearDao = database.gearDao(),
        mediaRepository = mediaRepository,
        authRepository = authRepository,
        syncScheduler = syncManager
    )

    val bookingRepository: BookingRepository = BookingRepository(
        bookingDao = database.bookingDao()
    )

    val saldoStore: SaldoStore = SaldoStore(appContext)

    val reviewRepository: ReviewRepository = ReviewRepository(
        remoteDataSource = remoteDataSource,
        authRepository = authRepository
    )

    val walletRepository: WalletRepository = WalletRepository(
        remoteDataSource = remoteDataSource,
        rentalDao = database.rentalDao(),
        authRepository = authRepository,
        saldoStore = saldoStore
    )

    val rentalRepository: RentalRepository = RentalRepository(
        rentalDao = database.rentalDao(),
        bookingDao = database.bookingDao(),
        gearDao = database.gearDao(),
        incomingRentalDao = database.incomingRentalDao(),
        authRepository = authRepository,
        syncScheduler = syncManager,
        remoteDataSource = remoteDataSource
    )
}
