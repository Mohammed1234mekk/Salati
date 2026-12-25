package com.example.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.AdminMemberDoc
import com.example.data.AdminRequestDoc
import com.example.data.PasswordResetRequestDoc
import com.example.data.SecurityAuditLogDoc
import com.example.ui.theme.SuccessJade
import com.example.ui.theme.VerifiedBlue
import com.example.ui.theme.WarmGoldGlow
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Owner-only dashboard tab managing Admin Password Reset Approval Requests
 * and viewing the append-only Security Audit Log.
 *
 * Double-gated: rendered ONLY when `isPrimaryOwner == true` AND Firestore security rules
 * strictly restrict listing/approval/rejection/audit reads to `isPrimaryOwner()`.
 */
@Composable
fun OwnerPasswordResetPanel(
    requests: List<PasswordResetRequestDoc>,
    auditLogs: List<SecurityAuditLogDoc>,
    cloudAdmins: List<AdminMemberDoc>,
    allAdminRequests: List<AdminRequestDoc>,
    isBusy: Boolean,
    errorMsg: String?,
    onApprove: (PasswordResetRequestDoc) -> Unit,
    onReject: (PasswordResetRequestDoc, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var statusFilter by remember { mutableStateOf("ALL") }
    var rejectTarget by remember { mutableStateOf<PasswordResetRequestDoc?>(null) }
    var rejectNote by remember { mutableStateOf("") }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val adminByEmail = remember(cloudAdmins) {
        cloudAdmins.associateBy { it.email.trim().lowercase() }
    }
    val reqByEmail = remember(allAdminRequests) {
        allAdminRequests.associateBy { it.email.trim().lowercase() }
    }
    val dateFmt = remember { SimpleDateFormat("d MMM yyyy · h:mm a", Locale("ar")) }

    val pendingCount = requests.count { it.effectiveStatus(nowMillis) == PasswordResetRequestDoc.STATUS_PENDING }
    val approvedCount = requests.count { it.effectiveStatus(nowMillis) == PasswordResetRequestDoc.STATUS_APPROVED }
    val rejectedCount = requests.count { it.effectiveStatus(nowMillis) == PasswordResetRequestDoc.STATUS_REJECTED }
    val expiredCount = requests.count { it.effectiveStatus(nowMillis) == PasswordResetRequestDoc.STATUS_EXPIRED }

    val filtered = remember(requests, statusFilter, nowMillis) {
        if (statusFilter == "ALL") requests
        else requests.filter { it.effectiveStatus(nowMillis) == statusFilter }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (errorMsg != null) {
            item(key = "pwr_error") {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }

        item(key = "pwr_header") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, WarmGoldGlow.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = WarmGoldGlow.copy(alpha = 0.18f),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.LockReset,
                                contentDescription = null,
                                tint = WarmGoldGlow,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "موافقة المالك على تغيير كلمة المرور",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "لا تُرسل أي روابط استعادة قبل موافقتك. لا تُخزّن أو تُرسل كلمات المرور نهائياً.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "pwr_stats") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ResetMiniStat("قيد الانتظار", pendingCount, WarmGoldGlow, Modifier.weight(1f))
                ResetMiniStat("موافق عليه", approvedCount, SuccessJade, Modifier.weight(1f))
                ResetMiniStat("مرفوض", rejectedCount, MaterialTheme.colorScheme.error, Modifier.weight(1f))
                ResetMiniStat("منتهي", expiredCount, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
            }
        }

        item(key = "pwr_filters") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val options = listOf(
                    "ALL" to "الكل (${requests.size})",
                    PasswordResetRequestDoc.STATUS_PENDING to "Pending ($pendingCount)",
                    PasswordResetRequestDoc.STATUS_APPROVED to "Approved ($approvedCount)",
                    PasswordResetRequestDoc.STATUS_REJECTED to "Rejected ($rejectedCount)",
                    PasswordResetRequestDoc.STATUS_EXPIRED to "Expired ($expiredCount)"
                )
                options.forEach { (key, label) ->
                    FilterChip(
                        selected = statusFilter == key,
                        onClick = { statusFilter = key },
                        label = { Text(label, maxLines = 1) },
                        modifier = Modifier.testTag("pwr_filter_$key")
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "pwr_empty") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(38.dp)
                        )
                        Text(
                            text = "لا توجد طلبات تغيير كلمة مرور في هذا التصنيف",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.requestId.ifBlank { it.id } }) { req ->
                val emailKey = req.email.trim().lowercase()
                val knownAdmin = adminByEmail[emailKey]
                val knownWaitlist = reqByEmail[emailKey]
                val displayName = knownAdmin?.displayName?.takeIf { it.isNotBlank() }
                    ?: knownWaitlist?.displayName?.takeIf { it.isNotBlank() }
                    ?: req.adminName.ifBlank { req.email.substringBefore("@") }
                val photoUrl = knownAdmin?.photoUrl?.takeIf { it.isNotBlank() }
                    ?: knownWaitlist?.photoUrl?.takeIf { it.isNotBlank() }
                    ?: req.photoUrl?.takeIf { it.isNotBlank() }
                val effectiveStatus = req.effectiveStatus(nowMillis)
                val requestedDateText = req.requestedAt?.toDate()?.let { dateFmt.format(it) } ?: "الآن"
                val expMs = req.expiresAt?.toDate()?.time
                val remainingMin = expMs?.let { ((it - nowMillis) / 60_000L).coerceAtLeast(0L) }

                PasswordResetRequestCard(
                    request = req,
                    displayName = displayName,
                    photoUrl = photoUrl,
                    effectiveStatus = effectiveStatus,
                    requestedDateText = requestedDateText,
                    remainingMinutes = remainingMin,
                    isRegisteredAdmin = knownAdmin != null && !knownAdmin.suspended,
                    isBusy = isBusy,
                    onApprove = { onApprove(req) },
                    onReject = {
                        rejectTarget = req
                        rejectNote = ""
                    }
                )
            }
        }

        // Security Audit Log section
        item(key = "pwr_audit_header") {
            Spacer(Modifier.height(6.dp))
            HorizontalDivider()
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.History,
                    contentDescription = null,
                    tint = WarmGoldGlow,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "سجل الأمان (${auditLogs.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (auditLogs.isEmpty()) {
            item(key = "pwr_audit_empty") {
                Text(
                    text = "لم تُسجّل أحداث إعادة تعيين كلمات مرور بعد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        } else {
            items(auditLogs, key = { it.id.ifBlank { "${it.requestId}_${it.action}_${it.createdAt?.seconds}" } }) { log ->
                SecurityAuditLogRow(
                    log = log,
                    timeText = log.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "الآن"
                )
            }
        }
    }

    rejectTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!isBusy) rejectTarget = null },
            title = { Text("رفض طلب إعادة التعيين") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "سيتم رفض طلب ${target.email} ولن يُسمح بإعادة تعيين كلمة المرور بناءً على هذا الطلب.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = rejectNote,
                        onValueChange = { if (it.length <= 200) rejectNote = it },
                        label = { Text("سبب الرفض (اختياري)") },
                        maxLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pwr_reject_note_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReject(target, rejectNote.trim())
                        rejectTarget = null
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("pwr_confirm_reject_button")
                ) {
                    Text("تأكيد الرفض")
                }
            },
            dismissButton = {
                TextButton(onClick = { rejectTarget = null }) {
                    Text("إلغاء")
                }
            }
        )
    }
}

