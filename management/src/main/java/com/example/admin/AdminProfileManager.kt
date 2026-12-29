package com.example.admin

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.AdminRequestDoc
import com.example.data.SupportChatRepository
import com.example.ui.theme.AdminBronze
import com.example.ui.theme.ManagerSilver
import com.example.ui.theme.OwnerGold
import com.example.ui.theme.SuccessJade
import com.example.ui.theme.VerifiedBlue
import com.example.ui.theme.WarmGoldGlow
import kotlinx.coroutines.launch

data class AdminProfile(
    val fullName: String = "",
    val phoneE164: String = "",
    val updatedAtMillis: Long = 0L
) {
    val isComplete: Boolean
        get() = fullName.trim().length >= 2 && phoneE164.length in 7..24
}

/**
 * Persists the admin's mandatory full name and phone number locally.
 */
class AdminProfileManager(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun key(base: String, uid: String?): String =
        if (!uid.isNullOrBlank()) "${base}_$uid" else base

    fun load(uid: String? = null): AdminProfile {
        val kName = key(KEY_NAME, uid)
        val kPhone = key(KEY_PHONE, uid)
        val kUpdated = key(KEY_UPDATED_AT, uid)
        val name = prefs.getString(kName, "").orEmpty()
        val phone = prefs.getString(kPhone, "").orEmpty()
        val updated = prefs.getLong(kUpdated, 0L)
        return AdminProfile(
            fullName = name,
            phoneE164 = phone,
            updatedAtMillis = updated
        )
    }

    /**
     * Reads legacy un-keyed profile saved before multi-account keying so existing installs
     * can migrate once when no uid-keyed or cloud profile is available yet.
     */
    fun loadLegacyFallback(): AdminProfile = AdminProfile(
        fullName = prefs.getString(KEY_NAME, "").orEmpty(),
        phoneE164 = prefs.getString(KEY_PHONE, "").orEmpty(),
        updatedAtMillis = prefs.getLong(KEY_UPDATED_AT, 0L)
    )

    fun saveProfile(fullName: String, rawPhone: String, uid: String? = null): Result<AdminProfile> {
        val cleanName = fullName.trim().take(80)
        val normalized = normalizePhoneE164(rawPhone)
        when {
            cleanName.length < 2 -> return Result.failure(
                IllegalArgumentException("أدخل الاسم الكامل (حرفين على الأقل)")
            )
            normalized == null -> return Result.failure(
                IllegalArgumentException("أدخل رقم هاتف صحيح (مثال: +201012345678)")
            )
        }
        val profile = AdminProfile(
            fullName = cleanName,
            phoneE164 = normalized,
            updatedAtMillis = System.currentTimeMillis()
        )
        prefs.edit()
            .putString(key(KEY_NAME, uid), profile.fullName)
            .putString(key(KEY_PHONE, uid), profile.phoneE164)
            .putLong(key(KEY_UPDATED_AT, uid), profile.updatedAtMillis)
            .apply()
        return Result.success(profile)
    }

    companion object {
        private const val PREFS_NAME = "salati_admin_profile"
        private const val KEY_NAME = "full_name"
        private const val KEY_PHONE = "phone_e164"
        private const val KEY_UPDATED_AT = "updated_at"

        /**
         * Normalizes user-entered phone numbers to clean E.164 format (+digits).
         * Automatically maps local Egyptian 01xxxxxxxxx numbers to +201xxxxxxxxx.
         */
        fun normalizePhoneE164(rawPhone: String): String? {
            var digits = AdminPinManager.normalizeDigits(rawPhone).replace(Regex("[^0-9+]"), "")
            if (digits.startsWith("+")) digits = digits.drop(1)
            if (digits.startsWith("00")) digits = digits.drop(2)
            if (!digits.all(Char::isDigit)) return null
            if (digits.length == 11 && digits.startsWith("01")) {
                digits = "20" + digits.drop(1)
            }
            return digits.takeIf { it.length in 10..15 }?.let { "+$it" }
        }
    }
}

/**
 * Simple mandatory Full Name + Phone Number onboarding/edit screen for the Admin app.
 */
