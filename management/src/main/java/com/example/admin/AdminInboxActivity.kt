package com.example.admin

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.auth.GitHubLogoVector
import com.example.auth.onGitHubSignInClicked
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOutGoogle
import com.example.data.AdminAccessCheck
import com.example.data.AdminMemberDoc
import com.example.data.AdminRequestDoc
import com.example.data.ForumRepository
import com.example.data.PasswordResetApprovalRepository
import com.example.data.PasswordResetRequestDoc
import com.example.data.SecurityAuditLogDoc
import com.example.data.ServerConfigRepository
import com.example.data.SupportBlockDoc
import com.example.data.SupportChatRepository
import com.example.data.SupportMessageDoc
import com.example.data.SupportThreadDoc
import com.example.domain.model.AppLanguage
import com.example.ui.screens.EmailVerificationRequiredCard
import com.example.ui.screens.SalatiAuthCard
import com.example.ui.screens.SilentSplashScreen
import com.example.ui.theme.SalatiTheme
import com.example.ui.theme.SuccessJade
import com.example.ui.theme.VerifiedBlue
import com.example.ui.theme.WarmGoldGlow
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Standalone owner-only launcher entry point ("إدارة صلاتي") appearing as a separate
 * app icon on the device home screen. Protected by BOTH:
 * 1) Verified owner Google Sign-In enforced server-side in Firestore security rules.
 * 2) Personal 4-6 digit secret PIN lock stored as a salted SHA-256 digest.
 */
class AdminInboxActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SalatiTheme(darkTheme = true, appLanguage = AppLanguage.ARABIC) {
                var showSplash by rememberSaveable { mutableStateOf(true) }
                Crossfade(
                    targetState = showSplash,
                    label = "adminSplashTransition"
                ) { inSplash ->
                    if (inSplash) {
                        SilentSplashScreen(
                            onFinished = { showSplash = false },
                            subtitleOverride = "تحكم. اداره.",
                            hintOverride = "لوحة إدارة صلاتي · دخول هادئ بدون صوت"
                        )
                    } else {
                        AdminInboxRoot()
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminInboxRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pinManager = remember(context) { AdminPinManager(context) }
    val directoryManager = remember(context) { AdminDirectoryManager(context) }
    val profileManager = remember(context) { AdminProfileManager(context) }
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val repository = remember(context) { runCatching { SupportChatRepository(context) }.getOrNull() }

    var currentUser by remember {
        mutableStateOf<FirebaseUser?>(runCatching { Firebase.auth.currentUser }.getOrNull())
    }
    var hasPinConfigured by remember { mutableStateOf(pinManager.hasPin()) }
    var isPinUnlocked by rememberSaveable { mutableStateOf(false) }
    var adminProfile by remember(currentUser?.uid) {
        mutableStateOf(profileManager.load(currentUser?.uid))
    }
    var isCheckingAdminProfile by remember(currentUser?.uid) {
        mutableStateOf(currentUser != null && !adminProfile.isComplete)
    }
    var showProfileEditor by remember(currentUser?.uid) { mutableStateOf(false) }
    var isCheckingAdmin by remember { mutableStateOf(false) }
    var adminAccessCheck by remember { mutableStateOf<AdminAccessCheck?>(null) }
    var adminCheckNonce by remember { mutableIntStateOf(0) }
    var ownAdminRequest by remember { mutableStateOf<AdminRequestDoc?>(null) }
    var lastNotifiedReqStatus by remember(currentUser?.uid) { mutableStateOf<String?>(null) }

    val safeSignOut: () -> Unit = {
        com.example.data.PresenceMonitoringRepository.markOfflineBeforeSignOut(
            context = context,
            scope = com.example.data.PresenceScope.ADMIN,
            coroutineScope = scope,
            user = currentUser,
            overrideName = adminProfile.fullName,
            phone = adminProfile.phoneE164
        ) {
            signOutGoogle(credentialManager, scope) { }
        }
    }

    // Track Admin App live online/offline presence with server timestamps
    com.example.data.TrackPresenceEffect(
        scope = com.example.data.PresenceScope.ADMIN,
        user = currentUser,
        overrideName = adminProfile.fullName,
        phone = adminProfile.phoneE164
    )

    DisposableEffect(Unit) {
        val auth = runCatching { Firebase.auth }.getOrNull()
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth?.addAuthStateListener(listener)
        onDispose { auth?.removeAuthStateListener(listener) }
    }

    // Authoritative server-side verification: reloads profile, refreshes ID token custom claims,
    // enforces email verification (unless explicit server claim), checks suspension, and probes Firestore with Source.SERVER.
    // Immediately re-verify server-side access whenever the app returns to foreground
    // so deleting or suspending an approved email revokes even an already-open session.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, currentUser?.uid) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME && currentUser != null) {
                adminCheckNonce++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(currentUser?.uid, adminCheckNonce, repository) {
        if (currentUser != null && repository != null) {
            val alreadyVerified = adminAccessCheck is AdminAccessCheck.VerifiedAdmin
            if (!alreadyVerified) {
                isCheckingAdmin = true
            }
            val result = kotlinx.coroutines.withTimeoutOrNull(12_000L) {
                repository.verifyAdminAccessOnServer()
            } ?: AdminAccessCheck.Error("انتهت مهلة التحقق من الخادم. تحقق من اتصال الإنترنت وأعد المحاولة.")

            if (alreadyVerified) {
                // Keep the active screen & upload state intact on transient network errors;
                // revoke immediately ONLY if the server explicitly denies/suspends access.
                if (result !is AdminAccessCheck.Error) {
                    adminAccessCheck = result
                }
            } else {
                adminAccessCheck = result
            }
            isCheckingAdmin = false
            if (result is AdminAccessCheck.VerifiedAdmin) {
                scope.launch {
                    repository.syncVerifiedAdminMetadataInBackground(
                        isPrimaryOwner = result.isPrimaryOwner,
                        isManager = result.isManager
                    )
                }
            }
        } else {
            isCheckingAdmin = false
            adminAccessCheck = null
            ownAdminRequest = null
        }
    }

    val isVerifiedAdmin = adminAccessCheck is AdminAccessCheck.VerifiedAdmin
    val isPrimaryOwner = (adminAccessCheck as? AdminAccessCheck.VerifiedAdmin)?.isPrimaryOwner == true
    val isManager = (adminAccessCheck as? AdminAccessCheck.VerifiedAdmin)?.isManager == true

    // Restore saved admin/owner name & phone from Firestore so it persists across sign-ins and reinstalls
    LaunchedEffect(currentUser?.uid, isVerifiedAdmin, repository) {
        val user = currentUser
        if (user == null || !isVerifiedAdmin || repository == null) {
            isCheckingAdminProfile = false
            return@LaunchedEffect
        }
        val uid = user.uid
        val localUidProfile = profileManager.load(uid)
        if (localUidProfile.isComplete) {
            adminProfile = localUidProfile
            isCheckingAdminProfile = false
            // Keep Firestore copy in sync silently for future logins on new devices
            runCatching {
                val cloud = repository.fetchOwnAdminProfile()
                if (cloud == null || cloud.first.length < 2 || cloud.second.length < 7) {
                    repository.saveOwnAdminProfile(localUidProfile.fullName, localUidProfile.phoneE164)
                }
            }
            return@LaunchedEffect
        }

        isCheckingAdminProfile = true
        val cloudPair = repository.fetchOwnAdminProfile()
        val cloudName = cloudPair?.first.orEmpty()
        val cloudPhone = cloudPair?.second.orEmpty()
        val normalizedCloudPhone = if (cloudPhone.isNotBlank()) {
            AdminProfileManager.normalizePhoneE164(cloudPhone) ?: cloudPhone
        } else ""

        if (cloudName.length >= 2 && normalizedCloudPhone.length >= 7) {
            val restored = profileManager.saveProfile(cloudName, normalizedCloudPhone, uid)
                .getOrNull()
                ?: AdminProfile(cloudName, normalizedCloudPhone, System.currentTimeMillis())
            adminProfile = restored
        } else {
            val legacy = profileManager.loadLegacyFallback()
            if (legacy.isComplete && isPrimaryOwner) {
                val migrated = profileManager.saveProfile(legacy.fullName, legacy.phoneE164, uid)
                    .getOrNull() ?: legacy
                adminProfile = migrated
                runCatching { repository.saveOwnAdminProfile(migrated.fullName, migrated.phoneE164) }
            } else if (cloudName.isNotBlank() || normalizedCloudPhone.isNotBlank()) {
                adminProfile = AdminProfile(cloudName, normalizedCloudPhone, 0L)
            }
        }
        isCheckingAdminProfile = false
    }

    // Auto-submit PENDING admin request for newly signed-in verified accounts, and notify on status transitions
    LaunchedEffect(currentUser?.uid, adminAccessCheck, repository) {
        if (currentUser != null &&
            (adminAccessCheck is AdminAccessCheck.NotAuthorized || adminAccessCheck is AdminAccessCheck.Suspended) &&
            repository != null
        ) {
            if (adminAccessCheck is AdminAccessCheck.NotAuthorized) {
                repository.autoSubmitPendingAdminRequestIfMissing()
            }
            repository.observeOwnAdminRequest()
                .catch { }
                .collect { req ->
                    val newStatus = req?.status?.uppercase()
                    val prevStatus = lastNotifiedReqStatus
                    if (newStatus != null && prevStatus != null && newStatus != prevStatus) {
                        AdminApprovalNotifications.notifyApplicantStatusChanged(context, newStatus)
                    }
                    lastNotifiedReqStatus = newStatus
                    ownAdminRequest = req
                    if (newStatus == "APPROVED" && adminAccessCheck !is AdminAccessCheck.VerifiedAdmin) {
                        adminCheckNonce++
                    }
                }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        com.example.auth.PendingAccountLinkDialogHost(
            isEnglish = false,
            onLinked = { adminCheckNonce++ }
        )

        when {
            !hasPinConfigured -> key("pin_setup") {
                PinLockScreen(
                    isSetupMode = true,
                    pinManager = pinManager,
                    onUnlocked = {
                        hasPinConfigured = true
                        isPinUnlocked = true
                    },
                    onPinReset = {
                        hasPinConfigured = pinManager.hasPin()
                        isPinUnlocked = false
                    }
                )
            }

            !isPinUnlocked -> key("pin_unlock") {
                PinLockScreen(
                    isSetupMode = false,
                    pinManager = pinManager,
                    onUnlocked = { isPinUnlocked = true },
                    onPinReset = {
                        hasPinConfigured = pinManager.hasPin()
                        isPinUnlocked = false
                    }
                )
            }

            // Never allow unauthenticated users into the Admin dashboard
            currentUser == null || repository == null -> Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.systemBars
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .imePadding()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (repository == null) {
                        Text(
                            text = "تعذّر تهيئة الاتصال بـ Firebase. أعد تشغيل التطبيق.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                    } else {
                        var showAdminAuthForm by rememberSaveable { mutableStateOf(false) }
                        if (!showAdminAuthForm) {
                            Card(
                                shape = RoundedCornerShape(26.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 420.dp)
                                    .border(1.dp, WarmGoldGlow.copy(alpha = 0.35f), RoundedCornerShape(26.dp))
                            ) {
                                Column(
                                    modifier = Modifier.padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(72.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Filled.AdminPanelSettings,
                                                contentDescription = null,
                                                tint = WarmGoldGlow,
                                                modifier = Modifier.size(38.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "إدارة صلاتي",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "تطبيق مستقل خاص بإدارة تطبيق صلاتي لاستقبال رسائل تواصل معنا والرد عليها مباشرة.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Button(
                                        onClick = { showAdminAuthForm = true },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("admin_open_sign_in_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Login,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "تسجيل الدخول",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        } else {
                            SalatiAuthCard(
                                credentialManager = credentialManager,
                                isAdminApp = true,
                                isEnglish = false,
                                showCloseButton = true,
                                onClose = { showAdminAuthForm = false },
                                onAuthSuccess = { adminCheckNonce++ },
                                onPasswordResetStatusChanged = { ctx, status ->
                                    AdminApprovalNotifications.notifyAdminPasswordResetStatus(ctx, status)
                                },
                                cachedAdminNameProvider = { ctx ->
                                    AdminProfileManager(ctx).load().fullName
                                }
                            )
                        }
                    }
                }
            }

            adminAccessCheck == null || (isCheckingAdmin && adminAccessCheck !is AdminAccessCheck.VerifiedAdmin) -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = WarmGoldGlow)
                    Text(
                        text = "جارٍ التحقق من صلاحيات الإدارة من الخادم…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            adminAccessCheck is AdminAccessCheck.EmailVerificationRequired -> Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmailVerificationRequiredCard(
                        user = currentUser!!,
                        isEnglish = false,
                        onVerified = { adminCheckNonce++ },
                        onSignOut = safeSignOut
                    )
                }
            }

            adminAccessCheck is AdminAccessCheck.Suspended -> AdminWaitlistRequestScreen(
                repository = repository,
                profileManager = profileManager,
                signedEmail = currentUser?.email.orEmpty(),
                existingRequest = (ownAdminRequest ?: AdminRequestDoc(
                    userId = currentUser?.uid.orEmpty(),
                    email = currentUser?.email.orEmpty(),
                    status = "SUSPENDED"
                )).copy(status = "SUSPENDED"),
                onSignOut = safeSignOut
            )

            adminAccessCheck is AdminAccessCheck.Error -> {
                val errMsg = (adminAccessCheck as AdminAccessCheck.Error).message
                Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { padding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Card(
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 420.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = "تعذّر التحقق من الخادم",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = errMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = { adminCheckNonce++ },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("admin_retry_server_check_button")
                                ) {
                                    Text("إعادة المحاولة")
                                }
                                OutlinedButton(
                                    onClick = safeSignOut,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("admin_error_signout_button")
                                ) {
                                    Text("تسجيل الخروج")
                                }
                            }
                        }
                    }
                }
            }

            !isVerifiedAdmin -> AdminWaitlistRequestScreen(
                repository = repository,
                profileManager = profileManager,
                signedEmail = currentUser?.email.orEmpty(),
                existingRequest = ownAdminRequest,
                onSignOut = safeSignOut,
                uid = currentUser?.uid
            )

            isCheckingAdminProfile -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.testTag("admin_profile_loading_indicator"))
            }

            !adminProfile.isComplete || showProfileEditor -> AdminMandatoryProfileScreen(
                profileManager = profileManager,
                uid = currentUser?.uid,
                initialProfile = adminProfile,
                allowCancel = adminProfile.isComplete,
                onCancel = { showProfileEditor = false },
                onSaveToCloud = { saved ->
                    repository.saveOwnAdminProfile(saved.fullName, saved.phoneE164)
                },
                onCompleted = { updated ->
                    adminProfile = updated
                    showProfileEditor = false
                }
            )

            else -> AdminInboxMainScreen(
                repository = repository,
                pinManager = pinManager,
                directoryManager = directoryManager,
                adminProfile = adminProfile,
                onEditProfile = { showProfileEditor = true },
                isPrimaryOwner = isPrimaryOwner,
                isManager = isManager,
                ownerEmail = currentUser?.email.orEmpty(),
                ownerPhotoUrl = currentUser?.photoUrl?.toString(),
                onLock = { isPinUnlocked = false },
                onSignOut = safeSignOut
            )
        }
    }
}

