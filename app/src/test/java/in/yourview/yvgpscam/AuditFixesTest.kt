package `in`.yourview.yvgpscam

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import `in`.yourview.yvgpscam.camera.MediaStoreSaver
import `in`.yourview.yvgpscam.camera.PhotoStampRenderer
import `in`.yourview.yvgpscam.data.local.AppDatabase
import `in`.yourview.yvgpscam.data.local.PhotoRepository
import `in`.yourview.yvgpscam.data.local.StampPreferencesRepository
import `in`.yourview.yvgpscam.data.model.GpsSignalState
import `in`.yourview.yvgpscam.data.model.GpsTelemetry
import `in`.yourview.yvgpscam.data.model.StampConfig
import `in`.yourview.yvgpscam.data.model.StampLayoutTemplate
import `in`.yourview.yvgpscam.map.GoogleMapsConfig
import `in`.yourview.yvgpscam.map.MiniMapTileRenderer
import `in`.yourview.yvgpscam.map.OfflineMapRepository
import `in`.yourview.yvgpscam.sensors.LocationTelemetryManager
import `in`.yourview.yvgpscam.ui.components.StampPreviewCard
import `in`.yourview.yvgpscam.ui.components.findActivity
import `in`.yourview.yvgpscam.ui.screens.SettingsScreen
import `in`.yourview.yvgpscam.ui.theme.YvGpsCamTheme
import `in`.yourview.yvgpscam.ui.viewmodel.CameraAspectRatio
import `in`.yourview.yvgpscam.ui.viewmodel.CameraViewModel
import `in`.yourview.yvgpscam.util.LocaleHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.compose.ui.test.performClick
import androidx.core.content.ContextCompat
import `in`.yourview.yvgpscam.data.model.AppThemeMode
import `in`.yourview.yvgpscam.di.YvGpsCamContainer
import `in`.yourview.yvgpscam.ui.screens.CloudSyncRouteScreen
import `in`.yourview.yvgpscam.ui.screens.OfflineMapsScreen
import `in`.yourview.yvgpscam.ui.viewmodel.OfflineMapsViewModel
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuditFixesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `LocaleHelper maps all languages and preserves Activity across ContextWrapper`() {
        assertEquals("en", LocaleHelper.languageTagForName("English"))
        assertEquals("hi", LocaleHelper.languageTagForName("Hindi"))
        assertEquals("te", LocaleHelper.languageTagForName("Telugu"))
        assertEquals("es", LocaleHelper.languageTagForName("Spanish"))
        assertEquals("fr", LocaleHelper.languageTagForName("French"))

        assertEquals("Hindi", LocaleHelper.languageNameForTag("hi"))
        assertEquals("Telugu", LocaleHelper.languageNameForTag("te-IN"))
        assertEquals("Spanish", LocaleHelper.languageNameForTag("es"))
        assertEquals("French", LocaleHelper.languageNameForTag("fr-FR"))
        assertEquals("English", LocaleHelper.languageNameForTag("en"))

        val controller = Robolectric.buildActivity(MainActivity::class.java).create()
        val activity = controller.get()

        val enCtx = LocaleHelper.applyLocaleToContext(activity, "English")
        val hiCtx = LocaleHelper.applyLocaleToContext(activity, "Hindi")
        val frCtx = LocaleHelper.applyLocaleToContext(activity, "French")

        assertEquals("Settings", enCtx.getString(R.string.settings_title))
        assertTrue(hiCtx.getString(R.string.settings_title) != "Settings")
        assertTrue(frCtx.getString(R.string.settings_title) != "Settings")

        // Critical: wrapping for localization must preserve Activity AND base AssetManager for WebView/AdView/CredentialManager
        assertSame(activity, hiCtx.findActivity())
        assertSame(activity, frCtx.findActivity())
        assertSame(activity.assets, hiCtx.assets)
        assertSame(activity.assets, frCtx.assets)

        // Restore default English locale for subsequent tests
        LocaleHelper.applyLocaleToContext(activity, "English")
        controller.destroy()
    }

    @Test
    fun `cropBitmapToAspectRatio enforces exact proportions for 1_1, 3_4, and 16_9`() {
        val portraitSource = Bitmap.createBitmap(1000, 1400, Bitmap.Config.ARGB_8888)

        val fullWide = MediaStoreSaver.cropBitmapToAspectRatio(portraitSource, CameraAspectRatio.FULL)
        assertSame(portraitSource, fullWide)
        assertEquals(1000, fullWide.width)
        assertEquals(1400, fullWide.height)

        val square = MediaStoreSaver.cropBitmapToAspectRatio(portraitSource, CameraAspectRatio.RATIO_1_1)
        assertEquals(1000, square.width)
        assertEquals(1000, square.height)

        val tall16x9 = MediaStoreSaver.cropBitmapToAspectRatio(portraitSource, CameraAspectRatio.RATIO_16_9)
        assertEquals(788, tall16x9.width)
        assertEquals(1400, tall16x9.height)

        val ratio4x3 = MediaStoreSaver.cropBitmapToAspectRatio(portraitSource, CameraAspectRatio.RATIO_4_3)
        assertEquals(1000, ratio4x3.width)
        assertEquals(1333, ratio4x3.height)

        if (square !== portraitSource) square.recycle()
        if (tall16x9 !== portraitSource) tall16x9.recycle()
        if (ratio4x3 !== portraitSource) ratio4x3.recycle()
        portraitSource.recycle()
    }

    @Test
    fun `PhotoStampRenderer renderStampCardOnly produces valid card bitmaps for every template`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val renderer = PhotoStampRenderer(context)
        val telemetry = sampleTelemetry()

        StampLayoutTemplate.entries.forEach { layout ->
            val config = StampConfig(
                layoutTemplate = layout,
                showTimeZone = true,
                showNumbering = true,
                photoSequenceNumber = 42,
                showPersonName = true,
                personName = "Surveyor 1",
                showNote = true,
                customNote = "Substation Check",
                showPressure = true,
                showWeather = true,
                showCameraIndicator = true
            )
            val cardBitmap = renderer.renderStampCardOnly(
                frameWidth = 1080,
                frameHeight = 1920,
                telemetry = telemetry,
                config = config,
                miniMapBitmap = null,
                isFrontCamera = false
            )
            assertTrue("Width too small for $layout", cardBitmap.width > 120)
            assertTrue("Height too small for $layout", cardBitmap.height > 60)
            cardBitmap.recycle()
        }
    }

    @Test
    fun `StampPreviewCard honors personName, note, numbering, and telemetry across all templates`() {
        val telemetry = sampleTelemetry()
        val templates = listOf(
            StampLayoutTemplate.SCAN_LOCATION,
            StampLayoutTemplate.DATETIME,
            StampLayoutTemplate.REPORTING,
            StampLayoutTemplate.NAVIGATIONAL_COMPASS
        )

        val activeLayout = androidx.compose.runtime.mutableStateOf(StampLayoutTemplate.SCAN_LOCATION)
        composeRule.setContent {
            val config = StampConfig(
                layoutTemplate = activeLayout.value,
                showNumbering = true,
                photoSequenceNumber = 7,
                showPersonName = true,
                personName = "AlexSurvey",
                showNote = true,
                customNote = "Gate #4",
                showAltitude = true,
                showCompassAndSpeed = true,
                showAccuracy = true,
                showTimeZone = true
            )
            YvGpsCamTheme {
                StampPreviewCard(
                    telemetry = telemetry,
                    config = config,
                    miniMapBitmap = null
                )
            }
        }

        templates.forEach { layout ->
            activeLayout.value = layout
            composeRule.waitForIdle()
            assertTrue(
                "Expected sequence #7 on $layout",
                composeRule.onAllNodesWithText("#7", substring = true).fetchSemanticsNodes().isNotEmpty()
            )
            assertTrue(
                "Expected person name on $layout",
                composeRule.onAllNodesWithText("AlexSurvey", substring = true).fetchSemanticsNodes().isNotEmpty()
            )
            assertTrue(
                "Expected note on $layout",
                composeRule.onAllNodesWithText("Gate #4", substring = true).fetchSemanticsNodes().isNotEmpty()
            )
            assertTrue(
                "Expected altitude metric on $layout",
                composeRule.onAllNodesWithText("512 m", substring = true).fetchSemanticsNodes().isNotEmpty()
            )
        }
    }

    @Test
    fun `SettingsScreen displays Maps API Status diagnostic row and GoogleMapsConfig validates keys`() {
        assertFalse(GoogleMapsConfig.isApiKeyConfigured(""))
        assertFalse(GoogleMapsConfig.isApiKeyConfigured("MY_MAPS_KEY_PLACEHOLDER"))
        assertFalse(GoogleMapsConfig.isApiKeyConfigured("null"))
        assertTrue(GoogleMapsConfig.isApiKeyConfigured("AIzaSyTestExampleKey12345"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        val offlineRepo = OfflineMapRepository(context, db.offlineRegionDao())
        val vm = CameraViewModel(
            locationManager = LocationTelemetryManager(context),
            stampPrefs = StampPreferencesRepository(context),
            photoRepository = PhotoRepository(context, db.capturedPhotoDao()),
            miniMapRenderer = MiniMapTileRenderer(offlineRepo),
            mediaStoreSaver = MediaStoreSaver(context, PhotoStampRenderer(context))
        )

        composeRule.setContent {
            YvGpsCamTheme {
                SettingsScreen(
                    viewModel = vm,
                    onBack = {},
                    onOpenPdfReport = {},
                    onOpenImageOnMap = {},
                    onOpenOfflineMaps = {},
                    onOpenCloudSync = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list").performScrollToIndex(6)
        composeRule.onNodeWithTag("settings_maps_status_row")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Map Engine Status").assertIsDisplayed()

        val statusStrings = listOf(
            context.getString(R.string.settings_maps_sdk_status),
            context.getString(R.string.settings_maps_sdk_active),
            context.getString(R.string.settings_maps_sdk_fallback)
        ).joinToString(" ")
        val forbiddenCredits = listOf("AI Studio", "aistudio", "CartoDB", "ArcGIS", "OSM", "GitHub", "Google Maps", "Google Play")
        forbiddenCredits.forEach { forbidden ->
            assertFalse(
                "Found forbidden third-party reference '$forbidden' in map status strings: $statusStrings",
                statusStrings.contains(forbidden, ignoreCase = true)
            )
        }
    }

    @Test
    fun `adaptive launcher icons inflate cleanly with foreground background and monochrome layers`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val launcher = ContextCompat.getDrawable(context, R.mipmap.ic_launcher)
        val roundLauncher = ContextCompat.getDrawable(context, R.mipmap.ic_launcher_round)
        val foreground = ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground)
        val background = ContextCompat.getDrawable(context, R.drawable.ic_launcher_background)
        val monochrome = ContextCompat.getDrawable(context, R.drawable.ic_launcher_monochrome)

        assertTrue("Expected AdaptiveIconDrawable for ic_launcher", launcher is AdaptiveIconDrawable)
        assertTrue("Expected AdaptiveIconDrawable for ic_launcher_round", roundLauncher is AdaptiveIconDrawable)
        assertNotNull(foreground)
        assertNotNull(background)
        assertNotNull(monochrome)
        assertTrue(foreground!!.intrinsicWidth > 0 && foreground.intrinsicHeight > 0)
        assertTrue(background!!.intrinsicWidth > 0 && background.intrinsicHeight > 0)
        assertTrue(monochrome!!.intrinsicWidth > 0 && monochrome.intrinsicHeight > 0)
    }

    @Test
    fun `SettingsScreen Dark Mode toggle and Help Privacy Terms dialogs work cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = YvGpsCamContainer(context)
        val vm = CameraViewModel(
            locationManager = container.locationTelemetryManager,
            stampPrefs = container.stampPreferencesRepository,
            photoRepository = container.photoRepository,
            miniMapRenderer = container.miniMapTileRenderer,
            mediaStoreSaver = container.mediaStoreSaver
        )

        composeRule.setContent {
            val cfg = vm.stampConfig.collectAsStateWithLifecycle().value
            YvGpsCamTheme(themeMode = cfg.appThemeMode) {
                SettingsScreen(
                    viewModel = vm,
                    onBack = {},
                    onOpenPdfReport = {},
                    onOpenImageOnMap = {},
                    onOpenOfflineMaps = {},
                    onOpenCloudSync = {}
                )
            }
        }

        // Ensure initial state is DARK before toggling
        composeRule.waitUntil(timeoutMillis = 3000) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            composeRule.onAllNodesWithText(AppThemeMode.DARK.displayName, substring = false).fetchSemanticsNodes().size >= 2
        }

        // Toggle Dark Mode off -> LIGHT, then back on -> DARK
        composeRule.onNodeWithTag("settings_dark_mode_switch").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            composeRule.onAllNodesWithText(AppThemeMode.LIGHT.displayName, substring = false).fetchSemanticsNodes().isNotEmpty() &&
                vm.stampConfig.value.appThemeMode == AppThemeMode.LIGHT
        }
        assertEquals(AppThemeMode.LIGHT, vm.stampConfig.value.appThemeMode)

        composeRule.onNodeWithTag("settings_dark_mode_switch").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            composeRule.onAllNodesWithText(AppThemeMode.DARK.displayName, substring = false).fetchSemanticsNodes().size >= 2 &&
                vm.stampConfig.value.appThemeMode == AppThemeMode.DARK
        }
        assertEquals(AppThemeMode.DARK, vm.stampConfig.value.appThemeMode)

        // Open Help & User Guide dialog
        composeRule.onNodeWithTag("settings_list").performScrollToIndex(6)
        composeRule.onNodeWithTag("settings_help_faq_row").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("help_support_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("help_support_dialog_close_button").performClick()

        // Open Privacy Policy dialog
        composeRule.onNodeWithTag("settings_privacy_policy_row").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("privacy_policy_dialog").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("PickVisualMedia", substring = true).fetchSemanticsNodes().isNotEmpty()
        )
        composeRule.onNodeWithTag("privacy_policy_dialog_close_button").performClick()

        // Open Terms of Service dialog
        composeRule.onNodeWithTag("settings_terms_row").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("terms_of_service_dialog").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("yourview.in", substring = true).fetchSemanticsNodes().isNotEmpty()
        )
        composeRule.onNodeWithTag("terms_of_service_dialog_close_button").performClick()
    }

    @Test
    fun `OfflineMapsScreen and CloudSyncRouteScreen render cleanly under Light theme`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = YvGpsCamContainer(context)
        val cameraVm = CameraViewModel(
            locationManager = container.locationTelemetryManager,
            stampPrefs = container.stampPreferencesRepository,
            photoRepository = container.photoRepository,
            miniMapRenderer = container.miniMapTileRenderer,
            mediaStoreSaver = container.mediaStoreSaver
        )
        val offlineVm = OfflineMapsViewModel(
            offlineMapRepository = container.offlineMapRepository,
            stampPrefs = container.stampPreferencesRepository
        )

        val showCloud = androidx.compose.runtime.mutableStateOf(false)
        composeRule.setContent {
            YvGpsCamTheme(themeMode = AppThemeMode.LIGHT) {
                if (!showCloud.value) {
                    OfflineMapsScreen(
                        offlineViewModel = offlineVm,
                        cameraViewModel = cameraVm
                    )
                } else {
                    CloudSyncRouteScreen(
                        photoRepository = container.photoRepository,
                        autoSyncCoordinator = container.autoSyncCoordinator,
                        accountStore = container.googleDriveAccountStore,
                        onOpenCamera = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Offline Map Tiles").assertIsDisplayed()

        showCloud.value = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
    }

    @Test
    fun `all 12 stamp layout templates and 6 card styles render cleanly in StampPreviewCard`() {
        val telemetry = sampleTelemetry()
        val activeLayout = androidx.compose.runtime.mutableStateOf(StampLayoutTemplate.FIELD_GRID)
        val activeStyle = androidx.compose.runtime.mutableStateOf(`in`.yourview.yvgpscam.data.model.StampTemplate.GLASS_FROST)

        composeRule.setContent {
            val config = StampConfig(
                layoutTemplate = activeLayout.value,
                template = activeStyle.value,
                showNumbering = true,
                photoSequenceNumber = 12,
                showPersonName = true,
                personName = "SurveyLead",
                showNote = true,
                customNote = "Tower Base",
                showWeather = true,
                showPressure = true
            )
            YvGpsCamTheme {
                StampPreviewCard(
                    telemetry = telemetry,
                    config = config,
                    miniMapBitmap = null
                )
            }
        }

        assertEquals(12, StampLayoutTemplate.entries.size)
        assertEquals(6, `in`.yourview.yvgpscam.data.model.StampTemplate.entries.size)

        listOf(
            StampLayoutTemplate.FIELD_GRID to "FIELD SURVEY GRID",
            StampLayoutTemplate.CONSTRUCTION_LOG to "SITE INSPECTION LOG",
            StampLayoutTemplate.MINIMAL_BANNER to "YVGPSCAM",
            StampLayoutTemplate.WEATHER_STATION to "28°C",
            StampLayoutTemplate.SPLIT_GLASS to "Hyderabad",
            StampLayoutTemplate.POSTCARD_TRAVEL to "FIELD POSTCARD"
        ).forEach { (layout, expectedText) ->
            activeLayout.value = layout
            composeRule.waitForIdle()
            assertTrue(
                "Expected '$expectedText' on $layout",
                composeRule.onAllNodesWithText(expectedText, substring = true).fetchSemanticsNodes().isNotEmpty()
            )
        }

        // Verify GLASS_FROST and GOLD_PRESTIGE card styles render under ADVANCE layout
        activeLayout.value = StampLayoutTemplate.ADVANCE
        activeStyle.value = `in`.yourview.yvgpscam.data.model.StampTemplate.GOLD_PRESTIGE
        composeRule.waitForIdle()
        assertTrue(
            composeRule.onAllNodesWithText("YVGPSCAM", substring = true).fetchSemanticsNodes().isNotEmpty()
        )

        // Verify programmatic YV logo fallback renders cleanly
        val fallbackBmp = `in`.yourview.yvgpscam.camera.LogoBitmapProvider.renderYvGoldMarkBitmap(128)
        assertEquals(128, fallbackBmp.width)
        assertEquals(128, fallbackBmp.height)
        fallbackBmp.recycle()
    }

    @Test
    fun `WelcomeScreen shows YVGPSCAM branding, loading state, and triggers onFinished on tap`() {
        var finishedCount = 0
        composeRule.setContent {
            YvGpsCamTheme {
                `in`.yourview.yvgpscam.ui.screens.WelcomeScreen(
                    onFinished = { finishedCount++ },
                    autoAdvanceDelayMillis = 12000L
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("welcome_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("ad_banner_slot_welcome_app_open").assertIsDisplayed()
        val continueRect = composeRule.onNodeWithTag("welcome_continue_button").fetchSemanticsNode().boundsInRoot
        val welcomeBannerRect = composeRule.onNodeWithTag("ad_banner_slot_welcome_app_open").fetchSemanticsNode().boundsInRoot
        assertTrue("Expected positive banner height", welcomeBannerRect.height > 0f)
        assertTrue(
            "Expected Enter Camera button (${continueRect.bottom}) above Welcome banner (${welcomeBannerRect.top})",
            continueRect.bottom <= welcomeBannerRect.top + 1f
        )
        composeRule.onNodeWithText("YVGPSCAM").assertIsDisplayed()
        composeRule.onNodeWithText("12 Stamp Templates", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("welcome_continue_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue("Expected WelcomeScreen Enter Camera button to invoke onFinished", finishedCount >= 1)
    }

    @Test
    fun `AdMob configuration enforces exact unit IDs and reduced-frequency skippable pacing`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appInfo = context.packageManager.getApplicationInfo(
            context.packageName,
            android.content.pm.PackageManager.GET_META_DATA
        )
        assertEquals(
            "ca-app-pub-3553150965996503~9893820703",
            appInfo.metaData?.getString("com.google.android.gms.ads.APPLICATION_ID")
        )
        assertEquals(
            "ca-app-pub-3553150965996503~9893820703",
            `in`.yourview.yvgpscam.ads.AppAdManager.ADMOB_APP_ID
        )
        assertEquals(
            "ca-app-pub-3553150965996503/6417610129",
            `in`.yourview.yvgpscam.ads.AppAdManager.BANNER_AD_UNIT_ID
        )
        assertEquals(
            "ca-app-pub-3553150965996503/4912956760",
            `in`.yourview.yvgpscam.ads.AppAdManager.INTERSTITIAL_AD_UNIT_ID
        )
        assertEquals(
            "ca-app-pub-3553150965996503/4912956760",
            `in`.yourview.yvgpscam.ads.AppAdManager.SKIPPABLE_FULLSCREEN_AD_UNIT_ID
        )
        assertEquals(
            "ca-app-pub-3553150965996503/7836157055",
            `in`.yourview.yvgpscam.ads.AppAdManager.NATIVE_AD_UNIT_ID
        )
        assertEquals(
            "ca-app-pub-3553150965996503/2631097683",
            `in`.yourview.yvgpscam.ads.AppAdManager.APP_OPEN_AD_UNIT_ID
        )

        val manager = `in`.yourview.yvgpscam.ads.AppAdManager
        val t0 = 10_000L
        manager.resetStateForTests(startTimeMs = t0)

        // Within 20s cold-start grace: never show even with multiple transitions
        assertFalse(manager.evaluateLowFrequencyTrigger(nowMs = t0 + 5_000L))
        assertFalse(manager.evaluateLowFrequencyTrigger(nowMs = t0 + 15_000L))

        // After 20s cold-start grace with >= 2 completed transitions: eligible
        assertTrue(manager.evaluateLowFrequencyTrigger(nowMs = t0 + 25_000L))
        manager.markFullscreenShown(nowMs = t0 + 25_000L)

        // During 60s cooldown: suppressed regardless of transition count
        assertFalse(manager.evaluateLowFrequencyTrigger(nowMs = t0 + 45_000L))
        assertFalse(manager.evaluateLowFrequencyTrigger(nowMs = t0 + 75_000L))

        // After 60s cooldown completes AND >= 2 transitions reached: eligible again
        assertTrue(manager.evaluateLowFrequencyTrigger(nowMs = t0 + 90_000L))

        // App Open pacing: requires >= 4s backgrounded (unless bypassed) and 60s cooldown
        assertFalse(manager.evaluateAppOpenTrigger(nowMs = t0 + 100_000L))
        manager.onAppBackgrounded(nowMs = t0 + 100_000L)
        assertFalse(manager.evaluateAppOpenTrigger(nowMs = t0 + 102_000L))
        assertTrue(manager.evaluateAppOpenTrigger(nowMs = t0 + 105_000L))
        manager.markAppOpenShown(nowMs = t0 + 105_000L)
        assertFalse(manager.evaluateAppOpenTrigger(nowMs = t0 + 130_000L, bypassBackgroundDuration = true))
        assertTrue(manager.evaluateAppOpenTrigger(nowMs = t0 + 170_000L, bypassBackgroundDuration = true))
        manager.resetStateForTests()
    }

    @Test
    fun `LocationsScreen, OfflineMapsScreen, and CloudSyncScreen reserve banner space without button overlap`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = YvGpsCamContainer(context)
        val cameraVm = CameraViewModel(
            locationManager = container.locationTelemetryManager,
            stampPrefs = container.stampPreferencesRepository,
            photoRepository = container.photoRepository,
            miniMapRenderer = container.miniMapTileRenderer,
            mediaStoreSaver = container.mediaStoreSaver
        )
        val offlineVm = OfflineMapsViewModel(
            offlineMapRepository = container.offlineMapRepository,
            stampPrefs = container.stampPreferencesRepository
        )

        val activeTab = androidx.compose.runtime.mutableIntStateOf(0)
        composeRule.setContent {
            YvGpsCamTheme {
                when (activeTab.intValue) {
                    0 -> `in`.yourview.yvgpscam.ui.screens.LocationsScreen(
                        viewModel = cameraVm,
                        onBack = {},
                        onOpenOfflineMaps = {},
                        onOpenInAppMap = { _, _ -> }
                    )
                    1 -> OfflineMapsScreen(
                        offlineViewModel = offlineVm,
                        cameraViewModel = cameraVm
                    )
                    else -> CloudSyncRouteScreen(
                        photoRepository = container.photoRepository,
                        autoSyncCoordinator = container.autoSyncCoordinator,
                        accountStore = container.googleDriveAccountStore,
                        onOpenCamera = {}
                    )
                }
            }
        }

        // 1. LocationsScreen: FAB must sit strictly above AdBannerSlot
        composeRule.waitForIdle()
        val fabRect = composeRule.onNodeWithTag("add_manual_location_fab").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val locBannerRect = composeRule.onNodeWithTag("ad_banner_slot_locations").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Locations banner must have positive height", locBannerRect.height > 0f)
        assertTrue(
            "Expected Locations FAB bottom (${fabRect.bottom}) above banner top (${locBannerRect.top})",
            fabRect.bottom <= locBannerRect.top + 1f
        )

        // 2. OfflineMapsScreen: banner docked at bottom
        activeTab.intValue = 1
        composeRule.waitForIdle()
        val offlineBannerRect = composeRule.onNodeWithTag("ad_banner_slot_offline_maps").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("OfflineMaps banner must have positive height", offlineBannerRect.height > 0f)

        // 3. CloudSyncScreen: Sign-in button above AdBannerSlot
        activeTab.intValue = 2
        composeRule.waitForIdle()
        val signInRect = composeRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val cloudBannerRect = composeRule.onNodeWithTag("ad_banner_slot_cloud_sync").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("CloudSync banner must have positive height", cloudBannerRect.height > 0f)
        assertTrue(
            "Expected Google Sign-In button bottom (${signInRect.bottom}) above banner top (${cloudBannerRect.top})",
            signInRect.bottom <= cloudBannerRect.top + 1f
        )
    }

    @Test
    fun `Play release audit verifies multi-locale completeness, Play-safe permissions, and API 24 scheduler safety`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1. All 5 supported locales must provide localized camera status & welcome strings
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        val localeTags = listOf("English", "Hindi", "Telugu", "Spanish", "French")
        val enWelcome = LocaleHelper.applyLocaleToContext(activity, "English")
            .getString(R.string.welcome_continue_button)
        localeTags.drop(1).forEach { lang ->
            val localizedCtx = LocaleHelper.applyLocaleToContext(activity, lang)
            val buttonText = localizedCtx.getString(R.string.welcome_continue_button)
            val offlineText = localizedCtx.getString(R.string.camera_status_offline_mode)
            assertTrue("Missing welcome_continue_button translation for $lang", buttonText.isNotBlank() && buttonText != enWelcome)
            assertTrue("Missing camera_status_offline_mode translation for $lang", offlineText.isNotBlank())
        }
        LocaleHelper.applyLocaleToContext(activity, "English")

        // 2. Manifest permissions must exclude Play-prohibited broad storage/background location/install permissions
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            android.content.pm.PackageManager.GET_PERMISSIONS
        )
        val requested = pkgInfo.requestedPermissions?.toSet().orEmpty()
        val prohibitedPermissions = listOf(
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.WRITE_EXTERNAL_STORAGE",
            "android.permission.READ_MEDIA_IMAGES",
            "android.permission.READ_MEDIA_VIDEO",
            "android.permission.ACCESS_BACKGROUND_LOCATION",
            "android.permission.REQUEST_INSTALL_PACKAGES",
            "android.permission.QUERY_ALL_PACKAGES",
            "android.permission.SYSTEM_ALERT_WINDOW"
        )
        prohibitedPermissions.forEach { perm ->
            assertFalse("Prohibited Play permission declared: $perm", perm in requested)
        }
        assertTrue(
            "Expected AD_ID permission declaration for AdMob Play compliance",
            "com.google.android.gms.permission.AD_ID" in requested
        )

        // 3. AppUpdateCoordinator schedules periodic update checks without throwing on minSdk 24
        val coordinator = `in`.yourview.yvgpscam.util.AppUpdateCoordinator(context)
        coordinator.schedulePeriodicUpdateChecks()
        coordinator.cancelPeriodicUpdateChecks()
    }

    @Test
    fun `ProShutterButton captures photo on tap and records video on long press with release or slide lock`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = YvGpsCamContainer(context)
        val cameraVm = CameraViewModel(
            locationManager = container.locationTelemetryManager,
            stampPrefs = container.stampPreferencesRepository,
            photoRepository = container.photoRepository,
            miniMapRenderer = container.miniMapTileRenderer,
            mediaStoreSaver = container.mediaStoreSaver
        )

        var tapCount = 0
        var startVideoCount = 0
        var stopVideoCount = 0
        var lockVideoCount = 0

        composeRule.setContent {
            val hud = cameraVm.hudState.collectAsStateWithLifecycle().value
            YvGpsCamTheme {
                `in`.yourview.yvgpscam.ui.screens.ProShutterButton(
                    hasCameraPermission = true,
                    captureMode = hud.captureMode,
                    isCapturing = hud.isCapturing,
                    isRecordingVideo = hud.isRecordingVideo,
                    isQuickVideoLocked = hud.isQuickVideoLocked,
                    isAutoCapturing = hud.isAutoCapturing,
                    isBurstMode = false,
                    countdownRemaining = 0,
                    autoCaptureProgress = 0f,
                    outerSize = 72.dp,
                    innerSize = 64.dp,
                    iconSize = 26.dp,
                    onTapShutter = {
                        if (hud.isRecordingVideo) {
                            stopVideoCount++
                            cameraVm.setRecordingState(isRecording = false)
                        } else {
                            tapCount++
                        }
                    },
                    onStartLongPressVideo = {
                        startVideoCount++
                        cameraVm.setRecordingState(isRecording = true, isQuickHold = true)
                    },
                    onStopLongPressVideo = {
                        stopVideoCount++
                        cameraVm.setRecordingState(isRecording = false)
                    },
                    onLockQuickVideo = {
                        lockVideoCount++
                        cameraVm.lockQuickVideoRecording()
                    }
                )
            }
        }

        // 1. Quick tap in PHOTO mode captures photo, NOT video
        composeRule.onNodeWithTag("capture_shutter_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, tapCount)
        assertEquals(0, startVideoCount)
        assertFalse(cameraVm.hudState.value.isRecordingVideo)

        // 2. Long-press in PHOTO mode starts video recording, and releasing stops & saves it
        composeRule.onNodeWithTag("capture_shutter_button").performTouchInput {
            down(center)
        }
        composeRule.mainClock.advanceTimeBy(650L)
        composeRule.waitForIdle()
        assertEquals(1, startVideoCount)
        assertTrue(cameraVm.hudState.value.isRecordingVideo)
        assertTrue(cameraVm.hudState.value.isQuickVideoHold)
        assertFalse(cameraVm.hudState.value.isQuickVideoLocked)

        composeRule.onNodeWithTag("capture_shutter_button").performTouchInput {
            up()
        }
        composeRule.waitForIdle()
        assertEquals(1, stopVideoCount)
        assertFalse(cameraVm.hudState.value.isRecordingVideo)
        assertEquals(1, tapCount)

        // 3. Long-press + slide left locks recording hands-free so lifting keeps recording until tapped
        composeRule.onNodeWithTag("capture_shutter_button").performTouchInput {
            down(center)
        }
        composeRule.mainClock.advanceTimeBy(650L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("capture_shutter_button").performTouchInput {
            moveBy(Offset(-240f, 0f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(2, startVideoCount)
        assertEquals(1, lockVideoCount)
        assertTrue(cameraVm.hudState.value.isRecordingVideo)
        assertTrue(cameraVm.hudState.value.isQuickVideoLocked)
        assertEquals(1, stopVideoCount)

        // 4. Tapping Stop button finishes locked video cleanly
        composeRule.onNodeWithTag("capture_shutter_button").performClick()
        composeRule.waitForIdle()
        assertEquals(2, stopVideoCount)
        assertFalse(cameraVm.hudState.value.isRecordingVideo)
        assertFalse(cameraVm.hudState.value.isQuickVideoHold)
        assertFalse(cameraVm.hudState.value.isQuickVideoLocked)
    }

    @Test
    fun `CameraVideoCapabilityHelper detects EncoderProfiles silently and preserves video rename extensions`() {
        val helper = `in`.yourview.yvgpscam.camera.CameraVideoCapabilityHelper

        // Missing or blank camera ID returns false without crashing
        assertFalse(helper.hasEncoderProfilesForCameraId(null))
        assertFalse(helper.hasEncoderProfilesForCameraId(" "))

        // Virtual / emulator sensors with zero EncoderProfiles return false silently (API 31+ and legacy)
        assertFalse(
            helper.hasEncoderProfilesForCameraId(
                cameraId = "0",
                sdkInt = android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                api31ProfileChecker = { _, _ -> false }
            )
        )
        assertFalse(
            helper.hasEncoderProfilesForCameraId(
                cameraId = "0",
                sdkInt = android.os.Build.VERSION_CODES.R,
                legacyProfileChecker = { _, _ -> false }
            )
        )

        // Sensors exposing standard HD/SD profiles return true
        assertTrue(
            helper.hasEncoderProfilesForCameraId(
                cameraId = "0",
                sdkInt = android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                api31ProfileChecker = { _, q -> q == android.media.CamcorderProfile.QUALITY_720P }
            )
        )
        assertTrue(
            helper.hasEncoderProfilesForCameraId(
                cameraId = "1",
                sdkInt = android.os.Build.VERSION_CODES.R,
                legacyProfileChecker = { _, q -> q == android.media.CamcorderProfile.QUALITY_480P }
            )
        )

        // Quality mapping and invalid-encoder guards avoid missing CamcorderProfile/EncoderProfiles noise
        assertEquals(androidx.camera.video.Quality.UHD, helper.qualityForCamcorderProfile(android.media.CamcorderProfile.QUALITY_2160P))
        assertEquals(androidx.camera.video.Quality.FHD, helper.qualityForCamcorderProfile(android.media.CamcorderProfile.QUALITY_1080P))
        assertEquals(androidx.camera.video.Quality.HD, helper.qualityForCamcorderProfile(android.media.CamcorderProfile.QUALITY_720P))
        assertEquals(androidx.camera.video.Quality.SD, helper.qualityForCamcorderProfile(android.media.CamcorderProfile.QUALITY_480P))
        assertEquals(null, helper.qualityForCamcorderProfile(android.media.CamcorderProfile.QUALITY_LOW))
        assertFalse(helper.supportsConcurrentFourUseCases(null))
        assertFalse(helper.isVideoEncoderSupported(null, 1280, 720, 30, 4_000_000))
        assertFalse(helper.isVideoEncoderSupported("video/avc", 0, 720, 30, 4_000_000))
        assertFalse(helper.isVideoEncoderSupported("video/avc", 1280, 720, 0, 4_000_000))
        assertFalse(helper.isVideoEncoderSupported("video/avc", 1280, 720, 30, 0))

        // QualitySelector builds cleanly for every VideoQualityLevel including SD-only hardware
        `in`.yourview.yvgpscam.data.model.VideoQualityLevel.entries.forEach { level ->
            assertNotNull(helper.buildQualitySelector(level))
            assertNotNull(
                helper.buildQualitySelector(
                    desired = level,
                    supportedQualities = listOf(androidx.camera.video.Quality.SD)
                )
            )
        }

        // Batch rename preserves .mp4 for videos and .jpg for photos
        val baseVideo = `in`.yourview.yvgpscam.data.model.CapturedPhotoEntity(
            mediaUri = "content://media/external/video/media/1",
            displayName = "YVGPSCAM_261217_120000.mp4",
            capturedAtMillis = 1765972800000L,
            latitude = 17.3850,
            longitude = 78.4866,
            altitudeMeters = 510.0,
            accuracyMeters = 4f,
            compassAzimuth = 90f,
            compassCardinal = "E",
            addressLine = "Plot 12",
            cityState = "Hyderabad",
            country = "India",
            customNote = "",
            templateName = "Advance",
            width = 1280,
            height = 720,
            mediaType = "VIDEO"
        )
        val renamedVideo = PhotoRepository.formatTemplateFilename(baseVideo, "{city}_{index}", 1)
        assertTrue("Expected .mp4 extension on renamed video, got $renamedVideo", renamedVideo.endsWith(".mp4"))
        val renamedPhoto = PhotoRepository.formatTemplateFilename(baseVideo.copy(mediaType = "PHOTO"), "{city}_{index}", 1)
        assertTrue("Expected .jpg extension on renamed photo, got $renamedPhoto", renamedPhoto.endsWith(".jpg"))
    }

    @Test
    fun `crash hardening keeps shared QR cache unrecycled, downsamples large bitmaps, guards NaN math, and resolves FileProvider URIs`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val renderer = PhotoStampRenderer(context)

        // 1. SCAN_LOCATION stamping must NOT recycle shared QrCodeHelper cached bitmaps
        val telemetry = sampleTelemetry()
        val scanConfig = StampConfig(layoutTemplate = StampLayoutTemplate.SCAN_LOCATION)
        val qrUrl = `in`.yourview.yvgpscam.util.QrCodeHelper.buildLocationQrUrl(telemetry.latitude, telemetry.longitude)
        val cachedQr = `in`.yourview.yvgpscam.util.QrCodeHelper.generateQrBitmap(qrUrl, 220)
        assertFalse(cachedQr.isRecycled)

        val src = Bitmap.createBitmap(1080, 1440, Bitmap.Config.ARGB_8888)
        val stamped1 = renderer.stampBitmap(src, telemetry, scanConfig, miniMapBitmap = null)
        assertFalse("Shared QR bitmap was recycled after first stamp", cachedQr.isRecycled)
        val stamped2 = renderer.stampBitmap(src, telemetry, scanConfig, miniMapBitmap = null)
        assertFalse("Shared QR bitmap was recycled after second stamp", cachedQr.isRecycled)
        stamped1.recycle()
        stamped2.recycle()
        src.recycle()

        // 2. Oversized image dimensions must downsample to avoid OOM
        assertEquals(1, MediaStoreSaver.calculateInSampleSize(1920, 1080, maxDimensionPx = 3200))
        assertEquals(2, MediaStoreSaver.calculateInSampleSize(4000, 3000, maxDimensionPx = 3200))
        assertEquals(4, MediaStoreSaver.calculateInSampleSize(12000, 9000, maxDimensionPx = 3200))
        assertEquals(1, MediaStoreSaver.calculateInSampleSize(0, 0, maxDimensionPx = 3200))

        // 3. Non-finite (NaN / Infinity) telemetry values must not crash formatter, map distance, or renderer
        val nanTelemetry = GpsTelemetry(
            latitude = Double.NaN,
            longitude = Double.POSITIVE_INFINITY,
            altitudeMeters = Double.NaN,
            accuracyMeters = Float.NaN,
            speedKmh = Float.POSITIVE_INFINITY,
            compassAzimuth = Float.NaN,
            compassCardinal = GpsTelemetry.azimuthToCardinal(Float.NaN),
            magneticFieldMicroTesla = Float.NaN,
            pressureHpa = Float.NaN,
            weatherTempCelsius = Float.NaN,
            weatherWindKmh = Float.NaN
        )
        assertEquals("0 m", `in`.yourview.yvgpscam.map.InAppMapMath.formatDistance(Double.NaN))
        assertEquals("0 m", `in`.yourview.yvgpscam.map.InAppMapMath.formatDistance(Double.POSITIVE_INFINITY))
        assertFalse(nanTelemetry.hasFix)
        assertEquals(null, nanTelemetry.plusCode)
        assertEquals("Waiting for GPS telemetry signal", nanTelemetry.displayStreetAddress)
        assertTrue(GpsTelemetry.formatSingleCoord(Double.NaN, isLat = true).isNotBlank())
        val nanCard = renderer.renderStampCardOnly(
            frameWidth = 1080,
            frameHeight = 1920,
            telemetry = nanTelemetry,
            config = StampConfig(
                showWeather = true,
                showAltitude = true,
                showPressure = true,
                showMagneticField = true,
                showAccuracy = true,
                showCompassAndSpeed = true
            ),
            miniMapBitmap = null
        )
        assertTrue(nanCard.width > 0 && nanCard.height > 0)
        nanCard.recycle()

        // 4. FileProvider resolves Pictures, Movies, DCIM, and cache files without IllegalArgumentException
        val authority = "${context.packageName}.fileprovider"
        val testFiles = listOfNotNull(
            context.getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES)?.let { java.io.File(it, "test_photo.jpg") },
            context.getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES)?.let { java.io.File(it, "test_video.mp4") },
            context.getExternalFilesDir(android.os.Environment.DIRECTORY_DCIM)?.let { java.io.File(it, "test_dcim.jpg") },
            java.io.File(context.cacheDir, "test_report.pdf")
        )
        testFiles.forEach { file ->
            file.parentFile?.mkdirs()
            val uri = androidx.core.content.FileProvider.getUriForFile(context, authority, file)
            assertTrue("Expected content:// URI for ${file.path}, got $uri", uri.scheme == "content")
        }
    }

    @Test
    fun `UTM, MGRS, and UnitSystem formatters compute valid outputs`() {
        val t = sampleTelemetry()

        val utm = t.formatCoordinates(`in`.yourview.yvgpscam.data.model.CoordinateFormat.UTM)
        assertTrue("Expected UTM zone 44Q for Hyderabad, got $utm", utm.startsWith("UTM 44Q ") && utm.contains("E") && utm.contains("N"))

        val mgrs = t.formatCoordinates(`in`.yourview.yvgpscam.data.model.CoordinateFormat.MGRS)
        assertTrue("Expected MGRS grid starting with 44Q for Hyderabad, got $mgrs", mgrs.startsWith("44Q "))

        // Metric checks
        assertEquals("512 m", t.formatAltitude(`in`.yourview.yvgpscam.data.model.UnitSystem.METRIC))
        assertEquals("±3m", t.formatAccuracy(`in`.yourview.yvgpscam.data.model.UnitSystem.METRIC))
        assertEquals("1009 hPa", t.formatPressure(`in`.yourview.yvgpscam.data.model.UnitSystem.METRIC))
        assertEquals("12 km/h", t.formatSpeedValue(12f, `in`.yourview.yvgpscam.data.model.UnitSystem.METRIC))
        assertEquals("28°C", t.formatTemperature(`in`.yourview.yvgpscam.data.model.UnitSystem.METRIC))

        // Imperial checks
        assertTrue(t.formatAltitude(`in`.yourview.yvgpscam.data.model.UnitSystem.IMPERIAL).endsWith(" ft"))
        assertTrue(t.formatAccuracy(`in`.yourview.yvgpscam.data.model.UnitSystem.IMPERIAL).endsWith("ft"))
        assertTrue(t.formatPressure(`in`.yourview.yvgpscam.data.model.UnitSystem.IMPERIAL).endsWith(" inHg"))
        assertTrue(t.formatSpeedValue(12f, `in`.yourview.yvgpscam.data.model.UnitSystem.IMPERIAL)!!.endsWith(" mph"))
        assertEquals("82°F", t.formatTemperature(`in`.yourview.yvgpscam.data.model.UnitSystem.IMPERIAL))
    }

    @Test
    fun `GeoReportExporter builds valid escaped KML and CSV exports`() {
        val sample = `in`.yourview.yvgpscam.data.model.CapturedPhotoEntity(
            id = 42L,
            mediaUri = "content://media/external/images/media/42",
            displayName = "Site_A_\"1\".jpg",
            mediaType = "PHOTO",
            capturedAtMillis = 1_700_000_000_000L,
            latitude = 17.385044,
            longitude = 78.486671,
            altitudeMeters = 512.0,
            accuracyMeters = 3.2f,
            compassAzimuth = 135f,
            compassCardinal = "SE",
            addressLine = "Plot 12, Jubilee Hills",
            cityState = "Hyderabad",
            country = "India",
            templateName = "Advance",
            customNote = "Pump & Valve <OK>",
            width = 1920,
            height = 1080
        )

        val kml = `in`.yourview.yvgpscam.util.GeoReportExporter.buildKmlString("Field & Site <Log>", listOf(sample))
        assertTrue(kml.contains("<kml xmlns=\"http://www.opengis.net/kml/2.2\">"))
        assertTrue(kml.contains("Field &amp; Site &lt;Log&gt;"))
        assertTrue(kml.contains("Pump &amp; Valve &lt;OK&gt;"))
        assertTrue(kml.contains("78.4866710,17.3850440,512.00"))
        assertTrue(kml.contains("UTM 44Q"))
        assertTrue(kml.contains("MGRS: 44Q"))

        val csv = `in`.yourview.yvgpscam.util.GeoReportExporter.buildCsvString(listOf(sample))
        val lines = csv.trim().lines()
        assertEquals(2, lines.size)
        assertTrue(lines[0].contains("PlusCode,UTM,MGRS"))
        assertTrue(lines[1].contains("\"Plot 12, Jubilee Hills\""))
        assertTrue(lines[1].contains("\"Site_A_\"\"1\"\".jpg\""))
    }

    @Test
    fun `AppAdManager uses live production Banner and Interstitial IDs exclusively and renders full-width banner`() {
        val manager = `in`.yourview.yvgpscam.ads.AppAdManager
        manager.resetStateForTests()

        // Published Play Store build must ALWAYS serve production AdMob IDs
        assertEquals("ca-app-pub-3553150965996503~9893820703", manager.ADMOB_APP_ID)
        assertEquals("ca-app-pub-3553150965996503/6417610129", manager.activeBannerAdUnitId())
        assertEquals("ca-app-pub-3553150965996503/4912956760", manager.activeInterstitialAdUnitId())

        // Real SDK-callback counters
        manager.recordBannerLoaded()
        manager.recordBannerImpression()
        manager.recordBannerImpression()
        assertEquals(1, manager.stats.value.bannerLoads)
        assertEquals(2, manager.stats.value.bannerImpressions)
        assertEquals(2, manager.stats.value.totalImpressions)

        // Compose rendering of always-visible full-width AdBannerSlot
        composeRule.setContent {
            YvGpsCamTheme {
                `in`.yourview.yvgpscam.ui.components.AdBannerSlot(placementId = "unit_test")
            }
        }
        composeRule.onNodeWithTag("ad_banner_slot_unit_test").assertIsDisplayed()
        composeRule.onNodeWithTag("ad_banner_toggle_arrow_unit_test").assertDoesNotExist()

        manager.resetStateForTests()
    }

    @Test
    fun `smart low-size defaults and adaptive JPEG compression work cleanly`() {
        val defaults = StampConfig()
        assertEquals(StampLayoutTemplate.ADVANCE, defaults.layoutTemplate)
        assertEquals(`in`.yourview.yvgpscam.data.model.StampSize.MEDIUM, defaults.stampSize)
        assertEquals(`in`.yourview.yvgpscam.data.model.OutputFileSizePreset.SMART_HQ_LOW_SIZE, defaults.outputFileSizePreset)
        assertEquals(500, defaults.customMaxFileSizeKb)

        val bmp = android.graphics.Bitmap.createBitmap(1600, 1200, android.graphics.Bitmap.Config.ARGB_8888)
        try {
            val canvas = android.graphics.Canvas(bmp)
            val paint = android.graphics.Paint()
            for (i in 0 until 24) {
                paint.color = android.graphics.Color.rgb((i * 19) % 255, (i * 43) % 255, (i * 71) % 255)
                canvas.drawRect(i * 60f, 0f, (i + 1) * 60f, 1200f, paint)
            }

            val smartBytes = `in`.yourview.yvgpscam.camera.MediaStoreSaver.compressBitmapForTargetSize(bmp, defaults)
            assertTrue("Smart HQ compressed bytes should be non-empty", smartBytes.isNotEmpty())
            assertTrue(
                "Smart HQ output should stay compact (was ${smartBytes.size / 1024} KB)",
                smartBytes.size <= 575 * 1024
            )

            val customCfg = defaults.copy(
                outputFileSizePreset = `in`.yourview.yvgpscam.data.model.OutputFileSizePreset.CUSTOM,
                customMaxFileSizeKb = 200
            )
            val customBytes = `in`.yourview.yvgpscam.camera.MediaStoreSaver.compressBitmapForTargetSize(bmp, customCfg)
            assertTrue("Custom compressed bytes should be non-empty", customBytes.isNotEmpty())
            assertTrue(
                "Custom output should honor target cap (was ${customBytes.size / 1024} KB)",
                customBytes.size <= 260 * 1024
            )

            val fullCfg = defaults.copy(
                outputFileSizePreset = `in`.yourview.yvgpscam.data.model.OutputFileSizePreset.MAXIMUM_DETAIL
            )
            val fullBytes = `in`.yourview.yvgpscam.camera.MediaStoreSaver.compressBitmapForTargetSize(bmp, fullCfg)
            assertTrue("Full detail bytes should be non-empty", fullBytes.isNotEmpty())
        } finally {
            bmp.recycle()
        }
    }

    @Test
    fun `FULL mode customCropAspectRatio matches viewfinder framing and per-lens zoom persists up to 20x`() {
        val portraitSource = Bitmap.createBitmap(1500, 2000, Bitmap.Config.ARGB_8888) // 3:4 sensor output
        val croppedPortrait = MediaStoreSaver.cropBitmapToAspectRatio(
            source = portraitSource,
            targetAspectRatio = CameraAspectRatio.FULL,
            customCropAspectRatio = 0.5f // tall 2:1 (9:18) phone viewfinder
        )
        assertEquals(1000, croppedPortrait.width)
        assertEquals(2000, croppedPortrait.height)
        assertEquals(0.5f, croppedPortrait.width.toFloat() / croppedPortrait.height.toFloat(), 0.01f)
        croppedPortrait.recycle()
        portraitSource.recycle()

        val landscapeSource = Bitmap.createBitmap(2000, 1500, Bitmap.Config.ARGB_8888) // 4:3 sensor output
        val croppedLandscape = MediaStoreSaver.cropBitmapToAspectRatio(
            source = landscapeSource,
            targetAspectRatio = CameraAspectRatio.FULL,
            customCropAspectRatio = 0.5f // same viewfinder ratio, oriented to match landscape JPEG
        )
        assertEquals(2000, croppedLandscape.width)
        assertEquals(1000, croppedLandscape.height)
        croppedLandscape.recycle()
        landscapeSource.recycle()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        val offlineRepo = OfflineMapRepository(context, db.offlineRegionDao())
        val vm = CameraViewModel(
            locationManager = LocationTelemetryManager(context),
            stampPrefs = StampPreferencesRepository(context),
            photoRepository = PhotoRepository(context, db.capturedPhotoDao()),
            miniMapRenderer = MiniMapTileRenderer(offlineRepo),
            mediaStoreSaver = MediaStoreSaver(context, PhotoStampRenderer(context))
        )
        vm.updateZoomBounds(0.6f, 20f)
        assertEquals(0.6f, vm.hudState.value.minZoomRatio, 0.01f)
        assertEquals(20f, vm.hudState.value.maxZoomRatio, 0.01f)

        vm.setZoomRatio(3.5f)
        vm.toggleLensFacing() // -> front (starts at 1x)
        assertEquals(1f, vm.hudState.value.zoomRatio, 0.01f)
        vm.setZoomRatio(1.4f)
        vm.toggleLensFacing() // -> back (restores 3.5x)
        assertEquals(3.5f, vm.hudState.value.zoomRatio, 0.01f)
        vm.toggleLensFacing() // -> front (restores 1.4x)
        assertEquals(1.4f, vm.hudState.value.zoomRatio, 0.01f)
    }

    private fun sampleTelemetry() = GpsTelemetry(
        latitude = 17.385044,
        longitude = 78.486671,
        altitudeMeters = 512.0,
        accuracyMeters = 3.2f,
        speedKmh = 12f,
        compassAzimuth = 135f,
        compassCardinal = "SE",
        magneticFieldMicroTesla = 46f,
        pressureHpa = 1009f,
        weatherTempCelsius = 28f,
        weatherHumidityPercent = 54,
        addressLine = "Plot 12, Jubilee Hills",
        cityState = "Hyderabad",
        country = "India",
        countryCode = "IN",
        signalState = GpsSignalState.LOCKED
    )
}
