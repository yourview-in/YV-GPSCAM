package `in`.yourview.yvgpscam.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.yourview.yvgpscam.R

private const val BRAND_NAME = "YourView"
private const val APP_TAG = "YVGPSCAM"
private const val WEBSITE_URL = "https://yourview.in"
private const val SUPPORT_EMAIL = "yourview.in@gmail.com"

@Composable
fun PrivacyPolicyDialog(
    onDismiss: () -> Unit
) {
    LegalDocumentDialog(
        title = "Privacy Policy",
        subtitle = "GPS Camera ($APP_TAG) • $BRAND_NAME (yourview.in)",
        icon = Icons.Default.PrivacyTip,
        sections = listOf(
            "1. Overview" to
                "$BRAND_NAME builds GPS Camera ($APP_TAG) to capture geotagged photos, videos, and field telemetry reports directly on your device. We respect your privacy and collect only the data required to deliver the features you choose to use.",
            "2. Camera & Microphone" to
                "• Camera (android.permission.CAMERA): Used strictly in the live viewfinder to capture stamped photos, record videos, and scan QR codes when enabled.\n" +
                "• Microphone (android.permission.RECORD_AUDIO): Requested only when you enable Voice audio for video recording.\n" +
                "• Photo Library Import: Existing images are selected through Android's zero-permission Photo Picker (PickVisualMedia), so the app never requests broad device storage access.",
            "3. Foreground Location & Device Sensors" to
                "• GPS / Coarse Location (ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION): Used only while the app is open in the foreground to read coordinates, altitude, speed, GPS accuracy, Plus Codes, reverse-geocoded addresses, and compass heading. Background location tracking is not used.\n" +
                "• Hardware Sensors: Magnetometer, accelerometer, and barometer sensors provide live magnetic flux (µT), horizon tilt level, and barometric pressure (hPa) locally on your device.\n" +
                "• Manual Location & Coordinates Override: You can set custom saved locations anytime without using live GPS.",
            "4. Media, EXIF & Local Storage" to
                "• Captured photos and videos are saved locally to your device gallery in Pictures/YVGPSCAM (with optional unstamped copies in Pictures/YVGPSCAM/Originals).\n" +
                "• GPS coordinates, timestamps, and camera metadata are embedded in standard EXIF tags and an on-device Room/DataStore database.",
            "5. Network & Map Services" to
                "• Map rendering, offline regional tile downloads, address geocoding, and coordinate weather forecasts require internet access (INTERNET, ACCESS_NETWORK_STATE) when online.\n" +
                "• Enabling Offline-Only Map Mode stops network map/geocoding requests and uses downloaded regional tiles and the built-in vector survey grid.",
            "6. Optional Google Drive Backup" to
                "• Cloud backup is completely optional. If you sign in with Google, YVGPSCAM uses Credential Manager and Drive file scope (drive.file) to back up and restore only your captured app photos inside your personal YVGPSCam Drive folder.\n" +
                "• You may disconnect your account or delete Drive backups at any time from the Drive tab.",
            "7. Advertising (Google AdMob)" to
                "• To keep GPS Camera ($APP_TAG) accessible, non-intrusive anchored adaptive banner ads and calm, reduced-frequency interstitial ads are served through Google AdMob.\n" +
                "• Google AdMob may process your device advertising ID, coarse IP/network signals, and ad interaction metrics in accordance with Google's advertising privacy policies. Banner placement automatically reserves dedicated space and never blocks camera controls. You can reset or limit your Advertising ID anytime from Android Settings → Privacy / Google → Ads.",
            "8. Notifications & App Updates" to
                "• Notification permission (POST_NOTIFICATIONS on Android 13+) is optional and used only for new version alerts if enabled in Settings.",
            "9. Your Rights & Contact" to
                "You control your local captures, EXIF stamps, and optional Google Drive backups at all times. For privacy inquiries or support requests, contact $BRAND_NAME at $SUPPORT_EMAIL or visit yourview.in."
        ),
        dialogTag = "privacy_policy_dialog",
        onDismiss = onDismiss
    )
}