@Composable
fun AdminMandatoryProfileScreen(
    profileManager: AdminProfileManager,
    uid: String? = null,
    initialProfile: AdminProfile? = null,
    allowCancel: Boolean = false,
    onCancel: () -> Unit = {},
    onSaveToCloud: (suspend (AdminProfile) -> Result<Unit>)? = null,
    onCompleted: (AdminProfile) -> Unit
) {
    val scope = rememberCoroutineScope()
    val initial = remember(uid, initialProfile) {
        initialProfile?.takeIf { it.fullName.isNotBlank() || it.phoneE164.isNotBlank() }
            ?: profileManager.load(uid)
    }
    var fullName by rememberSaveable(uid, initial.fullName) { mutableStateOf(initial.fullName) }
    var phoneInput by rememberSaveable(uid, initial.phoneE164) { mutableStateOf(initial.phoneE164) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    if (allowCancel) {
        BackHandler(onBack = onCancel)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp)
                    .border(1.dp, WarmGoldGlow.copy(alpha = 0.4f), RoundedCornerShape(26.dp))
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Badge,
                                contentDescription = null,
                                tint = WarmGoldGlow,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }

                    Text(
                        text = "إكمال بيانات الإدارة",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "الاسم الكامل ورقم الهاتف إجباريان للتعريف داخل لوحة الإدارة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = {
                            if (it.length <= 80) {
                                fullName = it
                                errorMsg = null
                            }
                        },
                        label = { Text("الاسم الكامل (إجباري)") },
                        leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_profile_name_input")
                    )

                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = {
                            if (it.length <= 20) {
                                phoneInput = it
                                errorMsg = null
                            }
                        },
                        label = { Text("رقم الهاتف (مثال: +201012345678)") },
                        leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_profile_phone_input")
                    )

                    errorMsg?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("admin_profile_error_text")
                        )
                    }

                    Spacer(Modifier.height(4.dp))

                    Button(
                        onClick = {
                            if (isSaving) return@Button
                            profileManager.saveProfile(fullName, phoneInput, uid)
                                .onSuccess { saved ->
                                    isSaving = true
                                    errorMsg = null
                                    scope.launch {
                                        if (onSaveToCloud != null) {
                                            runCatching { onSaveToCloud(saved) }
                                        }
                                        isSaving = false
                                        onCompleted(saved)
                                    }
                                }
                                .onFailure { errorMsg = it.localizedMessage }
                        },
                        enabled = !isSaving,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("admin_profile_save_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text("حفظ والمتابعة", fontWeight = FontWeight.Bold)
                        }
                    }

                    if (allowCancel) {
                        OutlinedButton(
                            onClick = onCancel,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("admin_profile_cancel_button")
                        ) {
                            Text("إلغاء والعودة")
                        }
                    }
                }
            }
        }
    }
}

/**
 * Simple waitlist screen shown to verified Google users who are not yet approved co-admins.
 * The applicant enters their full name and phone number only; the owner reviews and approves
 * the request directly from the Admin Waitlist tab.
 */
