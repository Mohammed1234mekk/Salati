package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalAutofillManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.credentials.CreatePasswordRequest
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.CreateCredentialException
import com.example.auth.GitHubLogoVector
import com.example.auth.GoogleLogoVector
import com.example.auth.checkPendingGitHubAuthResult
import com.example.auth.onGitHubSignInClicked
import com.example.auth.onGoogleSignInClicked
import com.example.auth.reloadCurrentUser
import com.example.auth.resendEmailVerification
import com.example.auth.sendPasswordReset
import com.example.auth.signInWithEmail
import com.example.auth.signUpWithEmail
import com.example.data.LocalPasswordResetStore
import com.example.data.PasswordResetApprovalRepository
import com.example.data.PasswordResetRequestDoc
import com.example.data.SupportChatRepository
import com.example.ui.theme.SuccessJade
import com.example.ui.theme.WarmGoldGlow
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

enum class AuthMode {
    SIGN_IN,
    SIGN_UP,
    FORGOT_PASSWORD
}

/**
 * Shared Firebase Authentication UI supporting:
 * 1) Email & Password (Sign In, Create Account, Forgot Password)
 * 2) Google Sign-In (via Jetpack Credential Manager)
 * 3) GitHub Sign-In (via Firebase OAuthProvider)
 *
 * Uses the active MaterialTheme color scheme so it matches both Salati and Salati Admin identically.
 */
