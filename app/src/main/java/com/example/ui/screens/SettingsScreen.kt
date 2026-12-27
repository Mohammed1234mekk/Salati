package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Copyright
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.R
import com.example.auth.GitHubLogoVector
import com.example.auth.LinkedSignInMethodsCard
import com.example.auth.onGitHubSignInClicked
import com.example.auth.onGoogleSignInClicked
import com.example.auth.reloadCurrentUser
import com.example.auth.resendEmailVerification
import com.example.auth.signOutGoogle
import com.example.data.SupportChatRepository
import kotlinx.coroutines.launch
import com.example.domain.model.AppLanguage
import com.example.domain.model.AsrMadhab
import com.example.domain.model.AudioCatalog
import com.example.domain.model.CalculationMethod
import com.example.domain.model.CityPreset
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.MyLocation
import com.example.domain.model.PrayerType
import com.example.domain.model.PresetCities
import com.example.domain.model.ThemeMode
import com.example.ui.components.VerifiedAdminRoleTag
import com.example.ui.components.adminRoleDisplayLabel
import com.example.domain.model.UserPreferences
import com.example.service.AlarmScheduler
import com.example.service.AudioDownloadState
import com.example.service.AudioPlaybackState
import com.example.service.DownloadStatus
import com.example.service.OfflineAudioManager
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.displayName
import com.example.ui.i18n.displaySubtitle
import com.example.ui.i18n.tr
import com.example.ui.theme.SuccessJade
import com.example.ui.theme.VerifiedBlue
import com.google.firebase.auth.FirebaseUser

