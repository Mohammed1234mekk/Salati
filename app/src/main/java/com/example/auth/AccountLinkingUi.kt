package com.example.auth

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.SuccessJade
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

/**
 * Global dialog host that automatically resolves cross-provider collisions
 * (e.g., signing in with GitHub when the same email already exists under Google
 * or Email/Password) by linking both sign-in methods to the original account,
 * preserving its exact UID, display name, photo, settings, and history.
 */
@Composable
fun PendingAccountLinkDialogHost(
    isEnglish: Boolean = false,
    onLinked: () -> Unit = {}
) {
    val pending by AccountLinkCoordinator.pendingLink.collectAsStateWithLifecycle()
    val currentPending = pending ?: return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var showEmailForm by remember(currentPending) { mutableStateOf(false) }
    var password by remember(currentPending) { mutableStateOf("") }
    var showPassword by remember(currentPending) { mutableStateOf(false) }
    var isBusy by remember(currentPending) { mutableStateOf(false) }
    var errorMsg by remember(currentPending) { mutableStateOf<String?>(null) }

    val t: (String, String) -> String = { ar, en -> if (isEnglish) en else ar }
    val incomingLabel = when (currentPending.incomingProviderId) {
        "github.com" -> "GitHub"
        "google.com" -> "Google"
        else -> currentPending.incomingProviderId
    }

    AlertDialog(
        onDismissRequest = {
            if (!isBusy) AccountLinkCoordinator.clear()
        },
        icon = {
            Icon(
                imageVector = Icons.Filled.Link,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = t("ربط الحساب بنفس الاسم والبيانات", "Link Your Existing Account"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = t(
                        "البريد (${currentPending.email}) مسجّل بالفعل بطريقة دخول أخرى. سجّل الدخول بطريقتك الأساسية الآن ليتم ربط $incomingLabel بها وتكمل بنفس الاسم وكل بياناتك.",
                        "The email (${currentPending.email}) is already registered with another sign-in method. Sign in with your existing method once to link $incomingLabel and keep your exact name and data."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                errorMsg?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (currentPending.incomingProviderId != "google.com") {
                    Button(
                        onClick = {
                            errorMsg = null
                            isBusy = true
                            linkPendingWithGoogle(
                                context = context,
                                credentialManager = credentialManager,
                                scope = scope,
                                pending = currentPending,
                                isEnglish = isEnglish,
                                onSuccess = {
                                    isBusy = false
                                    AccountLinkCoordinator.clear()
                                    onLinked()
                                },
                                onError = { msg ->
                                    isBusy = false
                                    errorMsg = msg
                                },
                                onCancelled = { isBusy = false }
                            )
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("link_dialog_google_button")
                    ) {
                        if (isBusy && !showEmailForm) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Text(t("المتابعة بـ Google وربط $incomingLabel", "Sign in with Google & link $incomingLabel"))
                        }
                    }
                }

                if (currentPending.incomingProviderId != "github.com") {
                    OutlinedButton(
                        onClick = {
                            errorMsg = null
                            isBusy = true
                            linkPendingWithGitHub(
                                context = context,
                                scope = scope,
                                pending = currentPending,
                                isEnglish = isEnglish,
                                onSuccess = {
                                    isBusy = false
                                    AccountLinkCoordinator.clear()
                                    onLinked()
                                },
                                onError = { msg ->
                                    isBusy = false
                                    errorMsg = msg
                                },
                                onCancelled = { isBusy = false }
                            )
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("link_dialog_github_button")
                    ) {
                        Icon(
                            imageVector = GitHubLogoVector,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(t("المتابعة بـ GitHub وربط $incomingLabel", "Sign in with GitHub & link $incomingLabel"))
                    }
                }

                if (!showEmailForm) {
                    TextButton(
                        onClick = { showEmailForm = true },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("link_dialog_show_email_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Email,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(t("حسابي مسجّل بالبريد وكلمة المرور", "My existing account uses Email & Password"))
                    }
                } else {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(t("كلمة المرور الحالية", "Existing password")) },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = t("إظهار أو إخفاء كلمة المرور", "Toggle password visibility")
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("link_dialog_password_input")
                    )
                    Button(
                        onClick = {
                            errorMsg = null
                            isBusy = true
                            scope.launch {
                                linkPendingWithEmailPassword(
                                    context = context,
                                    pending = currentPending,
                                    password = password,
                                    isEnglish = isEnglish
                                ).onSuccess {
                                    isBusy = false
                                    AccountLinkCoordinator.clear()
                                    onLinked()
                                }.onFailure { err ->
                                    isBusy = false
                                    errorMsg = err.localizedMessage
                                }
                            }
                        },
                        enabled = !isBusy && password.length >= 6,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("link_dialog_email_submit_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Text(t("ربط الحساب والمتابعة", "Link & Continue"))
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = { AccountLinkCoordinator.clear() },
                enabled = !isBusy
            ) {
                Text(t("إلغاء", "Cancel"))
            }
        },
        confirmButton = {}
    )
}

/**
 * Proactive card letting a signed-in user link Google, GitHub, and Email/Password
 * to their current account so any method always signs back into the same UID, name, and data.
 */
@Composable
fun LinkedSignInMethodsCard(
    user: FirebaseUser,
    isEnglish: Boolean = false,
    onProvidersChanged: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var refreshTick by remember(user.uid) { mutableIntStateOf(0) }
    val providerIds = remember(user.uid, refreshTick, user.providerData.size) {
        user.providerData.map { it.providerId }.toSet()
    }
    val hasGoogle = "google.com" in providerIds
    val hasGitHub = "github.com" in providerIds
    val hasPassword = "password" in providerIds

    var busyProvider by remember { mutableStateOf<String?>(null) }
    var statusError by remember { mutableStateOf<String?>(null) }
    var statusSuccess by remember { mutableStateOf<String?>(null) }
    var showPasswordDialog by remember { mutableStateOf(false) }

    val t: (String, String) -> String = { ar, en -> if (isEnglish) en else ar }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .border(0.7.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .testTag("linked_providers_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Link,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = t("طرق الدخول المرتبطة بحسابك", "Linked Sign-In Methods"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = t(
                            "اربط أكثر من طريقة للدخول بنفس الاسم وكل بياناتك دائماً.",
                            "Link extra methods to always sign in with the same name and data."
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            ProviderLinkRow(
                label = "Google",
                isLinked = hasGoogle,
                isBusy = busyProvider == "google.com",
                enabled = busyProvider == null,
                isEnglish = isEnglish,
                icon = {
                    Icon(
                        imageVector = Icons.Filled.AccountCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                },
                testTag = "link_provider_google_button",
                onLinkClick = {
                    statusError = null
                    statusSuccess = null
                    busyProvider = "google.com"
                    linkGoogleToCurrentUser(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope,
                        isEnglish = isEnglish,
                        onSuccess = {
                            busyProvider = null
                            refreshTick++
                            statusSuccess = t("تم ربط حساب Google بنجاح!", "Google account linked!")
                            onProvidersChanged()
                        },
                        onError = { msg ->
                            busyProvider = null
                            statusError = msg
                        },
                        onCancelled = { busyProvider = null }
                    )
                }
            )

            HorizontalDivider()

            ProviderLinkRow(
                label = "GitHub",
                isLinked = hasGitHub,
                isBusy = busyProvider == "github.com",
                enabled = busyProvider == null,
                isEnglish = isEnglish,
                icon = {
                    Icon(
                        imageVector = GitHubLogoVector,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                },
                testTag = "link_provider_github_button",
                onLinkClick = {
                    statusError = null
                    statusSuccess = null
                    busyProvider = "github.com"
                    linkGitHubToCurrentUser(
                        context = context,
                        scope = scope,
                        isEnglish = isEnglish,
                        onSuccess = {
                            busyProvider = null
                            refreshTick++
                            statusSuccess = t("تم ربط حساب GitHub بنجاح!", "GitHub account linked!")
                            onProvidersChanged()
                        },
                        onError = { msg ->
                            busyProvider = null
                            statusError = msg
                        },
                        onCancelled = { busyProvider = null }
                    )
                }
            )

            HorizontalDivider()

            ProviderLinkRow(
                label = t("البريد وكلمة المرور", "Email & Password"),
                isLinked = hasPassword,
                isBusy = busyProvider == "password",
                enabled = busyProvider == null && !user.email.isNullOrBlank(),
                isEnglish = isEnglish,
                actionLabel = t("إضافة", "Add"),
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Email,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                },
                testTag = "link_provider_email_button",
                onLinkClick = {
                    statusError = null
                    statusSuccess = null
                    showPasswordDialog = true
                }
            )

            statusError?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            statusSuccess?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelSmall,
                    color = SuccessJade,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    if (showPasswordDialog) {
        var newPassword by remember { mutableStateOf("") }
        var confirmPassword by remember { mutableStateOf("") }
        var showPass by remember { mutableStateOf(false) }
        var dialogError by remember { mutableStateOf<String?>(null) }
        var isSaving by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!isSaving) showPasswordDialog = false },
            title = {
                Text(
                    text = t("إضافة كلمة مرور لنفس الحساب", "Add Password to This Account"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = t(
                            "بعد إضافة كلمة المرور، ستتمكن من الدخول بالبريد (${user.email.orEmpty()}) وكلمة المرور بنفس الاسم وكل بياناتك.",
                            "After setting a password, you can sign in using ${user.email.orEmpty()} with your exact same name and data."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = { Text(t("كلمة المرور (6 أحرف+)", "Password (6+ chars)")) },
                        singleLine = true,
                        visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPass = !showPass }) {
                                Icon(
                                    imageVector = if (showPass) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = t("إظهار أو إخفاء كلمة المرور", "Toggle password")
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("link_email_new_password_input")
                    )
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text(t("تأكيد كلمة المرور", "Confirm password")) },
                        singleLine = true,
                        visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("link_email_confirm_password_input")
                    )
                    dialogError?.let {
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
                        if (newPassword.length < 6) {
                            dialogError = t("كلمة المرور يجب أن تكون 6 أحرف على الأقل.", "Password must be at least 6 characters.")
                            return@Button
                        }
                        if (newPassword != confirmPassword) {
                            dialogError = t("كلمتا المرور غير متطابقتين.", "Passwords do not match.")
                            return@Button
                        }
                        dialogError = null
                        isSaving = true
                        scope.launch {
                            linkEmailPasswordToCurrentUser(
                                context = context,
                                password = newPassword,
                                isEnglish = isEnglish
                            ).onSuccess {
                                isSaving = false
                                showPasswordDialog = false
                                refreshTick++
                                statusSuccess = t("تم ربط البريد وكلمة المرور بنفس حسابك!", "Email & Password linked!")
                                onProvidersChanged()
                            }.onFailure { err ->
                                isSaving = false
                                dialogError = err.localizedMessage
                            }
                        }
                    },
                    enabled = !isSaving,
                    modifier = Modifier.testTag("link_email_save_password_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(t("حفظ وربط", "Save & Link"))
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPasswordDialog = false },
                    enabled = !isSaving
                ) {
                    Text(t("إلغاء", "Cancel"))
                }
            }
        )
    }
}

@Composable
private fun ProviderLinkRow(
    label: String,
    isLinked: Boolean,
    isBusy: Boolean,
    enabled: Boolean,
    isEnglish: Boolean,
    actionLabel: String = if (isEnglish) "Link" else "ربط",
    icon: @Composable () -> Unit,
    testTag: String,
    onLinkClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        icon()
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        if (isLinked) {
            Surface(
                color = SuccessJade.copy(alpha = 0.14f),
                shape = RoundedCornerShape(50.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = SuccessJade,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (isEnglish) "Linked" else "مرتبط",
                        style = MaterialTheme.typography.labelSmall,
                        color = SuccessJade,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else {
            OutlinedButton(
                onClick = onLinkClick,
                enabled = enabled && !isBusy,
                shape = RoundedCornerShape(50.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag(testTag)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                } else {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
