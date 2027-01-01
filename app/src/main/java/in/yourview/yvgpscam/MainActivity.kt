package `in`.yourview.yvgpscam

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import `in`.yourview.yvgpscam.ads.AppAdManager
import `in`.yourview.yvgpscam.di.YvGpsCamContainer
import `in`.yourview.yvgpscam.ui.components.AppUpdateDialog
import `in`.yourview.yvgpscam.ui.components.LocalBannerSlotActive
import `in`.yourview.yvgpscam.ui.components.SystemBarsImmersiveEffect
import `in`.yourview.yvgpscam.ui.components.applyAppImmersiveFullScreen
import `in`.yourview.yvgpscam.ui.components.findActivity
import `in`.yourview.yvgpscam.ui.screens.CameraScreen
import `in`.yourview.yvgpscam.ui.screens.CloudSyncRouteScreen
import `in`.yourview.yvgpscam.ui.screens.FileNameScreen
import `in`.yourview.yvgpscam.ui.screens.GalleryScreen
import `in`.yourview.yvgpscam.ui.screens.ImageOnMapScreen
import `in`.yourview.yvgpscam.ui.screens.LocationsScreen
import `in`.yourview.yvgpscam.ui.screens.OfflineMapsScreen
import `in`.yourview.yvgpscam.ui.screens.PdfReportScreen
import `in`.yourview.yvgpscam.ui.screens.PhotoDetailScreen
import `in`.yourview.yvgpscam.ui.screens.SettingsScreen
import `in`.yourview.yvgpscam.ui.screens.StampStudioScreen
import `in`.yourview.yvgpscam.ui.screens.TemplatePickerScreen
import `in`.yourview.yvgpscam.ui.screens.WelcomeScreen
import androidx.compose.foundation.isSystemInDarkTheme
import `in`.yourview.yvgpscam.data.model.AppThemeMode
import `in`.yourview.yvgpscam.ui.theme.YvGpsCamTheme
import `in`.yourview.yvgpscam.ui.viewmodel.CameraViewModel
import `in`.yourview.yvgpscam.ui.viewmodel.GalleryViewModel
import `in`.yourview.yvgpscam.ui.viewmodel.OfflineMapsViewModel
import `in`.yourview.yvgpscam.util.LocaleHelper
import kotlinx.serialization.Serializable

@Serializable object CameraRoute
@Serializable object GalleryRoute
@Serializable object StampStudioRoute
@Serializable object TemplatePickerRoute
@Serializable object LocationsRoute
@Serializable object SettingsRoute
@Serializable data class ImageOnMapRoute(
    val focusPhotoId: Long? = null,
    val focusLat: Double? = null,
    val focusLon: Double? = null
)
@Serializable object OfflineMapsRoute
@Serializable object CloudSyncRoute
@Serializable object FileNameRoute
@Serializable data class PdfReportRoute(val initialPhotoIdsCsv: String = "")
@Serializable data class PhotoDetailRoute(val photoId: Long)

