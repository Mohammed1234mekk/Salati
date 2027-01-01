package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
 * Gleaming animated metallic role pill for verified team members:
 * Gold (OWNER / مالك), Silver (MANAGER / مدير), Bronze (ADMIN / مشرف).
 */
@Composable
fun MetallicRolePill(
    label: String,
    role: String?,
    modifier: Modifier = Modifier,
    onDarkBubble: Boolean = false,
    horizontalPadding: Dp = 7.dp,
    verticalPadding: Dp = 2.dp
) {
    val normalizedRole = role?.trim()?.uppercase()
    val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f

    val (darkEdge, midMetal, brightHighlight, brightText) = when (normalizedRole) {
        "OWNER" -> Quad(
            Color(0xFFB38714),
            OwnerGold,
            Color(0xFFFFF4B8),
            Color(0xFFFFEFA8)
        )
        "MANAGER" -> Quad(
            Color(0xFF7B8794),
            ManagerSilver,
            Color(0xFFF6F9FC),
            Color(0xFFFFFFFF)
        )
        else -> Quad(
            Color(0xFF8C4E19),
            AdminBronze,
            Color(0xFFF7CCA0),
            Color(0xFFFFD8B0)
        )
    }

    val infiniteTransition = rememberInfiniteTransition(label = "metallicRoleShimmer")
    val shimmerProgress by infiniteTransition.animateFloat(
        initialValue = -0.7f,
        targetValue = 1.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2300, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerProgress"
    )

    val shape = RoundedCornerShape(50.dp)
    val bgBrush = if (onDarkBubble) {
        Brush.horizontalGradient(
            listOf(
                darkEdge.copy(alpha = 0.44f),
                midMetal.copy(alpha = 0.38f),
                darkEdge.copy(alpha = 0.46f)
            )
        )
    } else if (isLightSurface) {
        Brush.horizontalGradient(
            listOf(
                darkEdge.copy(alpha = 0.24f),
                brightHighlight.copy(alpha = 0.50f),
                midMetal.copy(alpha = 0.28f)
            )
        )
    } else {
        Brush.horizontalGradient(
            listOf(
                darkEdge.copy(alpha = 0.34f),
                midMetal.copy(alpha = 0.26f),
                darkEdge.copy(alpha = 0.36f)
            )
        )
    }

    val borderBrush = Brush.linearGradient(
        listOf(
            darkEdge.copy(alpha = if (onDarkBubble) 0.9f else 0.72f),
            brightHighlight.copy(alpha = if (onDarkBubble) 1f else 0.95f),
            midMetal.copy(alpha = if (onDarkBubble) 0.95f else 0.80f),
            darkEdge.copy(alpha = if (onDarkBubble) 0.85f else 0.65f)
        )
    )

    val pillTextColor = when {
        onDarkBubble -> Color.White
        isLightSurface && normalizedRole == "OWNER" -> OwnerGoldTextLight
        isLightSurface && normalizedRole == "MANAGER" -> ManagerSilverTextLight
        isLightSurface -> AdminBronzeTextLight
        else -> brightText
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(bgBrush, shape)
            .drawWithContent {
                drawContent()
                val w = size.width
                val h = size.height
                val beamWidth = (w * 0.48f).coerceAtLeast(24f)
                val startX = shimmerProgress * w - beamWidth
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            brightHighlight.copy(alpha = if (isLightSurface) 0.52f else 0.38f),
                            Color.White.copy(alpha = if (onDarkBubble) 0.52f else 0.44f),
                            brightHighlight.copy(alpha = if (isLightSurface) 0.40f else 0.28f),
                            Color.Transparent
                        ),
                        start = Offset(startX, 0f),
                        end = Offset(startX + beamWidth, h)
                    )
                )
            }
            .border(width = 1.dp, brush = borderBrush, shape = shape)
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = pillTextColor,
            maxLines = 1
        )
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

/**
 * Displays the verified scalloped checkmark together with the account's shimmering metallic role pill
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
        MetallicRolePill(
            label = label,
            role = normalizedRole,
            onDarkBubble = onDarkBubble,
            horizontalPadding = 7.dp,
            verticalPadding = 1.dp
        )
    }
}

