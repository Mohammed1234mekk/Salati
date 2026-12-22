package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.i18n.tr
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.DeepMosqueEmerald
import com.example.ui.theme.NightSkyDeep
import com.example.ui.theme.SoftCream
import com.example.ui.theme.WarmGoldGlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/**
 * Serene, completely silent entry animation for Salati.
 * Strictly zero audio playback occurs here.
 */
@Composable
fun SilentSplashScreen(
    onFinished: () -> Unit,
    subtitleOverride: String? = null,
    hintOverride: String? = null
) {
    val logoScale = remember { Animatable(0.65f) }
    val logoAlpha = remember { Animatable(0f) }
    val titleAlpha = remember { Animatable(0f) }
    val titleOffsetY = remember { Animatable(24f) }
    val subtitleAlpha = remember { Animatable(0f) }
    val starReveal = remember { Animatable(0f) }

    val infinite = rememberInfiniteTransition(label = "mandala")
    val mandalaRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 28000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mandalaRot"
    )
    val haloScale by infinite.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "haloScale"
    )

    LaunchedEffect(Unit) {
        launch {
            starReveal.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        }
        launch {
            logoAlpha.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
        }
        launch {
            logoScale.animateTo(
                1f,
                spring(dampingRatio = 0.62f, stiffness = 200f)
            )
        }
        delay(380)
        launch {
            titleAlpha.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        }
        launch {
            titleOffsetY.animateTo(0f, tween(650, easing = FastOutSlowInEasing))
        }
        delay(300)
        subtitleAlpha.animateTo(1f, tween(550, easing = FastOutSlowInEasing))
        delay(1050)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(DeepMosqueEmerald, NightSkyDeep),
                    radius = 1200f
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            )
            .safeDrawingPadding()
            .testTag("silent_splash_screen"),
        contentAlignment = Alignment.Center
    ) {
        // Rotating geometric 8-point Islamic star mandala
        Canvas(
            modifier = Modifier
                .size(320.dp)
                .rotate(mandalaRotation)
                .alpha(starReveal.value * 0.28f)
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerR = size.minDimension * 0.46f
            val innerR = size.minDimension * 0.28f

            drawCircle(
                color = WarmGoldGlow.copy(alpha = 0.45f),
                radius = outerR,
                center = center,
                style = Stroke(width = 1.6f)
            )
            drawCircle(
                color = WarmGoldGlow.copy(alpha = 0.25f),
                radius = innerR * 1.15f,
                center = center,
                style = Stroke(width = 1.2f)
            )

            // Two overlapping rotated squares forming classic Rub el Hizb star
            for (angleOffset in listOf(0.0, 45.0)) {
                val path = Path()
                for (i in 0 until 4) {
                    val deg = Math.toRadians(angleOffset + i * 90.0)
                    val x = center.x + outerR * 0.88f * cos(deg).toFloat()
                    val y = center.y + outerR * 0.88f * sin(deg).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(
                    path = path,
                    color = WarmGoldGlow.copy(alpha = 0.65f),
                    style = Stroke(width = 2f)
                )
            }

            // Delicate perimeter star dots
            for (i in 0 until 16) {
                val deg = Math.toRadians(i * 22.5)
                val x = center.x + outerR * cos(deg).toFloat()
                val y = center.y + outerR * sin(deg).toFloat()
                drawCircle(
                    color = WarmGoldGlow,
                    radius = if (i % 2 == 0) 4f else 2.2f,
                    center = Offset(x, y)
                )
            }
        }

        // Ambient breathing halo
        Box(
            modifier = Modifier
                .size(168.dp)
                .scale(haloScale)
                .alpha(logoAlpha.value * 0.22f)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(WarmGoldGlow, Color.Transparent)
                    )
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(126.dp)
                    .scale(logoScale.value)
                    .alpha(logoAlpha.value)
                    .clip(CircleShape)
                    .background(DeepMosqueEmerald),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_salati_logo),
                    contentDescription = stringResource(R.string.cd_app_logo),
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = tr(stringResource(R.string.app_name), "Salati"),
                fontFamily = AmiriFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 52.sp,
                color = SoftCream,
                modifier = Modifier
                    .offset(y = titleOffsetY.value.dp)
                    .alpha(titleAlpha.value)
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = subtitleOverride ?: tr(stringResource(R.string.app_subtitle), "Adhan · Tasbih · Adhkar · Peace"),
                style = if (subtitleOverride != null) {
                    MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                } else {
                    MaterialTheme.typography.titleSmall
                },
                color = WarmGoldGlow.copy(alpha = 0.96f),
                modifier = Modifier
                    .alpha(subtitleAlpha.value)
                    .testTag("splash_subtitle_text")
            )
        }

        // Subtle silent badge hint at the bottom
        Text(
            text = hintOverride ?: tr("دخول هادئ بدون صوت · اضغط للمتابعة", "Silent calm entry · Tap to continue"),
            style = MaterialTheme.typography.bodySmall,
            color = SoftCream.copy(alpha = subtitleAlpha.value * 0.55f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 28.dp)
        )
    }
}