@Composable
fun AdminWaitlistRequestScreen(
    repository: SupportChatRepository,
    profileManager: AdminProfileManager,
    signedEmail: String,
    existingRequest: AdminRequestDoc?,
    onSignOut: () -> Unit,
    uid: String? = null
) {
    val scope = rememberCoroutineScope()
    val saved = remember(uid) { profileManager.load(uid) }
    var fullName by rememberSaveable(existingRequest?.displayName) {
        mutableStateOf(existingRequest?.displayName?.ifBlank { saved.fullName } ?: saved.fullName)
    }
    var phoneInput by rememberSaveable(existingRequest?.phone) {
        mutableStateOf(existingRequest?.phone?.ifBlank { saved.phoneE164 } ?: saved.phoneE164)
    }
    var isEditing by rememberSaveable { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val status = existingRequest?.status?.uppercase().orEmpty()
    val isSuspended = status == "SUSPENDED"
    val showPendingView = status == "PENDING" && !isEditing

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp)
                    .border(
                        1.dp,
                        if (status == "REJECTED" || isSuspended) MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                        else WarmGoldGlow.copy(alpha = 0.45f),
                        RoundedCornerShape(26.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (isSuspended) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.size(68.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Block,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                        Text(
                            text = "تم إيقاف حساب الإدارة",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "تم إيقاف صلاحية دخولك مؤقتاً من قِبل المالك الأساسي ($signedEmail). لا يمكنك الوصول إلى بيانات أو لوحة الإدارة أثناء الإيقاف.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    } else if (showPendingView) {
                        val pulseTransition = rememberInfiniteTransition(label = "waitlistPulse")
                        val dotAlpha by pulseTransition.animateFloat(
                            initialValue = 0.35f,
                            targetValue = 1f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(900),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "dotAlpha"
                        )
                        Surface(
                            shape = CircleShape,
                            color = WarmGoldGlow.copy(alpha = 0.16f),
                            modifier = Modifier.size(68.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Schedule,
                                    contentDescription = null,
                                    tint = WarmGoldGlow.copy(alpha = dotAlpha),
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }

                        Text(
                            text = "طلبك قيد المراجعة",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "تم إرسال طلب انضمامك بنجاح إلى المالك الأساسي. سيتم فتح لوحة الإدارة تلقائياً فور الموافقة عليه.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(WarmGoldGlow.copy(alpha = dotAlpha))
                                    )
                                    Text(
                                        text = "بانتظار موافقة المالك (Pending)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = WarmGoldGlow
                                    )
                                }
                                Text(
                                    text = existingRequest?.displayName.orEmpty(),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                if (!existingRequest?.phone.isNullOrBlank()) {
                                    Text(
                                        text = existingRequest?.phone.orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SuccessJade,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    text = signedEmail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { isEditing = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("waitlist_edit_button")
                        ) {
                            Text("تحديث الاسم أو رقم الهاتف")
                        }
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = if (status == "REJECTED") {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (status == "REJECTED") Icons.Filled.Block else Icons.Filled.Badge,
                                    contentDescription = null,
                                    tint = if (status == "REJECTED") MaterialTheme.colorScheme.error else WarmGoldGlow,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }

                        Text(
                            text = if (status == "REJECTED") "تم رفض الطلب السابق" else "طلب الانضمام للإدارة",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (status == "REJECTED") {
                                "قام المالك برفض الطلب السابق. يمكنك تعديل بياناتك وإعادة الإرسال للمراجعة."
                            } else {
                                "أكمل بياناتك ليُراجع المالك الأساسي طلب انضمامك، ولا يمكن الوصول للوحة الإدارة قبل الموافقة."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = signedEmail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )

                        OutlinedTextField(
                            value = fullName,
                            onValueChange = {
                                if (it.length <= 80) {
                                    fullName = it
                                    errorMsg = null
                                }
                            },
                            label = { Text("الاسم الكامل (إجباري)") },
                            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                            singleLine = true,
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("waitlist_name_input")
                        )

                        OutlinedTextField(
                            value = phoneInput,
                            onValueChange = {
                                if (it.length <= 20) {
                                    phoneInput = it
                                    errorMsg = null
                                }
                            },
                            label = { Text("رقم الهاتف (اختياري)") },
                            leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("waitlist_phone_input")
                        )

                        errorMsg?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center
                            )
                        }

                        Button(
                            onClick = {
                                val normalizedPhone = if (phoneInput.isBlank()) "" else AdminProfileManager.normalizePhoneE164(phoneInput)
                                when {
                                    fullName.trim().length < 2 ->
                                        errorMsg = "أدخل الاسم الكامل (حرفين على الأقل)"
                                    phoneInput.isNotBlank() && normalizedPhone == null ->
                                        errorMsg = "أدخل رقم هاتف صحيح (مثال: +201012345678)"
                                    else -> {
                                        val finalPhone = normalizedPhone.orEmpty()
                                        isSubmitting = true
                                        errorMsg = null
                                        scope.launch {
                                            if (finalPhone.isNotBlank()) {
                                                profileManager.saveProfile(fullName, finalPhone, uid)
                                            }
                                            repository.submitAdminRequest(fullName, finalPhone)
                                                .onSuccess { isEditing = false }
                                                .onFailure {
                                                    errorMsg = it.localizedMessage
                                                        ?: "تعذّر إرسال الطلب، حاول مرة أخرى."
                                                }
                                            isSubmitting = false
                                        }
                                    }
                                }
                            },
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("waitlist_submit_button")
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Text("إرسال طلب الانضمام", fontWeight = FontWeight.Bold)
                            }
                        }

                        if (isEditing && status == "PENDING") {
                            OutlinedButton(
                                onClick = { isEditing = false },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text("إلغاء")
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("waitlist_signout_button")
                    ) {
                        Text("تسجيل الخروج / تبديل الحساب")
                    }
                }
            }
        }
    }
}

/**
 * Compact verified admin badge strip displayed inside the Admin dashboard so the
 * admin can always see and update their name & phone number.
 */
@Composable
fun AdminVerifiedProfileBar(
    profile: AdminProfile,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
    roleLabel: String = "إدارة صلاتي"
) {
    Surface(
        color = SuccessJade.copy(alpha = 0.12f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .border(1.dp, SuccessJade.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val roleColor = when {
                roleLabel.contains("مالك") -> OwnerGold
                roleLabel.contains("مدير") -> ManagerSilver
                else -> AdminBronze
            }
            Icon(
                imageVector = Icons.Filled.Verified,
                contentDescription = "حساب إدارة",
                tint = VerifiedBlue,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = profile.fullName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        color = roleColor.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(50.dp),
                        modifier = Modifier.border(
                            width = 0.8.dp,
                            color = roleColor.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(50.dp)
                        )
                    ) {
                        Text(
                            text = when {
                                roleLabel.contains("مالك") -> "مالك"
                                roleLabel.contains("مدير") -> "مدير"
                                else -> "مشرف"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = roleColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(
                    text = "${profile.phoneE164} · $roleLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = SuccessJade
                )
            }
            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag("admin_edit_profile_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "تعديل الاسم أو رقم الهاتف",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