@Composable
private fun ResetMiniStat(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.border(0.8.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PasswordResetRequestCard(
    request: PasswordResetRequestDoc,
    displayName: String,
    photoUrl: String?,
    effectiveStatus: String,
    requestedDateText: String,
    remainingMinutes: Long?,
    isRegisteredAdmin: Boolean,
    isBusy: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    val (statusLabel, statusColor) = when (effectiveStatus) {
        PasswordResetRequestDoc.STATUS_PENDING -> "Pending · بانتظار الموافقة" to WarmGoldGlow
        PasswordResetRequestDoc.STATUS_APPROVED -> "Approved · تمت الموافقة" to SuccessJade
        PasswordResetRequestDoc.STATUS_REJECTED -> "Rejected · مرفوض" to MaterialTheme.colorScheme.error
        else -> "Expired · منتهي الصلاحية" to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (effectiveStatus == PasswordResetRequestDoc.STATUS_PENDING) 1.2.dp else 0.7.dp,
                color = statusColor.copy(alpha = if (effectiveStatus == PasswordResetRequestDoc.STATUS_PENDING) 0.65f else 0.3f),
                shape = RoundedCornerShape(18.dp)
            )
            .testTag("pwr_card_${request.requestId}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!photoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = photoUrl,
                        contentDescription = displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .border(1.dp, statusColor.copy(alpha = 0.5f), CircleShape)
                    )
                } else {
                    Surface(
                        shape = CircleShape,
                        color = statusColor.copy(alpha = 0.16f),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.AccountCircle,
                                contentDescription = displayName,
                                tint = statusColor,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isRegisteredAdmin) {
                            Surface(
                                shape = RoundedCornerShape(50.dp),
                                color = VerifiedBlue.copy(alpha = 0.15f)
                            ) {
                                Text(
                                    text = "أدمن مسجّل",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VerifiedBlue,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = request.email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50.dp),
                    color = statusColor.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = requestedDateText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "سبب الطلب: نسيان كلمة المرور",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (effectiveStatus == PasswordResetRequestDoc.STATUS_APPROVED) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (request.resetLinkSent) Icons.Filled.MarkEmailRead else Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = SuccessJade,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (request.resetLinkSent) {
                            "تم إرسال رابط إعادة التعيين الآمن عبر Firebase Authentication."
                        } else if (remainingMinutes != null) {
                            "بانتظار إرسال الأدمن لرابط التحقق (تنتهي الصلاحية خلال $remainingMinutes دقيقة)."
                        } else {
                            "تمت الموافقة ويمكن للأدمن متابعة إعادة التعيين عبر البريد."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SuccessJade
                    )
                }
            }

            if (effectiveStatus == PasswordResetRequestDoc.STATUS_REJECTED && !request.rejectionNote.isNullOrBlank()) {
                Text(
                    text = "ملاحظة الرفض: ${request.rejectionNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (effectiveStatus == PasswordResetRequestDoc.STATUS_PENDING) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onApprove,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SuccessJade,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pwr_approve_${request.requestId}")
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("موافقة", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onReject,
                        enabled = !isBusy,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pwr_reject_${request.requestId}")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("رفض", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SecurityAuditLogRow(
    log: SecurityAuditLogDoc,
    timeText: String
) {
    val (badgeText, badgeColor) = when (log.action) {
        "RESET_REQUESTED" -> "طلب جديد" to WarmGoldGlow
        "RESET_APPROVED" -> "موافقة المالك" to SuccessJade
        "RESET_REJECTED" -> "رفض المالك" to MaterialTheme.colorScheme.error
        "RESET_LINK_SENT" -> "إرسال رابط آمن" to VerifiedBlue
        "RESET_EXPIRED" -> "انتهاء الصلاحية" to MaterialTheme.colorScheme.onSurfaceVariant
        "ADMIN_REVOKED" -> "إلغاء أدمن" to MaterialTheme.colorScheme.error
        "ADMIN_SUSPENDED" -> "إيقاف أدمن" to WarmGoldGlow
        "PRAYER_SETTINGS_UPDATED" -> "تعديل مواقيت" to VerifiedBlue
        "HIJRI_DATE_UPDATED" -> "تعديل الهجري" to WarmGoldGlow
        "PRAYER_TIMES_RESET" -> "إعادة تلقائية" to SuccessJade
        "PRAYER_MANUAL_REFRESH" -> "تحديث يدوي" to VerifiedBlue
        else -> log.action to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50.dp),
                    color = badgeColor.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${log.targetName.ifBlank { log.targetEmail }} · ${log.targetEmail}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = log.details,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
