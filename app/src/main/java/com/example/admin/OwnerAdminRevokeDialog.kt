package com.example.admin

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.WarmGoldGlow

data class AdminReassignTarget(
    val uid: String,
    val displayName: String,
    val email: String,
    val isPrimaryOwner: Boolean = false
)

data class AdminRevokeCandidate(
    val email: String,
    val displayName: String,
    val uid: String?
)

/**
 * Confirmation dialog for Primary Owner revoking an approved admin ("إلغاء الأدمن / Remove Admin").
 * Displays open support conversation count and requires selecting whether open threads move to
 * the unassigned queue or to another active admin (including the Owner). Never deletes messages.
 */
@Composable
fun RevokeAdminConfirmationDialog(
    candidate: AdminRevokeCandidate,
    reassignTargets: List<AdminReassignTarget>,
    isBusy: Boolean,
    loadOpenThreadsCount: suspend (String?) -> Int,
    onConfirm: (email: String, reassignToUid: String?, reassignToName: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var openCount by remember(candidate.uid) { mutableStateOf<Int?>(null) }
    var selectedTargetUid by remember(candidate.email) { mutableStateOf("") } // "" = unassigned

    LaunchedEffect(candidate.uid) {
        openCount = loadOpenThreadsCount(candidate.uid)
    }

    val availableTargets = remember(reassignTargets, candidate.uid, candidate.email) {
        reassignTargets.filter {
            it.uid.isNotBlank() &&
                it.uid != candidate.uid &&
                !it.email.equals(candidate.email, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Filled.PersonRemove,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = {
            Text(
                text = "إلغاء صلاحية الأدمن؟",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${candidate.displayName} (${candidate.email})",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "سيتم سحب صلاحيات لوحة الإدارة فوراً، وإزالة علامة التوثيق الزرقاء من التطبيق الأصلي، وإبطال الجلسة وتسجيل العملية في سجل الأمان.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                // Open support conversations notice
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = WarmGoldGlow.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.8.dp, WarmGoldGlow.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when (val count = openCount) {
                            null -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = "جارٍ فحص محادثات الدعم المفتوحة...",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            0 -> {
                                Text(
                                    text = "لا توجد محادثات دعم مفتوحة معيّنة لهذا الأدمن حالياً.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            else -> {
                                Text(
                                    text = "لديه $count محادثة دعم مفتوحة. لن تُحذف أي رسائل أو محادثات — اختر أين تُنقل:",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()

                Text(
                    text = "وجهة نقل المحادثات المفتوحة:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )

                // Option 1: Unassigned queue
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { selectedTargetUid = "" }
                        .padding(vertical = 2.dp)
                        .testTag("revoke_reassign_unassigned"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selectedTargetUid.isEmpty(),
                        onClick = { selectedTargetUid = "" }
                    )
                    Column {
                        Text(
                            text = "نقل إلى قائمة غير معيّنة",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "يمكن لأي أدمن معتمد استلامها لاحقاً",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Option 2: Reassign to another active admin (including Owner)
                availableTargets.forEach { target ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { selectedTargetUid = target.uid }
                            .padding(vertical = 2.dp)
                            .testTag("revoke_reassign_${target.email}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedTargetUid == target.uid,
                            onClick = { selectedTargetUid = target.uid }
                        )
                        Column {
                            Text(
                                text = target.displayName + if (target.isPrimaryOwner) " (المالك)" else "",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = target.email,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chosen = availableTargets.firstOrNull { it.uid == selectedTargetUid }
                    onConfirm(candidate.email, chosen?.uid, chosen?.displayName)
                },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_revoke_admin_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onError
                    )
                } else {
                    Icon(Icons.Filled.PersonRemove, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text("إلغاء الأدمن")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("تراجع")
            }
        }
    )
}
