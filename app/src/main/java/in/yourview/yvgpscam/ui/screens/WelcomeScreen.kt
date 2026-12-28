package `in`.yourview.yvgpscam.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.yourview.yvgpscam.R
import `in`.yourview.yvgpscam.data.model.StampLayoutTemplate
import `in`.yourview.yvgpscam.ui.components.AdBannerSlot
import `in`.yourview.yvgpscam.ui.theme.JetBrainsMonoFontFamily
import `in`.yourview.yvgpscam.ui.theme.ShutterGold
import `in`.yourview.yvgpscam.ui.theme.SpaceGroteskFontFamily
import `in`.yourview.yvgpscam.ui.theme.TelemetryEmerald
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WelcomeScreen(
    onFinished: () -> Unit,
    autoAdvanceDelayMillis: Long = 1650L,
    modifier: Modifier = Modifier
) {
    val isLightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val accentGold = if (isLightTheme) Color(0xFF9A6700) else ShutterGold
    val accentEmerald = MaterialTheme.colorScheme.primary

    val entranceAlpha = remember { Animatable(0f) }
    val emblemScale = remember { Animatable(0.86f) }
    val loadingProgress = remember { Animatable(0f) }

    LaunchedEffect(autoAdvanceDelayMillis) {
        entranceAlpha.animateTo(1f, animationSpec = tween(420, easing = FastOutSlowInEasing))
    }

    LaunchedEffect(autoAdvanceDelayMillis) {
        emblemScale.animateTo(1f, animationSpec = tween(520, easing = FastOutSlowInEasing))
    }

    LaunchedEffect(autoAdvanceDelayMillis) {
        val duration = autoAdvanceDelayMillis.coerceAtLeast(300L).toInt()
        loadingProgress.animateTo(1f, animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing))
        delay(120L)
        onFinished()
    }

    // Pressing Back on Welcome enters main screen directly instead of exiting unexpectedly
    BackHandler { onFinished() }

    val statusText = when {
        loadingProgress.value < 0.38f -> stringResource(R.string.welcome_loading_engine)
        loadingProgress.value < 0.84f -> stringResource(R.string.welcome_loading_telemetry)
        else -> stringResource(R.string.welcome_loading_ready)
    }

    val backgroundBrush = if (isLightTheme) {
        Brush.verticalGradient(
            listOf(
                Color(0xFFF6F8FA),
                Color(0xFFECF3F8),
                Color(0xFFF6F8FA)
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color(0xFF070C12),
                Color(0xFF0E1824),
                Color(0xFF080D12)
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("welcome_screen")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val isCompactHeight = maxHeight < 440.dp
            val emblemSize = if (isCompactHeight) 76.dp else 136.dp
            val emblemCorner = if (isCompactHeight) 20.dp else 34.dp
            val glowSize = if (isCompactHeight) 180.dp else 280.dp
            val sectionGap = if (isCompactHeight) 8.dp else 16.dp

            // Subtle centered atmospheric glow behind emblem
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(glowSize)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                ShutterGold.copy(alpha = if (isLightTheme) 0.14f else 0.16f),
                                TelemetryEmerald.copy(alpha = if (isLightTheme) 0.06f else 0.08f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        horizontal = if (isCompactHeight) 16.dp else 24.dp,
                        vertical = if (isCompactHeight) 6.dp else 12.dp
                    )
                    .alpha(entranceAlpha.value),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(sectionGap)
            ) {
            // YVGPSCAM Brand Emblem
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .scale(emblemScale.value)
                    .size(emblemSize)
                    .clip(RoundedCornerShape(emblemCorner))
                    .background(Color.White)
                    .border(
                        width = 1.6.dp,
                        color = ShutterGold.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(emblemCorner)
                    )
                    .padding(6.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_brand_yv_logo),
                    contentDescription = "YVGPSCAM brand logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 2.dp else 6.dp)
            ) {
                Text(
                    text = stringResource(R.string.welcome_title),
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = if (isCompactHeight) 22.sp else 30.sp,
                    letterSpacing = 2.5.sp,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.welcome_subtitle),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = accentGold,
                    textAlign = TextAlign.Center
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                WelcomeFeaturePill(
                    icon = Icons.Default.Explore,
                    label = "Live GPS & Compass",
                    accent = accentEmerald
                )
                WelcomeFeaturePill(
                    icon = Icons.Default.GridView,
                    label = "${StampLayoutTemplate.entries.size} Stamp Templates",
                    accent = accentGold
                )
                WelcomeFeaturePill(
                    icon = Icons.Default.OfflinePin,
                    label = "Offline Maps & PDF",
                    accent = accentEmerald
                )
            }

            if (!isCompactHeight) {
                Spacer(Modifier.height(8.dp))
            }

            // Smooth Loading Progress Card
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = if (isLightTheme) 0.92f else 0.78f),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = 14.dp,
                            vertical = if (isCompactHeight) 9.dp else 14.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 6.dp else 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${(loadingProgress.value * 100).toInt()}%",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = accentGold
                        )
                    }

                    LinearProgressIndicator(
                        progress = { loadingProgress.value },
                        color = ShutterGold,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }

            Button(
                onClick = onFinished,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ShutterGold,
                    contentColor = Color(0xFF141619)
                ),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("welcome_continue_button")
            ) {
                Text(
                    text = stringResource(R.string.welcome_continue_button),
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.size(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.welcome_brand_footer),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            AdBannerSlot(placementId = "welcome_app_open")
        }
    }
}

@Composable
private fun WelcomeFeaturePill(
    icon: ImageVector,
    label: String,
    accent: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(accent.copy(alpha = 0.12f))
            .border(0.8.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}