@Composable
fun SalatiAuthCard(
    credentialManager: CredentialManager,
    isAdminApp: Boolean = false,
    isEnglish: Boolean = false,
    initialMode: AuthMode = AuthMode.SIGN_IN,
    showCloseButton: Boolean = false,
    onClose: () -> Unit = {},
    onAuthSuccess: (mode: AuthMode) -> Unit,
    onPasswordResetStatusChanged: ((android.content.Context, String) -> Unit)? = null,
    cachedAdminNameProvider: ((android.content.Context) -> String)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val autofillManager = LocalAutofillManager.current
    val scope = rememberCoroutineScope()

    var mode by rememberSaveable { mutableStateOf(initialMode) }
    var fullName by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var isGoogleLoading by remember { mutableStateOf(false) }
    var isGitHubLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var infoMsg by remember { mutableStateOf<String?>(null) }
    // Admin App: tracks email check state (pre-approved for instant password setup vs. waitlist request)
    var isApprovedEmailVerified by rememberSaveable { mutableStateOf(false) }
    var isRequestAccessMode by rememberSaveable { mutableStateOf(false) }
    val supportRepo = remember(context, isAdminApp) {
        if (isAdminApp) runCatching { SupportChatRepository(context) }.getOrNull() else null
    }

    // Admin App only: live owner-approval tracking for forgot-password requests
    val resetRepo = remember(context, isAdminApp) {
        if (isAdminApp) runCatching { PasswordResetApprovalRepository(context) }.getOrNull() else null
    }
    val resetStore = remember(context, isAdminApp) {
        if (isAdminApp) LocalPasswordResetStore(context) else null
    }
    var activeResetRequestId by remember(isAdminApp) {
        mutableStateOf(resetStore?.getActiveRequestId())
    }
    var activeResetDoc by remember(isAdminApp) { mutableStateOf<PasswordResetRequestDoc?>(null) }
    var isSendingApprovedLink by remember { mutableStateOf(false) }

    LaunchedEffect(isAdminApp, activeResetRequestId, resetRepo) {
        val reqId = activeResetRequestId
        if (!isAdminApp || reqId.isNullOrBlank() || resetRepo == null) {
            activeResetDoc = null
            return@LaunchedEffect
        }
        resetRepo.observeOwnResetRequest(reqId)
            .catch { }
            .collect { doc ->
                if (doc != null) {
                    val effective = doc.effectiveStatus()
                    if (effective == PasswordResetRequestDoc.STATUS_EXPIRED &&
                        doc.status.uppercase() != PasswordResetRequestDoc.STATUS_EXPIRED
                    ) {
                        scope.launch { resetRepo.markExpiredIfNeeded(doc) }
                    }
                    val prevNotified = resetStore?.getLastNotifiedStatus(reqId)
                    if (prevNotified != null && prevNotified != effective &&
                        effective in listOf(
                            PasswordResetRequestDoc.STATUS_APPROVED,
                            PasswordResetRequestDoc.STATUS_REJECTED,
                            PasswordResetRequestDoc.STATUS_EXPIRED
                        )
                    ) {
                        onPasswordResetStatusChanged?.invoke(context, effective)
                    }
                    resetStore?.setLastNotifiedStatus(reqId, effective)
                }
                activeResetDoc = doc
            }
    }

    LaunchedEffect(Unit) {
        checkPendingGitHubAuthResult(
            scope = scope,
            isEnglish = isEnglish,
            onAuthSuccess = { onAuthSuccess(AuthMode.SIGN_IN) },
            onAuthError = { msg -> errorMsg = msg }
        )
    }

    fun t(ar: String, en: String): String = if (isEnglish) en else ar
    val busy = isLoading || isGoogleLoading || isGitHubLoading || isSendingApprovedLink

    Card(
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 440.dp)
            .border(
                width = 1.dp,
                color = if (isAdminApp) WarmGoldGlow.copy(alpha = 0.4f)
                else MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                shape = RoundedCornerShape(26.dp)
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (showCloseButton) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    IconButton(
                        onClick = onClose,
                        enabled = !busy,
                        modifier = Modifier.testTag("auth_dialog_close_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = t("إغلاق", "Close"))
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isAdminApp) Icons.Filled.AdminPanelSettings else Icons.Filled.AccountCircle,
                        contentDescription = null,
                        tint = if (isAdminApp) WarmGoldGlow else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Text(
                text = when (mode) {
                    AuthMode.SIGN_IN -> if (isAdminApp) t("دخول إدارة صلاتي", "Salati Admin Sign In")
                    else t("تسجيل الدخول", "Sign In")
                    AuthMode.SIGN_UP -> when {
                        isAdminApp && isApprovedEmailVerified -> t("إنشاء كلمة مرور خاصة بك", "Create Your Password")
                        isAdminApp && isRequestAccessMode -> t("طلب صلاحية أدمن من المالك", "Request Admin Access")
                        isAdminApp -> t("تفعيل أو طلب حساب أدمن", "Admin Account Setup")
                        else -> t("إنشاء حساب جديد", "Create Account")
                    }
                    AuthMode.FORGOT_PASSWORD -> t("استعادة كلمة المرور", "Reset Password")
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Text(
                text = when (mode) {
                    AuthMode.SIGN_IN -> if (isAdminApp) {
                        t(
                            "سجّل الدخول بالبريد وكلمة المرور أو Google أو GitHub. الصلاحيات تُفحص على الخادم.",
                            "Sign in with Email, Google, or GitHub. Admin permissions are verified server-side."
                        )
                    } else {
                        t(
                            "سجّل الدخول لحفظ إعداداتك والتواصل مع الدعم والمنتدى.",
                            "Sign in to sync your settings, contact support, and view the forum."
                        )
                    }
                    AuthMode.SIGN_UP -> when {
                        isAdminApp && isApprovedEmailVerified -> t(
                            "بريدك الإلكتروني معتمد من المالك الأساسي! اختر كلمة مرور خاصة بك وأكدها لتفعيل صلاحية Admin تلقائياً بعد تأكيد البريد.",
                            "Your email is pre-approved! Set and confirm your password to activate Admin access."
                        )
                        isAdminApp && isRequestAccessMode -> t(
                            "أنشئ حسابك أولاً وأكّد بريدك الإلكتروني، ثم ستنتقل مباشرة لإرسال طلب صلاحية الأدمن للمالك للموافقة عليه.",
                            "Create your account and verify your email, then submit an admin access request to the owner."
                        )
                        isAdminApp -> t(
                            "أدخل بريدك الإلكتروني: إذا كان معتمداً من المالك ستدخل مباشرة لإنشاء كلمة المرور، وإذا لم يكن معتمداً يمكنك إرسال طلب صلاحية للمالك.",
                            "Enter your email to activate a pre-approved account or request admin access from the owner."
                        )
                        else -> t(
                            "أنشئ حسابك بالبريد الإلكتروني وكلمة المرور، وسيُرسل إليك رابط تأكيد للبريد.",
                            "Create your account with email & password. A verification link will be sent."
                        )
                    }
                    AuthMode.FORGOT_PASSWORD -> if (isAdminApp) {
                        t(
                            "أدخل بريدك الإلكتروني لإرسال طلب تغيير كلمة المرور إلى المالك الأساسي. لا يتم إرسال رابط التغيير إلا بعد الموافقة.",
                            "Enter your email to request password reset approval from the primary owner."
                        )
                    } else {
                        t(
                            "أدخل بريدك الإلكتروني لإرسال رابط إعادة تعيين كلمة المرور.",
                            "Enter your email to receive a password reset link."
                        )
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            val showSignupDetails = mode == AuthMode.SIGN_UP && (!isAdminApp || isApprovedEmailVerified || isRequestAccessMode)
            if (showSignupDetails) {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = {
                        if (it.length <= 80) {
                            fullName = it
                            errorMsg = null
                        }
                    },
                    label = { Text(t("الاسم الكامل", "Full name")) },
                    leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                    singleLine = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentType = ContentType.PersonFullName }
                        .testTag("auth_name_input")
                )
            }

            OutlinedTextField(
                value = email,
                onValueChange = {
                    if (it.length <= 160) {
                        if (email.trim().lowercase() != it.trim().lowercase()) {
                            isApprovedEmailVerified = false
                            isRequestAccessMode = false
                        }
                        email = it
                        errorMsg = null
                        infoMsg = null
                    }
                },
                label = { Text(t("البريد الإلكتروني", "Email address")) },
                leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
                singleLine = true,
                enabled = !busy,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = if (mode == AuthMode.FORGOT_PASSWORD || (isAdminApp && mode == AuthMode.SIGN_UP && !isApprovedEmailVerified && !isRequestAccessMode)) ImeAction.Done else ImeAction.Next
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentType = ContentType.EmailAddress + ContentType.Username }
                    .testTag("auth_email_input")
            )

            if (mode == AuthMode.SIGN_IN || showSignupDetails) {
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        if (it.length <= 128) {
                            password = it
                            errorMsg = null
                        }
                    },
                    label = { Text(if (showSignupDetails && isAdminApp) t("كلمة المرور الجديدة", "New password") else t("كلمة المرور", "Password")) },
                    leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                    trailingIcon = {
                        IconButton(
                            onClick = { showPassword = !showPassword },
                            modifier = Modifier.testTag("auth_toggle_password_button")
                        ) {
                            Icon(
                                imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showPassword) t("إخفاء كلمة المرور", "Hide password")
                                else t("إظهار كلمة المرور", "Show password")
                            )
                        }
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (showSignupDetails) ImeAction.Next else ImeAction.Done
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentType = if (showSignupDetails) ContentType.NewPassword else ContentType.Password
                        }
                        .testTag("auth_password_input")
                )
            }

            if (showSignupDetails) {
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        if (it.length <= 128) {
                            confirmPassword = it
                            errorMsg = null
                        }
                    },
                    label = { Text(t("تأكيد كلمة المرور", "Confirm password")) },
                    leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentType = ContentType.NewPassword }
                        .testTag("auth_confirm_password_input")
                )
            }

            if (mode == AuthMode.SIGN_IN) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            mode = AuthMode.FORGOT_PASSWORD
                            errorMsg = null
                            infoMsg = null
                        },
                        enabled = !busy,
                        modifier = Modifier.testTag("auth_forgot_password_button")
                    ) {
                        Text(t("نسيت كلمة المرور؟", "Forgot password?"))
                    }
                }
            }

            errorMsg?.let { err ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("auth_error_text")
                    )
                }
            }

            infoMsg?.let { info ->
                Surface(
                    color = SuccessJade.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = SuccessJade,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = info,
                            style = MaterialTheme.typography.bodySmall,
                            color = SuccessJade,
                            modifier = Modifier.testTag("auth_info_text")
                        )
                    }
                }
            }

            Button(
                onClick = {
                    errorMsg = null
                    infoMsg = null
                    isLoading = true
                    scope.launch {
                        when (mode) {
                            AuthMode.SIGN_IN -> {
                                val submittedEmail = email.trim()
                                val submittedPassword = password
                                signInWithEmail(submittedEmail, submittedPassword, isEnglish)
                                    .onSuccess {
                                        autofillManager?.commit()
                                        promptSavePasswordWithGoogle(
                                            context = context,
                                            credentialManager = credentialManager,
                                            email = submittedEmail,
                                            password = submittedPassword
                                        )
                                        onAuthSuccess(AuthMode.SIGN_IN)
                                    }
                                    .onFailure { errorMsg = it.localizedMessage }
                            }
                            AuthMode.SIGN_UP -> {
                                if (isAdminApp && !isApprovedEmailVerified && !isRequestAccessMode) {
                                    val repo = supportRepo
                                    if (repo == null) {
                                        errorMsg = t(
                                            "تعذّر التحقق من البريد الإلكتروني حالياً.",
                                            "Unable to verify email right now."
                                        )
                                    } else {
                                        repo.isEmailPreApproved(email)
                                            .onSuccess { approved ->
                                                if (approved) {
                                                    isApprovedEmailVerified = true
                                                    isRequestAccessMode = false
                                                    infoMsg = t(
                                                        "هذا البريد معتمد من المالك الأساسي! يمكنك الآن إنشاء كلمة مرور خاصة بك.",
                                                        "This email is pre-approved! Create your password now."
                                                    )
                                                } else {
                                                    isApprovedEmailVerified = false
                                                    isRequestAccessMode = true
                                                    infoMsg = t(
                                                        "هذا البريد غير مضاف مسبقاً لدى المالك. يمكنك إنشاء حساب الآن وإرسال طلب صلاحية أدمن للمالك للموافقة عليه.",
                                                        "This email is not pre-approved yet. You can create an account now and request admin access from the owner."
                                                    )
                                                }
                                            }
                                            .onFailure { errorMsg = it.localizedMessage }
                                    }
                                } else {
                                    val submittedEmail = email.trim()
                                    val submittedPassword = password
                                    signUpWithEmail(context, fullName, submittedEmail, submittedPassword, confirmPassword, isEnglish)
                                        .onSuccess {
                                            autofillManager?.commit()
                                            promptSavePasswordWithGoogle(
                                                context = context,
                                                credentialManager = credentialManager,
                                                email = submittedEmail,
                                                password = submittedPassword
                                            )
                                            infoMsg = if (isAdminApp && isRequestAccessMode) {
                                                t(
                                                    "تم إنشاء الحساب وإرسال رابط تأكيد البريد. بعد التأكيد ستتمكن من إرسال طلب الصلاحية للمالك.",
                                                    "Account created. Verify your email, then send your admin request to the owner."
                                                )
                                            } else {
                                                t(
                                                    "تم إنشاء الحساب وإرسال رابط تأكيد إلى بريدك الإلكتروني.",
                                                    "Account created. A verification link has been sent to your email."
                                                )
                                            }
                                            onAuthSuccess(AuthMode.SIGN_UP)
                                        }
                                        .onFailure { errorMsg = it.localizedMessage }
                                }
                            }
                            AuthMode.FORGOT_PASSWORD -> {
                                if (isAdminApp) {
                                    val repo = resetRepo
                                    if (repo == null) {
                                        errorMsg = t(
                                            "تعذّر الاتصال بـ Firebase لإرسال الطلب.",
                                            "Unable to reach Firebase to submit request."
                                        )
                                    } else {
                                        val cachedName = runCatching {
                                            cachedAdminNameProvider?.invoke(context).orEmpty()
                                        }.getOrDefault("")
                                        repo.submitForgotPasswordRequest(
                                            context = context,
                                            rawEmail = email,
                                            cachedAdminName = cachedName
                                        ).onSuccess { created ->
                                            activeResetRequestId = created.requestId
                                            activeResetDoc = created
                                            resetStore?.setLastNotifiedStatus(
                                                created.requestId,
                                                PasswordResetRequestDoc.STATUS_PENDING
                                            )
                                            infoMsg = t(
                                                "تم إرسال طلب تغيير كلمة المرور إلى المالك، يرجى الانتظار حتى الموافقة",
                                                "Password reset request sent to the owner. Please wait for approval."
                                            )
                                        }.onFailure { errorMsg = it.localizedMessage }
                                    }
                                } else {
                                    sendPasswordReset(email, isEnglish)
                                        .onSuccess {
                                            infoMsg = t(
                                                "تم إرسال رابط استعادة كلمة المرور إلى بريدك الإلكتروني.",
                                                "A password reset link has been sent to your email."
                                            )
                                        }
                                        .onFailure { errorMsg = it.localizedMessage }
                                }
                            }
                        }
                        isLoading = false
                    }
                },
                enabled = !busy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("auth_primary_submit_button")
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Text(
                        text = when (mode) {
                            AuthMode.SIGN_IN -> t("تسجيل الدخول", "Sign In")
                            AuthMode.SIGN_UP -> when {
                                isAdminApp && !isApprovedEmailVerified && !isRequestAccessMode ->
                                    t("متابعة بالبريد الإلكتروني", "Continue with Email")
                                isAdminApp && isApprovedEmailVerified ->
                                    t("إنشاء كلمة المرور وتفعيل الحساب", "Create Password & Activate")
                                isAdminApp && isRequestAccessMode ->
                                    t("إنشاء حساب وطلب صلاحية أدمن", "Create Account & Request Access")
                                else -> t("إنشاء حساب", "Create Account")
                            }
                            AuthMode.FORGOT_PASSWORD -> if (isAdminApp) {
                                t("إرسال طلب للمالك", "Send Request to Owner")
                            } else {
                                t("إرسال رابط الاستعادة", "Send Reset Link")
                            }
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (isAdminApp && mode == AuthMode.FORGOT_PASSWORD && activeResetDoc != null) {
                AdminResetRequestStatusCard(
                    request = activeResetDoc!!,
                    isSendingLink = isSendingApprovedLink,
                    onSendApprovedLink = {
                        val reqId = activeResetDoc?.requestId?.ifBlank { activeResetDoc?.id.orEmpty() }
                            ?: return@AdminResetRequestStatusCard
                        val repo = resetRepo ?: return@AdminResetRequestStatusCard
                        errorMsg = null
                        infoMsg = null
                        isSendingApprovedLink = true
                        scope.launch {
                            repo.sendApprovedResetLink(reqId)
                                .onSuccess { targetEmail ->
                                    infoMsg = t(
                                        "تم إرسال رابط إعادة التعيين الآمن إلى $targetEmail. افتح الرابط لإثبات ملكية البريد وتعيين كلمة مرور جديدة.",
                                        "Secure reset link sent to $targetEmail."
                                    )
                                }
                                .onFailure { errorMsg = it.localizedMessage }
                            isSendingApprovedLink = false
                        }
                    },
                    onClearToSubmitNew = {
                        resetStore?.clearActiveRequest()
                        activeResetRequestId = null
                        activeResetDoc = null
                        infoMsg = null
                        errorMsg = null
                    }
                )
            }

            if (mode != AuthMode.FORGOT_PASSWORD) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f))
                    Text(
                        text = t("أو", "OR"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f))
                }

                OutlinedButton(
                    onClick = {
                        errorMsg = null
                        infoMsg = null
                        isGoogleLoading = true
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            scope = scope,
                            onAuthSuccess = {
                                isGoogleLoading = false
                                onAuthSuccess(AuthMode.SIGN_IN)
                            },
                            onAuthError = { msg ->
                                isGoogleLoading = false
                                errorMsg = msg
                            },
                            onAuthCancelled = { isGoogleLoading = false }
                        )
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("auth_google_sign_in_button")
                ) {
                    if (isGoogleLoading) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Image(
                            imageVector = GoogleLogoVector,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Google",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        errorMsg = null
                        infoMsg = null
                        isGitHubLoading = true
                        onGitHubSignInClicked(
                            context = context,
                            scope = scope,
                            isEnglish = isEnglish,
                            onAuthSuccess = {
                                isGitHubLoading = false
                                onAuthSuccess(AuthMode.SIGN_IN)
                            },
                            onAuthError = { msg ->
                                isGitHubLoading = false
                                errorMsg = msg
                            },
                            onAuthCancelled = { isGitHubLoading = false }
                        )
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("auth_github_sign_in_button")
                ) {
                    if (isGitHubLoading) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            imageVector = GitHubLogoVector,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "GitHub",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(Modifier.height(2.dp))

            when (mode) {
                AuthMode.SIGN_IN -> TextButton(
                    onClick = {
                        mode = AuthMode.SIGN_UP
                        isApprovedEmailVerified = false
                        isRequestAccessMode = false
                        errorMsg = null
                        infoMsg = null
                    },
                    enabled = !busy,
                    modifier = Modifier.testTag("auth_switch_to_signup_button")
                ) {
                    Text(
                        if (isAdminApp) t("جديد؟ طلب صلاحية أدمن أو تفعيل بريد معتمد", "New? Request access or activate email")
                        else t("ليس لديك حساب؟ إنشاء حساب جديد", "Don't have an account? Create one")
                    )
                }
                AuthMode.SIGN_UP, AuthMode.FORGOT_PASSWORD -> TextButton(
                    onClick = {
                        mode = AuthMode.SIGN_IN
                        isApprovedEmailVerified = false
                        isRequestAccessMode = false
                        errorMsg = null
                        infoMsg = null
                    },
                    enabled = !busy,
                    modifier = Modifier.testTag("auth_switch_to_signin_button")
                ) {
                    Text(t("العودة إلى تسجيل الدخول", "Back to Sign In"))
                }
            }
        }
    }
}