@Composable
fun SettingsScreen(
    prefs: UserPreferences,
    currentUser: FirebaseUser?,
    syncMessage: String?,
    audioState: AudioPlaybackState,
    isVerifiedAdmin: Boolean = false,
    verifiedAdminRole: String? = null,
    displayNameOverride: String? = null,
    onEditName: (() -> Unit)? = null,
    offlineDownloads: Map<String, AudioDownloadState> = emptyMap(),
    offlineBytesUsed: Long = 0L,
    customAdhanTick: Int = 0,
    onDownloadAdhkar: (String, Boolean) -> Unit = { _, _ -> },
    onDownloadAdhan: (String) -> Unit = {},
    onDeleteOfflineAudio: (String) -> Unit = {},
    onImportCustomAdhan: (Uri, PrayerType?) -> Unit = { _, _ -> },
    onDeleteCustomAdhan: (PrayerType?) -> Unit = {},
    onSelectCity: (CityPreset) -> Unit,
    onSelectMethod: (CalculationMethod) -> Unit,
    onSelectMadhab: (AsrMadhab) -> Unit,
    onSelectMuezzin: (String) -> Unit,
    onSelectPrayerMuezzin: (PrayerType, String) -> Unit = { _, _ -> },
    onPreviewMuezzin: (String) -> Unit,
    onStopAudio: () -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    onToggleAutoLocation: (Boolean) -> Unit,
    onTogglePreAdhanReminder: (Boolean) -> Unit,
    onToggleIqamaReminder: (Boolean) -> Unit,
    onToggleCheckIn40Reminder: (Boolean) -> Unit,
    onTestReminders: () -> Unit,
    onUpdatePrayerOffset: (PrayerType, Int) -> Unit,
    onResetOffsets: () -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onTestOverlayAdhan: () -> Unit,
    onTestBackgroundAdhan: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit,
    onSignedOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var hasOverlayPerm by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasExactAlarmPerm by remember { mutableStateOf(AlarmScheduler.canScheduleExactAlarms(context)) }
    var hasNotifPerm by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    var hasFullScreenPerm by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                nm.canUseFullScreenIntent()
            } else {
                true
            }
        )
    }
    var isIgnoringBatteryOpt by remember {
        mutableStateOf(
            runCatching {
                val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
                pm.isIgnoringBatteryOptimizations(context.packageName)
            }.getOrDefault(false)
        )
    }

    var isSigningIn by remember { mutableStateOf(false) }
    var isGitHubSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    var showAuthDialog by remember { mutableStateOf(false) }
    var authDialogMode by remember { mutableStateOf(AuthMode.SIGN_IN) }
    var emailVerifiedOverride by remember(currentUser?.uid, currentUser?.isEmailVerified) {
        mutableStateOf(currentUser?.isEmailVerified == true)
    }
    var verifyMessage by remember(currentUser?.uid) { mutableStateOf<String?>(null) }
    var verifyError by remember(currentUser?.uid) { mutableStateOf<String?>(null) }
    var isVerifyBusy by remember { mutableStateOf(false) }

    var showCityDialog by remember { mutableStateOf(false) }
    var showMethodDialog by remember { mutableStateOf(false) }
    var showMadhabDialog by remember { mutableStateOf(false) }
    var showMuezzinDialog by remember { mutableStateOf(false) }
    var muezzinPickerTarget by remember { mutableStateOf<PrayerType?>(null) }
    var showPerPrayerMuezzinDialog by remember { mutableStateOf(false) }
    var showOffsetsDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showDownloadsDialog by remember { mutableStateOf(false) }
    var showLicenseDialog by remember { mutableStateOf(false) }
    var showCustomAdhanTargetDialog by remember { mutableStateOf(false) }
    var pendingCustomAdhanTarget by remember { mutableStateOf<PrayerType?>(null) }

    val customAdhanPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportCustomAdhan(uri, pendingCustomAdhanTarget)
        }
    }

    val customFajrFileName = remember(context, customAdhanTick) {
        OfflineAudioManager.getCustomAdhanName(context, AudioCatalog.CUSTOM_FAJR_ADHAN_ID)
    }
    val customDefaultFileName = remember(context, customAdhanTick) {
        OfflineAudioManager.getCustomAdhanName(context, AudioCatalog.CUSTOM_ADHAN_ID)
    }
    val formatVoiceLabel: (String) -> String = { id ->
        val isEn = lang == AppLanguage.ENGLISH
        when (id) {
            AudioCatalog.CUSTOM_FAJR_ADHAN_ID -> customFajrFileName?.let {
                if (isEn) "Phone: $it" else "من الهاتف: $it"
            } ?: AudioCatalog.findMuezzin(id).displayName(lang)
            AudioCatalog.CUSTOM_ADHAN_ID -> customDefaultFileName?.let {
                if (isEn) "Phone: $it" else "من الهاتف: $it"
            } ?: AudioCatalog.findMuezzin(id).displayName(lang)
            else -> AudioCatalog.findMuezzin(id).displayName(lang)
        }
    }

    // Refresh permission states whenever returning from Android System Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPerm = Settings.canDrawOverlays(context)
                hasExactAlarmPerm = AlarmScheduler.canScheduleExactAlarms(context)
                hasNotifPerm = NotificationManagerCompat.from(context).areNotificationsEnabled()
                hasFullScreenPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                    nm.canUseFullScreenIntent()
                } else {
                    true
                }
                isIgnoringBatteryOpt = runCatching {
                    val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
                    pm.isIgnoringBatteryOptimizations(context.packageName)
                }.getOrDefault(false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val openOverlaySettings = {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        context.startActivity(intent)
    }

    val openExactAlarmSettings = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:${context.packageName}")
            )
            context.startActivity(intent)
        }
    }

    val openFullScreenIntentSettings = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    Uri.parse("package:${context.packageName}")
                )
                context.startActivity(intent)
            }
        }
    }

    val refreshBatteryOptState: () -> Unit = {
        isIgnoringBatteryOpt = runCatching {
            val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as PowerManager
            pm.isIgnoringBatteryOptimizations(context.packageName)
        }.getOrDefault(false)
    }

    val batteryOptLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        refreshBatteryOptState()
    }

    val openBatteryOptimizationSettings: () -> Unit = {
        val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as PowerManager
        val pkgName = context.packageName
        if (runCatching { pm.isIgnoringBatteryOptimizations(pkgName) }.getOrDefault(false)) {
            isIgnoringBatteryOpt = true
        } else {
            val packageUri = Uri.parse("package:$pkgName")
            val directIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = packageUri
            }
            val listIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            val appDetailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = packageUri
            }

            try {
                batteryOptLauncher.launch(directIntent)
            } catch (_: Exception) {
                try {
                    batteryOptLauncher.launch(listIntent)
                } catch (_: Exception) {
                    runCatching { batteryOptLauncher.launch(appDetailsIntent) }
                }
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = tr("الإعدادات والحساب", "Settings & Account"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // --- Optional Google Account Card ---
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (currentUser == null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.AccountCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tr("الحساب والمزامنة السحابية", "Account & Cloud Sync"),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = tr(
                                            "سجّل الدخول بالبريد الإلكتروني أو حساب Google لحفظ إعداداتك وسجل صلواتك.",
                                            "Sign in with email & password or Google to sync your settings and prayer log."
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (authError != null) {
                                Text(
                                    text = authError!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            Button(
                                onClick = {
                                    authError = null
                                    authDialogMode = AuthMode.SIGN_IN
                                    showAuthDialog = true
                                },
                                enabled = !isSigningIn,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("settings_email_auth_button")
                            ) {
                                Text(
                                    text = tr(
                                        "تسجيل الدخول بالبريد الإلكتروني",
                                        "Sign in with Email & Password"
                                    ),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    authError = null
                                    isSigningIn = true
                                    onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onAuthSuccess = { isSigningIn = false },
                                        onAuthError = { msg ->
                                            isSigningIn = false
                                            authError = msg
                                        },
                                        onAuthCancelled = { isSigningIn = false }
                                    )
                                },
                                enabled = !isSigningIn,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("google_sign_in_button")
                            ) {
                                if (isSigningIn) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Text(
                                        text = tr(
                                            "المتابعة بحساب Google",
                                            "Continue with Google"
                                        ),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    authError = null
                                    isGitHubSigningIn = true
                                    onGitHubSignInClicked(
                                        context = context,
                                        scope = scope,
                                        isEnglish = lang == AppLanguage.ENGLISH,
                                        onAuthSuccess = { isGitHubSigningIn = false },
                                        onAuthError = { msg ->
                                            isGitHubSigningIn = false
                                            authError = msg
                                        },
                                        onAuthCancelled = { isGitHubSigningIn = false }
                                    )
                                },
                                enabled = !isSigningIn && !isGitHubSigningIn,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("github_sign_in_button")
                            ) {
                                if (isGitHubSigningIn) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = GitHubLogoVector,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = tr(
                                            "المتابعة بحساب GitHub",
                                            "Continue with GitHub"
                                        ),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = {
                                        authError = null
                                        authDialogMode = AuthMode.SIGN_UP
                                        showAuthDialog = true
                                    },
                                    enabled = !isSigningIn,
                                    modifier = Modifier.testTag("settings_open_signup_button")
                                ) {
                                    Text(tr("إنشاء حساب جديد", "Create account"))
                                }
                                TextButton(
                                    onClick = {
                                        authError = null
                                        authDialogMode = AuthMode.FORGOT_PASSWORD
                                        showAuthDialog = true
                                    },
                                    enabled = !isSigningIn,
                                    modifier = Modifier.testTag("settings_open_forgot_button")
                                ) {
                                    Text(tr("نسيت كلمة المرور؟", "Forgot password?"))
                                }
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (currentUser.photoUrl != null) {
                                    AsyncImage(
                                        model = currentUser.photoUrl,
                                        contentDescription = "صورة الحساب",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.AccountCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(48.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = displayNameOverride?.takeIf { it.isNotBlank() }
                                                ?: currentUser.displayName?.takeIf { it.isNotBlank() }
                                                ?: tr("مستخدم صلاتي", "Salati user"),
                                            style = MaterialTheme.typography.titleMedium,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (isVerifiedAdmin) {
                                            VerifiedAdminRoleTag(
                                                role = verifiedAdminRole ?: "ADMIN",
                                                size = 18.dp,
                                                testTag = "settings_admin_verified_badge"
                                            )
                                        }
                                        if (onEditName != null) {
                                            IconButton(
                                                onClick = onEditName,
                                                modifier = Modifier.testTag("settings_edit_name_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Edit,
                                                    contentDescription = tr("تعديل الاسم", "Edit name"),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (isVerifiedAdmin) {
                                        val roleTitle = adminRoleDisplayLabel(
                                            verifiedAdminRole ?: "ADMIN",
                                            lang == AppLanguage.ENGLISH
                                        ) ?: tr("مشرف", "Admin")
                                        Surface(
                                            color = VerifiedBlue.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(50.dp),
                                            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                                        ) {
                                            Text(
                                                text = tr("حساب موثّق · $roleTitle", "Verified · $roleTitle"),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = VerifiedBlue,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = currentUser.email ?: "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(top = 2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CloudDone,
                                            contentDescription = null,
                                            tint = SuccessJade,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = syncMessage ?: tr("المزامنة السحابية مفعّلة", "Cloud sync enabled"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SuccessJade
                                        )
                                    }
                                }
                            }

                            if (!emailVerifiedOverride) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_email_verify_banner")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = tr(
                                                "البريد الإلكتروني غير مؤكد بعد. أكّد بريدك لتفعيل المزايا المتقدمة.",
                                                "Email not verified yet. Please confirm your email from your inbox."
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        verifyMessage?.let {
                                            Text(
                                                text = it,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SuccessJade
                                            )
                                        }
                                        verifyError?.let {
                                            Text(
                                                text = it,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                        val isEn = lang == AppLanguage.ENGLISH
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            TextButton(
                                                onClick = {
                                                    isVerifyBusy = true
                                                    verifyMessage = null
                                                    verifyError = null
                                                    scope.launch {
                                                        resendEmailVerification(
                                                            user = currentUser,
                                                            isEnglish = isEn
                                                        ).onSuccess {
                                                            verifyMessage = if (isEn) {
                                                                "Verification link sent."
                                                            } else {
                                                                "تم إرسال رابط التأكيد."
                                                            }
                                                        }.onFailure {
                                                            verifyError = it.localizedMessage
                                                                ?: if (isEn) "Failed to send." else "تعذّر الإرسال."
                                                        }
                                                        isVerifyBusy = false
                                                    }
                                                },
                                                enabled = !isVerifyBusy,
                                                modifier = Modifier.testTag("settings_resend_verify_button")
                                            ) {
                                                Text(tr("إرسال رابط التأكيد", "Send verification link"))
                                            }
                                            TextButton(
                                                onClick = {
                                                    isVerifyBusy = true
                                                    verifyMessage = null
                                                    verifyError = null
                                                    scope.launch {
                                                        reloadCurrentUser()
                                                            .onSuccess { reloaded ->
                                                                if (reloaded?.isEmailVerified == true) {
                                                                    emailVerifiedOverride = true
                                                                    verifyMessage = if (isEn) {
                                                                        "Email verified!"
                                                                    } else {
                                                                        "تم تأكيد البريد بنجاح!"
                                                                    }
                                                                } else {
                                                                    verifyError = if (isEn) {
                                                                        "Email is still unverified."
                                                                    } else {
                                                                        "لم يُؤكَّد البريد بعد."
                                                                    }
                                                                }
                                                            }
                                                            .onFailure {
                                                                verifyError = it.localizedMessage
                                                                    ?: if (isEn) "Failed to refresh." else "تعذّر التحديث."
                                                            }
                                                        isVerifyBusy = false
                                                    }
                                                },
                                                enabled = !isVerifyBusy,
                                                modifier = Modifier.testTag("settings_refresh_verify_button")
                                            ) {
                                                Text(tr("تحديث", "Refresh"))
                                            }
                                        }
                                    }
                                }
                            }

                            LinkedSignInMethodsCard(
                                user = currentUser,
                                isEnglish = lang == AppLanguage.ENGLISH
                            )

                            OutlinedButton(
                                onClick = {
                                    com.example.data.PresenceMonitoringRepository.markOfflineBeforeSignOut(
                                        context = context,
                                        scope = com.example.data.PresenceScope.USER,
                                        coroutineScope = scope,
                                        user = currentUser,
                                        overrideName = displayNameOverride.orEmpty()
                                    ) {
                                        signOutGoogle(credentialManager, scope, onComplete = onSignedOut)
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("google_sign_out_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(text = tr(stringResource(R.string.google_sign_out), "Sign out"))
                            }
                        }
                    }
                }
            }

            // --- Overlay & Exact Alarm Permissions Section ---
            item {
                SectionLabel(tr("الأذان والظهور فوق التطبيقات", "Adhan & Overlay Alerts"))
            }

            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Display over other apps
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Layers,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tr(
                                        stringResource(R.string.overlay_permission_title),
                                        "Display over other apps"
                                    ),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = tr(
                                        stringResource(R.string.overlay_permission_desc),
                                        "Show the Adhan card over other apps when prayer time arrives"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (hasOverlayPerm) {
                                        tr("الإذن: مفعّل", "Permission: Enabled")
                                    } else {
                                        tr("الإذن: غير مفعّل بعد", "Permission: Not enabled")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasOverlayPerm) SuccessJade else MaterialTheme.colorScheme.error
                                )
                            }
                            Switch(
                                checked = prefs.overlayEnabled && hasOverlayPerm,
                                onCheckedChange = { want ->
                                    if (want && !hasOverlayPerm) {
                                        onToggleOverlay(true)
                                        openOverlaySettings()
                                    } else {
                                        onToggleOverlay(want)
                                    }
                                },
                                modifier = Modifier.testTag("overlay_switch")
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!hasOverlayPerm) {
                                FilledTonalButton(
                                    onClick = openOverlaySettings,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("grant_overlay_button")
                                ) {
                                    Text(tr(stringResource(R.string.grant_permission), "Enable now"))
                                }
                            }
                            OutlinedButton(
                                onClick = onTestOverlayAdhan,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("test_overlay_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(tr("تجربة النافذة والأذان", "Test Adhan overlay"))
                            }
                        }

                        FilledTonalButton(
                            onClick = onTestBackgroundAdhan,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("test_background_adhan_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Alarm,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                tr(
                                    "تجربة الأذان والتطبيق مقفول (بعد 10 ثوانٍ)",
                                    "Test Adhan in background (10s)"
                                )
                            )
                        }

                        HorizontalDivider()

                        // Exact Alarms row
                        PermissionStatusRow(
                            icon = Icons.Filled.Alarm,
                            title = tr(stringResource(R.string.exact_alarm_title), "Exact alarms"),
                            desc = tr(
                                stringResource(R.string.exact_alarm_desc),
                                "Ensure Adhan triggers on the exact second even in battery saver"
                            ),
                            granted = hasExactAlarmPerm,
                            onAction = openExactAlarmSettings
                        )

                        HorizontalDivider()

                        // Notifications row
                        PermissionStatusRow(
                            icon = Icons.Filled.Notifications,
                            title = tr(stringResource(R.string.notifications_title), "Prayer notifications"),
                            desc = tr(
                                stringResource(R.string.notifications_desc),
                                "Allow showing prayer time and adhkar notifications"
                            ),
                            granted = hasNotifPerm,
                            onAction = onRequestNotificationPermission
                        )

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            HorizontalDivider()
                            PermissionStatusRow(
                                icon = Icons.Filled.Notifications,
                                title = tr("إظهار الأذان على شاشة القفل", "Full-screen lock alert"),
                                desc = tr(
                                    "السماح بإيقاظ الشاشة وعرض تنبيه الأذان عندما يكون الهاتف مقفولاً",
                                    "Allow waking the screen to show the Adhan alert while locked"
                                ),
                                granted = hasFullScreenPerm,
                                onAction = openFullScreenIntentSettings
                            )
                        }

                        HorizontalDivider()

                        // Battery optimization status row
                        PermissionStatusRow(
                            icon = Icons.Filled.Tune,
                            title = tr("العمل في الخلفية بدون قيود", "Unrestricted background"),
                            desc = if (isIgnoringBatteryOpt) {
                                tr(
                                    "تم استثناء «صلاتي» من تحسين البطارية لضمان عمل الأذان والتطبيق مغلق",
                                    "Salati is excluded from battery optimization for reliable Adhan alarms"
                                )
                            } else {
                                tr(
                                    "غير مفعّل · استثنِ «صلاتي» من تحسين البطارية لضمان انطلاق صوت الأذان والتطبيق مغلق",
                                    "Disabled · Exclude Salati from battery optimization so Adhan rings when closed"
                                )
                            },
                            granted = isIgnoringBatteryOpt,
                            grantedLabel = tr("تم التفعيل", "Enabled"),
                            onAction = openBatteryOptimizationSettings
                        )

                        HorizontalDivider()

                        // Pre-Adhan 15 min reminder toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Notifications,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = tr("تذكير قبل الصلاة بـ 15 دقيقة", "Remind 15 min before prayer"),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = prefs.preAdhanReminderEnabled,
                                onCheckedChange = onTogglePreAdhanReminder,
                                modifier = Modifier.testTag("pre_adhan_reminder_switch")
                            )
                        }

                        HorizontalDivider()

                        // Post-Adhan 10 min Iqama reminder toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Alarm,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = tr("تذكير الإقامة بعد الأذان بـ 10 دقائق", "Iqama reminder 10 min after Adhan"),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = prefs.iqamaReminderEnabled,
                                onCheckedChange = onToggleIqamaReminder,
                                modifier = Modifier.testTag("iqama_reminder_switch")
                            )
                        }

                        HorizontalDivider()

                        // Post-Adhan 40 min "Did you pray?" reminder toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = SuccessJade,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = tr("هل صليت؟ بعد الأذان بـ 40 دقيقة", "Did you pray? 40 min after Adhan"),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = prefs.checkIn40ReminderEnabled,
                                onCheckedChange = onToggleCheckIn40Reminder,
                                modifier = Modifier.testTag("check_in_40_reminder_switch")
                            )
                        }

                        OutlinedButton(
                            onClick = onTestReminders,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("test_reminders_button")
                        ) {
                            Text(tr("تجربة رسائل التذكير الآن", "Test reminders now"))
                        }
                    }
                }
            }

            // --- Prayer Calculation & Voices Section ---
            item { SectionLabel(tr("إعدادات الصلاة والصوت", "Prayer & Audio")) }

            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        SettingsClickableRow(
                            icon = Icons.Filled.RecordVoiceOver,
                            title = tr("صوت أذان الفجر", "Fajr Adhan voice"),
                            subtitle = formatVoiceLabel(prefs.muezzinIdFor(PrayerType.FAJR)),
                            onClick = { muezzinPickerTarget = PrayerType.FAJR },
                            testTag = "settings_fajr_muezzin_row"
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsClickableRow(
                            icon = Icons.Filled.RecordVoiceOver,
                            title = tr("صوت الأذان لباقي الصلوات", "Other prayers Adhan voice"),
                            subtitle = formatVoiceLabel(prefs.muezzinId),
                            onClick = { showMuezzinDialog = true },
                            testTag = "settings_muezzin_row"
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsClickableRow(
                            icon = Icons.Filled.UploadFile,
                            title = tr("رفع صوت أذان من الهاتف", "Import Adhan audio from phone"),
                            subtitle = tr(
                                "محفوظ على هاتفك فقط — لا يُرفع للسحابة",
                                "Saved on this device only — never uploaded to cloud"
                            ),
                            onClick = { showCustomAdhanTargetDialog = true },
                            testTag = "settings_custom_adhan_import_row"
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        val customCount = listOf(
                            prefs.dhuhrMuezzinId,
                            prefs.asrMuezzinId,
                            prefs.maghribMuezzinId,
                            prefs.ishaMuezzinId
                        ).count { it.isNotBlank() }
                        SettingsClickableRow(
                            icon = Icons.Filled.Tune,
                            title = tr("تخصيص صوت كل صلاة", "Customize each prayer voice"),
                            subtitle = if (customCount > 0) {
                                tr(
                                    "تم تخصيص $customCount صلوات إضافية",
                                    "$customCount additional prayers customized"
                                )
                            } else {
                                tr(
                                    "اختر مؤذناً مختلفاً للظهر أو العصر أو المغرب أو العشاء",
                                    "Pick a different muezzin for Dhuhr, Asr, Maghrib, or Isha"
                                )
                            },
                            onClick = { showPerPrayerMuezzinDialog = true },
                            testTag = "settings_per_prayer_muezzin_row"
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        val downloadedCount = offlineDownloads.values.count { it.status == DownloadStatus.DOWNLOADED }
                        val usedMb = offlineBytesUsed / (1024f * 1024f)
                        SettingsClickableRow(
                            icon = Icons.Filled.OfflinePin,
                            title = tr("تنزيل الأذكار والأذان بدون إنترنت", "Download Adhkar & Adhan offline"),
                            subtitle = if (downloadedCount > 0) {
                                tr(
                                    "$downloadedCount ملف محفوظ · ${String.format("%.1f", usedMb)} MB",
                                    "$downloadedCount saved · ${String.format("%.1f", usedMb)} MB"
                                )
                            } else {
                                tr(
                                    "نزّل الأصوات داخل التطبيق لتعمل بدون إنترنت",
                                    "Save audio in-app to play without internet"
                                )
                            },
                            onClick = { showDownloadsDialog = true },
                            testTag = "settings_offline_downloads_row"
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsClickableRow(
                            icon = Icons.Filled.LocationCity,
                            title = tr("المدينة", "City"),
                            subtitle = "${PresetCities.displayCityName(prefs.cityName, lang)} · ${prefs.timeZoneId}",
                            onClick = { showCityDialog = true },
                            testTag = "settings_city_row"
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MyLocation,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    tr("تحديث تلقائي للمواقيت", "Auto-update prayer times"),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    tr(
                                        "يتحدث تلقائياً مع تغيّر الموقع أو اليوم أو المنطقة الزمنية",
                                        "Updates automatically on location, day, or timezone change"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = prefs.autoLocationEnabled,
                                onCheckedChange = onToggleAutoLocation,
                                modifier = Modifier.testTag("auto_location_switch")
                            )
                        }
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsClickableRow(
                            icon = Icons.Filled.Calculate,
                            title = tr("طريقة الحساب", "Calculation method"),
                            subtitle = prefs.calculationMethod.displayName(lang),
                            onClick = { showMethodDialog = true },
                            testTag = "settings_method_row"
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsClickableRow(
                            icon = Icons.Filled.Calculate,
                            title = tr("مذهب صلاة العصر", "Asr madhab"),
                            subtitle = prefs.asrMadhab.displayName(lang),
                            onClick = { showMadhabDialog = true },
                            testTag = "settings_madhab_row"
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsClickableRow(
                            icon = Icons.Filled.Tune,
                            title = tr("معايرة فروق الدقائق", "Manual minute offsets"),
                            subtitle = tr(
                                "تقديم أو تأخير الأذان ليتطابق مع مسجدك",
                                "Shift Adhan earlier or later to match your mosque"
                            ),
                            onClick = { showOffsetsDialog = true },
                            testTag = "settings_offsets_row"
                        )
                    }
                }
            }

            // --- Appearance & Intro Section ---
            item { SectionLabel(tr("المظهر واللغة", "Appearance & Language")) }

            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        SettingsClickableRow(
                            icon = Icons.Filled.Language,
                            title = tr("اللغة", "Language"),
                            subtitle = prefs.appLanguage.nativeName,
                            onClick = { showLanguageDialog = true },
                            testTag = "settings_language_row"
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsClickableRow(
                            icon = Icons.Filled.Palette,
                            title = tr("المظهر", "Theme"),
                            subtitle = prefs.themeMode.displayName(lang),
                            onClick = { showThemeDialog = true },
                            testTag = "settings_theme_row"
                        )
                    }
                }
            }

            // --- About App Section ---
            item { SectionLabel(tr("حول التطبيق", "About App")) }

            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_about_app_card")
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tr("إصدار التطبيق", "App Version"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = tr("صلاتي · الإصدار الرسمي", "Salati · Official Release"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(50.dp),
                                modifier = Modifier.testTag("app_version_footer")
                            ) {
                                Text(
                                    text = BuildConfig.VERSION_NAME,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )

                        val isPrimaryOwner = currentUser != null &&
                            (emailVerifiedOverride || currentUser.isEmailVerified) &&
                            currentUser.email?.trim()?.lowercase() ==
                            SupportChatRepository.PRIMARY_OWNER_EMAIL.lowercase()

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (isPrimaryOwner) {
                                        Modifier.clickable { showLicenseDialog = true }
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("settings_copyright_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Copyright,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tr("حقوق النشر", "Copyright"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Copyright © 2026 Salati",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isPrimaryOwner) {
                                Text(
                                    text = tr("عرض", "View"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    // --- Dialogs ---
    if (showPerPrayerMuezzinDialog) {
        val obligatory = PrayerType.entries.filter { it.isObligatory }
        AlertDialog(
            onDismissRequest = { showPerPrayerMuezzinDialog = false },
            title = { Text(tr("صوت الأذان لكل صلاة", "Adhan voice per prayer")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    obligatory.forEach { type ->
                        val activeId = prefs.muezzinIdFor(type)
                        val activeName = formatVoiceLabel(activeId)
                        val isUsingDefault = when (type) {
                            PrayerType.DHUHR -> prefs.dhuhrMuezzinId.isBlank()
                            PrayerType.ASR -> prefs.asrMuezzinId.isBlank()
                            PrayerType.MAGHRIB -> prefs.maghribMuezzinId.isBlank()
                            PrayerType.ISHA -> prefs.ishaMuezzinId.isBlank()
                            else -> false
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { muezzinPickerTarget = type }
                                .padding(horizontal = 8.dp, vertical = 12.dp)
                                .testTag("prayer_voice_row_${type.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = type.displayName(lang),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (isUsingDefault) {
                                        tr("الافتراضي: $activeName", "Default: $activeName")
                                    } else {
                                        activeName
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isUsingDefault) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.RecordVoiceOver,
                                contentDescription = tr("تغيير الصوت", "Change voice"),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPerPrayerMuezzinDialog = false }) {
                    Text(tr("تم", "Done"))
                }
            }
        )
    }

    val activeTargetPrayer = muezzinPickerTarget
    if (showMuezzinDialog || activeTargetPrayer != null) {
        val isPerPrayer = activeTargetPrayer != null
        val allowUseDefault = activeTargetPrayer != null && activeTargetPrayer != PrayerType.FAJR
        val rawOverride = when (activeTargetPrayer) {
            PrayerType.DHUHR -> prefs.dhuhrMuezzinId
            PrayerType.ASR -> prefs.asrMuezzinId
            PrayerType.MAGHRIB -> prefs.maghribMuezzinId
            PrayerType.ISHA -> prefs.ishaMuezzinId
            PrayerType.FAJR -> prefs.fajrMuezzinId.ifBlank { prefs.muezzinId }
            else -> prefs.muezzinId
        }
        val selectedVoiceId = if (isPerPrayer) rawOverride else prefs.muezzinId
        val dialogTitle = when (activeTargetPrayer) {
            PrayerType.FAJR -> tr("اختر صوت أذان الفجر", "Choose Fajr Adhan voice")
            null -> tr("صوت الأذان لباقي الصلوات", "Default Adhan voice")
            else -> tr(
                "صوت أذان صلاة ${activeTargetPrayer.displayName(lang)}",
                "${activeTargetPrayer.displayName(lang)} Adhan voice"
            )
        }
        val dismissPicker = {
            onStopAudio()
            showMuezzinDialog = false
            muezzinPickerTarget = null
        }
        val pickVoice: (String) -> Unit = { voiceId ->
            if (activeTargetPrayer != null) {
                onSelectPrayerMuezzin(activeTargetPrayer, voiceId)
            } else {
                onSelectMuezzin(voiceId)
            }
        }
        AlertDialog(
            onDismissRequest = dismissPicker,
            title = { Text(dialogTitle) },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (allowUseDefault) {
                        item(key = "use_default_voice") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { pickVoice("") }
                                    .padding(horizontal = 4.dp, vertical = 6.dp)
                                    .testTag("muezzin_use_default_row"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selectedVoiceId.isBlank(),
                                    onClick = { pickVoice("") }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tr("نفس صوت باقي الصلوات", "Same as other prayers"),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = formatVoiceLabel(prefs.muezzinId),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    item(key = "custom_local_voice") {
                        val customId = AudioCatalog.customMuezzinIdFor(activeTargetPrayer)
                        val savedCustomName = if (customId == AudioCatalog.CUSTOM_FAJR_ADHAN_ID) {
                            customFajrFileName
                        } else {
                            customDefaultFileName
                        }
                        val hasCustomFile = !savedCustomName.isNullOrBlank()
                        val isPreviewingCustom = audioState.activeKey == "preview_$customId" &&
                            (audioState.isPlaying || audioState.isBuffering)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .testTag("muezzin_custom_local_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (hasCustomFile) {
                                            pickVoice(customId)
                                        } else {
                                            pendingCustomAdhanTarget = activeTargetPrayer
                                            customAdhanPicker.launch("audio/*")
                                        }
                                    }
                                    .padding(horizontal = 4.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = hasCustomFile && selectedVoiceId == customId,
                                    enabled = hasCustomFile,
                                    onClick = {
                                        if (hasCustomFile) pickVoice(customId)
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tr("صوت من الهاتف (محلي فقط)", "Audio from phone (local only)"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (hasCustomFile) {
                                            "$savedCustomName · ${tr("لا يُرفع للسحابة", "Not uploaded")}"
                                        } else {
                                            tr("اختر MP3 / M4A / WAV من جهازك فقط", "Pick MP3 / M4A / WAV on this device only")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (hasCustomFile) {
                                            SuccessJade
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        pendingCustomAdhanTarget = activeTargetPrayer
                                        customAdhanPicker.launch("audio/*")
                                    },
                                    modifier = Modifier.testTag("muezzin_pick_custom_file")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.UploadFile,
                                        contentDescription = tr("اختيار ملف صوتي من الهاتف", "Pick audio file from phone"),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (hasCustomFile) {
                                    IconButton(
                                        onClick = {
                                            if (isPreviewingCustom) onStopAudio()
                                            else onPreviewMuezzin(customId)
                                        },
                                        modifier = Modifier.testTag("muezzin_preview_custom")
                                    ) {
                                        Icon(
                                            imageVector = if (isPreviewingCustom) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                            contentDescription = tr("معاينة الصوت المحلي", "Preview custom audio"),
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteCustomAdhan(activeTargetPrayer) },
                                        modifier = Modifier.testTag("muezzin_delete_custom")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = tr("حذف الصوت المحلي", "Delete custom audio"),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                    items(AudioCatalog.muezzins, key = { it.id }) { voice ->
                        val isPreviewing = audioState.activeKey == "preview_${voice.id}" &&
                            (audioState.isPlaying || audioState.isBuffering)
                        val dlKey = OfflineAudioManager.adhanKey(voice.id)
                        val dlState = offlineDownloads[dlKey] ?: AudioDownloadState()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { pickVoice(voice.id) }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedVoiceId == voice.id,
                                onClick = { pickVoice(voice.id) }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(voice.displayName(lang), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (dlState.status == DownloadStatus.DOWNLOADED) {
                                        tr("مُنزّل على التطبيق", "Downloaded on app")
                                    } else if (dlState.status == DownloadStatus.DOWNLOADING) {
                                        tr(
                                            "جارٍ التنزيل ${(dlState.progress * 100).toInt()}%",
                                            "Downloading ${(dlState.progress * 100).toInt()}%"
                                        )
                                    } else {
                                        voice.displaySubtitle(lang)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (dlState.status == DownloadStatus.DOWNLOADED) {
                                        SuccessJade
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            when (dlState.status) {
                                DownloadStatus.DOWNLOADING -> {
                                    Box(
                                        modifier = Modifier.size(48.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                    }
                                }
                                DownloadStatus.DOWNLOADED -> {
                                    IconButton(
                                        onClick = { onDeleteOfflineAudio(dlKey) },
                                        modifier = Modifier.testTag("muezzin_delete_${voice.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DownloadDone,
                                            contentDescription = tr("مُنزّل — اضغط للحذف", "Downloaded — tap to remove"),
                                            tint = SuccessJade
                                        )
                                    }
                                }
                                DownloadStatus.NOT_DOWNLOADED, DownloadStatus.ERROR -> {
                                    IconButton(
                                        onClick = { onDownloadAdhan(voice.id) },
                                        modifier = Modifier.testTag("muezzin_download_${voice.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Download,
                                            contentDescription = tr("تنزيل الأذان", "Download Adhan"),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = {
                                    if (isPreviewing) onStopAudio()
                                    else onPreviewMuezzin(voice.id)
                                },
                                modifier = Modifier.testTag("muezzin_preview_${voice.id}")
                            ) {
                                if (isPreviewing && audioState.isBuffering) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (isPreviewing) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                        contentDescription = tr("معاينة الصوت", "Preview voice"),
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = dismissPicker) { Text(tr("تم", "Done")) }
            }
        )
    }

    if (showCustomAdhanTargetDialog) {
        AlertDialog(
            onDismissRequest = { showCustomAdhanTargetDialog = false },
            title = { Text(tr("رفع صوت أذان من الهاتف", "Import Adhan from phone")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = tr(
                            "يُحفظ الملف الصوتي على هاتفك أنت فقط ولا يُرفع إلى السحابة أو يظهر لأي مستخدم آخر.",
                            "The audio file stays strictly on your phone and is never uploaded to the cloud."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = tr("أذان الفجر", "Fajr Adhan"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = customFajrFileName ?: tr("لم يتم اختيار ملف مخصص بعد", "No custom file yet"),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (customFajrFileName != null) SuccessJade else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                FilledTonalButton(
                                    onClick = {
                                        showCustomAdhanTargetDialog = false
                                        pendingCustomAdhanTarget = PrayerType.FAJR
                                        customAdhanPicker.launch("audio/*")
                                    },
                                    modifier = Modifier.testTag("custom_adhan_pick_fajr")
                                ) {
                                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (customFajrFileName != null) tr("تغيير", "Change") else tr("اختيار ملف", "Choose"))
                                }
                                if (customFajrFileName != null) {
                                    val isPlaying = audioState.activeKey == "preview_${AudioCatalog.CUSTOM_FAJR_ADHAN_ID}" && audioState.isPlaying
                                    IconButton(
                                        onClick = {
                                            if (isPlaying) onStopAudio()
                                            else onPreviewMuezzin(AudioCatalog.CUSTOM_FAJR_ADHAN_ID)
                                        }
                                    ) {
                                        Icon(
                                            if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                            contentDescription = tr("تشغيل", "Play"),
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    IconButton(onClick = { onDeleteCustomAdhan(PrayerType.FAJR) }) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = tr("حذف", "Delete"),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = tr("باقي الصلوات (الظهر · العصر · المغرب · العشاء)", "Other prayers (Dhuhr · Asr · Maghrib · Isha)"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = customDefaultFileName ?: tr("لم يتم اختيار ملف مخصص بعد", "No custom file yet"),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (customDefaultFileName != null) SuccessJade else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                FilledTonalButton(
                                    onClick = {
                                        showCustomAdhanTargetDialog = false
                                        pendingCustomAdhanTarget = null
                                        customAdhanPicker.launch("audio/*")
                                    },
                                    modifier = Modifier.testTag("custom_adhan_pick_default")
                                ) {
                                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (customDefaultFileName != null) tr("تغيير", "Change") else tr("اختيار ملف", "Choose"))
                                }
                                if (customDefaultFileName != null) {
                                    val isPlaying = audioState.activeKey == "preview_${AudioCatalog.CUSTOM_ADHAN_ID}" && audioState.isPlaying
                                    IconButton(
                                        onClick = {
                                            if (isPlaying) onStopAudio()
                                            else onPreviewMuezzin(AudioCatalog.CUSTOM_ADHAN_ID)
                                        }
                                    ) {
                                        Icon(
                                            if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                            contentDescription = tr("تشغيل", "Play"),
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    IconButton(onClick = { onDeleteCustomAdhan(null) }) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = tr("حذف", "Delete"),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onStopAudio()
                        showCustomAdhanTargetDialog = false
                    }
                ) {
                    Text(tr("إغلاق", "Close"))
                }
            }
        )
    }

    if (showCityDialog) {
        AlertDialog(
            onDismissRequest = { showCityDialog = false },
            title = { Text(tr("اختر المدينة", "Choose city")) },
            text = {
                LazyColumn(modifier = Modifier.height(340.dp)) {
                    items(PresetCities.all, key = { it.name }) { city ->
                        val cityLabel = if (lang == AppLanguage.ENGLISH) city.englishName else city.name
                        val countryLabel = if (lang == AppLanguage.ENGLISH) city.englishCountry else city.country
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectCity(city)
                                    showCityDialog = false
                                }
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(cityLabel, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    countryLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (prefs.cityName == city.name) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCityDialog = false }) { Text(tr("إغلاق", "Close")) }
            }
        )
    }

    if (showMethodDialog) {
        OptionPickerDialog(
            title = tr("طريقة حساب المواقيت", "Calculation method"),
            options = CalculationMethod.entries.map { it to it.displayName(lang) },
            selected = prefs.calculationMethod,
            onSelect = {
                onSelectMethod(it)
                showMethodDialog = false
            },
            onDismiss = { showMethodDialog = false }
        )
    }

    if (showMadhabDialog) {
        OptionPickerDialog(
            title = tr("مذهب صلاة العصر", "Asr madhab"),
            options = AsrMadhab.entries.map { it to it.displayName(lang) },
            selected = prefs.asrMadhab,
            onSelect = {
                onSelectMadhab(it)
                showMadhabDialog = false
            },
            onDismiss = { showMadhabDialog = false }
        )
    }

    if (showOffsetsDialog) {
        AlertDialog(
            onDismissRequest = { showOffsetsDialog = false },
            title = { Text(tr("معايرة فروق الدقائق", "Manual minute offsets")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PrayerType.entries.forEach { type ->
                        val offset = prefs.offsetMinutes(type)
                        val unit = tr("د", "m")
                        val label = when {
                            offset > 0 -> "+$offset $unit"
                            offset < 0 -> "$offset $unit"
                            else -> "0 $unit"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = type.displayName(lang),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onUpdatePrayerOffset(type, offset - 1) },
                                    modifier = Modifier.testTag("offset_minus_${type.name.lowercase()}")
                                ) {
                                    Icon(Icons.Filled.Remove, contentDescription = tr("إنقاص دقيقة", "Decrease minute"), modifier = Modifier.size(18.dp))
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                IconButton(
                                    onClick = { onUpdatePrayerOffset(type, offset + 1) },
                                    modifier = Modifier.testTag("offset_plus_${type.name.lowercase()}")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = tr("زيادة دقيقة", "Increase minute"), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onResetOffsets) { Text(tr("تصفير الكل", "Reset all")) }
            },
            confirmButton = {
                TextButton(onClick = { showOffsetsDialog = false }) { Text(tr("تم", "Done")) }
            }
        )
    }

    if (showThemeDialog) {
        OptionPickerDialog(
            title = tr("مظهر التطبيق", "App theme"),
            options = ThemeMode.entries.map { it to it.displayName(lang) },
            selected = prefs.themeMode,
            onSelect = {
                onSelectTheme(it)
                showThemeDialog = false
            },
            onDismiss = { showThemeDialog = false }
        )
    }

    if (showLanguageDialog) {
        OptionPickerDialog(
            title = tr("لغة التطبيق", "App language"),
            options = AppLanguage.entries.map { it to it.nativeName },
            selected = prefs.appLanguage,
            onSelect = {
                onSelectLanguage(it)
                showLanguageDialog = false
            },
            onDismiss = { showLanguageDialog = false }
        )
    }

    if (showAuthDialog) {
        SalatiAuthDialog(
            credentialManager = credentialManager,
            isEnglish = lang == AppLanguage.ENGLISH,
            initialMode = authDialogMode,
            onDismiss = { showAuthDialog = false },
            onAuthSuccess = { showAuthDialog = false }
        )
    }

    val canViewLicense = currentUser != null &&
        (emailVerifiedOverride || currentUser.isEmailVerified) &&
        currentUser.email?.trim()?.lowercase() ==
        SupportChatRepository.PRIMARY_OWNER_EMAIL.lowercase()

    if (showLicenseDialog && canViewLicense) {
        AlertDialog(
            onDismissRequest = { showLicenseDialog = false },
            title = { Text("MIT License") },
            text = {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Column(
                        modifier = Modifier
                            .height(340.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = MIT_LICENSE_TEXT,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("MIT License", MIT_LICENSE_TEXT))
                        Toast.makeText(
                            context,
                            if (lang == AppLanguage.ENGLISH) "License copied" else "تم نسخ نص الرخصة",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.testTag("mit_license_copy_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(tr("نسخ", "Copy"))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showLicenseDialog = false },
                    modifier = Modifier.testTag("mit_license_dialog_close")
                ) {
                    Text(tr("إغلاق", "Close"))
                }
            }
        )
    }

    if (showDownloadsDialog) {
        OfflineDownloadsDialog(
            offlineDownloads = offlineDownloads,
            offlineBytesUsed = offlineBytesUsed,
            onDownloadAdhkar = onDownloadAdhkar,
            onDownloadAdhan = onDownloadAdhan,
            onDeleteOfflineAudio = onDeleteOfflineAudio,
            onDismiss = { showDownloadsDialog = false }
        )
    }
}

@Composable
private fun OfflineDownloadsDialog(
    offlineDownloads: Map<String, AudioDownloadState>,
    offlineBytesUsed: Long,
    onDownloadAdhkar: (String, Boolean) -> Unit,
    onDownloadAdhan: (String) -> Unit,
    onDeleteOfflineAudio: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val usedMb = String.format("%.1f MB", offlineBytesUsed / (1024f * 1024f))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(tr("التنزيل بدون إنترنت", "Offline Downloads"))
                Text(
                    text = tr("المساحة المستخدمة: $usedMb", "Storage used: $usedMb"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier.height(420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Text(
                        text = tr("أصوات الأذكار (الصباح والمساء)", "Adhkar Audio (Morning & Evening)"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }

                items(AudioCatalog.adhkarReciters, key = { "dl_rec_${it.id}" }) { reciter ->
                    val morningKey = OfflineAudioManager.adhkarKey(reciter.id, true)
                    val eveningKey = OfflineAudioManager.adhkarKey(reciter.id, false)
                    val morningState = offlineDownloads[morningKey] ?: AudioDownloadState()
                    val eveningState = offlineDownloads[eveningKey] ?: AudioDownloadState()

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = reciter.displayName(lang),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            DownloadActionRow(
                                label = tr("أذكار الصباح", "Morning Adhkar"),
                                state = morningState,
                                onDownload = { onDownloadAdhkar(reciter.id, true) },
                                onDelete = { onDeleteOfflineAudio(morningKey) },
                                testTag = "download_$morningKey"
                            )
                            DownloadActionRow(
                                label = tr("أذكار المساء", "Evening Adhkar"),
                                state = eveningState,
                                onDownload = { onDownloadAdhkar(reciter.id, false) },
                                onDelete = { onDeleteOfflineAudio(eveningKey) },
                                testTag = "download_$eveningKey"
                            )
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = tr("أصوات الأذان", "Adhan Voices"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }

                items(
                    AudioCatalog.muezzins,
                    key = { "dl_adhan_${it.id}" }
                ) { voice ->
                    val key = OfflineAudioManager.adhanKey(voice.id)
                    val state = offlineDownloads[key] ?: AudioDownloadState()
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            DownloadActionRow(
                                label = voice.displayName(lang),
                                state = state,
                                onDownload = { onDownloadAdhan(voice.id) },
                                onDelete = { onDeleteOfflineAudio(key) },
                                testTag = "download_$key"
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("إغلاق", "Close"))
            }
        }
    )
}

@Composable
private fun DownloadActionRow(
    label: String,
    state: AudioDownloadState,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium
                )
                val statusLabel = when (state.status) {
                    DownloadStatus.DOWNLOADED -> {
                        val mb = String.format("%.1f MB", state.bytesOnDisk / (1024f * 1024f))
                        tr("محمّل · $mb", "Saved · $mb")
                    }
                    DownloadStatus.DOWNLOADING -> tr(
                        "جارٍ التنزيل ${(state.progress * 100).toInt()}%",
                        "Downloading ${(state.progress * 100).toInt()}%"
                    )
                    DownloadStatus.ERROR -> tr("فشل التنزيل — أعد المحاولة", "Failed — tap to retry")
                    DownloadStatus.NOT_DOWNLOADED -> tr("غير محمّل", "Not downloaded")
                }
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = when (state.status) {
                        DownloadStatus.DOWNLOADED -> SuccessJade
                        DownloadStatus.ERROR -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            when (state.status) {
                DownloadStatus.DOWNLOADING -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp
                    )
                }
                DownloadStatus.DOWNLOADED -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.DownloadDone,
                            contentDescription = null,
                            tint = SuccessJade,
                            modifier = Modifier.size(18.dp)
                        )
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("${testTag}_delete")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = tr("حذف الملف", "Delete file"),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                DownloadStatus.NOT_DOWNLOADED, DownloadStatus.ERROR -> {
                    IconButton(
                        onClick = onDownload,
                        modifier = Modifier.testTag(testTag)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = tr("تنزيل", "Download"),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
        if (state.status == DownloadStatus.DOWNLOADING) {
            LinearProgressIndicator(
                progress = { state.progress.coerceIn(0.05f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(50.dp))
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
    )
}

@Composable
private fun PermissionStatusRow(
    icon: ImageVector,
    title: String,
    desc: String,
    granted: Boolean,
    grantedLabel: String? = null,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (granted) SuccessJade else MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (granted) {
            Surface(
                color = SuccessJade.copy(alpha = 0.14f),
                shape = RoundedCornerShape(50.dp)
            ) {
                Text(
                    text = grantedLabel ?: tr(stringResource(R.string.status_enabled), "Enabled"),
                    style = MaterialTheme.typography.labelSmall,
                    color = SuccessJade,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        } else {
            TextButton(onClick = onAction) {
                Text(tr(stringResource(R.string.grant_permission), "Enable now"))
            }
        }
    }
}

@Composable
private fun SettingsClickableRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun <T> OptionPickerDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(value) }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = value == selected,
                            onClick = { onSelect(value) }
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("إغلاق", "Close")) }
        }
    )
}

private const val MIT_LICENSE_TEXT = """MIT License

Copyright (c) 2026 Salati (mohammedemad14112012@gmail.com)

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE."""