@Composable
private fun AdminSignInScreen(
    credentialManager: CredentialManager,
    onSignedIn: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(false) }
    var isGitHubLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .border(1.dp, WarmGoldGlow.copy(alpha = 0.35f), RoundedCornerShape(26.dp))
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(68.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.AdminPanelSettings,
                                contentDescription = null,
                                tint = WarmGoldGlow,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }

                    Text(
                        text = "إدارة صلاتي",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "تطبيق مستقل خاص بإدارة تطبيق صلاتي لاستقبال رسائل تواصل معنا والرد عليها مباشرة.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    if (errorMsg != null) {
                        Text(
                            text = errorMsg!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                    }

                    Button(
                        onClick = {
                            errorMsg = null
                            isLoading = true
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                scope = scope,
                                onAuthSuccess = {
                                    isLoading = false
                                    onSignedIn()
                                },
                                onAuthError = { msg ->
                                    isLoading = false
                                    errorMsg = msg
                                },
                                onAuthCancelled = { isLoading = false }
                            )
                        },
                        enabled = !isLoading && !isGitHubLoading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("admin_google_sign_in_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text("تسجيل الدخول (Google)")
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            errorMsg = null
                            isGitHubLoading = true
                            onGitHubSignInClicked(
                                context = context,
                                scope = scope,
                                isEnglish = false,
                                onAuthSuccess = {
                                    isGitHubLoading = false
                                    onSignedIn()
                                },
                                onAuthError = { msg ->
                                    isGitHubLoading = false
                                    errorMsg = msg
                                },
                                onAuthCancelled = { isGitHubLoading = false }
                            )
                        },
                        enabled = !isLoading && !isGitHubLoading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("admin_github_sign_in_button")
                    ) {
                        if (isGitHubLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = GitHubLogoVector,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("تسجيل الدخول (GitHub)")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WrongAccountScreen(
    signedEmail: String,
    onSignOut: () -> Unit
) {
    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "غير مصرح بهذا الحساب",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "تم تسجيل الدخول بحساب ($signedEmail). هذا الصندوق مخصص فقط لحسابات الإدارة المصرح لها.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("تبديل الحساب")
                    }
                }
            }
        }
    }
}

