package `in`.yourview.yvgpscam.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import `in`.yourview.yvgpscam.data.model.AppThemeMode
import `in`.yourview.yvgpscam.data.model.CoordinateFormat
import `in`.yourview.yvgpscam.data.model.DateTimeFormat
import `in`.yourview.yvgpscam.data.model.FileNameField
import `in`.yourview.yvgpscam.data.model.MapStyle
import `in`.yourview.yvgpscam.data.model.OutputFileSizePreset
import `in`.yourview.yvgpscam.data.model.PhotoQualityLevel
import `in`.yourview.yvgpscam.data.model.ScreenTapAction
import `in`.yourview.yvgpscam.data.model.StampAccentColor
import `in`.yourview.yvgpscam.data.model.StampConfig
import `in`.yourview.yvgpscam.data.model.StampFont
import `in`.yourview.yvgpscam.data.model.StampLayoutTemplate
import `in`.yourview.yvgpscam.data.model.StampOrientationMode
import `in`.yourview.yvgpscam.data.model.StampPosition
import `in`.yourview.yvgpscam.data.model.StampSize
import `in`.yourview.yvgpscam.data.model.StampTemplate
import `in`.yourview.yvgpscam.data.model.UnitSystem
import `in`.yourview.yvgpscam.data.model.VideoQualityLevel
import `in`.yourview.yvgpscam.data.model.VolumeButtonAction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.stampDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "yvgpscam_stamp_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

class StampPreferencesRepository(private val context: Context) {

    private object Keys {
        val TEMPLATE = stringPreferencesKey("template")
        val LAYOUT_TEMPLATE = stringPreferencesKey("layout_template")
        val REPORTING_LABEL = stringPreferencesKey("reporting_label")
        val STAMP_FONT = stringPreferencesKey("stamp_font")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val STAMP_SIZE = stringPreferencesKey("stamp_size")
        val STAMP_POSITION = stringPreferencesKey("stamp_position")
        val CUSTOM_BRAND_LABEL = stringPreferencesKey("custom_brand_label")
        val COORDINATE_FORMAT = stringPreferencesKey("coordinate_format")
        val DATETIME_FORMAT = stringPreferencesKey("datetime_format")
        val MAP_STYLE = stringPreferencesKey("map_style")
        val OFFLINE_ONLY_MAP = booleanPreferencesKey("offline_only_map")
        val SHOW_LOGO = booleanPreferencesKey("show_logo")
        val SHOW_MINI_MAP = booleanPreferencesKey("show_mini_map")
        val SHOW_SHORT_ADDRESS = booleanPreferencesKey("show_short_address")
        val SHOW_ADDRESS = booleanPreferencesKey("show_address")
        val SHOW_COUNTRY_FLAG = booleanPreferencesKey("show_country_flag")
        val SHOW_COORDINATES = booleanPreferencesKey("show_coordinates")
        val SHOW_PLUS_CODE = booleanPreferencesKey("show_plus_code")
        val SHOW_DATETIME = booleanPreferencesKey("show_datetime")
        val SHOW_TIMEZONE = booleanPreferencesKey("show_timezone")
        val SHOW_NUMBERING = booleanPreferencesKey("show_numbering")
        val PHOTO_SEQUENCE_NUMBER = intPreferencesKey("photo_sequence_number")
        val SHOW_NOTE = booleanPreferencesKey("show_note")
        val SHOW_ALTITUDE = booleanPreferencesKey("show_altitude")
        val SHOW_COMPASS_SPEED = booleanPreferencesKey("show_compass_speed")
        val SHOW_ACCURACY = booleanPreferencesKey("show_accuracy")
        val SHOW_MAGNETIC = booleanPreferencesKey("show_magnetic")
        val SHOW_PRESSURE = booleanPreferencesKey("show_pressure")
        val SHOW_WEATHER = booleanPreferencesKey("show_weather")
        val SHOW_PERSON_NAME = booleanPreferencesKey("show_person_name")
        val PERSON_NAME = stringPreferencesKey("person_name")
        val CUSTOM_NOTE = stringPreferencesKey("custom_note")
        val STAMP_OPACITY = floatPreferencesKey("stamp_opacity")
        val LOGO_OPACITY = floatPreferencesKey("logo_opacity")
        val CLEAN_CORE_STAMP_V2 = booleanPreferencesKey("clean_core_stamp_v2")

