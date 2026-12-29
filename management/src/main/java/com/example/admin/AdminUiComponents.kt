package com.example.admin

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AdminMemberDoc
import com.example.data.AdminRequestDoc
import com.example.ui.theme.AdminBronze
import com.example.ui.theme.ManagerSilver
import com.example.ui.theme.SuccessJade
import com.example.ui.theme.WarmGoldGlow

private val QUICK_REPLY_TEMPLATES = listOf(
    "وعليكم السلام، أهلاً بك!",
    "تم استلام رسالتك وجارٍ المتابعة",
    "جزاك الله خيراً على اقتراحك الطيب",
    "تم حل المشكلة، يُرجى إعادة المحاولة"
)

@Composable
fun QuickReplyChipsBar(
    onSelectTemplate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        QUICK_REPLY_TEMPLATES.forEachIndexed { idx, template ->
            SuggestionChip(
                onClick = { onSelectTemplate(template) },
                label = {
                    Text(
                        text = template,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                },
                modifier = Modifier.testTag("quick_reply_chip_$idx")
            )
        }
    }
}

@Composable
fun AdminsManagerDialog(
    admins: List<AdminMemberEntry>,
    isCloudConnected: Boolean,
    isBusy: Boolean,
    isPrimaryOwner: Boolean = false,
    feedbackError: String?,
    pendingRequests: List<AdminRequestDoc> = emptyList(),
    initialTab: Int = 0,
    onApproveRequest: (AdminRequestDoc, String) -> Unit = { _, _ -> },
    onRejectRequest: (AdminRequestDoc) -> Unit = {},
    onAddAdmin: (displayName: String, email: String, phone: String, role: String) -> Unit,
    onRemoveAdmin: (email: String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(AdminMemberDoc.ROLE_ADMIN) }
    var localError by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = AlertDialogDefaults.containerColor,
            tonalElevation = AlertDialogDefaults.TonalElevation,
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(max = 540.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PersonAdd,
                        contentDescription = null,
                        tint = WarmGoldGlow
                    )
                    Text(
                        text = "إدارة المشرفين",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Single scrollable body so tabs, email, phone, and submit button never squish or clip
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isCloudConnected) {
                        TabRow(
                            selectedTabIndex = selectedTab,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Tab(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                text = { Text("المشرفون (${admins.size})", maxLines = 1) },
                                modifier = Modifier.testTag("admins_dialog_tab_members")
                            )
                            Tab(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                text = {
                                    Text(
                                        text = if (pendingRequests.isNotEmpty()) {
                                            "الانتظار (${pendingRequests.size})"
                                        } else {
                                            "الانتظار"
                                        },
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.testTag("admins_dialog_tab_waitlist")
                            )
                        }
                    }
                    if (selectedTab == 1 && isCloudConnected) {
                        if (pendingRequests.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Schedule,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "لا توجد طلبات في قائمة الانتظار حالياً",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pendingRequests.forEach { req ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = WarmGoldGlow.copy(alpha = 0.12f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(
                                                1.dp,
                                                WarmGoldGlow.copy(alpha = 0.45f),
                                                RoundedCornerShape(14.dp)
                                            )
                                            .testTag("waitlist_request_${req.userId}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = req.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (req.phone.isNotBlank()) {
                                                Text(
                                                    text = req.phone,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = SuccessJade
                                                )
                                            }
                                            Text(
                                                text = req.email,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (isPrimaryOwner) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Button(
                                                        onClick = { onApproveRequest(req, AdminMemberDoc.ROLE_ADMIN) },
                                                        enabled = !isBusy,
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(48.dp)
                                                            .testTag("approve_waitlist_${req.userId}")
                                                    ) {
                                                        Text("مشرف", fontWeight = FontWeight.Bold, maxLines = 1)
                                                    }
                                                    OutlinedButton(
                                                        onClick = { onApproveRequest(req, AdminMemberDoc.ROLE_MANAGER) },
                                                        enabled = !isBusy,
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(48.dp)
                                                            .testTag("approve_waitlist_manager_${req.userId}")
                                                    ) {
                                                        Text(
                                                            "مدير",
                                                            fontWeight = FontWeight.Bold,
                                                            color = ManagerSilver,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                                OutlinedButton(
                                                    onClick = { onRejectRequest(req) },
                                                    enabled = !isBusy,
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(48.dp)
                                                        .testTag("reject_waitlist_${req.userId}")
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Close,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("رفض", color = MaterialTheme.colorScheme.error)
                                                }
                                            } else {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Button(
                                                        onClick = { onApproveRequest(req, AdminMemberDoc.ROLE_ADMIN) },
                                                        enabled = !isBusy,
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(48.dp)
                                                            .testTag("approve_waitlist_${req.userId}")
                                                    ) {
                                                        Icon(
                                                            Icons.Filled.Check,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("موافقة (مشرف)", fontWeight = FontWeight.Bold, maxLines = 1)
                                                    }
                                                    OutlinedButton(
                                                        onClick = { onRejectRequest(req) },
                                                        enabled = !isBusy,
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(48.dp)
                                                            .testTag("reject_waitlist_${req.userId}")
                                                    ) {
                                                        Icon(
                                                            Icons.Filled.Close,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.error,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("رفض", color = MaterialTheme.colorScheme.error)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (feedbackError != null) {
                            Text(
                                text = feedbackError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    } else {
                        // Primary owner card (always protected)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, WarmGoldGlow.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = WarmGoldGlow,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "المشرف الرئيسي",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = AdminPinManager.ADMIN_EMAIL,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Added co-admins list
                        if (admins.isNotEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                admins.forEach { admin ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(
                                                start = 12.dp,
                                                end = 4.dp,
                                                top = 8.dp,
                                                bottom = 8.dp
                                            ),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = admin.displayName,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    val rColor = if (admin.isManager) ManagerSilver else AdminBronze
                                                    Surface(
                                                        color = rColor.copy(alpha = 0.16f),
                                                        shape = RoundedCornerShape(50.dp)
                                                    ) {
                                                        Text(
                                                            text = if (admin.isManager) "مدير" else "مشرف",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = rColor,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = admin.email,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (admin.phone.isNotBlank()) {
                                                    Text(
                                                        text = admin.phone,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = WarmGoldGlow
                                                    )
                                                }
                                            }
                                            if (isPrimaryOwner) {
                                                IconButton(
                                                    onClick = { onRemoveAdmin(admin.email) },
                                                    enabled = !isBusy,
                                                    modifier = Modifier.testTag("remove_admin_${admin.email}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Delete,
                                                        contentDescription = "حذف المشرف",
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "لم تتم إضافة مشرفين آخرين بعد.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                        Text(
                            text = "إضافة مشرف جديد",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )

                        OutlinedTextField(
                            value = name,
                            onValueChange = { if (it.length <= 80) name = it; localError = null },
                            label = { Text("الاسم") },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Person,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_add_name_input")
                        )

                        OutlinedTextField(
                            value = email,
                            onValueChange = { if (it.length <= 160) email = it; localError = null },
                            label = { Text("حساب جوجل (Email)") },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Email,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_add_email_input")
                        )

                        OutlinedTextField(
                            value = phone,
                            onValueChange = { if (it.length <= 24) phone = it; localError = null },
                            label = { Text("رقم الهاتف") },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Phone,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_add_phone_input")
                        )

                        if (isPrimaryOwner) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = selectedRole == AdminMemberDoc.ROLE_ADMIN,
                                    onClick = { selectedRole = AdminMemberDoc.ROLE_ADMIN },
                                    label = { Text("مشرف (عادي)", maxLines = 1) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("admin_add_role_admin")
                                )
                                FilterChip(
                                    selected = selectedRole == AdminMemberDoc.ROLE_MANAGER,
                                    onClick = { selectedRole = AdminMemberDoc.ROLE_MANAGER },
                                    label = { Text("مدير", maxLines = 1) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("admin_add_role_manager")
                                )
                            }
                        }

                        val displayError = localError ?: feedbackError
                        if (displayError != null) {
                            Text(
                                text = displayError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        Text(
                            text = when {
                                isCloudConnected && isPrimaryOwner ->
                                    "المالك فقط يختار بين (مشرف) و(مدير) أو يحذف أي مشرف أو مدير."
                                isCloudConnected ->
                                    "بصفتك مديراً يمكنك إضافة مشرف عادي فقط."
                                else ->
                                    "سيُحفظ المشرف محلياً الآن، ويُفعّل على السحابة عند تسجيل الدخول."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Button(
                            onClick = {
                                val cleanName = name.trim()
                                val cleanEmail = AdminDirectoryManager.normalizeEmail(email)
                                val cleanPhone = AdminDirectoryManager.normalizePhone(phone)
                                when {
                                    cleanName.isEmpty() -> localError = "أدخل اسم المشرف"
                                    !AdminDirectoryManager.isValidEmail(cleanEmail) -> localError = "أدخل بريد جوجل إلكتروني صحيح"
                                    cleanEmail == AdminPinManager.ADMIN_EMAIL.lowercase() -> localError = "هذا الحساب هو المشرف الرئيسي بالفعل"
                                    !AdminDirectoryManager.isValidPhone(cleanPhone) -> localError = "أدخل رقم هاتف صحيح"
                                    else -> {
                                        localError = null
                                        onAddAdmin(
                                            cleanName,
                                            cleanEmail,
                                            cleanPhone,
                                            if (isPrimaryOwner) selectedRole else AdminMemberDoc.ROLE_ADMIN
                                        )
                                        name = ""
                                        email = ""
                                        phone = ""
                                        selectedRole = AdminMemberDoc.ROLE_ADMIN
                                    }
                                }
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("admin_add_submit_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("إضافة المشرف")
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                    }
                }

                // Footer
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("إغلاق")
                    }
                }
            }
        }
    }
}
