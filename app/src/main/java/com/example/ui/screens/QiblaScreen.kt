package com.example.ui.screens

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AppLanguage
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
    val lang = LocalAppLanguage.current

    val qiblaBearing = remember(prefs.latitude, prefs.longitude) {
        QiblaCalculator.bearingDegrees(prefs.latitude, prefs.longitude).toFloat()
    }
    val distanceKm = remember(prefs.latitude, prefs.longitude) {
        QiblaCalculator.distanceKm(prefs.latitude, prefs.longitude)
    }
    // Magnetic declination corrects magnetic North reported by sensors to true geographic North.
    val magneticDeclination = remember(prefs.latitude, prefs.longitude) {
        runCatching {
            GeomagneticField(
                prefs.latitude.toFloat(),
                prefs.longitude.toFloat(),
                0f,
                System.currentTimeMillis()
            ).declination
        }.getOrDefault(0f)
    }

    var trueAzimuth by remember { mutableFloatStateOf(0f) }
    var unwrappedAzimuth by remember { mutableFloatStateOf(0f) }
    var sensorAvailable by remember { mutableStateOf(true) }
    var sensorAccuracy by remember { mutableIntStateOf(SensorManager.SENSOR_STATUS_ACCURACY_HIGH) }

    DisposableEffect(context, magneticDeclination) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val displayManager = context.getSystemService(DisplayManager::class.java)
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
            val rawR = FloatArray(9)
            val remappedR = FloatArray(9)
            val ori = FloatArray(3)
            var initializedHeading = false
            var smoothedAzimuth = 0f

            fun publishAzimuth(magneticDeg: Float) {
                val trueDeg = (magneticDeg + magneticDeclination + 360f) % 360f
                val filtered = if (!initializedHeading) {
                    initializedHeading = true
                    unwrappedAzimuth = trueDeg
                    trueDeg
                } else {
                    val delta = shortestAngleDelta(smoothedAzimuth, trueDeg)
                    val next = (smoothedAzimuth + delta * 0.22f + 360f) % 360f
                    unwrappedAzimuth += shortestAngleDelta(unwrappedAzimuth, next)
                    next
                }
                smoothedAzimuth = filtered
                trueAzimuth = filtered
            }

            fun extractTrueAzimuth(matrix: FloatArray): Float {
                val rotation = displayManager
                    ?.getDisplay(Display.DEFAULT_DISPLAY)
                    ?.rotation
                    ?: Surface.ROTATION_0
                val (axisX, axisY) = when (rotation) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                val ok = SensorManager.remapCoordinateSystem(matrix, axisX, axisY, remappedR)
                SensorManager.getOrientation(if (ok) remappedR else matrix, ori)
                return ((Math.toDegrees(ori[0].toDouble()) + 360.0) % 360.0).toFloat()
            }

            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    when (event.sensor.type) {
                        Sensor.TYPE_ROTATION_VECTOR -> {
                            runCatching {
                                SensorManager.getRotationMatrixFromVector(rawR, event.values)
                                publishAzimuth(extractTrueAzimuth(rawR))
                            }
                        }

                        Sensor.TYPE_ACCELEROMETER -> {
                            if (!hasAccel) {
                                System.arraycopy(event.values, 0, accelVals, 0, 3)
                                hasAccel = true
                            } else {
                                for (i in 0..2) {
                                    accelVals[i] += 0.25f * (event.values[i] - accelVals[i])
                                }
                            }
                        }

                        Sensor.TYPE_MAGNETIC_FIELD -> {
                            if (!hasMagnet) {
                                System.arraycopy(event.values, 0, magnetVals, 0, 3)
                                hasMagnet = true
                            } else {
                                for (i in 0..2) {
                                    magnetVals[i] += 0.25f * (event.values[i] - magnetVals[i])
                                }
                            }
                        }
                    }

                    if (rotationSensor == null && hasAccel && hasMagnet) {
                        if (SensorManager.getRotationMatrix(rawR, null, accelVals, magnetVals)) {
                            publishAzimuth(extractTrueAzimuth(rawR))
                        }
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                    if (sensor?.type == Sensor.TYPE_MAGNETIC_FIELD ||
                        sensor?.type == Sensor.TYPE_ROTATION_VECTOR
                    ) {
                        sensorAccuracy = accuracy
                    }
                }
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

    val targetOffset = shortestAngleDelta(trueAzimuth, qiblaBearing)
    val isAligned = sensorAvailable && abs(targetOffset) <= 5f
    val needsCalibration = sensorAvailable &&
        (sensorAccuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
            sensorAccuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW)

    // Use unwrapped continuous angle so crossing 360° <-> 0° never spins backwards.
    val animatedDial by animateFloatAsState(
        targetValue = -unwrappedAzimuth,
        animationSpec = tween(durationMillis = 120),
        label = "qiblaDial"
    )
    val animatedNeedle by animateFloatAsState(
        targetValue = qiblaBearing - unwrappedAzimuth,
        animationSpec = tween(durationMillis = 120),
        label = "qiblaNeedle"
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
    val labelNorth = if (lang == AppLanguage.ENGLISH) "N" else "ش"
    val labelEast = if (lang == AppLanguage.ENGLISH) "E" else "ق"
    val labelSouth = if (lang == AppLanguage.ENGLISH) "S" else "ج"
    val labelWest = if (lang == AppLanguage.ENGLISH) "W" else "غ"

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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = tr(stringResource(R.string.qibla_title), "Qibla Direction"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = PresetCities.displayCityName(prefs.cityName, lang),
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
                        else -> tr(
                            stringResource(R.string.qibla_turn_prompt),
                            "Turn your phone until the arrow aligns with the Kaaba"
                        )
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isAligned) SuccessJade
                    else MaterialTheme.colorScheme.onSecondaryContainer,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                )
            }

            // Low-accuracy calibration hint
            if (needsCalibration) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFFB300).copy(alpha = 0.16f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = tr("تنبيه معايرة البوصلة", "Compass calibration warning"),
                            tint = Color(0xFFE68900),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = tr(
                                "دقة البوصلة منخفضة — حرّك الهاتف على شكل رقم 8 بعيداً عن المعادن للمعايرة",
                                "Compass accuracy is low — move your phone in a figure-8 away from metal to calibrate"
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Compass Canvas
            Box(
                modifier = Modifier
                    .size(296.dp)
                    .testTag("qibla_compass_box"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val outerR = size.minDimension * 0.43f
                    val innerR = size.minDimension * 0.34f
                    val dialRotation = if (sensorAvailable) animatedDial else 0f

                    // Ambient glow ring when aligned
                    drawCircle(
                        color = if (isAligned) SuccessJade.copy(alpha = 0.22f)
                        else surfaceVariant.copy(alpha = 0.65f),
                        radius = outerR + 10.dp.toPx(),
                        center = center
                    )

                    // Fixed top phone heading pointer
                    val pointerY = center.y - outerR - 14.dp.toPx()
                    val pointerPath = Path().apply {
                        moveTo(center.x, pointerY + 10.dp.toPx())
                        lineTo(center.x - 7.dp.toPx(), pointerY)
                        lineTo(center.x + 7.dp.toPx(), pointerY)
                        close()
                    }
                    drawPath(
                        path = pointerPath,
                        color = if (isAligned) SuccessJade else primaryColor
                    )

                    // Outer ring
                    drawCircle(
                        color = if (isAligned) SuccessJade else primaryColor,
                        radius = outerR,
                        center = center,
                        style = Stroke(width = 4.dp.toPx())
                    )

                    // Rotating compass dial ticks
                    rotate(degrees = dialRotation, pivot = center) {
                        for (deg in 0 until 360 step 10) {
                            val rad = Math.toRadians(deg.toDouble() - 90.0)
                            val major = deg % 30 == 0
                            val len = if (major) 13.dp.toPx() else 6.5.dp.toPx()
                            val start = Offset(
                                center.x + (outerR - len) * cos(rad).toFloat(),
                                center.y + (outerR - len) * sin(rad).toFloat()
                            )
                            val end = Offset(
                                center.x + outerR * cos(rad).toFloat(),
                                center.y + outerR * sin(rad).toFloat()
                            )
                            drawLine(
                                color = if (deg == 0) Color(0xFFD32F2F)
                                else onSurface.copy(alpha = if (major) 0.55f else 0.25f),
                                start = start,
                                end = end,
                                strokeWidth = if (deg == 0) 3.2.dp.toPx() else if (major) 2.2.dp.toPx() else 1.2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Upright cardinal labels (N / E / S / W) orbiting true direction
                    val textRadius = outerR - 26.dp.toPx()
                    val paint = android.graphics.Paint().apply {
                        isAntiAlias = true
                        textAlign = android.graphics.Paint.Align.CENTER
                        textSize = 13.dp.toPx()
                        typeface = android.graphics.Typeface.DEFAULT_BOLD
                    }
                    val cardinals = listOf(
                        0f to (labelNorth to Color(0xFFD32F2F)),
                        90f to (labelEast to onSurface.copy(alpha = 0.72f)),
                        180f to (labelSouth to onSurface.copy(alpha = 0.72f)),
                        270f to (labelWest to onSurface.copy(alpha = 0.72f))
                    )
                    cardinals.forEach { (deg, pair) ->
                        val (txt, color) = pair
                        val rad = Math.toRadians((deg + dialRotation - 90f).toDouble())
                        val x = center.x + textRadius * cos(rad).toFloat()
                        val y = center.y + textRadius * sin(rad).toFloat() + 4.5.dp.toPx()
                        paint.color = color.toArgb()
                        drawContext.canvas.nativeCanvas.drawText(txt, x, y, paint)
                    }

                    // Inner subtle circle
                    drawCircle(
                        color = primaryColor.copy(alpha = 0.08f),
                        radius = innerR,
                        center = center
                    )

                    // Qibla pointer arrow
                    val arrowDeg = if (sensorAvailable) animatedNeedle else qiblaBearing
                    rotate(degrees = arrowDeg, pivot = center) {
                        val tipY = center.y - outerR + 22.dp.toPx()
                        val arrowPath = Path().apply {
                            moveTo(center.x, tipY)
                            lineTo(center.x - 13.dp.toPx(), center.y)
                            lineTo(center.x, center.y - 11.dp.toPx())
                            lineTo(center.x + 13.dp.toPx(), center.y)
                            close()
                        }
                        drawPath(
                            path = arrowPath,
                            color = if (isAligned) SuccessJade else WarmGoldGlow
                        )

                        // Kaaba square marker at tip
                        drawRect(
                            color = Color(0xFF151515),
                            topLeft = Offset(center.x - 10.dp.toPx(), tipY - 21.dp.toPx()),
                            size = Size(20.dp.toPx(), 20.dp.toPx())
                        )
                        drawLine(
                            color = WarmGoldGlow,
                            start = Offset(center.x - 10.dp.toPx(), tipY - 14.dp.toPx()),
                            end = Offset(center.x + 10.dp.toPx(), tipY - 14.dp.toPx()),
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
                        color = secondaryColor,
                        radius = 3.5.dp.toPx(),
                        center = center
                    )
                }
            }

            // Metrics cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QiblaStatCard(
                    icon = Icons.Filled.Explore,
                    label = tr("زاوية القبلة", "Qibla angle"),
                    value = String.format(Locale.US, "%.1f°", qiblaBearing),
                    modifier = Modifier.weight(1f)
                )
                if (sensorAvailable) {
                    QiblaStatCard(
                        icon = Icons.Filled.Explore,
                        label = tr("اتجاه هاتفك", "Heading"),
                        value = String.format(Locale.US, "%.0f°", trueAzimuth),
                        modifier = Modifier.weight(1f)
                    )
                }
                QiblaStatCard(
                    icon = Icons.Filled.Place,
                    label = tr("المسافة لمكة", "Distance"),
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
                        "ضع الهاتف بشكل أفقي وبعيداً عن المعادن والمغناطيس للحصول على أدق قراءة. تم تصحيح الانحراف المغناطيسي للشمال الجغرافي تلقائياً.",
                        "Hold your phone flat and away from metal or magnets. Magnetic declination is automatically corrected to true North."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

private fun shortestAngleDelta(fromDeg: Float, toDeg: Float): Float =
    ((toDeg - fromDeg + 540f) % 360f) - 180f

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
                .padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
        }
    }
}