        // File Name Config
        val FN_ENABLED = booleanPreferencesKey("fn_enabled")
        val FN_DATETIME = booleanPreferencesKey("fn_datetime")
        val FN_SEQUENCE = booleanPreferencesKey("fn_sequence")
        val FN_CUSTOM_1 = booleanPreferencesKey("fn_custom_1")
        val FN_CUSTOM_1_TEXT = stringPreferencesKey("fn_custom_1_text")
        val FN_CUSTOM_2 = booleanPreferencesKey("fn_custom_2")
        val FN_CUSTOM_2_TEXT = stringPreferencesKey("fn_custom_2_text")
        val FN_CUSTOM_3 = booleanPreferencesKey("fn_custom_3")
        val FN_CUSTOM_3_TEXT = stringPreferencesKey("fn_custom_3_text")
        val FN_FULL_ADDRESS = booleanPreferencesKey("fn_full_address")
        val FN_LAT_LON = booleanPreferencesKey("fn_lat_lon_v2")
        val FN_PLUS_CODE = booleanPreferencesKey("fn_plus_code")
        val FN_TIMEZONE = booleanPreferencesKey("fn_timezone")
        val FN_NOTE = booleanPreferencesKey("fn_note")
        val FN_FIELD_ORDER = stringPreferencesKey("fn_field_order_v2")

        // Settings & Tools
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val APP_THEME_MODE = stringPreferencesKey("app_theme_mode")
        val PHOTO_QUALITY = stringPreferencesKey("photo_quality")
        val OUTPUT_FILE_SIZE_PRESET = stringPreferencesKey("output_file_size_preset")
        val CUSTOM_MAX_FILE_SIZE_KB = intPreferencesKey("custom_max_file_size_kb")
        val VIDEO_QUALITY = stringPreferencesKey("video_quality")
        val VOLUME_BUTTON_ACTION = stringPreferencesKey("volume_button_action")
        val SCREEN_TAP_ACTION = stringPreferencesKey("screen_tap_action")
        val QR_DETECTION_ENABLED = booleanPreferencesKey("qr_detection_enabled")
        val STAMP_ORIENTATION = stringPreferencesKey("stamp_orientation")
        val SHOW_CAMERA_INDICATOR = booleanPreferencesKey("show_camera_indicator")
        val AUTO_SAVE_ORIGINAL = booleanPreferencesKey("auto_save_original")
        val EMAIL_AFTER_CAPTURE = booleanPreferencesKey("email_after_capture")
        val DEFAULT_REPORT_EMAIL = stringPreferencesKey("default_report_email")
        val AUTO_SHARE_AFTER_CAPTURE = booleanPreferencesKey("auto_share_after_capture")
        val SHOW_REPORTS_MODE = booleanPreferencesKey("show_reports_mode")
        val MIRROR_FRONT_CAM = booleanPreferencesKey("mirror_front_cam")
        val RECORD_VIDEO_VOICE = booleanPreferencesKey("record_video_voice")
        val SHOW_DIGITAL_LEVEL = booleanPreferencesKey("show_digital_level")
        val TIMER_DELAY_SECONDS = intPreferencesKey("timer_delay_seconds")
        val UNIT_SYSTEM = stringPreferencesKey("unit_system")
        val SHUTTER_SOUND_ENABLED = booleanPreferencesKey("shutter_sound_enabled")
        val SHOW_HASHTAGS = booleanPreferencesKey("show_hashtags")
        val HASHTAGS = stringPreferencesKey("hashtags")