private tailrec fun Context.findActivityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}

private suspend fun promptSavePasswordWithGoogle(
    context: Context,
    credentialManager: CredentialManager,
    email: String,
    password: String
) {
    val cleanEmail = email.trim()
    if (cleanEmail.isEmpty() || password.isEmpty()) return
    val hostContext = context.findActivityOrNull() ?: context
    try {
        val request = CreatePasswordRequest(id = cleanEmail, password = password)
        credentialManager.createCredential(context = hostContext, request = request)
    } catch (e: CancellationException) {
        throw e
    } catch (_: CreateCredentialException) {
        // User declined or dismissed the Save Password prompt, or no provider is available.
    } catch (_: Exception) {
        // Non-fatal: never block authentication completion.
    }
}

@Composable
fun SalatiAuthDialog(
    credentialManager: CredentialManager,
    isEnglish: Boolean = false,
    initialMode: AuthMode = AuthMode.SIGN_IN,
    onDismiss: () -> Unit,
    onAuthSuccess: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            SalatiAuthCard(
                credentialManager = credentialManager,
                isAdminApp = false,
                isEnglish = isEnglish,
                initialMode = initialMode,
                showCloseButton = true,
                onClose = onDismiss,
                onAuthSuccess = { onAuthSuccess() }
            )
        }
    }
}