@Composable
fun TermsOfServiceDialog(
    onDismiss: () -> Unit
) {
    LegalDocumentDialog(
        title = "Terms of Service",
        subtitle = "GPS Camera ($APP_TAG) • $BRAND_NAME (yourview.in)",
        icon = Icons.Default.Gavel,
        sections = listOf(
            "1. Acceptance of Terms" to
                "By installing or using GPS Camera ($APP_TAG) developed by $BRAND_NAME (yourview.in), you agree to these Terms of Service and our Privacy Policy.",
            "2. License & Brand Attribution" to
                "• $BRAND_NAME grants you a personal, non-exclusive license to capture, stamp, export, and share geotagged photos, videos, and PDF reports.\n" +
                "• The $APP_TAG watermark and filename prefix remain part of stamped exports generated by the application.",
            "3. User Content & Responsibility" to
                "• You retain full ownership and responsibility for all photos, videos, notes, locations, and PDF reports you create or share.\n" +
                "• You agree not to capture, record, or distribute media where prohibited by law or without required consent.",
            "4. GPS, Sensor & Map Accuracy Disclaimer" to
                "• Coordinates, altitude, speed, compass heading, magnetic field, pressure, weather values, and map tiles depend on device hardware, satellite reception, and external data availability.\n" +
                "• While designed for accurate field documentation, GPS Camera ($APP_TAG) is not certified for safety-critical navigation, aviation, emergency response, or legal land-boundary surveying. Verify critical measurements independently.",
            "5. Optional Cloud & Update Services" to
                "• Optional Google Drive synchronization relies on your Google Account authorization and network availability. Keep local or secondary backups of critical field evidence.\n" +
                "• Offline-Only Map Mode operates without cellular/internet requests using locally cached tiles and vector grid fallbacks.",
            "6. Support & Inquiries" to
                "Questions regarding these Terms can be sent to $SUPPORT_EMAIL or via $WEBSITE_URL."
        ),
        dialogTag = "terms_of_service_dialog",
        onDismiss = onDismiss
    )
}

@Composable
fun HelpAndSupportDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    LegalDocumentDialog(
        title = "Help & User Guide",
        subtitle = "GPS Camera ($APP_TAG) • $BRAND_NAME (yourview.in)",
        icon = Icons.AutoMirrored.Filled.HelpOutline,
        sections = listOf(
            "Camera & Quick Tools" to
                "• Capture Photo / Long-Press Video: Tap the shutter button to capture a photo, or press and hold the shutter button to record video immediately (slide left to lock hands-free, or release to save). Switch modes (PHOTO, VIDEO, AUTO CAP, REPORTS) or use the top-bar tools for Grid, Timer, Full View, Burst, Torch, Horizon Level, Mirror, Voice audio, and Offline mode.\n" +
                "• Stamp Existing Photo: Tap Stamp Photo (or the gallery import icon) to stamp any photo from Android's Photo Picker with live or manual GPS telemetry.",
            "Templates & Stamp Studio" to
                "• Open Templates -> Advance Template to toggle Short/Full Address, Country Flag, Lat/Long format, Plus Code, Date/Time format, Time Zone, Sequence Number, Note/Hashtag, Surveyor Name, Weather, Wind/Compass, Altitude, Magnetic Field, Pressure, and Accuracy.\n" +
                "• Choose Normal, Satellite, Terrain, or Hybrid mini-map styles, fonts, accent colors, card opacity, and 6 stamp positions.",
            "Locations & Custom File Names" to
                "• Locations: Switch between Live GPS and saved Manual Locations for pre-site testing or indoor documentation.\n" +
                "• File Name: Reorder timestamp, sequence number, YVGPSCAM prefix, city, coordinates, or Plus Code segments saved to Pictures/YVGPSCAM.",
            "Collection, Map & PDF Reports" to
                "• Collection: Browse Grid, List, or Multi-Photo Map view, filter by date or search address/note, and long-press items to batch Rename, Share, Delete, or compile PDF Reports.\n" +
                "• Image on Map & Offline Maps: Inspect pinned captures on an interactive map and download regional tiles for zero-network field work.",
            "Google Drive Backup & Appearance" to
                "• Drive: Sign in with Google to enable automatic background backup and restore in your YVGPSCam Drive folder.\n" +
                "• Dark / Light Theme: Toggle Dark Mode directly in Settings -> General or choose System Default.",
            "Direct Support" to
                "Need help or want to report a bug? Reach $BRAND_NAME anytime via email ($SUPPORT_EMAIL) or visit yourview.in."
        ),
        footerContent = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("mailto:$SUPPORT_EMAIL")
                            putExtra(Intent.EXTRA_SUBJECT, "YVGPSCAM Support Request")
                        }
                        runCatching { context.startActivity(intent) }.onFailure {
                            Toast.makeText(context, "Email: $SUPPORT_EMAIL", Toast.LENGTH_LONG).show()
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("help_email_support_button")
                ) {
                    Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Email Us", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(WEBSITE_URL))
                        runCatching { context.startActivity(intent) }.onFailure {
                            Toast.makeText(context, WEBSITE_URL, Toast.LENGTH_LONG).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("help_visit_website_button")
                ) {
                    Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("yourview.in", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        },
        dialogTag = "help_support_dialog",
        onDismiss = onDismiss
    )
}

@Composable
private fun LegalDocumentDialog(
    title: String,
    subtitle: String,
    icon: ImageVector,
    sections: List<Pair<String, String>>,
    dialogTag: String,
    footerContent: (@Composable () -> Unit)? = null,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag(dialogTag),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_brand_yv_logo),
                    contentDescription = "YVGPSCAM Logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(androidx.compose.ui.graphics.Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(9.dp))
                        .padding(3.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                sections.forEach { (heading, body) ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = heading,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = body,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                if (footerContent != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    footerContent()
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("${dialogTag}_close_button")
            ) {
                Text("Close", fontWeight = FontWeight.Bold)
            }
        }
    )
}