private data class TopLevelDestination(
    val route: Any,
    @param:StringRes val labelResId: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

internal fun resolveScreenOrientationForRoute(isMainCameraPage: Boolean): Int =
    if (isMainCameraPage) {
        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    } else {
        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

private class VolumeInterceptorHolder {
    var onVolumeKey: ((Boolean) -> Boolean)? = null
}

class MainActivity : ComponentActivity() {
    private val volumeInterceptor = VolumeInterceptorHolder()
    private val notificationUpdateTrigger = kotlinx.coroutines.flow.MutableStateFlow(0)
    private var currentIsDarkTheme: Boolean = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            runCatching {
                requestedOrientation = resolveScreenOrientationForRoute(isMainCameraPage = true)
            }
        }
        runCatching { enableEdgeToEdge() }
        applyAppImmersiveFullScreen(window, immersive = true, isDarkTheme = currentIsDarkTheme)
        if (!coilConfigured) {
            coilConfigured = true
            runCatching {
                val appCtx = applicationContext
                Coil.setImageLoader(
                    ImageLoader.Builder(appCtx)
                        .memoryCache {
                            MemoryCache.Builder(appCtx)
                                .maxSizePercent(0.20)
                                .build()
                        }
                        .diskCache {
                            DiskCache.Builder()
                                .directory(java.io.File(appCtx.cacheDir, "coil_image_cache"))
                                .maxSizeBytes(64L * 1024L * 1024L)
                                .build()
                        }
                        .allowRgb565(true)
                        .crossfade(false)
                        .respectCacheHeaders(false)
                        .build()
                )
            }
        }
        AppAdManager.setHostActivity(this)
        val container = YvGpsCamContainer.getInstance(applicationContext)
        val openedFromUpdateNotification =
            intent?.getBooleanExtra(`in`.yourview.yvgpscam.util.AppUpdateCoordinator.EXTRA_OPEN_UPDATE_POPUP, false) == true
        val openedAfterPackageReplace =
            intent?.getBooleanExtra(`in`.yourview.yvgpscam.util.AppUpdateCoordinator.EXTRA_POST_UPDATE_LAUNCH, false) == true
        if (openedFromUpdateNotification) {
            notificationUpdateTrigger.value += 1
        }
        setContent {
            YvGpsCamApp(
                container = container,
                appContext = applicationContext,
                openedAfterPackageReplace = openedAfterPackageReplace,
                volumeInterceptor = volumeInterceptor,
                notificationUpdateTrigger = notificationUpdateTrigger,
                onThemeModeResolved = { isDark -> currentIsDarkTheme = isDark }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        AppAdManager.setHostActivity(this)
        YvGpsCamContainer.getInstance(applicationContext).networkConnectivityObserver.refreshNow()
    }

    override fun onDestroy() {
        AppAdManager.releaseBannerForActivity(this)
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyAppImmersiveFullScreen(window, immersive = true, isDarkTheme = currentIsDarkTheme)
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(`in`.yourview.yvgpscam.util.AppUpdateCoordinator.EXTRA_OPEN_UPDATE_POPUP, false)) {
            notificationUpdateTrigger.value += 1
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            val handled = volumeInterceptor.onVolumeKey?.invoke(keyCode == KeyEvent.KEYCODE_VOLUME_UP) ?: false
            if (handled) return true
        }
        return super.onKeyDown(keyCode, event)
    }

    companion object {
        @Volatile
        private var coilConfigured: Boolean = false
    }
}

@Composable
private fun YvGpsCamApp(
    container: YvGpsCamContainer,
    appContext: Context,
    openedAfterPackageReplace: Boolean = false,
    volumeInterceptor: VolumeInterceptorHolder,
    notificationUpdateTrigger: kotlinx.coroutines.flow.StateFlow<Int>,
    onThemeModeResolved: (Boolean) -> Unit = {}
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val localContext = LocalContext.current
    val hostActivity = remember(localContext) { localContext.findActivity() }
    val isMainCameraPage = currentDestination == null || currentDestination.hasRoute<CameraRoute>()

    LaunchedEffect(container) {
        // Yield the initial frame so VRI[MainActivity] finishes SurfaceSyncGroup well under 1000ms
        androidx.compose.runtime.withFrameNanos { }
        hostActivity?.let { AppAdManager.setHostActivity(it) }
        AppAdManager.initialize(hostActivity ?: appContext)
        withContext(Dispatchers.IO) {
            runCatching { container.autoSyncCoordinator.start() }
            container.appUpdateCoordinator.schedulePeriodicUpdateChecks()
            container.appUpdateCoordinator.checkAndRecordInstalledVersionChange(openedAfterPackageReplace)
        }
    }

    LaunchedEffect(isMainCameraPage, hostActivity) {
        runCatching {
            hostActivity?.requestedOrientation = resolveScreenOrientationForRoute(isMainCameraPage)
        }
    }

    val cameraViewModel: CameraViewModel = viewModel(
        factory = remember {
            CameraViewModel.Factory(
                container.locationTelemetryManager,
                container.stampPreferencesRepository,
                container.photoRepository,
                container.miniMapTileRenderer,
                container.mediaStoreSaver,
                container.networkConnectivityObserver,
                container.locationMetadataSyncStore
            )
        }
    )
    val galleryViewModel: GalleryViewModel = viewModel(
        factory = remember {
            GalleryViewModel.Factory(
                appContext,
                container.photoRepository,
                container.miniMapTileRenderer,
                container.stampPreferencesRepository,
                container.googleDriveAccountStore
            )
        }
    )
    val offlineMapsViewModel: OfflineMapsViewModel = viewModel(
        factory = remember {
            OfflineMapsViewModel.Factory(
                container.offlineMapRepository,
                container.stampPreferencesRepository
            )
        }
    )

    val stampConfig by cameraViewModel.stampConfig.collectAsStateWithLifecycle()
    val systemDark = isSystemInDarkTheme()
    val resolvedDarkTheme = when (stampConfig.appThemeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> systemDark
    }
    LaunchedEffect(resolvedDarkTheme) {
        onThemeModeResolved(resolvedDarkTheme)
    }
    SystemBarsImmersiveEffect(immersive = true, isDarkTheme = resolvedDarkTheme)
    val isNetworkOnline by container.networkConnectivityObserver.isOnline.collectAsStateWithLifecycle()
    val connectionGeneration by container.networkConnectivityObserver.connectionGeneration.collectAsStateWithLifecycle()
    val appUpdateState by container.appUpdateCoordinator.updateState.collectAsStateWithLifecycle()
    val autoPushUpdates by container.appUpdateCoordinator.autoPushEnabled.collectAsStateWithLifecycle()
    val autoOpenAfterUpdate by container.appUpdateCoordinator.autoOpenAfterUpdateEnabled.collectAsStateWithLifecycle()
    val manifestFeedUrl by container.appUpdateCoordinator.manifestFeedUrl.collectAsStateWithLifecycle()
    val postUpdateBanner by container.appUpdateCoordinator.postUpdateBanner.collectAsStateWithLifecycle()
    val notifTriggerCount by notificationUpdateTrigger.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    val updateFlowLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        container.appUpdateCoordinator.onUpdateFlowResult(result.resultCode)
    }

    LaunchedEffect(container, hostActivity, updateFlowLauncher) {
        androidx.compose.runtime.withFrameNanos { }
        container.appUpdateCoordinator.checkForUpdates(
            hostActivity = hostActivity,
            launcher = updateFlowLauncher
        )
    }

    LaunchedEffect(isNetworkOnline, connectionGeneration) {
        androidx.compose.runtime.withFrameNanos { }
        val hasLocPerm = androidx.core.content.ContextCompat.checkSelfPermission(
            appContext,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
            androidx.core.content.ContextCompat.checkSelfPermission(
                appContext,
                android.Manifest.permission.ACCESS_COARSE_LOCATION
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (isNetworkOnline) {
            AppAdManager.onNetworkConnected(appContext, hostActivity)
            container.offlineMapRepository.resetNetworkBackoff()
            container.appUpdateCoordinator.checkForUpdates(
                fromResume = true,
                hostActivity = hostActivity,
                launcher = updateFlowLauncher
            )
            if (container.locationMetadataSyncStore.pendingCountFlow.value > 0) {
                `in`.yourview.yvgpscam.work.LocationMetadataSyncScheduler.enqueueWhenConnected(
                    context = appContext,
                    replaceExisting = true
                )
            }
        } else {
            AppAdManager.onNetworkOffline()
        }
        cameraViewModel.onNetworkConnectivityChanged(
            isOnline = isNetworkOnline,
            hasLocationPermission = hasLocPerm
        )
    }

    LaunchedEffect(postUpdateBanner) {
        val msg = postUpdateBanner
        if (!msg.isNullOrBlank()) {
            Toast.makeText(localContext, msg, Toast.LENGTH_LONG).show()
            container.appUpdateCoordinator.clearPostUpdateBanner()
        }
    }

    LaunchedEffect(notifTriggerCount) {
        if (notifTriggerCount > 0) {
            container.appUpdateCoordinator.checkForUpdates(forceShowIfDismissed = true)
        }
    }

    var showWelcome by rememberSaveable { mutableStateOf(true) }
    val latestShowWelcome by androidx.compose.runtime.rememberUpdatedState(showWelcome)

    DisposableEffect(lifecycleOwner, hostActivity, updateFlowLauncher) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    AppAdManager.onAppBackgrounded()
                }
                Lifecycle.Event.ON_START -> {
                    if (!latestShowWelcome) {
                        AppAdManager.maybeShowAppOpenAd(hostActivity)
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    hostActivity?.let { activity ->
                        container.appUpdateCoordinator.onResumeCheck(activity, updateFlowLauncher)
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            container.appUpdateCoordinator.dispose()
        }
    }

    DisposableEffect(isMainCameraPage, cameraViewModel) {
        volumeInterceptor.onVolumeKey = if (isMainCameraPage) {
            { isUp -> cameraViewModel.onHardwareVolumePressed(isUp) }
        } else {
            null
        }
        onDispose {
            volumeInterceptor.onVolumeKey = null
        }
    }

    val destinations = remember {
        listOf(
            TopLevelDestination(CameraRoute, R.string.nav_camera, Icons.Filled.CameraAlt, Icons.Outlined.CameraAlt, "nav_camera"),
            TopLevelDestination(GalleryRoute, R.string.nav_gallery, Icons.Filled.PhotoLibrary, Icons.Outlined.PhotoLibrary, "nav_gallery"),
            TopLevelDestination(TemplatePickerRoute, R.string.nav_studio, Icons.Filled.Tune, Icons.Outlined.Tune, "nav_studio"),
            TopLevelDestination(OfflineMapsRoute, R.string.nav_offline, Icons.Filled.OfflinePin, Icons.Outlined.OfflinePin, "nav_offline"),
            TopLevelDestination(CloudSyncRoute, R.string.nav_cloud, Icons.Filled.CloudUpload, Icons.Outlined.CloudUpload, "nav_cloud")
        )
    }

    val isFullHeightSubScreen = isMainCameraPage ||
        currentDestination?.hasRoute<PhotoDetailRoute>() == true ||
        currentDestination?.hasRoute<FileNameRoute>() == true ||
        currentDestination?.hasRoute<SettingsRoute>() == true ||
        currentDestination?.hasRoute<LocationsRoute>() == true ||
        currentDestination?.hasRoute<ImageOnMapRoute>() == true ||
        currentDestination?.hasRoute<PdfReportRoute>() == true ||
        currentDestination?.hasRoute<StampStudioRoute>() == true ||
        currentDestination?.hasRoute<TemplatePickerRoute>() == true

    fun navigateTopLevel(route: Any) {
        val isSwitchingTab = currentDestination != null &&
            when (route) {
                is CameraRoute -> !currentDestination.hasRoute<CameraRoute>()
                is GalleryRoute -> !currentDestination.hasRoute<GalleryRoute>()
                is TemplatePickerRoute -> !currentDestination.hasRoute<TemplatePickerRoute>()
                is OfflineMapsRoute -> !currentDestination.hasRoute<OfflineMapsRoute>()
                is CloudSyncRoute -> !currentDestination.hasRoute<CloudSyncRoute>()
                else -> false
            }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
        if (isSwitchingTab) {
            AppAdManager.recordTransitionAndMaybeShow(hostActivity)
        }
    }

    val localizedContext = remember(localContext, stampConfig.appLanguage) {
        LocaleHelper.applyLocaleToContext(localContext, stampConfig.appLanguage)
    }

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedContext.resources.configuration
    ) {
        YvGpsCamTheme(themeMode = stampConfig.appThemeMode) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 700.dp

                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        if (!useNavRail && !isFullHeightSubScreen) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp
                            ) {
                                destinations.forEach { dest ->
                                    val selected = when (dest.route) {
                                        is CameraRoute -> currentDestination?.hasRoute<CameraRoute>() == true
                                        is GalleryRoute -> currentDestination?.hasRoute<GalleryRoute>() == true
                                        is TemplatePickerRoute -> currentDestination?.hasRoute<TemplatePickerRoute>() == true
                                        is OfflineMapsRoute -> currentDestination?.hasRoute<OfflineMapsRoute>() == true
                                        is CloudSyncRoute -> currentDestination?.hasRoute<CloudSyncRoute>() == true
                                        else -> false
                                    }
                                    val destLabel = stringResource(dest.labelResId)
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTopLevel(dest.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = destLabel
                                            )
                                        },
                                        label = { Text(destLabel) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primary,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        modifier = Modifier.testTag(dest.testTag)
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useNavRail && !isFullHeightSubScreen) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                destinations.forEach { dest ->
                                    val selected = when (dest.route) {
                                        is CameraRoute -> currentDestination?.hasRoute<CameraRoute>() == true
                                        is GalleryRoute -> currentDestination?.hasRoute<GalleryRoute>() == true
                                        is TemplatePickerRoute -> currentDestination?.hasRoute<TemplatePickerRoute>() == true
                                        is OfflineMapsRoute -> currentDestination?.hasRoute<OfflineMapsRoute>() == true
                                        is CloudSyncRoute -> currentDestination?.hasRoute<CloudSyncRoute>() == true
                                        else -> false
                                    }
                                    val destLabel = stringResource(dest.labelResId)
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateTopLevel(dest.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = destLabel
                                            )
                                        },
                                        label = { Text(destLabel) },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primary,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        modifier = Modifier.testTag(dest.testTag)
                                    )
                                }
                            }
                        }

                    CompositionLocalProvider(LocalBannerSlotActive provides !showWelcome) {
                    NavHost(
                        navController = navController,
                        startDestination = CameraRoute,
                        enterTransition = {
                            fadeIn(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
                                slideInHorizontally(
                                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                                    initialOffsetX = { (it * 0.06f).toInt() }
                                )
                        },
                        exitTransition = {
                            fadeOut(animationSpec = tween(160, easing = FastOutSlowInEasing))
                        },
                        popEnterTransition = {
                            fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing)) +
                                slideInHorizontally(
                                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                                    initialOffsetX = { -(it * 0.05f).toInt() }
                                )
                        },
                        popExitTransition = {
                            fadeOut(animationSpec = tween(160, easing = FastOutSlowInEasing)) +
                                slideOutHorizontally(
                                    animationSpec = tween(180, easing = FastOutSlowInEasing),
                                    targetOffsetX = { (it * 0.06f).toInt() }
                                )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .then(if (useNavRail && !isFullHeightSubScreen) Modifier.navigationBarsPadding() else Modifier)
                    ) {
                        composable<CameraRoute> {
                            CameraScreen(
                                viewModel = cameraViewModel,
                                hasPendingUpdate = appUpdateState != null,
                                onOpenGallery = { navigateTopLevel(GalleryRoute) },
                                onOpenTemplates = { navController.navigate(TemplatePickerRoute) },
                                onOpenLocations = { navController.navigate(LocationsRoute) },
                                onOpenFileName = { navController.navigate(FileNameRoute) },
                                onOpenSettings = { navController.navigate(SettingsRoute) },
                                onOpenImageOnMap = { navController.navigate(ImageOnMapRoute()) },
                                onOpenInAppMapCoords = { lat, lon ->
                                    navController.navigate(ImageOnMapRoute(focusLat = lat, focusLon = lon))
                                },
                                onOpenPdfReport = { navController.navigate(PdfReportRoute()) },
                                onOpenCloudSync = { navigateTopLevel(CloudSyncRoute) }
                            )
                        }
                        composable<GalleryRoute> {
                            GalleryScreen(
                                galleryViewModel = galleryViewModel,
                                offlineOnlyMapMode = stampConfig.offlineOnlyMapMode,
                                onPhotoClick = { photoId ->
                                    navController.navigate(PhotoDetailRoute(photoId))
                                },
                                onGoToCamera = { navigateTopLevel(CameraRoute) },
                                onOpenImageOnMap = { navController.navigate(ImageOnMapRoute()) },
                                onOpenInAppMapForPhoto = { photoId ->
                                    navController.navigate(ImageOnMapRoute(focusPhotoId = photoId))
                                },
                                onOpenPdfReport = { selectedIds ->
                                    navController.navigate(PdfReportRoute(selectedIds.joinToString(",")))
                                },
                                onOpenCloudSync = { navigateTopLevel(CloudSyncRoute) }
                            )
                        }
                        composable<TemplatePickerRoute> {
                            TemplatePickerScreen(
                                viewModel = cameraViewModel,
                                onBack = {
                                    navController.popBackStack()
                                    AppAdManager.recordTransitionAndMaybeShow(hostActivity)
                                },
                                onCustomizeAdvance = { navController.navigate(StampStudioRoute) }
                            )
                        }
                        composable<StampStudioRoute> {
                            StampStudioScreen(
                                viewModel = cameraViewModel,
                                onBack = {
                                    navController.popBackStack()
                                    AppAdManager.recordTransitionAndMaybeShow(hostActivity)
                                }
                            )
                        }
                        composable<LocationsRoute> {
                            LocationsScreen(
                                viewModel = cameraViewModel,
                                onBack = {
                                    navController.popBackStack()
                                    AppAdManager.recordTransitionAndMaybeShow(hostActivity)
                                },
                                onOpenOfflineMaps = { navigateTopLevel(OfflineMapsRoute) },
                                onOpenInAppMap = { lat, lon ->
                                    navController.navigate(ImageOnMapRoute(focusLat = lat, focusLon = lon))
                                }
                            )
                        }
                        composable<SettingsRoute> {
                            SettingsScreen(
                                viewModel = cameraViewModel,
                                onBack = {
                                    navController.popBackStack()
                                    AppAdManager.recordTransitionAndMaybeShow(hostActivity)
                                },
                                onOpenPdfReport = { navController.navigate(PdfReportRoute()) },
                                onOpenImageOnMap = { navController.navigate(ImageOnMapRoute()) },
                                onOpenOfflineMaps = { navigateTopLevel(OfflineMapsRoute) },
                                onOpenCloudSync = { navigateTopLevel(CloudSyncRoute) },
                                onOpenFileName = { navController.navigate(FileNameRoute) },
                                autoPushUpdatesEnabled = autoPushUpdates,
                                autoOpenAfterUpdateEnabled = autoOpenAfterUpdate,
                                manifestFeedUrl = manifestFeedUrl,
                                updateState = appUpdateState,
                                onToggleAutoPushUpdates = { enabled ->
                                    container.appUpdateCoordinator.setAutoPushEnabled(enabled)
                                },
                                onToggleAutoOpenAfterUpdate = { enabled ->
                                    container.appUpdateCoordinator.setAutoOpenAfterUpdateEnabled(enabled)
                                },
                                onUpdateManifestFeedUrl = { url ->
                                    container.appUpdateCoordinator.setManifestFeedUrl(url)
                                },
                                onCheckForUpdates = {
                                    container.appUpdateCoordinator.checkForUpdates(
                                        forceShowIfDismissed = true,
                                        onUpToDate = {
                                            val info = `in`.yourview.yvgpscam.util.AppUpdateCoordinator.resolveInstalledBuildInfo(localContext)
                                            Toast.makeText(
                                                localContext,
                                                "YVGPSCAM v${info.versionName} (Build ${info.versionCode}) is up to date",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    )
                                }
                            )
                        }
                        composable<ImageOnMapRoute> { backStack ->
                            val route = backStack.toRoute<ImageOnMapRoute>()
                            ImageOnMapScreen(
                                galleryViewModel = galleryViewModel,
                                cameraViewModel = cameraViewModel,
                                focusPhotoId = route.focusPhotoId,
                                focusLat = route.focusLat,
                                focusLon = route.focusLon,
                                onBack = {
                                    navController.popBackStack()
                                    AppAdManager.recordTransitionAndMaybeShow(hostActivity)
                                },
                                onInspectPhoto = { photoId ->
                                    navController.navigate(PhotoDetailRoute(photoId))
                                }
                            )
                        }
                        composable<PdfReportRoute> { backStack ->
                            val route = backStack.toRoute<PdfReportRoute>()
                            val initialIds = remember(route.initialPhotoIdsCsv) {
                                route.initialPhotoIdsCsv
                                    .split(",")
                                    .mapNotNull { it.trim().toLongOrNull() }
                                    .toSet()
                            }
                            PdfReportScreen(
                                galleryViewModel = galleryViewModel,
                                cameraViewModel = cameraViewModel,
                                initialSelectedPhotoIds = initialIds,
                                onBack = {
                                    navController.popBackStack()
                                    AppAdManager.recordTransitionAndMaybeShow(hostActivity)
                                }
                            )
                        }
                        composable<FileNameRoute> {
                            FileNameScreen(
                                viewModel = cameraViewModel,
                                onBack = {
                                    navController.popBackStack()
                                    AppAdManager.recordTransitionAndMaybeShow(hostActivity)
                                }
                            )
                        }
                        composable<OfflineMapsRoute> {
                            OfflineMapsScreen(
                                offlineViewModel = offlineMapsViewModel,
                                cameraViewModel = cameraViewModel
                            )
                        }
                        composable<CloudSyncRoute> {
                            CloudSyncRouteScreen(
                                photoRepository = container.photoRepository,
                                autoSyncCoordinator = container.autoSyncCoordinator,
                                accountStore = container.googleDriveAccountStore,
                                onOpenCamera = { navigateTopLevel(CameraRoute) }
                            )
                        }
                        composable<PhotoDetailRoute> { backStack ->
                            val route = backStack.toRoute<PhotoDetailRoute>()
                            PhotoDetailScreen(
                                photoId = route.photoId,
                                galleryViewModel = galleryViewModel,
                                offlineOnlyMapMode = stampConfig.offlineOnlyMapMode,
                                onBack = {
                                    navController.popBackStack()
                                    AppAdManager.recordTransitionAndMaybeShow(hostActivity)
                                },
                                onOpenInAppMap = { targetPhotoId ->
                                    navController.navigate(ImageOnMapRoute(focusPhotoId = targetPhotoId))
                                }
                            )
                        }
                    }
                    }
                }
            }

            AnimatedVisibility(
                visible = showWelcome,
                exit = fadeOut(animationSpec = tween(320)) + scaleOut(targetScale = 1.04f, animationSpec = tween(320))
            ) {
                WelcomeScreen(
                    onFinished = {
                        showWelcome = false
                        AppAdManager.maybeShowAppOpenAd(hostActivity, bypassBackgroundDuration = true)
                    }
                )
            }

            if (!showWelcome) {
                appUpdateState?.let { pendingUpdate ->
                    AppUpdateDialog(
                        updateState = pendingUpdate,
                        onUpdateNow = {
                            hostActivity?.let { activity ->
                                container.appUpdateCoordinator.startUpdate(activity, updateFlowLauncher)
                            } ?: container.appUpdateCoordinator.openStoreListing(localContext, pendingUpdate.storeUrl)
                        },
                        onRestartToInstall = {
                            container.appUpdateCoordinator.completeFlexibleUpdate()
                        },
                        onDismiss = {
                            container.appUpdateCoordinator.dismissUpdateForNow()
                        }
                    )
                }
            }
        }
    }
    }
}
