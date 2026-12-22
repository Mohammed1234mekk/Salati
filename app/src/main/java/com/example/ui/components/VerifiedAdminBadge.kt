package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.theme.VerifiedBlue
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Official Instagram-style blue scalloped verification badge with a crisp white checkmark.
 * Must ONLY be rendered for server-verified, active (non-suspended) Admin / Owner accounts.
 */
@Composable
fun VerifiedAdminBadge(
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    badgeColor: Color = VerifiedBlue,
    checkColor: Color = Color.White,
    testTag: String? = null
) {
    val lang = LocalAppLanguage.current
    val description = if (lang == AppLanguage.ENGLISH) {
        "Verified Salati Admin"
    } else {
        "حساب إدارة موثّق"
    }

    val appliedModifier = modifier
        .size(size)
        .semantics { contentDescription = description }
        .let { if (testTag != null) it.testTag(testTag) else it }

    Canvas(modifier = appliedModifier) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val outerR = this.size.minDimension / 2f
        val innerR = outerR * 0.80f
        val lobes = 12
        val totalSamples = lobes * 8

        val rosette = Path()
        for (i in 0..totalSamples) {
            val angle = (2.0 * PI * i) / totalSamples
            // Smooth scalloped curve between innerR and outerR
            val wave = (cos(angle * lobes) + 1.0) / 2.0
            val r = innerR + (outerR - innerR) * wave.toFloat()
            val x = cx + r * cos(angle).toFloat()
            val y = cy + r * sin(angle).toFloat()
            if (i == 0) rosette.moveTo(x, y) else rosette.lineTo(x, y)
        }
        rosette.close()
        drawPath(path = rosette, color = badgeColor)

        val checkPath = Path().apply {
            moveTo(cx - outerR * 0.34f, cy + outerR * 0.02f)
            lineTo(cx - outerR * 0.09f, cy + outerR * 0.27f)
            lineTo(cx + outerR * 0.36f, cy - outerR * 0.22f)
        }
        drawPath(
            path = checkPath,
            color = checkColor,
            style = Stroke(
                width = (outerR * 0.20f).coerceAtLeast(1.6f),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}
