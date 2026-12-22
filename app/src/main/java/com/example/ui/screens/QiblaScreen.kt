package com.example.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.PresetCities
import com.example.domain.model.UserPreferences
import com.example.domain.prayer.QiblaCalculator
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.SuccessJade
import com.example.ui.theme.WarmGoldGlow
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun QiblaScreen(
    prefs: UserPreferences,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val qiblaBearing = remember(prefs.latitude, prefs.longitude) {
        QiblaCalculator.bearingDegrees(prefs.latitude, prefs.longitude).toFloat()
    }
    val distanceKm = remember(prefs.latitude, prefs.longitude) {
        QiblaCalculator.distanceKm(prefs.latitude, prefs.longitude)
    }

    var azimuth by remember { mutableFloatStateOf(0f) }
    var sensorAvailable by remember { mutableStateOf(true) }

    DisposableEffect(context) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val rotationSensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magnet = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        if (rotationSensor == null && (accel == null || magnet == null)) {
            sensorAvailable = false
            onDispose { }
        } else {
            val accelVals = FloatArray(3)
            val magnetVals = FloatArray(3)
            var hasAccel = false
            var hasMagnet = false
            val rMat = FloatArray(9)
            val ori = FloatArray(3)

            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    when (event.sensor.type) {
                        Sensor.TYPE_ROTATION_VECTOR -> {
                            SensorManager.getRotationMatrixFromVector(rMat, event.values)
                            SensorManager.getOrientation(rMat, ori)
                            val deg = (Math.toDegrees(ori[0].toDouble()) + 360.0) % 360.0
                            azimuth = deg.toFloat()
                        }

                        Sensor.TYPE_ACCELEROMETER -> {
                            System.arraycopy(event.values, 0, accelVals, 0, 3)
                            hasAccel = true
                        }

                        Sensor.TYPE_MAGNETIC_FIELD -> {
                            System.arraycopy(event.values, 0, magnetVals, 0, 3)
                            hasMagnet = true
                        }
                    }
                    if (rotationSensor == null && hasAccel && hasMagnet) {
                        if (SensorManager.getRotationMatrix(rMat, null, accelVals, magnetVals)) {
                            SensorManager.getOrientation(rMat, ori)
                            val deg = (Math.toDegrees(ori[0].toDouble()) + 360.0) % 360.0
                            azimuth = deg.toFloat()
                        }
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }

            if (rotationSensor != null) {
                sm.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_UI)
            } else {
                sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
                sm.registerListener(listener, magnet, SensorManager.SENSOR_DELAY_UI)
            }

            onDispose {
                sm.unregisterListener(listener)
            }
        }
    }

    val targetOffset = ((qiblaBearing - azimuth + 540f) % 360f) - 180f
    val isAligned = sensorAvailable && abs(targetOffset) <= 6f
    val animatedNeedle by animateFloatAsState(
        targetValue = qiblaBearing - azimuth,
        animationSpec = tween(durationMillis = 180),
        label = "qiblaNeedle"
    )
    val animatedDial by animateFloatAsState(
        targetValue = -azimuth,
        animationSpec = tween(durationMillis = 180),
        label = "qiblaDial"
    )

    LaunchedEffect(isAligned) {
        if (isAligned) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val onSurface = MaterialTheme.colorScheme.onSurface

    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = tr(stringResource(R.string.qibla_title), "Qibla Direction"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = PresetCities.displayCityName(prefs.cityName, LocalAppLanguage.current),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Alignment status pill
            Surface(
                shape = RoundedCornerShape(50.dp),
                color = if (isAligned) SuccessJade.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = when {
                        !sensorAvailable -> tr(
                            "زاوية القبلة من الشمال: ${qiblaBearing.toInt()}°",
                            "Qibla angle from North: ${qiblaBearing.toInt()}°"
                        )
                        isAligned -> tr(stringResource(R.string.qibla_aligned), "Aligned with the Qibla")
                        else -> tr(stringResource(R.string.qibla_turn_prompt), "Turn your phone until the arrow aligns with the Kaaba")
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isAligned) SuccessJade
                    else MaterialTheme.colorScheme.onSecondaryContainer,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                )
            }

            // Compass Canvas
            Box(
                modifier = Modifier
                    .size(286.dp)
                    .testTag("qibla_compass_box"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val outerR = size.minDimension * 0.45f
                    val innerR = size.minDimension * 0.36f

                    // Ambient glow ring when aligned
                    drawCircle(
                        color = if (isAligned) SuccessJade.copy(alpha = 0.22f)
                        else surfaceVariant.copy(alpha = 0.65f),
                        radius = outerR + 10.dp.toPx(),
                        center = center
                    )

                    // Outer ring
                    drawCircle(
                        color = if (isAligned) SuccessJade else primaryColor,
                        radius = outerR,
                        center = center,
                        style = Stroke(width = 4.dp.toPx())
                    )

                    // Rotating compass dial ticks
                    rotate(degrees = if (sensorAvailable) animatedDial else 0f, pivot = center) {
                        for (deg in 0 until 360 step 10) {
                            val rad = Math.toRadians(deg.toDouble() - 90.0)
                            val major = deg % 30 == 0
                            val len = if (major) 14.dp.toPx() else 7.dp.toPx()
                            val start = Offset(
                                center.x + (outerR - len) * cos(rad).toFloat(),
                                center.y + (outerR - len) * sin(rad).toFloat()
                            )
                            val end = Offset(
                                center.x + outerR * cos(rad).toFloat(),
                                center.y + outerR * sin(rad).toFloat()
                            )
                            drawLine(
                                color = if (deg == 0) secondaryColor
                                else onSurface.copy(alpha = if (major) 0.55f else 0.25f),
                                start = start,
                                end = end,
                                strokeWidth = if (major) 2.5.dp.toPx() else 1.2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Inner subtle circle
                    drawCircle(
                        color = primaryColor.copy(alpha = 0.10f),
                        radius = innerR,
                        center = center
                    )

                    // Qibla pointer arrow
                    val arrowDeg = if (sensorAvailable) animatedNeedle else qiblaBearing
                    rotate(degrees = arrowDeg, pivot = center) {
                        val tipY = center.y - outerR + 16.dp.toPx()
                        val arrowPath = Path().apply {
                            moveTo(center.x, tipY)
                            lineTo(center.x - 14.dp.toPx(), center.y)
                            lineTo(center.x, center.y - 12.dp.toPx())
                            lineTo(center.x + 14.dp.toPx(), center.y)
                            close()
                        }
                        drawPath(
                            path = arrowPath,
                            color = if (isAligned) SuccessJade else WarmGoldGlow
                        )

                        // Kaaba square marker at tip
                        drawRect(
                            color = Color(0xFF151515),
                            topLeft = Offset(center.x - 10.dp.toPx(), tipY - 22.dp.toPx()),
                            size = androidx.compose.ui.geometry.Size(20.dp.toPx(), 20.dp.toPx())
                        )
                        drawLine(
                            color = WarmGoldGlow,
                            start = Offset(center.x - 10.dp.toPx(), tipY - 15.dp.toPx()),
                            end = Offset(center.x + 10.dp.toPx(), tipY - 15.dp.toPx()),
                            strokeWidth = 2.dp.toPx()
                        )
                    }

                    // Center pivot dot
                    drawCircle(
                        color = primaryColor,
                        radius = 8.dp.toPx(),
                        center = center
                    )
                    drawCircle(
                        color = WarmGoldGlow,
                        radius = 3.5.dp.toPx(),
                        center = center
                    )
                }
            }

            // Metrics cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QiblaStatCard(
                    icon = Icons.Filled.Explore,
                    label = tr("زاوية القبلة", "Qibla angle"),
                    value = String.format(Locale.US, "%.1f°", qiblaBearing),
                    modifier = Modifier.weight(1f)
                )
                QiblaStatCard(
                    icon = Icons.Filled.Place,
                    label = tr("المسافة لمكة", "Distance to Makkah"),
                    value = String.format(Locale.US, tr("%,.0f كم", "%,.0f km"), distanceKm),
                    modifier = Modifier.weight(1f)
                )
            }

            if (!sensorAvailable) {
                Text(
                    text = tr(
                        "هذا الجهاز لا يحتوي على حساس بوصلة، لذلك يُعرض اتجاه القبلة كزاوية ثابتة من الشمال الجغرافي.",
                        "This device has no compass sensor, so Qibla is shown as a fixed angle from true North."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            } else {
                Text(
                    text = tr(
                        "ضع الهاتف بشكل أفقي وبعيداً عن المعادن والمغناطيس للحصول على أدق قراءة.",
                        "Hold your phone flat and away from metal or magnets for best accuracy."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun QiblaStatCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
