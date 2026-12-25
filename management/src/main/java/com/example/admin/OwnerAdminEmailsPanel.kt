package com.example.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AdminMemberDoc
import com.example.ui.theme.SuccessJade
import com.example.ui.theme.WarmGoldGlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Owner-only "إدارة إيميلات الأدمن" panel allowing the Primary Owner to pre-approve,
 * edit, suspend, or delete Admin emails and inspect whether each email has activated
 * its account, linked Admin name, added date, and first sign-in timestamp.
 */
@Composable
fun OwnerAdminEmailsPanel(
    cloudAdmins: List<AdminMemberDoc>,
    isActionBusy: Boolean,
    onAddEmail: (displayName: String, email: String, phone: String) -> Unit,
    onEditEmail: (oldEmail: String, newEmail: String, displayName: String, phone: String) -> Unit,
    onDeleteEmail: (email: String) -> Unit,
    onToggleSuspended: (email: String, suspended: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editingDoc by remember { mutableStateOf<AdminMemberDoc?>(null) }
    var deletingDoc by remember { mutableStateOf<AdminMemberDoc?>(null) }

    val dateFormatter = remember {
        SimpleDateFormat("yyyy/MM/dd · h:mm a", Locale("ar"))
    }
    val activatedCount = remember(cloudAdmins) { cloudAdmins.count { it.accountCreated } }
    val unusedCount = remember(cloudAdmins) { cloudAdmins.count { !it.accountCreated } }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MarkEmailRead,
                        contentDescription = null,
                        tint = WarmGoldGlow
                    )
                    Text(
                        text = "إدارة إيميلات الأدمن",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Button(
                    onClick = { showAddDialog = true },
                    enabled = !isActionBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("owner_add_approved_email_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("إضافة بريد", fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EmailSummaryChip("الإجمالي", cloudAdmins.size, WarmGoldGlow, Modifier.weight(1f))
                EmailSummaryChip("مُفعّل", activatedCount, SuccessJade, Modifier.weight(1f))
                EmailSummaryChip("لم يُستخدم", unusedCount, MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
            }
        }

        if (cloudAdmins.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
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
                            imageVector = Icons.Filled.Email,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "لا توجد إيميلات معتمدة مضافة بعد",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "أضف أي بريد إلكتروني ليتمكن صاحبه من إنشاء كلمة مرور والدخول تلقائياً كـ Admin بعد التحقق من بريده.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(cloudAdmins, key = { it.email.ifBlank { it.id } }) { doc ->
                val addedText = doc.createdAt?.toDate()?.let { dateFormatter.format(it) } ?: "—"
                val firstLoginText = doc.firstSignInAt?.toDate()?.let { dateFormatter.format(it) } ?: "لم يسجل بعد"
                val statusColor = when {
                    doc.suspended -> MaterialTheme.colorScheme.error
                    doc.accountCreated -> SuccessJade
                    else -> WarmGoldGlow
                }
                val statusLabel = when {
                    doc.suspended -> "موقوف"
                    doc.accountCreated -> "تم إنشاء الحساب"
                    else -> "لم يُستخدم بعد"
                }

                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.8.dp, statusColor.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                        .testTag("approved_email_card_${doc.email}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(statusColor.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when {
                                        doc.suspended -> Icons.Filled.Block
                                        doc.accountCreated -> Icons.Filled.CheckCircle
                                        else -> Icons.Filled.Schedule
                                    },
                                    contentDescription = null,
                                    tint = statusColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = doc.displayName.ifBlank { doc.email.substringBefore("@") },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = doc.email,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                color = statusColor.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(50.dp)
                            ) {
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "تاريخ الإضافة",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = addedText,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "أول تسجيل دخول",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = firstLoginText,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        if (doc.phone.isNotBlank()) {
                            Text(
                                text = "الهاتف: ${doc.phone}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onToggleSuspended(doc.email, !doc.suspended) },
                                enabled = !isActionBusy,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("approved_email_toggle_${doc.email}")
                            ) {
                                Text(
                                    text = if (doc.suspended) "إعادة التفعيل" else "إيقاف مؤقت",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            IconButton(
                                onClick = { editingDoc = doc },
                                enabled = !isActionBusy,
                                modifier = Modifier.testTag("approved_email_edit_${doc.email}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "تعديل البريد المعتمد",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            OutlinedButton(
                                onClick = { onDeleteEmail(doc.email) },
                                enabled = !isActionBusy,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("approved_email_delete_${doc.email}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "إلغاء الأدمن",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "إلغاء الأدمن",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        ApprovedEmailEditorDialog(
            title = "إضافة بريد أدمن معتمد",
            initialName = "",
            initialEmail = "",
            initialPhone = "",
            confirmLabel = "إضافة واعتماد",
            onDismiss = { showAddDialog = false },
            onConfirm = { name, email, phone ->
                showAddDialog = false
                onAddEmail(name, email, phone)
            }
        )
    }

    editingDoc?.let { target ->
        ApprovedEmailEditorDialog(
            title = "تعديل البريد المعتمد",
            initialName = target.displayName,
            initialEmail = target.email,
            initialPhone = target.phone,
            confirmLabel = "حفظ التعديل",
            onDismiss = { editingDoc = null },
            onConfirm = { name, email, phone ->
                val old = target.email
                editingDoc = null
                onEditEmail(old, email, name, phone)
            }
        )
    }

    deletingDoc?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingDoc = null },
            title = { Text("حذف البريد الإلكتروني المعتمد؟", fontWeight = FontWeight.Bold) },
            text = {
                Text("سيتم حذف (${target.email}) من القائمة المعتمدة وسحب صلاحية الدخول إلى لوحة الإدارة فوراً حتى لو كانت جلسته مفتوحة حالياً.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val email = target.email
                        deletingDoc = null
                        onDeleteEmail(email)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_approved_email_button")
                ) {
                    Text("حذف وسحب الصلاحية")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingDoc = null }) {
                    Text("إلغاء")
                }
            }
        )
    }
}

@Composable
private fun EmailSummaryChip(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accent.copy(alpha = 0.14f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.border(0.7.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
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
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ApprovedEmailEditorDialog(
    title: String,
    initialName: String,
    initialEmail: String,
    initialPhone: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (displayName: String, email: String, phone: String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var email by remember { mutableStateOf(initialEmail) }
    var phone by remember { mutableStateOf(initialPhone) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = email,
                    onValueChange = { if (it.length <= 160) { email = it; error = null } },
                    label = { Text("البريد الإلكتروني المعتمد") },
                    leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("approved_email_input")
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 80) name = it },
                    label = { Text("اسم الأدمن (اختياري)") },
                    leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("approved_email_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { if (it.length <= 24) phone = it },
                    label = { Text("رقم الهاتف (اختياري)") },
                    leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("approved_email_phone_input")
                )
                error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanEmail = email.trim().lowercase()
                    val cleanPhone = phone.trim().replace(Regex("\\s+"), " ")
                    when {
                        !cleanEmail.matches(Regex("^[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}$")) -> {
                            error = "أدخل بريداً إلكترونياً صحيحاً."
                        }
                        cleanPhone.isNotEmpty() && !cleanPhone.matches(Regex("^\\+?[0-9\\s\\-]{7,24}$")) -> {
                            error = "رقم الهاتف غير صحيح."
                        }
                        else -> {
                            onConfirm(name.trim().ifBlank { cleanEmail.substringBefore("@") }, cleanEmail, cleanPhone)
                        }
                    }
                },
                modifier = Modifier.testTag("approved_email_save_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}