        // Manual Location Override
        val USE_MANUAL_LOCATION = booleanPreferencesKey("use_manual_location")
        val SELECTED_MANUAL_LOC_ID = stringPreferencesKey("selected_manual_loc_id")
        val MANUAL_LOCATIONS_JSON = stringPreferencesKey("manual_locations_json")
    }

    private fun readFromPreferences(prefs: Preferences): StampConfig = StampConfig(
        template = prefs[Keys.TEMPLATE]?.let { runCatching { StampTemplate.valueOf(it) }.getOrNull() }
            ?: StampTemplate.TACTICAL_DARK,
        layoutTemplate = prefs[Keys.LAYOUT_TEMPLATE]?.let { runCatching { StampLayoutTemplate.valueOf(it) }.getOrNull() }
            ?: StampLayoutTemplate.ADVANCE,
        reportingLabel = prefs[Keys.REPORTING_LABEL] ?: "Check In",
        stampFont = prefs[Keys.STAMP_FONT]?.let { runCatching { StampFont.valueOf(it) }.getOrNull() }
            ?: StampFont.PLUS_JAKARTA_SANS,
        accentColor = prefs[Keys.ACCENT_COLOR]?.let { runCatching { StampAccentColor.valueOf(it) }.getOrNull() }
            ?: StampAccentColor.YV_GOLD,
        stampSize = prefs[Keys.STAMP_SIZE]?.let { runCatching { StampSize.valueOf(it) }.getOrNull() }
            ?: StampSize.MEDIUM,
        stampPosition = prefs[Keys.STAMP_POSITION]?.let { runCatching { StampPosition.valueOf(it) }.getOrNull() }
            ?: StampPosition.BOTTOM_CENTER,
        customBrandLabel = StampConfig.FIXED_BRAND_NAME,
        coordinateFormat = prefs[Keys.COORDINATE_FORMAT]?.let { runCatching { CoordinateFormat.valueOf(it) }.getOrNull() }
            ?: CoordinateFormat.DECIMAL_DEGREES,
        dateTimeFormat = prefs[Keys.DATETIME_FORMAT]?.let { runCatching { DateTimeFormat.valueOf(it) }.getOrNull() }
            ?: DateTimeFormat.READABLE_12H,
        mapStyle = parseMapStyle(prefs[Keys.MAP_STYLE]),
        offlineOnlyMapMode = prefs[Keys.OFFLINE_ONLY_MAP] ?: false,
        showLogo = true,
        showMiniMap = prefs[Keys.SHOW_MINI_MAP] ?: true,
        showShortAddress = if (prefs[Keys.CLEAN_CORE_STAMP_V2] == true) (prefs[Keys.SHOW_SHORT_ADDRESS] ?: true) else true,
        showAddress = if (prefs[Keys.CLEAN_CORE_STAMP_V2] == true) (prefs[Keys.SHOW_ADDRESS] ?: true) else true,
        showCountryFlag = if (prefs[Keys.CLEAN_CORE_STAMP_V2] == true) (prefs[Keys.SHOW_COUNTRY_FLAG] ?: false) else false,
        showCoordinates = if (prefs[Keys.CLEAN_CORE_STAMP_V2] == true) (prefs[Keys.SHOW_COORDINATES] ?: true) else true,
        showPlusCode = if (prefs[Keys.CLEAN_CORE_STAMP_V2] == true) (prefs[Keys.SHOW_PLUS_CODE] ?: false) else false,
        showDateTime = if (prefs[Keys.CLEAN_CORE_STAMP_V2] == true) (prefs[Keys.SHOW_DATETIME] ?: true) else true,
        showTimeZone = if (prefs[Keys.CLEAN_CORE_STAMP_V2] == true) (prefs[Keys.SHOW_TIMEZONE] ?: false) else false,
        showNumbering = if (prefs[Keys.CLEAN_CORE_STAMP_V2] == true) (prefs[Keys.SHOW_NUMBERING] ?: false) else false,
        photoSequenceNumber = (prefs[Keys.PHOTO_SEQUENCE_NUMBER] ?: 1).coerceAtLeast(1),
        showNote = if (prefs[Keys.CLEAN_CORE_STAMP_V2] == true) (prefs[Keys.SHOW_NOTE] ?: false) else false,
        showAltitude = if (prefs[Keys.CLEAN_CORE_STAMP_V2] == true) (prefs[Keys.SHOW_ALTITUDE] ?: false) else false,
        showCompassAndSpeed = if (prefs[Keys.CLEAN_CORE_STAMP_V2] == true) (prefs[Keys.SHOW_COMPASS_SPEED] ?: false) else false,
        showAccuracy = if (prefs[Keys.CLEAN_CORE_STAMP_V2] == true) (prefs[Keys.SHOW_ACCURACY] ?: false) else false,
        showMagneticField = if (prefs[Keys.CLEAN_CORE_STAMP_V2] == true) (prefs[Keys.SHOW_MAGNETIC] ?: false) else false,
        showPressure = if (prefs[Keys.CLEAN_CORE_STAMP_V2] == true) (prefs[Keys.SHOW_PRESSURE] ?: false) else false,
        showWeather = if (prefs[Keys.CLEAN_CORE_STAMP_V2] == true) (prefs[Keys.SHOW_WEATHER] ?: false) else false,
        showPersonName = if (prefs[Keys.CLEAN_CORE_STAMP_V2] == true) (prefs[Keys.SHOW_PERSON_NAME] ?: false) else false,
        personName = prefs[Keys.PERSON_NAME] ?: "",
        customNote = prefs[Keys.CUSTOM_NOTE] ?: "",
        stampOpacity = (prefs[Keys.STAMP_OPACITY] ?: 0.88f).coerceIn(0.35f, 1.0f),
        logoOpacity = (prefs[Keys.LOGO_OPACITY] ?: 1.0f).coerceIn(0.25f, 1.0f),
        customFileNameEnabled = prefs[Keys.FN_ENABLED] ?: true,
        fnIncludeDateTime = prefs[Keys.FN_DATETIME] ?: true,
        fnIncludeSequence = prefs[Keys.FN_SEQUENCE] ?: true,
        fnIncludeCustom1 = true,
        fnCustomText1 = StampConfig.FIXED_BRAND_NAME,
        fnIncludeCustom2 = prefs[Keys.FN_CUSTOM_2] ?: false,
        fnCustomText2 = prefs[Keys.FN_CUSTOM_2_TEXT] ?: "",
        fnIncludeCustom3 = prefs[Keys.FN_CUSTOM_3] ?: false,
        fnCustomText3 = prefs[Keys.FN_CUSTOM_3_TEXT] ?: "",
        fnIncludeFullAddress = prefs[Keys.FN_FULL_ADDRESS] ?: false,
        fnIncludeLatLon = prefs[Keys.FN_LAT_LON] ?: false,
        fnIncludePlusCode = prefs[Keys.FN_PLUS_CODE] ?: false,
        fnIncludeTimeZone = prefs[Keys.FN_TIMEZONE] ?: false,
        fnIncludeNote = prefs[Keys.FN_NOTE] ?: false,
        fnFieldOrderSerialized = prefs[Keys.FN_FIELD_ORDER]
            ?: StampConfig.DEFAULT_FN_FIELD_ORDER.joinToString(",") { it.name },
        appLanguage = prefs[Keys.APP_LANGUAGE] ?: "English",
        appThemeMode = prefs[Keys.APP_THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
            ?: AppThemeMode.DARK,
        photoQuality = prefs[Keys.PHOTO_QUALITY]?.let { runCatching { PhotoQualityLevel.valueOf(it) }.getOrNull() }
            ?: PhotoQualityLevel.HIGH,
        outputFileSizePreset = prefs[Keys.OUTPUT_FILE_SIZE_PRESET]?.let { runCatching { OutputFileSizePreset.valueOf(it) }.getOrNull() }
            ?: OutputFileSizePreset.SMART_HQ_LOW_SIZE,
        customMaxFileSizeKb = (prefs[Keys.CUSTOM_MAX_FILE_SIZE_KB] ?: 500).coerceIn(150, 2500),
        videoQuality = prefs[Keys.VIDEO_QUALITY]?.let { runCatching { VideoQualityLevel.valueOf(it) }.getOrNull() }
            ?: VideoQualityLevel.FHD_1080P,
        volumeButtonAction = prefs[Keys.VOLUME_BUTTON_ACTION]?.let { runCatching { VolumeButtonAction.valueOf(it) }.getOrNull() }
            ?: VolumeButtonAction.PHOTO_CAPTURE,
        screenTapAction = prefs[Keys.SCREEN_TAP_ACTION]?.let { runCatching { ScreenTapAction.valueOf(it) }.getOrNull() }
            ?: ScreenTapAction.FOCUS,
        qrDetectionEnabled = prefs[Keys.QR_DETECTION_ENABLED] ?: true,
        stampOrientation = prefs[Keys.STAMP_ORIENTATION]?.let { runCatching { StampOrientationMode.valueOf(it) }.getOrNull() }
            ?: StampOrientationMode.AUTOMATIC,
        showCameraIndicator = prefs[Keys.SHOW_CAMERA_INDICATOR] ?: false,
        autoSaveOriginalPhoto = prefs[Keys.AUTO_SAVE_ORIGINAL] ?: false,
        emailAfterCapture = prefs[Keys.EMAIL_AFTER_CAPTURE] ?: false,
        defaultReportEmail = prefs[Keys.DEFAULT_REPORT_EMAIL] ?: "",
        autoShareAfterCapture = prefs[Keys.AUTO_SHARE_AFTER_CAPTURE] ?: false,
        showReportsModeOnCamera = prefs[Keys.SHOW_REPORTS_MODE] ?: true,
        mirrorFrontCamera = prefs[Keys.MIRROR_FRONT_CAM] ?: true,
        recordVideoWithVoice = prefs[Keys.RECORD_VIDEO_VOICE] ?: true,
        showDigitalLevel = prefs[Keys.SHOW_DIGITAL_LEVEL] ?: false,
        timerDelaySeconds = prefs[Keys.TIMER_DELAY_SECONDS] ?: 0,
        unitSystem = prefs[Keys.UNIT_SYSTEM]?.let { runCatching { UnitSystem.valueOf(it) }.getOrNull() }
            ?: UnitSystem.METRIC,
        shutterSoundEnabled = prefs[Keys.SHUTTER_SOUND_ENABLED] ?: true,
        showHashtags = prefs[Keys.SHOW_HASHTAGS] ?: false,
        hashtags = prefs[Keys.HASHTAGS] ?: "",
        useManualLocation = prefs[Keys.USE_MANUAL_LOCATION] ?: false,
        selectedManualLocationId = prefs[Keys.SELECTED_MANUAL_LOC_ID]?.takeIf { it.isNotBlank() },
        manualLocationsJson = prefs[Keys.MANUAL_LOCATIONS_JSON] ?: "[]"
    )

    val stampConfig: Flow<StampConfig> = context.stampDataStore.data
        .map { prefs -> readFromPreferences(prefs) }
        .distinctUntilChanged()

    suspend fun updateConfig(transform: (StampConfig) -> StampConfig) {
        context.stampDataStore.edit { prefs ->
            val current = readFromPreferences(prefs)
            val updated = transform(current)
            prefs[Keys.TEMPLATE] = updated.template.name
            prefs[Keys.LAYOUT_TEMPLATE] = updated.layoutTemplate.name
            prefs[Keys.REPORTING_LABEL] = updated.reportingLabel
            prefs[Keys.STAMP_FONT] = updated.stampFont.name
            prefs[Keys.ACCENT_COLOR] = updated.accentColor.name
            prefs[Keys.STAMP_SIZE] = updated.stampSize.name
            prefs[Keys.STAMP_POSITION] = updated.stampPosition.name
            prefs[Keys.CUSTOM_BRAND_LABEL] = StampConfig.FIXED_BRAND_NAME
            prefs[Keys.COORDINATE_FORMAT] = updated.coordinateFormat.name
            prefs[Keys.DATETIME_FORMAT] = updated.dateTimeFormat.name
            prefs[Keys.MAP_STYLE] = updated.mapStyle.name
            prefs[Keys.OFFLINE_ONLY_MAP] = updated.offlineOnlyMapMode
            prefs[Keys.SHOW_LOGO] = true
            prefs[Keys.SHOW_MINI_MAP] = updated.showMiniMap
            prefs[Keys.SHOW_SHORT_ADDRESS] = updated.showShortAddress
            prefs[Keys.SHOW_ADDRESS] = updated.showAddress
            prefs[Keys.SHOW_COUNTRY_FLAG] = updated.showCountryFlag
            prefs[Keys.SHOW_COORDINATES] = updated.showCoordinates
            prefs[Keys.SHOW_PLUS_CODE] = updated.showPlusCode
            prefs[Keys.SHOW_DATETIME] = updated.showDateTime
            prefs[Keys.SHOW_TIMEZONE] = updated.showTimeZone
            prefs[Keys.SHOW_NUMBERING] = updated.showNumbering
            prefs[Keys.PHOTO_SEQUENCE_NUMBER] = updated.photoSequenceNumber.coerceAtLeast(1)
            prefs[Keys.SHOW_NOTE] = updated.showNote
            prefs[Keys.SHOW_ALTITUDE] = updated.showAltitude
            prefs[Keys.SHOW_COMPASS_SPEED] = updated.showCompassAndSpeed
            prefs[Keys.SHOW_ACCURACY] = updated.showAccuracy
            prefs[Keys.SHOW_MAGNETIC] = updated.showMagneticField
            prefs[Keys.SHOW_PRESSURE] = updated.showPressure
            prefs[Keys.SHOW_WEATHER] = updated.showWeather
            prefs[Keys.SHOW_PERSON_NAME] = updated.showPersonName
            prefs[Keys.PERSON_NAME] = updated.personName
            prefs[Keys.CUSTOM_NOTE] = updated.customNote
            prefs[Keys.CLEAN_CORE_STAMP_V2] = true
            prefs[Keys.STAMP_OPACITY] = updated.stampOpacity
            prefs[Keys.LOGO_OPACITY] = updated.logoOpacity
            prefs[Keys.FN_ENABLED] = updated.customFileNameEnabled
            prefs[Keys.FN_DATETIME] = updated.fnIncludeDateTime
            prefs[Keys.FN_SEQUENCE] = updated.fnIncludeSequence
            prefs[Keys.FN_CUSTOM_1] = true
            prefs[Keys.FN_CUSTOM_1_TEXT] = StampConfig.FIXED_BRAND_NAME
            prefs[Keys.FN_CUSTOM_2] = updated.fnIncludeCustom2
            prefs[Keys.FN_CUSTOM_2_TEXT] = updated.fnCustomText2
            prefs[Keys.FN_CUSTOM_3] = updated.fnIncludeCustom3
            prefs[Keys.FN_CUSTOM_3_TEXT] = updated.fnCustomText3
            prefs[Keys.FN_FULL_ADDRESS] = updated.fnIncludeFullAddress
            prefs[Keys.FN_LAT_LON] = updated.fnIncludeLatLon
            prefs[Keys.FN_PLUS_CODE] = updated.fnIncludePlusCode
            prefs[Keys.FN_TIMEZONE] = updated.fnIncludeTimeZone
            prefs[Keys.FN_NOTE] = updated.fnIncludeNote
            prefs[Keys.FN_FIELD_ORDER] = updated.fnFieldOrderSerialized
            prefs[Keys.APP_LANGUAGE] = updated.appLanguage
            prefs[Keys.APP_THEME_MODE] = updated.appThemeMode.name
            prefs[Keys.PHOTO_QUALITY] = updated.photoQuality.name
            prefs[Keys.OUTPUT_FILE_SIZE_PRESET] = updated.outputFileSizePreset.name
            prefs[Keys.CUSTOM_MAX_FILE_SIZE_KB] = updated.customMaxFileSizeKb.coerceIn(150, 2500)
            prefs[Keys.VIDEO_QUALITY] = updated.videoQuality.name
            prefs[Keys.VOLUME_BUTTON_ACTION] = updated.volumeButtonAction.name
            prefs[Keys.SCREEN_TAP_ACTION] = updated.screenTapAction.name
            prefs[Keys.QR_DETECTION_ENABLED] = updated.qrDetectionEnabled
            prefs[Keys.STAMP_ORIENTATION] = updated.stampOrientation.name
            prefs[Keys.SHOW_CAMERA_INDICATOR] = updated.showCameraIndicator
            prefs[Keys.AUTO_SAVE_ORIGINAL] = updated.autoSaveOriginalPhoto
            prefs[Keys.EMAIL_AFTER_CAPTURE] = updated.emailAfterCapture
            prefs[Keys.DEFAULT_REPORT_EMAIL] = updated.defaultReportEmail
            prefs[Keys.AUTO_SHARE_AFTER_CAPTURE] = updated.autoShareAfterCapture
            prefs[Keys.SHOW_REPORTS_MODE] = updated.showReportsModeOnCamera
            prefs[Keys.MIRROR_FRONT_CAM] = updated.mirrorFrontCamera
            prefs[Keys.RECORD_VIDEO_VOICE] = updated.recordVideoWithVoice
            prefs[Keys.SHOW_DIGITAL_LEVEL] = updated.showDigitalLevel
            prefs[Keys.TIMER_DELAY_SECONDS] = updated.timerDelaySeconds
            prefs[Keys.UNIT_SYSTEM] = updated.unitSystem.name
            prefs[Keys.SHUTTER_SOUND_ENABLED] = updated.shutterSoundEnabled
            prefs[Keys.SHOW_HASHTAGS] = updated.showHashtags
            prefs[Keys.HASHTAGS] = updated.hashtags
            prefs[Keys.USE_MANUAL_LOCATION] = updated.useManualLocation
            prefs[Keys.SELECTED_MANUAL_LOC_ID] = updated.selectedManualLocationId.orEmpty()
            prefs[Keys.MANUAL_LOCATIONS_JSON] = updated.manualLocationsJson
        }
    }

    suspend fun incrementSequenceNumber() {
        context.stampDataStore.edit { prefs ->
            val current = (prefs[Keys.PHOTO_SEQUENCE_NUMBER] ?: 1).coerceAtLeast(1)
            prefs[Keys.PHOTO_SEQUENCE_NUMBER] = current + 1
        }
    }

    private fun parseMapStyle(raw: String?): MapStyle = when (raw) {
        "SATELLITE" -> MapStyle.SATELLITE
        "TERRAIN", "TOPO_VECTOR" -> MapStyle.TERRAIN
        "HYBRID" -> MapStyle.HYBRID
        "STANDARD", "STREET_TILE", null -> MapStyle.STANDARD
        else -> runCatching { MapStyle.valueOf(raw) }.getOrDefault(MapStyle.STANDARD)
    }
}
