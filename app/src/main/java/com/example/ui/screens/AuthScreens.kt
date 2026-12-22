package com.example.ui.screens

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.credentials.CredentialManager
import com.example.auth.onGoogleSignInClicked
import com.example.auth.reloadCurrentUser
import com.example.auth.resendEmailVerification
import com.example.auth.sendPasswordReset
import com.example.auth.signInWithEmail
import com.example.auth.signUpWithEmail
import com.example.ui.theme.SuccessJade
import com.example.ui.theme.WarmGoldGlow
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

enum class AuthMode {
    SIGN_IN,
    SIGN_UP,
    FORGOT_PASSWORD
}

/**
 * Shared Firebase Authentication UI supporting strictly the two permitted methods:
 * 1) Email & Password (Sign In, Create Account, Forgot Password)
 * 2) Google Sign-In (via Jetpack Credential Manager)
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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mode by rememberSaveable { mutableStateOf(initialMode) }
    var fullName by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var isGoogleLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var infoMsg by remember { mutableStateOf<String?>(null) }

    fun t(ar: String, en: String): String = if (isEnglish) en else ar
    val busy = isLoading || isGoogleLoading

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
                    AuthMode.SIGN_UP -> if (isAdminApp) t("إنشاء حساب للمراجعة", "Create Account")
                    else t("إنشاء حساب جديد", "Create Account")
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
                            "سجّل الدخول بالبريد الإلكتروني وكلمة المرور أو بحساب Google. الصلاحيات تُفحص على الخادم.",
                            "Sign in with Email & Password or Google. Admin permissions are verified server-side."
                        )
                    } else {
                        t(
                            "سجّل الدخول لحفظ إعداداتك والتواصل مع الدعم والمنتدى.",
                            "Sign in to sync your settings, contact support, and view the forum."
                        )
                    }
                    AuthMode.SIGN_UP -> t(
                        "أنشئ حسابك بالبريد الإلكتروني وكلمة المرور، وسيُرسل إليك رابط تأكيد للبريد.",
                        "Create your account with email & password. A verification link will be sent."
                    )
                    AuthMode.FORGOT_PASSWORD -> t(
                        "أدخل بريدك الإلكتروني لإرسال رابط إعادة تعيين كلمة المرور.",
                        "Enter your email to receive a password reset link."
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            if (mode == AuthMode.SIGN_UP) {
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
                        .testTag("auth_name_input")
                )
            }

            OutlinedTextField(
                value = email,
                onValueChange = {
                    if (it.length <= 160) {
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
                    imeAction = if (mode == AuthMode.FORGOT_PASSWORD) ImeAction.Done else ImeAction.Next
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auth_email_input")
            )

            if (mode != AuthMode.FORGOT_PASSWORD) {
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        if (it.length <= 128) {
                            password = it
                            errorMsg = null
                        }
                    },
                    label = { Text(t("كلمة المرور", "Password")) },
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
                        imeAction = if (mode == AuthMode.SIGN_UP) ImeAction.Next else ImeAction.Done
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_password_input")
                )
            }

            if (mode == AuthMode.SIGN_UP) {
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
                                signInWithEmail(email, password, isEnglish)
                                    .onSuccess { onAuthSuccess(AuthMode.SIGN_IN) }
                                    .onFailure { errorMsg = it.localizedMessage }
                            }
                            AuthMode.SIGN_UP -> {
                                signUpWithEmail(context, fullName, email, password, confirmPassword, isEnglish)
                                    .onSuccess {
                                        infoMsg = t(
                                            "تم إنشاء الحساب وإرسال رابط تأكيد إلى بريدك الإلكتروني.",
                                            "Account created. A verification link has been sent to your email."
                                        )
                                        onAuthSuccess(AuthMode.SIGN_UP)
                                    }
                                    .onFailure { errorMsg = it.localizedMessage }
                            }
                            AuthMode.FORGOT_PASSWORD -> {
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
                            AuthMode.SIGN_UP -> t("إنشاء حساب", "Create Account")
                            AuthMode.FORGOT_PASSWORD -> t("إرسال رابط الاستعادة", "Send Reset Link")
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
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
                        Text(
                            text = t("المتابعة بحساب Google", "Continue with Google"),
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
                        errorMsg = null
                        infoMsg = null
                    },
                    enabled = !busy,
                    modifier = Modifier.testTag("auth_switch_to_signup_button")
                ) {
                    Text(t("ليس لديك حساب؟ إنشاء حساب جديد", "Don't have an account? Create one"))
                }
                AuthMode.SIGN_UP, AuthMode.FORGOT_PASSWORD -> TextButton(
                    onClick = {
                        mode = AuthMode.SIGN_IN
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