/**
 * Shown in the Admin app when a user signed in via Email & Password whose email
 * has not yet been verified on Firebase servers.
 */
@Composable
fun EmailVerificationRequiredCard(
    user: FirebaseUser,
    isEnglish: Boolean = false,
    onVerified: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var isBusy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    fun t(ar: String, en: String): String = if (isEnglish) en else ar

    Card(
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 440.dp)
            .border(1.dp, WarmGoldGlow.copy(alpha = 0.45f), RoundedCornerShape(26.dp))
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = WarmGoldGlow.copy(alpha = 0.16f),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.MarkEmailRead,
                        contentDescription = null,
                        tint = WarmGoldGlow,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            Text(
                text = t("تأكيد البريد الإلكتروني مطلوب", "Email verification required"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = t(
                    "لأسباب أمنية، يجب تأكيد بريدك الإلكتروني (${user.email.orEmpty()}) من الرسالة المرسلة إليك قبل فحص صلاحيات الإدارة.",
                    "For security, please verify your email (${user.email.orEmpty()}) using the link sent to your inbox before checking admin access."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            message?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = SuccessJade,
                    textAlign = TextAlign.Center
                )
            }
            errorMsg?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
            }

            Button(
                onClick = {
                    isBusy = true
                    message = null
                    errorMsg = null
                    scope.launch {
                        reloadCurrentUser()
                            .onSuccess { reloaded ->
                                if (reloaded?.isEmailVerified == true) {
                                    onVerified()
                                } else {
                                    errorMsg = t(
                                        "لم يتم تأكيد البريد الإلكتروني بعد. افتح الرابط في بريدك ثم اضغط مجدداً.",
                                        "Your email is not verified yet. Open the link in your inbox and try again."
                                    )
                                }
                            }
                            .onFailure {
                                errorMsg = it.localizedMessage ?: t("تعذّر تحديث الحالة.", "Failed to refresh status.")
                            }
                        isBusy = false
                    }
                },
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("admin_verify_refresh_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(t("تم التأكيد — تحقق الآن", "I've verified — check now"), fontWeight = FontWeight.Bold)
                }
            }

            OutlinedButton(
                onClick = {
                    isBusy = true
                    message = null
                    errorMsg = null
                    scope.launch {
                        resendEmailVerification(user, isEnglish)
                            .onSuccess {
                                message = t(
                                    "تمت إعادة إرسال رابط التأكيد إلى بريدك الإلكتروني.",
                                    "Verification email sent again."
                                )
                            }
                            .onFailure { errorMsg = it.localizedMessage }
                        isBusy = false
                    }
                },
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("admin_resend_verification_button")
            ) {
                Text(t("إعادة إرسال رابط التأكيد", "Resend verification link"))
            }

            OutlinedButton(
                onClick = onSignOut,
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("admin_verify_signout_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(t("تسجيل الخروج وتبديل الحساب", "Sign out / switch account"))
            }
        }
    }
}

