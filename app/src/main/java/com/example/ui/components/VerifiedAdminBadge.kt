package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.theme.AdminBronze
import com.example.ui.theme.AdminBronzeTextLight
import com.example.ui.theme.ManagerSilver
import com.example.ui.theme.ManagerSilverTextLight
import com.example.ui.theme.OwnerGold
import com.example.ui.theme.OwnerGoldTextLight
import com.example.ui.theme.VerifiedBlue
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Localized role label for a verified Salati team member: مالك (OWNER), مدير (MANAGER), مشرف (ADMIN). */
fun adminRoleDisplayLabel(role: String?, isEnglish: Boolean): String? = when (role?.trim()?.uppercase()) {
    "OWNER" -> if (isEnglish) "Owner" else "مالك"
    "MANAGER" -> if (isEnglish) "Manager" else "مدير"
    "ADMIN" -> if (isEnglish) "Admin" else "مشرف"
    else -> null
}

/** Role pill accent color: Metallic Gold (Owner), Silver (Manager), Bronze (Admin). */
fun adminRoleAccentColor(role: String?): Color = when (role?.trim()?.uppercase()) {
    "OWNER" -> OwnerGold
    "MANAGER" -> ManagerSilver
    else -> AdminBronze
}

/**
 * Official blue scalloped verification badge with a crisp white checkmark.
 * Must ONLY be rendered for server-verified, active (non-suspended) Admin / Manager / Owner accounts.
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

/**
 * Displays the verified scalloped checkmark together with the account's role pill
 * (مالك / مدير / مشرف). Use [onDarkBubble] = true when placed on primary/colored chat bubbles.
 */
@Composable
fun VerifiedAdminRoleTag(
    role: String?,
    modifier: Modifier = Modifier,
    size: Dp = 15.dp,
    onDarkBubble: Boolean = false,
    testTag: String? = null
) {
    val lang = LocalAppLanguage.current
    val isEnglish = lang == AppLanguage.ENGLISH
    val label = adminRoleDisplayLabel(role, isEnglish) ?: adminRoleDisplayLabel("ADMIN", isEnglish)!!
    val normalizedRole = role?.trim()?.uppercase()
    val accent = adminRoleAccentColor(normalizedRole)
    val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val pillBg = if (onDarkBubble) accent.copy(alpha = 0.28f) else accent.copy(alpha = 0.18f)
    val pillBorder = BorderStroke(
        width = 0.8.dp,
        color = if (onDarkBubble) accent.copy(alpha = 0.85f) else accent.copy(alpha = 0.55f)
    )
    val pillTextColor = when {
        onDarkBubble -> Color.White
        isLightSurface && normalizedRole == "OWNER" -> OwnerGoldTextLight
        isLightSurface && normalizedRole == "MANAGER" -> ManagerSilverTextLight
        isLightSurface -> AdminBronzeTextLight
        else -> accent
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        VerifiedAdminBadge(
            size = size,
            badgeColor = VerifiedBlue,
            checkColor = Color.White,
            testTag = testTag
        )
        Surface(
            color = pillBg,
            border = pillBorder,
            shape = RoundedCornerShape(50.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = pillTextColor,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
            )
        }
    }
}