@Composable
private fun PinLockScreen(
    isSetupMode: Boolean,
    pinManager: AdminPinManager,
    onUnlocked: () -> Unit,
    onPinReset: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var digits by remember(isSetupMode) { mutableStateOf("") }
    var firstSetupPin by remember(isSetupMode) { mutableStateOf<String?>(null) }
    var feedback by remember(isSetupMode) { mutableStateOf<String?>(null) }
    var showDigits by remember(isSetupMode) { mutableStateOf(false) }
    var isBusy by remember(isSetupMode) { mutableStateOf(false) }
    var showResetDialog by remember(isSetupMode) { mutableStateOf(false) }
    var lockoutSeconds by remember(isSetupMode) { mutableIntStateOf(pinManager.lockoutRemainingSeconds()) }

    LaunchedEffect(lockoutSeconds) {
        if (lockoutSeconds > 0) {
            delay(1000L)
            lockoutSeconds = pinManager.lockoutRemainingSeconds()
        }
    }

    val titleText = when {
        !isSetupMode -> "أدخل الرقم السري"
        firstSetupPin == null -> "أنشئ الرقم السري الخاص بك"
        else -> "أعد إدخال الرقم السري للتأكيد"
    }

    val subtitleText = when {
        lockoutSeconds > 0 -> "محاولات خاطئة كثيرة — انتظر $lockoutSeconds ثانية"
        feedback != null -> feedback!!
        !isSetupMode -> "حماية إضافية للوصول إلى رسائل المستخدمين"
        firstSetupPin == null -> "الخطوة 1 من 2 · اختر رقماً سرياً من 4 إلى 6 أرقام"
        else -> "الخطوة 2 من 2 · أعد نفس الرقم للتأكيد"
    }

    val handleDigit: (String) -> Unit = { d ->
        if (!isBusy && lockoutSeconds == 0 && digits.length < 6) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            feedback = null
            digits += d
        }
    }

    val handleSubmit: () -> Unit = {
        if (!isBusy && lockoutSeconds == 0) {
            if (digits.length < 4) {
                feedback = "أدخل 4 أرقام على الأقل"
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            } else {
                isBusy = true
                if (isSetupMode) {
                    if (firstSetupPin == null) {
                        firstSetupPin = digits
                        digits = ""
                        feedback = null
                    } else if (digits == firstSetupPin) {
                        if (pinManager.setPin(digits)) {
                            onUnlocked()
                        } else {
                            feedback = "تعذّر حفظ الرقم السري، حاول مرة أخرى"
                            firstSetupPin = null
                            digits = ""
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    } else {
                        feedback = "الرقمان غير متطابقين، أعد المحاولة"
                        firstSetupPin = null
                        digits = ""
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                } else {
                    when (val result = pinManager.verifyPin(digits)) {
                        AdminPinManager.VerifyResult.Success -> onUnlocked()
                        is AdminPinManager.VerifyResult.WrongPin -> {
                            feedback = "الرقم السري غير صحيح (${result.attemptsLeft} محاولات متبقية)"
                            digits = ""
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        is AdminPinManager.VerifyResult.LockedOut -> {
                            lockoutSeconds = result.secondsRemaining
                            feedback = null
                            digits = ""
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        AdminPinManager.VerifyResult.NotConfigured -> {
                            onPinReset()
                        }
                    }
                }
                isBusy = false
            }
        }
    }

    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = WarmGoldGlow,
                modifier = Modifier.size(40.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = titleText,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitleText,
                style = MaterialTheme.typography.bodySmall,
                color = if (feedback != null || lockoutSeconds > 0) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(20.dp))

            // Right-to-left (RTL) 6-box PIN display (responsive width for all phones)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 340.dp)
                        .testTag("pin_boxes_row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(6) { idx ->
                        val filled = idx < digits.length
                        val isActive = idx == digits.length && lockoutSeconds == 0
                        val ch = if (filled && showDigits) digits[idx].toString() else ""
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        filled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    }
                                )
                                .border(
                                    width = if (isActive) 2.dp else 1.dp,
                                    color = when {
                                        isActive -> WarmGoldGlow
                                        filled -> WarmGoldGlow.copy(alpha = 0.75f)
                                        else -> MaterialTheme.colorScheme.outlineVariant
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .testTag("pin_box_$idx"),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                filled && showDigits -> Text(
                                    text = ch,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = WarmGoldGlow
                                )
                                filled -> Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(WarmGoldGlow)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            TextButton(
                onClick = { showDigits = !showDigits },
                modifier = Modifier.testTag("pin_toggle_visibility_button")
            ) {
                Icon(
                    imageVector = if (showDigits) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (showDigits) "إخفاء الأرقام" else "إظهار الأرقام")
            }

            Spacer(Modifier.height(14.dp))

            // Right-to-left (RTL) numeric keypad layout matching Arabic reading direction
            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("BACK", "0", "OK")
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    rows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            row.forEach { key ->
                                Surface(
                                    shape = CircleShape,
                                    color = when (key) {
                                        "OK" -> if (digits.length >= 4 && lockoutSeconds == 0) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                        }
                                        "BACK" -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    modifier = Modifier
                                        .size(70.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = lockoutSeconds == 0 && !isBusy) {
                                            when (key) {
                                                "BACK" -> {
                                                    if (digits.isNotEmpty()) {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        digits = digits.dropLast(1)
                                                        feedback = null
                                                    }
                                                }
                                                "OK" -> handleSubmit()
                                                else -> handleDigit(key)
                                            }
                                        }
                                        .testTag("pin_key_$key")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        when (key) {
                                            "BACK" -> Icon(
                                                imageVector = Icons.Filled.Backspace,
                                                contentDescription = "حذف"
                                            )
                                            "OK" -> Text(
                                                text = when {
                                                    !isSetupMode -> "دخول"
                                                    firstSetupPin == null -> "التالي"
                                                    else -> "حفظ"
                                                },
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                            else -> Text(
                                                text = key,
                                                fontSize = 24.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            if (isSetupMode && firstSetupPin != null) {
                TextButton(
                    onClick = {
                        firstSetupPin = null
                        digits = ""
                        feedback = null
                    },
                    modifier = Modifier.testTag("pin_setup_back_button")
                ) {
                    Text("إعادة إدخال الرقم الأول")
                }
            } else if (!isSetupMode) {
                TextButton(
                    onClick = { showResetDialog = true },
                    modifier = Modifier.testTag("pin_forgot_button")
                ) {
                    Text("نسيت الرقم السري؟")
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("إعادة تعيين الرقم السري", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "سيتم إعادة تعيين الرقم السري المحلي إلى الرقم الافتراضي (0000)، ويمكنك تغييره من داخل التطبيق في أي وقت. صلاحيات السحابة والإدارة تظل محمية بحساب المالك الموثّق.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("إلغاء")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetDialog = false
                        pinManager.resetPin()
                        Toast.makeText(context, "تم إعادة تعيين الرقم السري إلى 0000", Toast.LENGTH_SHORT).show()
                        digits = ""
                        feedback = null
                        lockoutSeconds = 0
                        onPinReset()
                    },
                    modifier = Modifier.testTag("pin_reset_confirm_button")
                ) {
                    Text("إعادة تعيين")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminInboxMainScreen(
    repository: SupportChatRepository,
    pinManager: AdminPinManager,
    directoryManager: AdminDirectoryManager,
    adminProfile: AdminProfile,
    onEditProfile: () -> Unit,
    isPrimaryOwner: Boolean,
    isManager: Boolean = false,
    ownerEmail: String = AdminPinManager.ADMIN_EMAIL,
    ownerPhotoUrl: String? = null,
    onLock: () -> Unit,
    onSignOut: () -> Unit
) {
    val hasManagementPrivileges = isPrimaryOwner || isManager
    val currentRoleLabel = when {
        isPrimaryOwner -> "المالك الأساسي"
        isManager -> "مدير"
        else -> "مشرف"
    }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val forumRepository = remember(context) { runCatching { ForumRepository(context) }.getOrNull() }
    val serverRepository = remember(context) { runCatching { ServerConfigRepository(context) }.getOrNull() }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var monitoringInitialSubTab by rememberSaveable { mutableIntStateOf(0) }
    var threads by remember { mutableStateOf<List<SupportThreadDoc>>(emptyList()) }
    var forumPostsCount by remember { mutableIntStateOf(0) }
    var liveIncomingThread by remember { mutableStateOf<SupportThreadDoc?>(null) }
    var knownUnreadKey by remember { mutableStateOf<Set<String>?>(null) }
    var activeThread by remember { mutableStateOf<SupportThreadDoc?>(null) }
    var messages by remember { mutableStateOf<List<SupportMessageDoc>>(emptyList()) }
    var liveVerifiedRoles by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(repository) {
        repository.observeVerifiedAdminRoles()
            .catch { }
            .collect { liveVerifiedRoles = it }
    }
    var cloudAdmins by remember { mutableStateOf<List<AdminMemberDoc>>(emptyList()) }
    var allRequests by remember { mutableStateOf<List<AdminRequestDoc>>(emptyList()) }
    var pendingRequests by remember { mutableStateOf<List<AdminRequestDoc>>(emptyList()) }
    var knownPendingIds by remember { mutableStateOf<Set<String>?>(null) }
    val passwordResetRepo = remember(context) {
        runCatching { PasswordResetApprovalRepository(context) }.getOrNull()
    }
    var passwordResetRequests by remember { mutableStateOf<List<PasswordResetRequestDoc>>(emptyList()) }
    var securityAuditLogs by remember { mutableStateOf<List<SecurityAuditLogDoc>>(emptyList()) }
    var knownPendingResetIds by remember { mutableStateOf<Set<String>?>(null) }
    var isResetActionBusy by remember { mutableStateOf(false) }
    var resetActionError by remember { mutableStateOf<String?>(null) }
    var adminsDialogInitialTab by remember { mutableIntStateOf(0) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var adminErrorMsg by remember { mutableStateOf<String?>(null) }
    var isAdminBusy by remember { mutableStateOf(false) }
    var replyText by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var showAdminsDialog by remember { mutableStateOf(false) }
    var showEndConversationDialog by remember { mutableStateOf(false) }
    var isEndingConversation by remember { mutableStateOf(false) }
    var threadToDelete by remember { mutableStateOf<SupportThreadDoc?>(null) }
    var bulkDeleteMode by remember { mutableStateOf<String?>(null) }
    var isDeletingConversation by remember { mutableStateOf(false) }
    var blockedSupportUsers by remember { mutableStateOf<Map<String, SupportBlockDoc>>(emptyMap()) }
    var threadToToggleBlock by remember { mutableStateOf<SupportThreadDoc?>(null) }
    var blockReasonInput by remember { mutableStateOf("") }
    var isUpdatingBlock by remember { mutableStateOf(false) }
    var previewBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }

    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        repository.observeAllSupportBlocks()
            .catch { }
            .collect { blockedSupportUsers = it }
    }

    LaunchedEffect(Unit) {
        repository.observeAllThreads()
            .catch { error ->
                errorMsg = error.localizedMessage ?: "تعذر تحميل المحادثات"
            }
            .collect { list ->
                val unreadKeys = list.filter { it.hasUnreadForAdmin }
                    .map { "${it.id}_${it.updatedAt?.toDate()?.time ?: 0L}" }
                    .toSet()
                val prev = knownUnreadKey
                if (prev != null) {
                    val fresh = list.firstOrNull { thread ->
                        thread.hasUnreadForAdmin &&
                            thread.id != activeThread?.id &&
                            "${thread.id}_${thread.updatedAt?.toDate()?.time ?: 0L}" !in prev
                    }
                    if (fresh != null) {
                        liveIncomingThread = fresh
                    }
                }
                knownUnreadKey = unreadKeys
                threads = list
                activeThread?.let { cur ->
                    val updated = list.firstOrNull { it.id == cur.id }
                    if (updated != null) {
                        activeThread = updated
                    } else {
                        activeThread = null
                        messages = emptyList()
                        replyText = ""
                    }
                }
                errorMsg = null
            }
    }

    LaunchedEffect(forumRepository) {
        forumRepository?.observePosts()
            ?.catch { }
            ?.collect { forumPostsCount = it.size }
    }

    LaunchedEffect(hasManagementPrivileges) {
        if (hasManagementPrivileges) {
            repository.observeAdmins()
                .catch { /* handled safely via adminErrorMsg if user opens dialog */ }
                .collect { list ->
                    cloudAdmins = list
                    directoryManager.saveLocalAdmins(
                        list.map {
                            AdminMemberEntry(
                                email = it.email,
                                displayName = it.displayName,
                                phone = it.phone,
                                role = it.effectiveRole(),
                                addedAtMillis = it.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                            )
                        }
                    )
                }
        }
    }

    LaunchedEffect(hasManagementPrivileges, isPrimaryOwner) {
        if (hasManagementPrivileges) {
            if (isPrimaryOwner) {
                repository.syncPrimaryOwnerVerifiedBadge()
            }
            repository.observeAdminRequests()
                .catch { /* handled safely via adminErrorMsg */ }
                .collect { list ->
                    allRequests = list
                    if (isPrimaryOwner) {
                        scope.launch { repository.syncVerifiedBadgesWithRequests(list) }
                    }
                    val pending = list.filter { it.status == "PENDING" }
                    val pendingIds = pending.map { it.userId }.toSet()
                    val prev = knownPendingIds
                    if (prev != null) {
                        val brandNew = pending.firstOrNull { it.userId !in prev }
                        if (brandNew != null) {
                            AdminApprovalNotifications.notifyOwnerNewRequest(
                                context = context,
                                applicantName = brandNew.displayName,
                                applicantEmail = brandNew.email
                            )
                        }
                    }
                    knownPendingIds = pendingIds
                    pendingRequests = pending
                }
        }
    }

    // Live observation of Admin Password Reset Requests + instant notification (Owner & Managers)
    LaunchedEffect(hasManagementPrivileges, passwordResetRepo) {
        if (hasManagementPrivileges && passwordResetRepo != null) {
            passwordResetRepo.observeAllPasswordResetRequests()
                .catch { resetActionError = it.localizedMessage }
                .collect { list ->
                    val pendingResets = list.filter {
                        it.effectiveStatus() == PasswordResetRequestDoc.STATUS_PENDING
                    }
                    val currentIds = pendingResets.map { it.requestId.ifBlank { it.id } }.toSet()
                    val prev = knownPendingResetIds
                    if (prev != null) {
                        val brandNew = pendingResets.firstOrNull {
                            it.requestId.ifBlank { it.id } !in prev
                        }
                        if (brandNew != null) {
                            val emailKey = brandNew.email.trim().lowercase()
                            val resolvedName = cloudAdmins
                                .firstOrNull { it.email.trim().lowercase() == emailKey }
                                ?.displayName?.takeIf { it.isNotBlank() }
                                ?: allRequests.firstOrNull { it.email.trim().lowercase() == emailKey }
                                    ?.displayName?.takeIf { it.isNotBlank() }
                                ?: brandNew.adminName.ifBlank { brandNew.email.substringBefore("@") }
                            AdminApprovalNotifications.notifyOwnerPasswordResetRequest(
                                context = context,
                                adminName = resolvedName,
                                adminEmail = brandNew.email
                            )
                        }
                    }
                    knownPendingResetIds = currentIds
                    passwordResetRequests = list
                }
        } else {
            passwordResetRequests = emptyList()
            knownPendingResetIds = null
        }
    }

    LaunchedEffect(hasManagementPrivileges, passwordResetRepo) {
        if (hasManagementPrivileges && passwordResetRepo != null) {
            passwordResetRepo.observeSecurityAuditLogs()
                .catch { }
                .collect { securityAuditLogs = it }
        } else {
            securityAuditLogs = emptyList()
        }
    }

    LaunchedEffect(activeThread?.id) {
        val threadId = activeThread?.id ?: return@LaunchedEffect
        repository.markThreadReadByAdmin(threadId)
        repository.observeThreadMessages(threadId)
            .catch { error ->
                errorMsg = error.localizedMessage ?: "تعذر تحميل الرسائل"
            }
            .collect { msgs ->
                messages = msgs
                if (msgs.isNotEmpty()) {
                    listState.animateScrollToItem(msgs.lastIndex)
                }
            }
    }

    if (activeThread != null) {
        BackHandler {
            activeThread = null
            messages = emptyList()
            replyText = ""
        }
    }

    val timeFmt = remember { SimpleDateFormat("d MMM · h:mm a", Locale("ar")) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.systemBars,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    if (activeThread != null) {
                        IconButton(onClick = {
                            activeThread = null
                            messages = emptyList()
                            replyText = ""
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "رجوع"
                            )
                        }
                    }
                },
                title = {
                    if (activeThread != null) {
                        val cur = activeThread!!
                        val activeName = formatThreadDisplayName(cur)
                        val isWaiting = !cur.isClosed() && (cur.hasUnreadForAdmin ||
                            messages.lastOrNull()?.senderRole == "USER")
                        val isActiveUserBlocked = blockedSupportUsers.containsKey(cur.userId)
                        val subtitle = when {
                            isActiveUserBlocked -> "محظور من الدعم · ${cur.userEmail.ifBlank { cur.userPhone }}"
                            cur.isClosed() -> "محادثة منتهية · ${cur.userEmail.ifBlank { cur.userPhone }}"
                            isWaiting -> "بانتظار ردك الآن · ${cur.userEmail.ifBlank { cur.userPhone }}"
                            cur.assignedAdminName.isNotBlank() -> "المسؤول: ${cur.assignedAdminName}"
                            else -> cur.userEmail.ifBlank { cur.userPhone }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ChatUserAvatar(
                                name = activeName,
                                isAdmin = false,
                                sizeDp = 38.dp,
                                photoUrl = cur.userPhotoUrl
                            )
                            Column {
                                Text(
                                    text = activeName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        isActiveUserBlocked || cur.isClosed() -> MaterialTheme.colorScheme.error
                                        isWaiting -> WarmGoldGlow
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        Column {
                            Text(
                                text = "إدارة صلاتي · محادثات الدعم",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val unreadCount = threads.count { !it.isClosed() && it.effectiveUnreadAdminCount() > 0 }
                            Text(
                                text = if (unreadCount > 0) "$unreadCount محادثة غير مقروءة" else "${threads.size} محادثة",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (unreadCount > 0) Color(0xFFE53935) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    if (activeThread != null) {
                        val curActive = activeThread!!
                        val isActiveBlocked = blockedSupportUsers.containsKey(curActive.userId)
                        if (hasManagementPrivileges && curActive.userId.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    blockReasonInput = blockedSupportUsers[curActive.userId]?.reason.orEmpty()
                                    threadToToggleBlock = curActive
                                },
                                enabled = !isUpdatingBlock && !isDeletingConversation,
                                modifier = Modifier.testTag("admin_toggle_support_block_button")
                            ) {
                                Icon(
                                    imageVector = if (isActiveBlocked) Icons.Filled.CheckCircle else Icons.Filled.Block,
                                    contentDescription = if (isActiveBlocked) "إلغاء حظر المستخدم من الدعم" else "حظر المستخدم من الدعم الفني",
                                    tint = if (isActiveBlocked) SuccessJade else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        if (!curActive.isClosed()) {
                            TextButton(
                                onClick = { showEndConversationDialog = true },
                                enabled = !isEndingConversation && !isDeletingConversation,
                                modifier = Modifier.testTag("admin_end_conversation_button")
                            ) {
                                Text(
                                    text = "إنهاء",
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        IconButton(
                            onClick = { threadToDelete = curActive },
                            enabled = !isDeletingConversation,
                            modifier = Modifier.testTag("admin_delete_active_conversation_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "حذف المحادثة",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    if (hasManagementPrivileges) {
                        IconButton(
                            onClick = {
                                adminErrorMsg = null
                                adminsDialogInitialTab = if (pendingRequests.isNotEmpty()) 1 else 0
                                showAdminsDialog = true
                            },
                            modifier = Modifier.testTag("open_admins_manager_button")
                        ) {
                            Box {
                                Icon(Icons.Filled.PersonAdd, contentDescription = "إدارة المشرفين وقائمة الانتظار")
                                if (pendingRequests.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .align(Alignment.TopEnd)
                                            .clip(CircleShape)
                                            .background(WarmGoldGlow)
                                            .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                    )
                                }
                            }
                        }
                    }
                    IconButton(
                        onClick = { showChangePinDialog = true },
                        modifier = Modifier.testTag("admin_change_pin_button")
                    ) {
                        Icon(Icons.Filled.Pin, contentDescription = "تغيير الرقم السري")
                    }
                    IconButton(onClick = onLock) {
                        Icon(Icons.Filled.Lock, contentDescription = "قفل التطبيق")
                    }
                    IconButton(onClick = onSignOut) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "تسجيل الخروج")
                    }
                }
            )
        }
    ) { padding ->
        if (activeThread == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                AdminVerifiedProfileBar(
                    profile = adminProfile,
                    onEdit = onEditProfile,
                    roleLabel = currentRoleLabel
                )
                if (hasManagementPrivileges && pendingRequests.isNotEmpty()) {
                    val firstReq = pendingRequests.first()
                    Surface(
                        color = WarmGoldGlow.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                            .border(1.dp, WarmGoldGlow.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                            .clickable {
                                adminErrorMsg = null
                                monitoringInitialSubTab = 1
                                selectedTab = 3
                            }
                            .testTag("admin_pending_waitlist_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = WarmGoldGlow,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (pendingRequests.size == 1) {
                                        "طلب انضمام بالانتظار: ${firstReq.displayName}"
                                    } else {
                                        "${pendingRequests.size} طلبات انضمام قيد المراجعة"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${firstReq.email} — اضغط للموافقة أو الرفض",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SuccessJade
                                )
                            }
                        }
                    }
                }
                val pendingResetRequests = passwordResetRequests.filter {
                    it.effectiveStatus() == PasswordResetRequestDoc.STATUS_PENDING
                }
                if (hasManagementPrivileges && pendingResetRequests.isNotEmpty()) {
                    val firstReset = pendingResetRequests.first()
                    val emailKey = firstReset.email.trim().lowercase()
                    val resetDisplayName = cloudAdmins
                        .firstOrNull { it.email.trim().lowercase() == emailKey }
                        ?.displayName?.takeIf { it.isNotBlank() }
                        ?: firstReset.adminName.ifBlank { firstReset.email.substringBefore("@") }
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.42f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                            .border(1.dp, WarmGoldGlow.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                            .clickable {
                                resetActionError = null
                                monitoringInitialSubTab = 3
                                selectedTab = 3
                            }
                            .testTag("admin_pending_password_reset_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = WarmGoldGlow,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (pendingResetRequests.size == 1) {
                                        "طلب تغيير كلمة مرور: $resetDisplayName"
                                    } else {
                                        "${pendingResetRequests.size} طلبات تغيير كلمة مرور بانتظار موافقتك"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${firstReset.email} · السبب: نسيان كلمة المرور — اضغط للموافقة أو الرفض",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WarmGoldGlow
                                )
                            }
                        }
                    }
                }
                val totalUnreadMessages = threads.sumOf {
                    if (it.isClosed()) 0 else it.effectiveUnreadAdminCount()
                }
                TabRow(
                    selectedTabIndex = selectedTab.coerceAtMost(if (hasManagementPrivileges) 3 else 2),
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("الرسائل", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                                if (totalUnreadMessages > 0) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFE53935))
                                            .testTag("admin_messages_red_dot")
                                    )
                                }
                            }
                        },
                        icon = {
                            Box {
                                Icon(Icons.Filled.MarkEmailUnread, contentDescription = null, modifier = Modifier.size(18.dp))
                                if (totalUnreadMessages > 0) {
                                    Surface(
                                        color = Color(0xFFE53935),
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(start = 10.dp)
                                    ) {
                                        Text(
                                            text = if (totalUnreadMessages > 99) "99+" else totalUnreadMessages.toString(),
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        },
                        modifier = Modifier.testTag("admin_tab_messages")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("المنتدى", maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                        icon = { Icon(Icons.Filled.Forum, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.testTag("admin_tab_forum")
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("السيرفر", maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                        icon = { Icon(Icons.Filled.Dns, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.testTag("admin_tab_server")
                    )
                    if (hasManagementPrivileges) {
                        val totalOwnerAlerts = pendingRequests.size + pendingResetRequests.size
                        Tab(
                            selected = selectedTab == 3,
                            onClick = {
                                monitoringInitialSubTab = if (pendingResetRequests.isNotEmpty()) 3 else 0
                                selectedTab = 3
                            },
                            text = {
                                Text(
                                    text = if (totalOwnerAlerts > 0) "المراقبة ($totalOwnerAlerts)" else "المراقبة",
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            icon = { Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.testTag("admin_tab_monitoring")
                        )
                    }
                }

                // Instant real-time incoming message alert banner (swipe left or right to dismiss)
                liveIncomingThread?.let { fresh ->
                    val bannerKey = "${fresh.id}_${fresh.updatedAt?.toDate()?.time ?: 0L}"
                    key(bannerKey) {
                        val dismissState = rememberSwipeToDismissBoxState()
                        LaunchedEffect(dismissState.currentValue) {
                            if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
                                liveIncomingThread = null
                            }
                        }
                        SwipeToDismissBox(
                            state = dismissState,
                            enableDismissFromStartToEnd = true,
                            enableDismissFromEndToStart = true,
                            backgroundContent = {}
                        ) {
                            Surface(
                                color = WarmGoldGlow.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .border(1.dp, WarmGoldGlow.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                                    .clickable {
                                        activeThread = fresh
                                        liveIncomingThread = null
                                    }
                                    .testTag("admin_live_incoming_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.MarkEmailUnread, contentDescription = null, tint = WarmGoldGlow, modifier = Modifier.size(20.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "رسالة جديدة من ${fresh.userName.ifBlank { "مستخدم" }}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = fresh.lastMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(onClick = { liveIncomingThread = null }) { Text("إخفاء") }
                                }
                            }
                        }
                    }
                }

                if (selectedTab == 3 && hasManagementPrivileges) {
                    OwnerMonitoringPanel(
                        cloudAdmins = cloudAdmins,
                        allRequests = allRequests,
                        ownerEmail = ownerEmail,
                        ownerDisplayName = adminProfile.fullName,
                        ownerPhone = adminProfile.phoneE164,
                        ownerPhotoUrl = ownerPhotoUrl,
                        ownerUid = Firebase.auth.currentUser?.uid.orEmpty(),
                        isPrimaryOwner = isPrimaryOwner,
                        isActionBusy = isAdminBusy,
                        actionError = adminErrorMsg,
                        initialSubTab = monitoringInitialSubTab,
                        onApproveRequest = { req, role ->
                            isAdminBusy = true
                            adminErrorMsg = null
                            val effectiveRole = if (isPrimaryOwner) role else AdminMemberDoc.ROLE_ADMIN
                            scope.launch {
                                repository.approveAdminRequest(req, effectiveRole)
                                    .onFailure { adminErrorMsg = it.localizedMessage ?: "تعذرت الموافقة على الطلب" }
                                isAdminBusy = false
                            }
                        },
                        onRejectRequest = { req ->
                            isAdminBusy = true
                            adminErrorMsg = null
                            scope.launch {
                                repository.rejectAdminRequest(req)
                                    .onFailure { adminErrorMsg = it.localizedMessage ?: "تعذر رفض الطلب" }
                                isAdminBusy = false
                            }
                        },
                        onToggleAdminSuspended = { email, suspended, reqUserId ->
                            if (!isPrimaryOwner) return@OwnerMonitoringPanel
                            isAdminBusy = true
                            adminErrorMsg = null
                            scope.launch {
                                repository.setAdminSuspended(email, suspended, reqUserId)
                                    .onFailure { adminErrorMsg = it.localizedMessage ?: "تعذر تحديث حالة الحساب" }
                                isAdminBusy = false
                            }
                        },
                        onChangeAdminRole = { email, newRole, targetUid ->
                            if (!isPrimaryOwner) return@OwnerMonitoringPanel
                            isAdminBusy = true
                            adminErrorMsg = null
                            scope.launch {
                                repository.updateAdminRole(email, newRole, targetUid)
                                    .onSuccess {
                                        val label = if (newRole == AdminMemberDoc.ROLE_MANAGER) "مدير" else "مشرف"
                                        Toast.makeText(context, "تم تحديث الصلاحية إلى $label بنجاح", Toast.LENGTH_SHORT).show()
                                    }
                                    .onFailure { adminErrorMsg = it.localizedMessage ?: "تعذر تحديث الصلاحية" }
                                isAdminBusy = false
                            }
                        },
                        onRevokeAdmin = { email, reassignToUid, reassignToName ->
                            if (!isPrimaryOwner) return@OwnerMonitoringPanel
                            isAdminBusy = true
                            adminErrorMsg = null
                            scope.launch {
                                repository.removeAdmin(email, reassignToUid, reassignToName)
                                    .onSuccess { movedCount ->
                                        directoryManager.saveLocalAdmins(
                                            directoryManager.loadLocalAdmins().filterNot {
                                                it.email.equals(email, ignoreCase = true)
                                            }
                                        )
                                        val msg = if (movedCount > 0) {
                                            if (!reassignToUid.isNullOrBlank()) {
                                                "تم إلغاء الأدمن ونقل $movedCount محادثة إلى ${reassignToName ?: "الأدمن المحدد"}"
                                            } else {
                                                "تم إلغاء الأدمن ونقل $movedCount محادثة إلى قائمة غير معيّنة"
                                            }
                                        } else {
                                            "تم إلغاء صلاحية الأدمن وإزالته بالكامل"
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    }
                                    .onFailure { adminErrorMsg = it.localizedMessage ?: "تعذّر إلغاء صلاحية الأدمن" }
                                isAdminBusy = false
                            }
                        },
                        onDeleteRequest = { req ->
                            if (!isPrimaryOwner) return@OwnerMonitoringPanel
                            isAdminBusy = true
                            adminErrorMsg = null
                            scope.launch {
                                repository.deleteAdminRequest(req.userId)
                                    .onSuccess {
                                        Toast.makeText(context, "تم حذف الطلب بنجاح", Toast.LENGTH_SHORT).show()
                                    }
                                    .onFailure { adminErrorMsg = it.localizedMessage ?: "تعذّر حذف الطلب" }
                                isAdminBusy = false
                            }
                        },
                        loadOpenThreadsCount = { targetUid ->
                            repository.countOpenThreadsAssignedTo(targetUid)
                        },
                        passwordResetRequests = passwordResetRequests,
                        securityAuditLogs = securityAuditLogs,
                        isResetBusy = isResetActionBusy,
                        resetErrorMsg = resetActionError,
                        onApprovePasswordReset = { req ->
                            val repo = passwordResetRepo ?: return@OwnerMonitoringPanel
                            isResetActionBusy = true
                            resetActionError = null
                            scope.launch {
                                repo.approvePasswordResetRequest(req)
                                    .onSuccess {
                                        Toast.makeText(
                                            context,
                                            "تمت الموافقة على الطلب (صلاحية 15 دقيقة)",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    .onFailure {
                                        resetActionError = it.localizedMessage ?: "تعذّرت الموافقة على الطلب"
                                    }
                                isResetActionBusy = false
                            }
                        },
                        onRejectPasswordReset = { req, note ->
                            val repo = passwordResetRepo ?: return@OwnerMonitoringPanel
                            isResetActionBusy = true
                            resetActionError = null
                            scope.launch {
                                repo.rejectPasswordResetRequest(req, note)
                                    .onSuccess {
                                        Toast.makeText(
                                            context,
                                            "تم رفض طلب تغيير كلمة المرور",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    .onFailure {
                                        resetActionError = it.localizedMessage ?: "تعذّر رفض الطلب"
                                    }
                                isResetActionBusy = false
                            }
                        },
                        onAddApprovedEmail = { name, email, phone, role ->
                            isAdminBusy = true
                            adminErrorMsg = null
                            val effectiveRole = if (isPrimaryOwner) role else AdminMemberDoc.ROLE_ADMIN
                            scope.launch {
                                repository.addOrUpdateAdmin(name, email, phone, effectiveRole)
                                    .onSuccess {
                                        val label = if (effectiveRole == AdminMemberDoc.ROLE_MANAGER) "مدير" else "مشرف"
                                        Toast.makeText(context, "تم إضافة واعتماد $label بنجاح", Toast.LENGTH_SHORT).show()
                                    }
                                    .onFailure { adminErrorMsg = it.localizedMessage ?: "تعذّرت إضافة البريد" }
                                isAdminBusy = false
                            }
                        },
                        onEditApprovedEmail = { oldEmail, newEmail, name, phone, role ->
                            isAdminBusy = true
                            adminErrorMsg = null
                            val targetEmail = if (isPrimaryOwner) newEmail else oldEmail
                            val effectiveRole = if (isPrimaryOwner) role else null
                            scope.launch {
                                repository.updateApprovedAdminEmail(oldEmail, targetEmail, name, phone, effectiveRole)
                                    .onSuccess {
                                        Toast.makeText(context, "تم تحديث البيانات بنجاح", Toast.LENGTH_SHORT).show()
                                    }
                                    .onFailure { adminErrorMsg = it.localizedMessage ?: "تعذّر تعديل البريد" }
                                isAdminBusy = false
                            }
                        },
                        onDeleteApprovedEmail = { email ->
                            if (!isPrimaryOwner) return@OwnerMonitoringPanel
                            isAdminBusy = true
                            adminErrorMsg = null
                            scope.launch {
                                repository.removeAdmin(email)
                                    .onSuccess {
                                        directoryManager.saveLocalAdmins(
                                            directoryManager.loadLocalAdmins().filterNot {
                                                it.email.equals(email, ignoreCase = true)
                                            }
                                        )
                                        Toast.makeText(context, "تم حذف البريد وسحب الصلاحية فوراً", Toast.LENGTH_SHORT).show()
                                    }
                                    .onFailure { adminErrorMsg = it.localizedMessage ?: "تعذّر حذف البريد" }
                                isAdminBusy = false
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                } else if (selectedTab == 2) {
                    AdminServerPanel(
                        serverRepository = serverRepository,
                        threadsCount = threads.size,
                        unreadCount = threads.count { it.hasUnreadForAdmin },
                        forumPostsCount = forumPostsCount,
                        onChangePin = { showChangePinDialog = true },
                        isPrimaryOwner = hasManagementPrivileges,
                        onOpenPrayerAndDateControl = if (hasManagementPrivileges) {
                            {
                                monitoringInitialSubTab = 5
                                selectedTab = 3
                            }
                        } else null,
                        modifier = Modifier.weight(1f)
                    )
                } else if (selectedTab == 1) {
                    AdminForumPanel(
                        cloudRepository = forumRepository,
                        modifier = Modifier.weight(1f)
                    )
                } else if (threads.isEmpty() && errorMsg == null) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                        Icon(
                            imageVector = Icons.Filled.MarkEmailUnread,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "لا توجد رسائل بعد",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "ستظهر هنا فوراً أي رسالة يرسلها المستخدمون عبر أيقونة تواصل معنا",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 32.dp)
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (errorMsg != null) {
                        item {
                            Text(
                                text = errorMsg!!,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    item(key = "conversations_bulk_actions") {
                        val closedCount = threads.count { it.isClosed() }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${threads.size} محادثة",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (closedCount > 0) {
                                    TextButton(
                                        onClick = { bulkDeleteMode = "CLOSED" },
                                        enabled = !isDeletingConversation,
                                        modifier = Modifier.testTag("admin_delete_closed_threads_button")
                                    ) {
                                        Text(
                                            text = "حذف المغلقة ($closedCount)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = { bulkDeleteMode = "ALL" },
                                    enabled = !isDeletingConversation,
                                    modifier = Modifier.testTag("admin_delete_all_threads_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "حذف الكل",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                    items(threads, key = { it.id }) { thread ->
                        val displayName = formatThreadDisplayName(thread)
                        val isClosed = thread.isClosed()
                        val unreadCnt = if (isClosed) 0 else thread.effectiveUnreadAdminCount()
                        val hasUnread = unreadCnt > 0
                        val statusCode = thread.effectiveStatus()
                        val isWaiting = statusCode == SupportThreadDoc.STATUS_WAITING
                        val statusColor = when (statusCode) {
                            SupportThreadDoc.STATUS_CLOSED -> MaterialTheme.colorScheme.error
                            SupportThreadDoc.STATUS_WAITING -> Color(0xFFE53935)
                            SupportThreadDoc.STATUS_REPLIED -> SuccessJade
                            else -> WarmGoldGlow
                        }
                        val statusLabel = when (statusCode) {
                            SupportThreadDoc.STATUS_CLOSED -> "مغلقة"
                            SupportThreadDoc.STATUS_WAITING -> "بانتظار الرد"
                            SupportThreadDoc.STATUS_REPLIED -> "تم الرد"
                            else -> "مفتوحة"
                        }
                        val previewPrefix = if (thread.lastSenderRole == "ADMIN") "أنت: " else ""
                        val contactMeta = thread.userEmail.ifBlank { thread.userPhone }
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = when {
                                    hasUnread -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
                                    isClosed -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    else -> MaterialTheme.colorScheme.surface
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (hasUnread) 1.2.dp else 0.7.dp,
                                    color = if (hasUnread) Color(0xFFE53935).copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(18.dp)
                                )
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { activeThread = thread }
                                .testTag("admin_thread_${thread.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box {
                                    ChatUserAvatar(
                                        name = displayName,
                                        isAdmin = false,
                                        sizeDp = 46.dp,
                                        photoUrl = thread.userPhotoUrl
                                    )
                                    if (hasUnread) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .align(Alignment.TopEnd)
                                                .clip(CircleShape)
                                                .background(Color(0xFFE53935))
                                                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        thread.updatedAt?.toDate()?.let { d ->
                                            Text(
                                                text = timeFmt.format(d),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 11.sp,
                                                color = if (hasUnread) Color(0xFFE53935) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                                            )
                                        }
                                    }
                                    if (contactMeta.isNotBlank()) {
                                        Text(
                                            text = contactMeta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "$previewPrefix${thread.lastMessage.ifBlank { "محادثة جديدة" }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (hasUnread) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (unreadCnt > 0) {
                                            Surface(
                                                color = Color(0xFFE53935),
                                                shape = CircleShape
                                            ) {
                                                Text(
                                                    text = if (unreadCnt > 99) "99+" else unreadCnt.toString(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Surface(
                                            color = statusColor.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(50.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = when (statusCode) {
                                                        SupportThreadDoc.STATUS_CLOSED -> Icons.Filled.Lock
                                                        SupportThreadDoc.STATUS_WAITING -> Icons.Filled.Schedule
                                                        else -> Icons.Filled.DoneAll
                                                    },
                                                    contentDescription = null,
                                                    tint = statusColor,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Text(
                                                    text = statusLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = statusColor
                                                )
                                            }
                                        }
                                    }
                                    val isUserBlocked = blockedSupportUsers.containsKey(thread.userId)
                                    if (thread.assignedAdminName.isNotBlank() || isUserBlocked) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (isUserBlocked) {
                                                Surface(
                                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                                    shape = RoundedCornerShape(50.dp),
                                                    modifier = Modifier.testTag("admin_thread_blocked_badge_${thread.id}")
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Block,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.error,
                                                            modifier = Modifier.size(11.dp)
                                                        )
                                                        Text(
                                                            text = "محظور من الدعم",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.error
                                                        )
                                                    }
                                                }
                                            }
                                            if (thread.assignedAdminName.isNotBlank()) {
                                                Text(
                                                    text = "المسؤول: ${thread.assignedAdminName}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = { threadToDelete = thread },
                                    enabled = !isDeletingConversation,
                                    modifier = Modifier.testTag("admin_delete_thread_${thread.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "إلغاء وحذف المحادثة",
                                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val threadUserName = activeThread?.let { formatThreadDisplayName(it) } ?: "مستخدم صلاتي"
                    val adminDisplayName = adminProfile.fullName.ifBlank { "إدارة صلاتي" }
                    items(messages, key = { it.id }) { msg ->
                        val isAdminMsg = msg.senderRole == "ADMIN"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (isAdminMsg) Arrangement.End else Arrangement.Start,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            if (!isAdminMsg) {
                                ChatUserAvatar(name = threadUserName, isAdmin = false, sizeDp = 30.dp)
                                Spacer(Modifier.width(6.dp))
                            }
                            Surface(
                                color = if (isAdminMsg) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                shape = RoundedCornerShape(
                                    topStart = 18.dp,
                                    topEnd = 18.dp,
                                    bottomStart = if (isAdminMsg) 18.dp else 4.dp,
                                    bottomEnd = if (isAdminMsg) 4.dp else 18.dp
                                ),
                                modifier = Modifier.widthIn(max = 268.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = if (isAdminMsg) adminDisplayName else threadUserName,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isAdminMsg) {
                                                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f)
                                            } else {
                                                WarmGoldGlow
                                            }
                                        )
                                        if (isAdminMsg) {
                                            val fallbackRole = when {
                                                isPrimaryOwner -> "OWNER"
                                                isManager -> "MANAGER"
                                                else -> "ADMIN"
                                            }
                                            val msgRole = liveVerifiedRoles[msg.senderId] ?: fallbackRole
                                            com.example.ui.components.VerifiedAdminRoleTag(
                                                role = msgRole,
                                                onDarkBubble = true,
                                                size = 13.dp
                                            )
                                        }
                                    }
                                    if (msg.mediaKind == "IMAGE" && !msg.mediaPreviewBase64.isNullOrBlank()) {
                                        val bmp = remember(msg.mediaPreviewBase64) {
                                            SupportChatRepository.decodeBase64Bitmap(msg.mediaPreviewBase64)
                                        }
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "صورة مرفقة",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(4f / 3f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { previewBitmap = bmp }
                                            )
                                        }
                                    } else if (msg.mediaKind == "VIDEO") {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Videocam,
                                                contentDescription = null,
                                                tint = WarmGoldGlow,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "فيديو مرفق (${msg.mediaFileName ?: "video.mp4"}) — محفوظ على جهاز المرسل",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }

                                    if (msg.text.isNotBlank()) {
                                        Text(
                                            text = msg.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (isAdminMsg) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }

                                    msg.createdAt?.toDate()?.let { d ->
                                        Text(
                                            text = timeFmt.format(d),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 10.sp,
                                            color = (if (isAdminMsg) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }).copy(alpha = 0.72f),
                                            modifier = Modifier.align(Alignment.End)
                                        )
                                    }
                                }
                            }
                            if (isAdminMsg) {
                                Spacer(Modifier.width(6.dp))
                                ChatUserAvatar(name = adminDisplayName, isAdmin = true, sizeDp = 30.dp)
                            }
                        }
                    }
                    if (messages.lastOrNull()?.senderRole == "USER") {
                        item(key = "admin_user_waiting_pill") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    color = WarmGoldGlow.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(50.dp),
                                    modifier = Modifier.border(
                                        0.8.dp,
                                        WarmGoldGlow.copy(alpha = 0.45f),
                                        RoundedCornerShape(50.dp)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Schedule,
                                            contentDescription = null,
                                            tint = WarmGoldGlow,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "$threadUserName في انتظار ردك",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = WarmGoldGlow
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                if (activeThread?.isClosed() == true) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("admin_conversation_closed_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            Text(
                                text = "تم إنهاء هذه المحادثة. السجل محفوظ بالكامل ولا يمكن للمستخدم إرسال رسائل جديدة فيها.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                } else {
                    QuickReplyChipsBar(
                        onSelectTemplate = { template -> replyText = template }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val cleanReply = SupportChatRepository.sanitizeSupportText(replyText)
                        OutlinedTextField(
                            value = replyText,
                            onValueChange = { next ->
                                if (next.length <= 1000) {
                                    replyText = if (next.isNotEmpty() &&
                                        SupportChatRepository.sanitizeSupportText(next).isEmpty()
                                    ) {
                                        ""
                                    } else {
                                        next
                                    }
                                }
                            },
                            placeholder = { Text("اكتب ردك للمستخدم...") },
                            maxLines = 3,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_reply_input")
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = if (cleanReply.isNotEmpty() && !isSending) {
                                SuccessJade
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(enabled = cleanReply.isNotEmpty() && !isSending) {
                                    val threadId = activeThread?.id ?: return@clickable
                                    val body = SupportChatRepository.sanitizeSupportText(replyText)
                                    if (body.isEmpty()) return@clickable
                                    isSending = true
                                    scope.launch {
                                        repository.sendAdminReply(
                                            threadId = threadId,
                                            text = body,
                                            adminName = adminProfile.fullName
                                        )
                                            .onSuccess { replyText = "" }
                                            .onFailure { errorMsg = it.localizedMessage }
                                        isSending = false
                                    }
                                }
                                .testTag("admin_send_reply_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isSending) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "إرسال الرد",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEndConversationDialog && activeThread != null) {
        val target = activeThread!!
        AlertDialog(
            onDismissRequest = { showEndConversationDialog = false },
            title = { Text("إنهاء المحادثة؟", fontWeight = FontWeight.Bold) },
            text = {
                Text("هل أنت متأكد من إنهاء المحادثة مع ${formatThreadDisplayName(target)}؟ سيتم الاحتفاظ بسجل الرسائل كاملاً، ولن يتمكن المستخدم من إرسال رسائل جديدة إلا عبر محادثة جديدة.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEndConversationDialog = false
                        isEndingConversation = true
                        scope.launch {
                            repository.endConversation(target.id, adminProfile.fullName)
                                .onSuccess {
                                    Toast.makeText(context, "تم إنهاء المحادثة وحفظ السجل", Toast.LENGTH_SHORT).show()
                                }
                                .onFailure { errorMsg = it.localizedMessage ?: "تعذّر إنهاء المحادثة" }
                            isEndingConversation = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_end_conversation_button")
                ) {
                    Text("إنهاء المحادثة")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndConversationDialog = false }) {
                    Text("إلغاء")
                }
            }
        )
    }

    if (hasManagementPrivileges && threadToToggleBlock != null) {
        val target = threadToToggleBlock!!
        val existingBlock = blockedSupportUsers[target.userId]
        val isCurrentlyBlocked = existingBlock != null
        val targetDisplayName = formatThreadDisplayName(target)
        AlertDialog(
            onDismissRequest = { if (!isUpdatingBlock) threadToToggleBlock = null },
            icon = {
                Icon(
                    imageVector = if (isCurrentlyBlocked) Icons.Filled.CheckCircle else Icons.Filled.Block,
                    contentDescription = null,
                    tint = if (isCurrentlyBlocked) SuccessJade else MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    text = if (isCurrentlyBlocked) "إلغاء حظر المستخدم من الدعم؟" else "حظر المستخدم من الدعم الفني؟",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isCurrentlyBlocked) {
                            "هل تريد السماح لـ $targetDisplayName بإرسال الرسائل إلى الدعم الفني مجدداً؟"
                        } else {
                            "سيُمنع $targetDisplayName من إرسال رسائل جديدة إلى الدعم الفني فقط. ستظل باقي مميزات تطبيق صلاتي تعمل لديه بشكل طبيعي."
                        }
                    )
                    if (isCurrentlyBlocked && existingBlock?.reason?.isNotBlank() == true) {
                        Text(
                            text = "سبب الحظر السابق: ${existingBlock.reason}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (!isCurrentlyBlocked) {
                        OutlinedTextField(
                            value = blockReasonInput,
                            onValueChange = { if (it.length <= 200) blockReasonInput = it },
                            label = { Text("سبب الحظر (اختياري)") },
                            singleLine = false,
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("support_block_reason_input")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isUpdatingBlock = true
                        scope.launch {
                            val result = if (isCurrentlyBlocked) {
                                repository.unblockUserFromSupport(target.userId)
                            } else {
                                repository.blockUserFromSupport(
                                    userId = target.userId,
                                    userName = targetDisplayName,
                                    userEmail = target.userEmail,
                                    reason = blockReasonInput,
                                    adminName = adminProfile.fullName
                                )
                            }
                            result.onSuccess {
                                Toast.makeText(
                                    context,
                                    if (isCurrentlyBlocked) "تم إلغاء حظر المستخدم من الدعم الفني"
                                    else "تم حظر المستخدم من إرسال رسائل إلى الدعم الفني فقط",
                                    Toast.LENGTH_SHORT
                                ).show()
                                threadToToggleBlock = null
                                blockReasonInput = ""
                            }.onFailure { err ->
                                errorMsg = err.localizedMessage ?: "تعذّر تحديث حالة الحظر"
                                Toast.makeText(
                                    context,
                                    "تعذّر تحديث حالة الحظر: ${err.localizedMessage ?: ""}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                            isUpdatingBlock = false
                        }
                    },
                    enabled = !isUpdatingBlock,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isCurrentlyBlocked) SuccessJade else MaterialTheme.colorScheme.error,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag(
                        if (isCurrentlyBlocked) "confirm_support_unblock_button" else "confirm_support_block_button"
                    )
                ) {
                    if (isUpdatingBlock) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Text(if (isCurrentlyBlocked) "إلغاء الحظر" else "حظر من الدعم")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { threadToToggleBlock = null },
                    enabled = !isUpdatingBlock
                ) {
                    Text("إلغاء")
                }
            }
        )
    }

    threadToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!isDeletingConversation) threadToDelete = null },
            icon = {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("حذف المحادثة نهائياً؟", fontWeight = FontWeight.Bold) },
            text = {
                Text("هل أنت متأكد من إلغاء وحذف المحادثة مع ${formatThreadDisplayName(target)} وجميع رسائلها؟ لا يمكن التراجع عن هذا الإجراء.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        isDeletingConversation = true
                        scope.launch {
                            repository.deleteConversation(target.id)
                                .onSuccess {
                                    if (activeThread?.id == target.id) {
                                        activeThread = null
                                        messages = emptyList()
                                        replyText = ""
                                    }
                                    if (liveIncomingThread?.id == target.id) {
                                        liveIncomingThread = null
                                    }
                                    threadToDelete = null
                                    Toast.makeText(context, "تم حذف المحادثة بنجاح", Toast.LENGTH_SHORT).show()
                                }
                                .onFailure {
                                    errorMsg = it.localizedMessage ?: "تعذّر حذف المحادثة"
                                    Toast.makeText(context, "تعذّر حذف المحادثة: ${it.localizedMessage ?: ""}", Toast.LENGTH_LONG).show()
                                    threadToDelete = null
                                }
                            isDeletingConversation = false
                        }
                    },
                    enabled = !isDeletingConversation,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_conversation_button")
                ) {
                    if (isDeletingConversation) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onError
                        )
                    } else {
                        Text("حذف نهائياً")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { threadToDelete = null },
                    enabled = !isDeletingConversation
                ) {
                    Text("إلغاء")
                }
            }
        )
    }

    bulkDeleteMode?.let { mode ->
        val targets = if (mode == "CLOSED") threads.filter { it.isClosed() } else threads
        val titleText = if (mode == "CLOSED") "حذف المحادثات المغلقة؟" else "حذف جميع المحادثات؟"
        val bodyText = if (mode == "CLOSED") {
            "سيتم حذف ${targets.size} محادثة مغلقة مع جميع رسائلها نهائياً. لا يمكن التراجع عن هذا الإجراء."
        } else {
            "سيتم حذف جميع المحادثات (${targets.size}) مع جميع رسائلها نهائياً من قاعدة البيانات. لا يمكن التراجع عن هذا الإجراء."
        }
        AlertDialog(
            onDismissRequest = { if (!isDeletingConversation) bulkDeleteMode = null },
            icon = {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text(titleText, fontWeight = FontWeight.Bold) },
            text = { Text(bodyText) },
            confirmButton = {
                Button(
                    onClick = {
                        val ids = targets.map { it.id }
                        isDeletingConversation = true
                        scope.launch {
                            repository.deleteConversations(ids)
                                .onSuccess { count ->
                                    if (activeThread?.id in ids) {
                                        activeThread = null
                                        messages = emptyList()
                                        replyText = ""
                                    }
                                    if (liveIncomingThread?.id in ids) {
                                        liveIncomingThread = null
                                    }
                                    bulkDeleteMode = null
                                    Toast.makeText(context, "تم حذف $count محادثة بنجاح", Toast.LENGTH_SHORT).show()
                                }
                                .onFailure {
                                    errorMsg = it.localizedMessage ?: "تعذّر حذف المحادثات"
                                    Toast.makeText(context, "تعذّر حذف المحادثات: ${it.localizedMessage ?: ""}", Toast.LENGTH_LONG).show()
                                    bulkDeleteMode = null
                                }
                            isDeletingConversation = false
                        }
                    },
                    enabled = !isDeletingConversation && targets.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_bulk_delete_conversations_button")
                ) {
                    if (isDeletingConversation) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onError
                        )
                    } else {
                        Text("تأكيد الحذف")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { bulkDeleteMode = null },
                    enabled = !isDeletingConversation
                ) {
                    Text("إلغاء")
                }
            }
        )
    }

    if (showAdminsDialog && hasManagementPrivileges) {
        AdminsManagerDialog(
            admins = cloudAdmins.map {
                AdminMemberEntry(
                    email = it.email,
                    displayName = it.displayName,
                    phone = it.phone,
                    role = it.effectiveRole(),
                    addedAtMillis = it.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                )
            },
            isCloudConnected = true,
            isBusy = isAdminBusy,
            isPrimaryOwner = isPrimaryOwner,
            feedbackError = adminErrorMsg,
            pendingRequests = pendingRequests,
            initialTab = adminsDialogInitialTab,
            onApproveRequest = { req, role ->
                isAdminBusy = true
                adminErrorMsg = null
                val effectiveRole = if (isPrimaryOwner) role else AdminMemberDoc.ROLE_ADMIN
                scope.launch {
                    repository.approveAdminRequest(req, effectiveRole)
                        .onFailure { adminErrorMsg = it.localizedMessage ?: "تعذرت الموافقة على الطلب" }
                    isAdminBusy = false
                }
            },
            onRejectRequest = { req ->
                isAdminBusy = true
                adminErrorMsg = null
                scope.launch {
                    repository.rejectAdminRequest(req)
                        .onFailure { adminErrorMsg = it.localizedMessage ?: "تعذر رفض الطلب" }
                    isAdminBusy = false
                }
            },
            onAddAdmin = { displayName, email, phone, role ->
                isAdminBusy = true
                adminErrorMsg = null
                val effectiveRole = if (isPrimaryOwner) role else AdminMemberDoc.ROLE_ADMIN
                scope.launch {
                    repository.addOrUpdateAdmin(displayName, email, phone, effectiveRole)
                        .onFailure { adminErrorMsg = it.localizedMessage ?: "تعذرت إضافة المشرف" }
                    isAdminBusy = false
                }
            },
            onRemoveAdmin = { email ->
                if (!isPrimaryOwner) return@AdminsManagerDialog
                isAdminBusy = true
                adminErrorMsg = null
                scope.launch {
                    repository.removeAdmin(email)
                        .onSuccess { movedCount ->
                            directoryManager.saveLocalAdmins(
                                directoryManager.loadLocalAdmins().filterNot {
                                    it.email.equals(email, ignoreCase = true)
                                }
                            )
                            val msg = if (movedCount > 0) {
                                "تم إلغاء الأدمن ونقل $movedCount محادثة مفتوحة إلى قائمة غير معيّنة"
                            } else {
                                "تم إلغاء صلاحية الأدمن وإزالته بالكامل"
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                        .onFailure { adminErrorMsg = it.localizedMessage ?: "تعذر إلغاء المشرف" }
                    isAdminBusy = false
                }
            },
            onDismiss = { showAdminsDialog = false }
        )
    }

    if (showChangePinDialog) {
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var pinErr by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showChangePinDialog = false },
            title = { Text("تغيير الرقم السري") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "يمكنك تغيير الرقم السري لقفل التطبيق في أي وقت (يدعم الأرقام العربية ٠-٩ والإنجليزية 0-9).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { raw ->
                            val clean = AdminPinManager.normalizeDigits(raw)
                            if (clean.length <= 6 && clean.all(Char::isDigit)) {
                                newPin = clean
                                pinErr = null
                            }
                        },
                        label = { Text("الرقم السري الجديد (4-6 أرقام)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.testTag("change_pin_new_input")
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { raw ->
                            val clean = AdminPinManager.normalizeDigits(raw)
                            if (clean.length <= 6 && clean.all(Char::isDigit)) {
                                confirmPin = clean
                                pinErr = null
                            }
                        },
                        label = { Text("تأكيد الرقم السري") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.testTag("change_pin_confirm_input")
                    )
                    if (pinErr != null) {
                        Text(pinErr!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangePinDialog = false }) { Text("إلغاء") }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newPin.length < 4 || newPin != confirmPin) {
                            pinErr = "تأكد من تطابق الرقمين (4 إلى 6 أرقام)"
                        } else if (pinManager.setPin(newPin)) {
                            showChangePinDialog = false
                            Toast.makeText(context, "تم تغيير الرقم السري بنجاح", Toast.LENGTH_SHORT).show()
                        } else {
                            pinErr = "تعذّر حفظ الرقم السري"
                        }
                    },
                    modifier = Modifier.testTag("change_pin_save_button")
                ) { Text("حفظ") }
            }
        )
    }

    previewBitmap?.let { bmp ->
        Dialog(
            onDismissRequest = { previewBitmap = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .clickable { previewBitmap = null }
            ) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "معاينة الصورة",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                )
                IconButton(
                    onClick = { previewBitmap = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(18.dp)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = Color.White)
                }
            }
        }
    }
}

private data class LocalSupportMsg(
    val id: String,
    val isFromUser: Boolean,
    val isAdminReply: Boolean,
    val text: String,
    val mediaPath: String?,
    val mediaKind: String,
    val timestampMillis: Long
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LocalAdminInboxScreen(
    credentialManager: CredentialManager,
    pinManager: AdminPinManager,
    directoryManager: AdminDirectoryManager,
    adminProfile: AdminProfile,
    onEditProfile: () -> Unit,
    onLock: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val timeFmt = remember { SimpleDateFormat("d MMM · h:mm a", Locale("ar")) }

    var selectedTab by remember { mutableIntStateOf(0) }
    var messages by remember { mutableStateOf<List<LocalSupportMsg>>(emptyList()) }
    var localForumCount by remember { mutableIntStateOf(0) }
    var localAdmins by remember { mutableStateOf(directoryManager.loadLocalAdmins()) }
    var adminErrorMsg by remember { mutableStateOf<String?>(null) }
    var showAdminsDialog by remember { mutableStateOf(false) }
    var replyText by remember { mutableStateOf("") }
    var isConnecting by remember { mutableStateOf(false) }
    var statusError by remember { mutableStateOf<String?>(null) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(Unit, selectedTab) {
        messages = readLocalSupportChat(context)
        localForumCount = ForumRepository.loadLocalPosts(context).size
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.lastIndex)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                title = {
                    Column {
                        Text(
                            text = "إدارة صلاتي · محادثة الجهاز",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "وضع محلي بدون حساب",
                            style = MaterialTheme.typography.labelSmall,
                            color = WarmGoldGlow
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showAdminsDialog = true },
                        modifier = Modifier.testTag("local_owner_only_admins_button")
                    ) {
                        Icon(Icons.Filled.PersonAdd, contentDescription = "إدارة المشرفين")
                    }
                    IconButton(onClick = { showChangePinDialog = true }) {
                        Icon(Icons.Filled.Pin, contentDescription = "تغيير الرقم السري")
                    }
                    IconButton(onClick = onLock) {
                        Icon(Icons.Filled.Lock, contentDescription = "قفل التطبيق")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            AdminVerifiedProfileBar(
                profile = adminProfile,
                onEdit = onEditProfile
            )
            // Optional cloud sync banner — lets owner connect Google whenever ready
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudQueue,
                        contentDescription = null,
                        tint = WarmGoldGlow,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "تعرض الآن رسائل هذا الجهاز فقط. اربط بحسابك لاستقبال رسائل جميع المستخدمين عبر السحابة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (!isConnecting) {
                                isConnecting = true
                                statusError = null
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onAuthSuccess = { isConnecting = false },
                                    onAuthError = { msg ->
                                        isConnecting = false
                                        statusError = msg
                                    },
                                    onAuthCancelled = { isConnecting = false }
                                )
                            }
                        },
                        enabled = !isConnecting,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("local_admin_connect_google")
                    ) {
                        if (isConnecting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Filled.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ربط", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            if (statusError != null) {
                Text(
                    text = statusError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            HorizontalDivider()

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("الرسائل", maxLines = 1) },
                    icon = { Icon(Icons.Filled.MarkEmailUnread, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("local_admin_tab_messages")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("المنتدى", maxLines = 1) },
                    icon = { Icon(Icons.Filled.Forum, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("local_admin_tab_forum")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("السيرفر", maxLines = 1) },
                    icon = { Icon(Icons.Filled.Dns, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("local_admin_tab_server")
                )
            }

            if (selectedTab == 2) {
                AdminServerPanel(
                    serverRepository = null,
                    threadsCount = if (messages.any { it.id != "welcome" }) 1 else 0,
                    unreadCount = 0,
                    forumPostsCount = localForumCount,
                    onRequestOwnerSignIn = {
                        if (!isConnecting) {
                            isConnecting = true
                            statusError = null
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                scope = scope,
                                onAuthSuccess = { isConnecting = false },
                                onAuthError = { msg ->
                                    isConnecting = false
                                    statusError = msg
                                },
                                onAuthCancelled = { isConnecting = false }
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            } else if (selectedTab == 1) {
                AdminForumPanel(
                    cloudRepository = null,
                    modifier = Modifier.weight(1f)
                )
            } else {
            val userOrAdminMsgs = messages.filter { it.id != "welcome" }
            if (userOrAdminMsgs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MarkEmailUnread,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "لا توجد رسائل محلية بعد",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "أي رسالة تُرسل من أيقونة «تواصل معنا» على هذا الجهاز ستظهر هنا ويمكنك الرد عليها مباشرة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val adminDisplayName = adminProfile.fullName.ifBlank { "إدارة صلاتي" }
                    items(userOrAdminMsgs, key = { it.id }) { msg ->
                        val isOwner = msg.isAdminReply || !msg.isFromUser
                        val senderLabel = if (isOwner) adminDisplayName else "مستخدم التطبيق"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (isOwner) Arrangement.End else Arrangement.Start,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            if (!isOwner) {
                                ChatUserAvatar(name = senderLabel, isAdmin = false, sizeDp = 30.dp)
                                Spacer(Modifier.width(6.dp))
                            }
                            Surface(
                                color = if (isOwner) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                shape = RoundedCornerShape(
                                    topStart = 18.dp,
                                    topEnd = 18.dp,
                                    bottomStart = if (isOwner) 18.dp else 4.dp,
                                    bottomEnd = if (isOwner) 4.dp else 18.dp
                                ),
                                modifier = Modifier.widthIn(max = 268.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = senderLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isOwner) {
                                                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f)
                                            } else {
                                                WarmGoldGlow
                                            }
                                        )
                                        if (isOwner) {
                                            Icon(
                                                imageVector = Icons.Filled.Verified,
                                                contentDescription = "مشرف موثّق",
                                                tint = VerifiedBlue,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                    if (msg.mediaKind == "IMAGE" && !msg.mediaPath.isNullOrBlank()) {
                                        val safeFile = remember(msg.mediaPath) {
                                            resolvePrivateSupportMedia(context, msg.mediaPath)
                                        }
                                        val bmp = remember(safeFile) {
                                            safeFile?.let { runCatching { BitmapFactory.decodeFile(it.absolutePath) }.getOrNull() }
                                        }
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "صورة مرفقة",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(4f / 3f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { previewBitmap = bmp }
                                            )
                                        }
                                    } else if (msg.mediaKind == "VIDEO" && !msg.mediaPath.isNullOrBlank()) {
                                        val safeName = remember(msg.mediaPath) { File(msg.mediaPath).name }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Videocam,
                                                contentDescription = null,
                                                tint = WarmGoldGlow,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "فيديو مرفق ($safeName)",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }

                                    if (msg.text.isNotBlank()) {
                                        Text(
                                            text = msg.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (isOwner) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }

                                    Text(
                                        text = timeFmt.format(Date(msg.timestampMillis)),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        color = (if (isOwner) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }).copy(alpha = 0.72f),
                                        modifier = Modifier.align(Alignment.End)
                                    )
                                }
                            }
                            if (isOwner) {
                                Spacer(Modifier.width(6.dp))
                                ChatUserAvatar(name = senderLabel, isAdmin = true, sizeDp = 30.dp)
                            }
                        }
                    }
                    if (userOrAdminMsgs.lastOrNull()?.let { it.isFromUser && !it.isAdminReply } == true) {
                        item(key = "local_user_waiting_pill") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    color = WarmGoldGlow.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(50.dp),
                                    modifier = Modifier.border(
                                        0.8.dp,
                                        WarmGoldGlow.copy(alpha = 0.45f),
                                        RoundedCornerShape(50.dp)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Schedule,
                                            contentDescription = null,
                                            tint = WarmGoldGlow,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "مستخدم التطبيق في انتظار ردك",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = WarmGoldGlow
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            QuickReplyChipsBar(
                onSelectTemplate = { template -> replyText = template }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val cleanLocalReply = SupportChatRepository.sanitizeSupportText(replyText)
                OutlinedTextField(
                    value = replyText,
                    onValueChange = { next ->
                        if (next.length <= 1000) {
                            replyText = if (next.isNotEmpty() &&
                                SupportChatRepository.sanitizeSupportText(next).isEmpty()
                            ) {
                                ""
                            } else {
                                next
                            }
                        }
                    },
                    placeholder = { Text("اكتب ردك هنا...") },
                    maxLines = 3,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("local_admin_reply_input")
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = if (cleanLocalReply.isNotEmpty()) {
                        SuccessJade
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(enabled = cleanLocalReply.isNotEmpty()) {
                            val body = SupportChatRepository.sanitizeSupportText(replyText)
                            if (body.isEmpty()) return@clickable
                            replyText = ""
                            val updated = messages + LocalSupportMsg(
                                id = "admin_${UUID.randomUUID().toString().take(12)}",
                                isFromUser = false,
                                isAdminReply = true,
                                text = body,
                                mediaPath = null,
                                mediaKind = "NONE",
                                timestampMillis = System.currentTimeMillis()
                            )
                            messages = updated
                            scope.launch {
                                writeLocalSupportChat(context, updated)
                                val displayCount = updated.count { it.id != "welcome" }
                                if (displayCount > 0) {
                                    listState.animateScrollToItem(displayCount - 1)
                                }
                            }
                        }
                        .testTag("local_admin_send_reply_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "إرسال الرد",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            }
        }
    }

    if (showAdminsDialog) {
        AlertDialog(
            onDismissRequest = { showAdminsDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = WarmGoldGlow)
                    Text("إدارة المشرفين", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Text(
                    text = "إضافة أو حذف المشرفين متاحة للمشرف الرئيسي فقط بعد تسجيل الدخول بحسابه الموثّق (${AdminPinManager.ADMIN_EMAIL}).",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            dismissButton = {
                TextButton(onClick = { showAdminsDialog = false }) { Text("إغلاق") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAdminsDialog = false
                        if (!isConnecting) {
                            isConnecting = true
                            statusError = null
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                scope = scope,
                                onAuthSuccess = { isConnecting = false },
                                onAuthError = { msg ->
                                    isConnecting = false
                                    statusError = msg
                                },
                                onAuthCancelled = { isConnecting = false }
                            )
                        }
                    },
                    modifier = Modifier.testTag("owner_sign_in_to_manage_admins_button")
                ) {
                    Text("تسجيل الدخول (Google)")
                }
            }
        )
    }

    if (showChangePinDialog) {
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var pinErr by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showChangePinDialog = false },
            title = { Text("تغيير الرقم السري") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { raw ->
                            val clean = AdminPinManager.normalizeDigits(raw)
                            if (clean.length <= 6 && clean.all(Char::isDigit)) {
                                newPin = clean
                                pinErr = null
                            }
                        },
                        label = { Text("الرقم السري الجديد (4-6 أرقام)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { raw ->
                            val clean = AdminPinManager.normalizeDigits(raw)
                            if (clean.length <= 6 && clean.all(Char::isDigit)) {
                                confirmPin = clean
                                pinErr = null
                            }
                        },
                        label = { Text("تأكيد الرقم السري") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    if (pinErr != null) {
                        Text(pinErr!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangePinDialog = false }) { Text("إلغاء") }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newPin.length < 4 || newPin != confirmPin) {
                        pinErr = "تأكد من تطابق الرقمين (4 إلى 6 أرقام)"
                    } else if (pinManager.setPin(newPin)) {
                        showChangePinDialog = false
                        Toast.makeText(context, "تم تغيير الرقم السري بنجاح", Toast.LENGTH_SHORT).show()
                    } else {
                        pinErr = "تعذّر حفظ الرقم السري"
                    }
                }) { Text("حفظ") }
            }
        )
    }

    previewBitmap?.let { bmp ->
        Dialog(
            onDismissRequest = { previewBitmap = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .clickable { previewBitmap = null }
            ) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "معاينة الصورة",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                )
                IconButton(
                    onClick = { previewBitmap = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(18.dp)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = Color.White)
                }
            }
        }
    }
}

private fun resolvePrivateSupportMedia(context: android.content.Context, rawPath: String): File? {
    return try {
        val baseDir = File(context.filesDir, "support_media").canonicalFile
        val candidate = File(rawPath).canonicalFile
        val basePrefix = baseDir.path + File.separator
        if (candidate.path.startsWith(basePrefix) && candidate.exists() && candidate.isFile) {
            candidate
        } else {
            null
        }
    } catch (_: Exception) {
        null
    }
}

private suspend fun readLocalSupportChat(context: android.content.Context): List<LocalSupportMsg> =
    withContext(Dispatchers.IO) {
        val file = File(context.filesDir, "support_chat.json")
        if (!file.exists()) return@withContext emptyList()
        return@withContext try {
            val arr = JSONArray(file.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        LocalSupportMsg(
                            id = obj.getString("id"),
                            isFromUser = obj.getBoolean("isFromUser"),
                            isAdminReply = obj.optBoolean("isAdminReply", false),
                            text = obj.optString("text", ""),
                            mediaPath = obj.optString("mediaPath").takeIf { it.isNotBlank() },
                            mediaKind = obj.optString("mediaKind", "NONE"),
                            timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

private suspend fun writeLocalSupportChat(context: android.content.Context, items: List<LocalSupportMsg>) =
    withContext(Dispatchers.IO) {
        try {
            val arr = JSONArray()
            items.takeLast(120).forEach { msg ->
                arr.put(
                    JSONObject().apply {
                        put("id", msg.id)
                        put("isFromUser", msg.isFromUser)
                        put("isAdminReply", msg.isAdminReply)
                        put("text", msg.text)
                        put("mediaPath", msg.mediaPath ?: "")
                        put("mediaKind", msg.mediaKind)
                        put("timestampMillis", msg.timestampMillis)
                    }
                )
            }
            File(context.filesDir, "support_chat.json").writeText(arr.toString())
        } catch (_: Exception) {
        }
    }

private fun formatThreadDisplayName(thread: SupportThreadDoc): String {
    val name = thread.userName.trim()
    if (name.length >= 2) return name
    val emailPrefix = thread.userEmail.substringBefore("@").trim()
    if (emailPrefix.isNotBlank()) return emailPrefix
    return "مستخدم صلاتي"
}

private val chatAvatarPalette = listOf(
    Color(0xFF1F7A68),
    Color(0xFF2F6DB5),
    Color(0xFF8C5A2B),
    Color(0xFF6B4C9A),
    Color(0xFF1E7E8C),
    Color(0xFF9C4D5D)
)

@Composable
private fun ChatUserAvatar(
    name: String,
    isAdmin: Boolean,
    sizeDp: Dp,
    photoUrl: String? = null
) {
    val bgColor = if (isAdmin) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        val index = (name.hashCode() and 0x7FFFFFFF) % chatAvatarPalette.size
        chatAvatarPalette[index]
    }
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "م"
    val cleanPhoto = photoUrl?.trim()?.takeIf { it.startsWith("https://") }
    Surface(
        shape = CircleShape,
        color = bgColor,
        modifier = Modifier
            .size(sizeDp)
            .border(
                width = 1.dp,
                color = if (isAdmin) VerifiedBlue.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.2f),
                shape = CircleShape
            )
    ) {
        Box(contentAlignment = Alignment.Center) {
            when {
                isAdmin -> Icon(
                    imageVector = Icons.Filled.SupportAgent,
                    contentDescription = "إدارة صلاتي",
                    tint = WarmGoldGlow,
                    modifier = Modifier.size(sizeDp * 0.56f)
                )
                cleanPhoto != null -> AsyncImage(
                    model = cleanPhoto,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
                else -> Text(
                    text = initial,
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = (sizeDp.value * 0.42f).sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}