@Composable
private fun AdminResetRequestStatusCard(
    request: PasswordResetRequestDoc,
    isSendingLink: Boolean,
    onSendApprovedLink: () -> Unit,
    onClearToSubmitNew: () -> Unit
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(request.requestId, request.status) {
        while (true) {
            delay(1_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val effective = request.effectiveStatus(nowMillis)
    val (title, subtitle, accent) = when (effective) {
        PasswordResetRequestDoc.STATUS_PENDING -> Triple(
            "Pending · في انتظار موافقة المالك",
            "تم إرسال طلب تغيير كلمة المرور إلى المالك، يرجى الانتظار حتى الموافقة. لا يمكن تغيير كلمة المرور قبل الموافقة.",
            WarmGoldGlow
        )
        PasswordResetRequestDoc.STATUS_APPROVED -> Triple(
            "Approved · تمت موافقة المالك",
            if (request.resetLinkSent) {
                "تم إرسال رابط إعادة التعيين الآمن إلى بريدك الإلكتروني. افتح الرابط لإثبات ملكية البريد وتعيين كلمة مرور جديدة."
            } else {
                "وافق المالك على طلبك. اضغط الزر بالأسفل لإرسال رابط التحقق الآمن عبر Firebase Authentication لإثبات ملكية بريدك."
            },
            SuccessJade
        )
        PasswordResetRequestDoc.STATUS_REJECTED -> Triple(
            "Rejected · تم رفض الطلب",
            if (!request.rejectionNote.isNullOrBlank()) {
                "قام المالك الأساسي برفض طلب تغيير كلمة المرور.\nملاحظة: ${request.rejectionNote}"
            } else {
                "قام المالك الأساسي برفض طلب تغيير كلمة المرور، ولن يتم تنفيذ أي تغيير."
            },
            MaterialTheme.colorScheme.error
        )
        else -> Triple(
            "Expired · انتهت صلاحية الطلب",
            "انتهت مدة صلاحية الطلب أو الموافقة. يمكنك إرسال طلب جديد للمالك.",
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    val remainingSeconds = request.expiresAt?.toDate()?.time
        ?.let { ((it - nowMillis) / 1000L).coerceAtLeast(0L) }
    val countdownLabel = remainingSeconds?.let { sec ->
        val m = sec / 60L
        val s = sec % 60L
        "%02d:%02d".format(m, s)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = accent.copy(alpha = 0.12f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .testTag("admin_reset_status_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = when (effective) {
                        PasswordResetRequestDoc.STATUS_APPROVED -> Icons.Filled.CheckCircle
                        PasswordResetRequestDoc.STATUS_PENDING -> Icons.Filled.Schedule
                        else -> Icons.Filled.Lock
                    },
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
            Text(
                text = "البريد: ${request.email}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (effective == PasswordResetRequestDoc.STATUS_APPROVED && !request.resetLinkSent) {
                if (countdownLabel != null) {
                    Text(
                        text = "الوقت المتبقي لاستخدام الموافقة: $countdownLabel",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
                Button(
                    onClick = onSendApprovedLink,
                    enabled = !isSendingLink && (remainingSeconds == null || remainingSeconds > 0L),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("admin_send_approved_reset_link_button")
                ) {
                    if (isSendingLink) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(Icons.Filled.MarkEmailRead, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("إرسال رابط إعادة التعيين الآمن", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (effective == PasswordResetRequestDoc.STATUS_REJECTED ||
                effective == PasswordResetRequestDoc.STATUS_EXPIRED ||
                (effective == PasswordResetRequestDoc.STATUS_APPROVED && request.resetLinkSent)
            ) {
                OutlinedButton(
                    onClick = onClearToSubmitNew,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("admin_reset_new_request_button")
                ) {
                    Text("إرسال طلب جديد")
                }
            }
        }
    }
}

