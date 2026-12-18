package org.umn.gearhub.navigation

import org.umn.gearhub.data.reference.ServiceAreas
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.di.appContainer
import org.umn.gearhub.util.DepositPolicy
import org.umn.gearhub.ui.animation.LocalSharedTransitionScope
import org.umn.gearhub.ui.animation.ProvideNavAnimatedScope
import org.umn.gearhub.ui.components.BottomNavBar
import org.umn.gearhub.di.gearHubViewModel
import org.umn.gearhub.ui.screens.activity.ActivityScreen
import org.umn.gearhub.ui.screens.activity.ActivityViewModel
import org.umn.gearhub.ui.screens.addgear.AddGearScreen
import org.umn.gearhub.ui.screens.addgear.AddGearViewModel
import org.umn.gearhub.ui.screens.auth.AuthViewModel
import org.umn.gearhub.ui.screens.auth.LoginScreen
import org.umn.gearhub.ui.screens.auth.RegisterScreen
import org.umn.gearhub.ui.screens.condition.ConditionScreen
import org.umn.gearhub.ui.screens.condition.ConditionViewModel
import org.umn.gearhub.ui.screens.detail.GearDetailScreen
import org.umn.gearhub.ui.screens.detail.GearDetailViewModel
import org.umn.gearhub.ui.screens.home.HomeScreen
import org.umn.gearhub.ui.screens.home.HomeViewModel
import org.umn.gearhub.ui.screens.location.LocationScreen
import org.umn.gearhub.ui.screens.location.LocationViewModel
import org.umn.gearhub.ui.screens.mygears.MyGearsScreen
import org.umn.gearhub.ui.screens.mygears.MyGearsViewModel
import org.umn.gearhub.ui.screens.payment.PaymentScreen
import org.umn.gearhub.ui.screens.payment.PaymentViewModel
import org.umn.gearhub.ui.screens.payment.SuccessScreen
import org.umn.gearhub.ui.screens.profile.ProfileScreen
import org.umn.gearhub.ui.screens.rent.RentScreen
import org.umn.gearhub.ui.screens.rent.RentViewModel
import org.umn.gearhub.ui.screens.search.SearchScreen
import org.umn.gearhub.ui.screens.search.SearchViewModel
import org.umn.gearhub.ui.screens.verification.KTMVerificationScreen
import org.umn.gearhub.ui.screens.verification.KTMVerificationViewModel
import org.umn.gearhub.util.SeenIncomingRentalsStore
import org.umn.gearhub.util.activeLocationOf
import org.umn.gearhub.util.isGpsActive

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppNavGraph(modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val container = appContainer()

    val authViewModel = gearHubViewModel { c ->
        AuthViewModel(
            context = context,
            authRepository = c.authRepository,
            rentalRepository = c.rentalRepository,
            syncScheduler = c.syncManager
        )
    }
    val locationViewModel: LocationViewModel = viewModel()

    val currentUser by authViewModel.currentUser.collectAsState()
    val currentUserId by authViewModel.currentUserId.collectAsState()
    val isVerified by authViewModel.isVerified.collectAsState()
    val sessionReady by authViewModel.sessionReady.collectAsState()
    val syncState by container.syncManager.syncIndicatorState.collectAsState()

    val unverifiedHandler: () -> Unit = { navController.navigate(Routes.PROFILE) { launchSingleTop = true } }
    val locationState by locationViewModel.uiState.collectAsState()
    var selectedLocation by rememberSaveable { mutableStateOf(ServiceAreas.DEFAULT) }
    var previewGear by remember { mutableStateOf<Gear?>(null) }
    var sharedOrigin by rememberSaveable { mutableStateOf<String?>(null) }
    val openGear: (Int, List<Gear>, String) -> Unit = { id, gears, origin ->
        previewGear = gears.firstOrNull { it.id == id }
        sharedOrigin = origin
        navController.navigate(Routes.detail(id))
    }
    val gpsActive = isGpsActive(locationState.userLocation, locationState.isUsingGPS)
    val activeLocation = activeLocationOf(
        selectedLocation = selectedLocation,
        userLocation = locationState.userLocation,
        isUsingGPS = locationState.isUsingGPS
    )
    val gearIdArg = listOf(navArgument("gearId") { type = NavType.IntType })
    val paymentArgs = listOf(
        navArgument("gearId") { type = NavType.IntType },
        navArgument("pickup") { type = NavType.LongType },
        navArgument("returnDate") { type = NavType.LongType }
    )
    val successArgs = paymentArgs + navArgument("methodId") { type = NavType.IntType }
    val categoryArg = listOf(
        navArgument("category") {
            type = NavType.StringType
            nullable = true
            defaultValue = null
        }
    )

    val onBottomNav: (String) -> Unit = { route ->
        val currentRoute = navController.currentBackStackEntry?.destination?.route
        if (!isSameBottomNavDestination(currentRoute, route)) {
            when (route) {
                Routes.HOME -> navController.navigate(Routes.HOME) {
                    popUpTo(Routes.HOME) { inclusive = false }
                    launchSingleTop = true
                }
                Routes.SEARCH -> navController.navigate(Routes.search()) {
                    popUpTo(Routes.HOME) { inclusive = false }
                    launchSingleTop = true
                }
                Routes.ADD_GEAR -> navController.navigate(Routes.ADD_GEAR) { launchSingleTop = true }
                Routes.ACTIVITY, Routes.PROFILE -> navController.navigate(route) {
                    popUpTo(Routes.HOME) { inclusive = false }
                    launchSingleTop = true
                }
            }
        }
    }

    if (!sessionReady) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val startDestination = if (currentUser != null) Routes.HOME else Routes.LOGIN
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val bottomNavRoute = bottomNavRouteFor(navBackStackEntry?.destination?.route)

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (bottomNavRoute != null) {
                BottomNavBar(
                    currentRoute = bottomNavRoute,
                    onNavigate = onBottomNav,
                    isVerified = isVerified,
                    onUnverifiedClick = unverifiedHandler
                )
            }
        }
    ) { innerPadding ->
        SharedTransitionLayout(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                NavHost(
                    navController,
                    startDestination = startDestination,
                    enterTransition = gearHubEnter,
                    exitTransition = gearHubExit,
                    popEnterTransition = gearHubPopEnter,
                    popExitTransition = gearHubPopExit
                ) {
                composable(Routes.LOGIN) {
                    LoginScreen(
                        onSignIn = { email, password -> authViewModel.signIn(email, password) },
                        onLoginSuccess = {
                            navController.navigate(Routes.HOME) {
                                popUpTo(Routes.LOGIN) { inclusive = true }
                            }
                        },
                        onRegisterClick = {
                            navController.navigate(Routes.REGISTER) { launchSingleTop = true }
                        }
                    )
                }
                composable(Routes.REGISTER) {
                    RegisterScreen(
                        onSignUp = { name, email, password -> authViewModel.signUp(name, email, password) },
                        onRegisterSuccess = { navController.popBackStack() },
                        onLoginClick = { navController.popBackStack() }
                    )
                }
                composable(Routes.HOME) {
                    val homeViewModel = gearHubViewModel { c ->
                        HomeViewModel(c.gearRepository, c.rentalRepository, c.syncManager)
                    }
                    val homeUiState by homeViewModel.uiState.collectAsState()
                    ProvideNavAnimatedScope(this, origin = Routes.HOME) {
                        HomeScreen(
                            uiState = homeUiState,
                            currentUser = currentUser,
                            selectedLocation = selectedLocation,
                            activeLocation = activeLocation,
                            isUsingGPS = gpsActive,
                            isVerified = isVerified,
                            onLocationClick = {
                                navController.navigate(Routes.LOCATION) { launchSingleTop = true }
                            },
                            onGearClick = { id -> openGear(id, homeUiState.gears, Routes.HOME) },
                            onSearchClick = { navController.navigate(Routes.search()) },
                            onCategoryClick = { category ->
                                navController.navigate(Routes.search(category.name))
                            },
                            onBottomNav = onBottomNav,
                            onRefresh = homeViewModel::triggerSync
                        )
                    }
                }
                composable(Routes.LOCATION) {
                    LocationScreen(
                        selectedLocation = selectedLocation,
                        locationState = locationState,
                        onDetect = { granted ->
                            if (granted) {
                                locationViewModel.detect(context)
                            } else {
                                locationViewModel.onPermissionDenied()
                            }
                        },
                        onBack = { navController.popBackStack() },
                        onConfirm = { location, useGps ->
                            selectedLocation = location
                            locationViewModel.setUsingGPS(useGps)
                            navController.popBackStack()
                        }
                    )
                }
                composable(Routes.SEARCH_PATTERN, categoryArg) { entry ->
                    val searchViewModel = gearHubViewModel { c ->
                        SearchViewModel(c.gearRepository, c.bookingRepository, c.syncManager)
                    }
                    val searchUiState by searchViewModel.uiState.collectAsState()
                    ProvideNavAnimatedScope(this, origin = Routes.SEARCH) {
                        SearchScreen(
                            uiState = searchUiState,
                            selectedLocation = selectedLocation,
                            activeLocation = activeLocation,
                            isUsingGPS = gpsActive,
                            onLocationClick = {
                                navController.navigate(Routes.LOCATION) { launchSingleTop = true }
                            },
                            initialCategory = entry.arguments?.getString("category"),
                            onGearClick = { id -> openGear(id, searchUiState.gears, Routes.SEARCH) },
                            onRefresh = container.syncManager::enqueueSync
                        )
                    }
                }
                composable(Routes.DETAIL, gearIdArg) { entry ->
                    val gearId = entry.arguments?.getInt("gearId") ?: return@composable
                    val detailViewModel = gearHubViewModel(key = "detail_$gearId") { c ->
                        GearDetailViewModel(gearId, c.gearRepository, c.bookingRepository, c.reviewRepository)
                    }
                    val detailUiState by detailViewModel.uiState.collectAsState()
                    ProvideNavAnimatedScope(this, origin = sharedOrigin) {
                        GearDetailScreen(
                            uiState = detailUiState,
                            onBack = { navController.popBackStack() },
                            onRentClick = { id -> navController.navigate(Routes.rent(id)) },
                            userLocation = activeLocation,
                            selectedLocation = selectedLocation,
                            isUsingGPS = gpsActive,
                            previewGear = previewGear?.takeIf { it.id == gearId },
                            currentUserId = currentUserId
                        )
                    }
                }
                composable(Routes.RENT, gearIdArg) { entry ->
                    val gearId = entry.arguments?.getInt("gearId") ?: return@composable
                    val rentViewModel = gearHubViewModel(key = "rent_$gearId") { c ->
                        RentViewModel(gearId, c.gearRepository, c.bookingRepository)
                    }
                    RentScreen(
                        viewModel = rentViewModel,
                        onBack = { navController.popBackStack() },
                        onContinue = { id, pickup, returnDate ->
                            navController.navigate(Routes.payment(id, pickup, returnDate))
                        },
                        syncState = syncState
                    )
                }
                composable(Routes.PAYMENT, paymentArgs) { entry ->
                    val args = entry.arguments
                    val gearId = args?.getInt("gearId") ?: -1
                    val pickup = args?.getLong("pickup") ?: 0L
                    val returnDate = args?.getLong("returnDate") ?: 0L
                    val paymentViewModel = gearHubViewModel(key = "payment_${gearId}_${pickup}_$returnDate") { c ->
                        PaymentViewModel(
                            c.context.applicationContext as android.app.Application,
                            gearId,
                            pickup,
                            returnDate,
                            c.gearRepository,
                            c.rentalRepository,
                            c.walletRepository
                        )
                    }
                    PaymentScreen(
                        viewModel = paymentViewModel,
                        onBack = { navController.popBackStack() },
                        onPaid = { id, p, r, methodId ->
                            navController.navigate(Routes.success(id, p, r, methodId)) {
                                popUpTo(Routes.HOME) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                        syncState = syncState
                    )
                }
                val startVerificationHandler: () -> Unit = {
                    navController.navigate(Routes.KTM_VERIFICATION) { launchSingleTop = true }
                }

                composable(Routes.ACTIVITY) {
                    val activityViewModel = gearHubViewModel { c ->
                        ActivityViewModel(
                            c.rentalRepository,
                            c.gearRepository,
                            c.syncManager,
                            c.saldoStore,
                            SeenIncomingRentalsStore(c.context),
                            c.walletRepository,
                            c.reviewRepository
                        )
                    }
                    val activityUiState by activityViewModel.uiState.collectAsState()
                    ActivityScreen(
                        uiState = activityUiState,
                        onRentalClick = { id ->
                            previewGear = null
                            sharedOrigin = null
                            navController.navigate(Routes.detail(id))
                        },
                        onConditionClick = { rentalId -> navController.navigate(Routes.condition(rentalId)) },
                        onCancelRental = activityViewModel::cancelRental,
                        onReturnRental = activityViewModel::markAsReturned,
                        onClearMessages = activityViewModel::clearMessages,
                        isVerified = isVerified,
                        onStartVerification = startVerificationHandler,
                        onBottomNav = onBottomNav,
                        onRefresh = activityViewModel::refresh,
                        onIncomingSeen = activityViewModel::markIncomingSeen,
                        onReviewReturn = activityViewModel::reviewReturn,
                        onResolveDispute = activityViewModel::resolveReturnDispute,
                        onSubmitReview = activityViewModel::submitReview
                    )
                }
                composable(
                    route = Routes.CONDITION,
                    arguments = listOf(navArgument("rentalId") { type = NavType.IntType })
                ) { backStackEntry ->
                    val rentalId = backStackEntry.arguments?.getInt("rentalId") ?: 0
                    val conditionViewModel = gearHubViewModel(key = "condition_$rentalId") { c ->
                        ConditionViewModel(
                            c.context.applicationContext as android.app.Application,
                            rentalId = rentalId,
                            rentalRepository = c.rentalRepository,
                            gearRepository = c.gearRepository,
                            mediaRepository = c.mediaRepository,
                            syncScheduler = c.syncManager,
                            walletRepository = c.walletRepository
                        )
                    }
                    val conditionUiState by conditionViewModel.uiState.collectAsState()
                    ConditionScreen(
                        rentalId = rentalId,
                        uiState = conditionUiState,
                        onBack = { navController.popBackStack() },
                        onConfirmCondition = conditionViewModel::confirmCondition,
                        onConfirm = { navController.popBackStack() }
                    )
                }
                composable(Routes.KTM_VERIFICATION) {
                    val verificationViewModel = gearHubViewModel { c ->
                        KTMVerificationViewModel(c.mediaRepository)
                    }
                    val verificationUiState by verificationViewModel.uiState.collectAsState()
                    LaunchedEffect(Unit) {
                        if (isVerified) navController.popBackStack()
                    }
                    KTMVerificationScreen(
                        uiState = verificationUiState,
                        onBack = { navController.popBackStack() },
                        onSubmitVerification = verificationViewModel::submitVerification,
                        onConsumeVerified = verificationViewModel::consumeVerified,
                        onVerified = {
                            authViewModel.setVerified(true)
                            navController.popBackStack()
                        }
                    )
                }
                composable(Routes.PROFILE) {
                    val rentalsFlow = remember { container.rentalRepository.observeAll() }
                    val rentals by rentalsFlow.collectAsState(initial = emptyList())
                    val balanceVersion by container.walletRepository.balanceVersion.collectAsState()
                    val walletBalance = remember(currentUser?.email, balanceVersion) {
                        container.walletRepository.cachedBalance()
                    }
                    LaunchedEffect(currentUser?.email) {
                        container.walletRepository.refreshBalance()
                    }
                    ProfileScreen(
                        heldDeposit = DepositPolicy.heldAmount(rentals),
                        walletBalance = walletBalance,
                        onLoadLedger = {
                            container.walletRepository.refreshBalance()
                            container.walletRepository.fetchLedgerEntries()
                        },
                        currentUser = currentUser,
                        isVerified = isVerified,
                        syncState = syncState,
                        onUpdateDisplayName = authViewModel::updateDisplayName,
                        onStartVerification = startVerificationHandler,
                        onAddGear = { navController.navigate(Routes.ADD_GEAR) { launchSingleTop = true } },
                        onMyGears = { navController.navigate(Routes.MY_GEARS) { launchSingleTop = true } },
                        onActivity = { onBottomNav(Routes.ACTIVITY) },
                        onLogout = {
                            authViewModel.logout()
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    )
                }
                composable(Routes.MY_GEARS) {
                    val ownerName = currentUser?.name ?: "Pengguna GearHub"
                    val myGearsViewModel = gearHubViewModel(key = "my_gears_${currentUserId}_$ownerName") { c ->
                        MyGearsViewModel(currentUserId, ownerName, c.gearRepository, c.syncManager)
                    }
                    val myGearsUiState by myGearsViewModel.uiState.collectAsState()
                    ProvideNavAnimatedScope(this, origin = Routes.MY_GEARS) {
                        MyGearsScreen(
                            uiState = myGearsUiState,
                            onBack = { navController.popBackStack() },
                            onGearClick = { id -> openGear(id, myGearsUiState.gears, Routes.MY_GEARS) },
                            onAddGearClick = { navController.navigate(Routes.ADD_GEAR) { launchSingleTop = true } },
                            onUpdateGear = myGearsViewModel::updateGear,
                            onDeleteGear = myGearsViewModel::deleteGear,
                            onClearMessages = myGearsViewModel::clearMessages,
                            onRefresh = container.syncManager::enqueueSync
                        )
                    }
                }
                composable(Routes.ADD_GEAR) {
                    val addGearViewModel = gearHubViewModel { c ->
                        AddGearViewModel(c.gearRepository)
                    }
                    val addGearUiState by addGearViewModel.uiState.collectAsState()
                    AddGearScreen(
                        uiState = addGearUiState,
                        ownerName = currentUser?.name ?: "Pengguna GearHub",
                        isVerified = isVerified,
                        onUnverifiedClick = startVerificationHandler,
                        onBack = { navController.popBackStack() },
                        onHome = { onBottomNav(Routes.HOME) },
                        onPublish = addGearViewModel::publishGear,
                        onConsumePublished = addGearViewModel::consumePublished,
                        onStartLocationCapture = addGearViewModel::startLocationCapture,
                        onLocationCaptured = addGearViewModel::onLocationCaptured,
                        onLocationCaptureFailed = addGearViewModel::onLocationCaptureFailed,
                        onClearCapturedLocation = addGearViewModel::clearCapturedLocation,
                        onPublished = { id ->
                            previewGear = null
                            sharedOrigin = null
                            navController.navigate(Routes.detail(id)) {
                                popUpTo(Routes.ADD_GEAR) { inclusive = true }
                            }
                        }
                    )
                }
                composable(Routes.SUCCESS, successArgs) { entry ->
                    val args = entry.arguments
                    val gearId = args?.getInt("gearId") ?: -1
                    val detailViewModel = gearHubViewModel(key = "success_gear_$gearId") { c ->
                        GearDetailViewModel(gearId, c.gearRepository, c.bookingRepository, c.reviewRepository)
                    }
                    val detailUiState by detailViewModel.uiState.collectAsState()
                    SuccessScreen(
                        gear = detailUiState.gear,
                        pickupMillis = args?.getLong("pickup") ?: 0L,
                        returnMillis = args?.getLong("returnDate") ?: 0L,
                        methodId = args?.getInt("methodId") ?: 0,
                        onHome = {
                            navController.navigate(Routes.HOME) {
                                popUpTo(Routes.HOME) { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                    )
                }
                }
            }
        }
    }
}
