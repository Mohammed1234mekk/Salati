package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.ForumRepository
import com.example.data.SupportChatRepository
import com.example.domain.model.PrayerType
import kotlinx.coroutines.flow.catch
import com.example.domain.model.SebhaState
import com.example.domain.model.ThemeMode
import com.example.service.AdhanForegroundService
import com.example.ui.SalatiViewModel
import com.example.ui.screens.AdhkarScreen
import com.example.ui.screens.ContactChatSheet
import com.example.ui.screens.ForumScreen
import com.example.ui.screens.MandatoryNameDialog
import com.example.ui.screens.PrayersScreen
import com.example.ui.screens.ProfileNameStore
import com.example.ui.screens.QiblaScreen
import com.example.ui.screens.SebhaScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.i18n.tr
import com.example.ui.screens.SilentSplashScreen
import com.example.ui.theme.SalatiTheme
import com.example.ui.theme.WarmGoldGlow
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

private enum class SalatiDestination(
    val route: String,
    val labelRes: Int,
    val labelEn: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    PRAYERS("prayers", R.string.nav_prayers, "Prayers", Icons.Filled.Mosque, Icons.Outlined.Mosque),
    ADHKAR("adhkar", R.string.nav_adhkar, "Adhkar", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    SEBHA("sebha", R.string.nav_sebha, "Tasbih", Icons.Filled.TouchApp, Icons.Outlined.TouchApp),
    QIBLA("qibla", R.string.nav_qibla, "Qibla", Icons.Filled.Explore, Icons.Outlined.Explore),
    SETTINGS("settings", R.string.nav_settings, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SalatiAppRoot()
        }
    }
}

@Composable
fun SalatiAppRoot(
    viewModel: SalatiViewModel = viewModel()
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val todayLog by viewModel.todayLog.collectAsStateWithLifecycle()
    val schedule by viewModel.schedule.collectAsStateWithLifecycle()
    val dhikrCounts by viewModel.dhikrCounts.collectAsStateWithLifecycle()
    val sebhaState by viewModel.sebhaState.collectAsStateWithLifecycle()
    val audioState by viewModel.audioState.collectAsStateWithLifecycle()
    val offlineDownloads by viewModel.offlineDownloads.collectAsStateWithLifecycle()
    val offlineBytesUsed by viewModel.offlineBytesUsed.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val syncMessage by viewModel.syncMessage.collectAsStateWithLifecycle()
    val isRefreshingLocation by viewModel.isRefreshingLocation.collectAsStateWithLifecycle()

    val isDark = when (prefs.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    // Track optional Google Auth session without blocking unauthenticated app usage
    var currentUser by remember {
        mutableStateOf<FirebaseUser?>(
            try {
                Firebase.auth.currentUser
            } catch (_: Exception) {
                null
            }
        )
    }

    DisposableEffect(Unit) {
        val auth = try {
            Firebase.auth
        } catch (_: Exception) {
            null
        }
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth?.addAuthStateListener(listener)
        onDispose { auth?.removeAuthStateListener(listener) }
    }

    LaunchedEffect(currentUser?.uid) {
        val uid = currentUser?.uid
        if (!uid.isNullOrBlank()) {
            viewModel.attachCloudSync(uid)
        } else {
            viewModel.detachCloudSync()
        }
    }

    var showSplash by rememberSaveable { mutableStateOf(true) }

    SalatiTheme(darkTheme = isDark, appLanguage = prefs.appLanguage) {
        Crossfade(targetState = showSplash, label = "splashTransition") { inSplash ->
            if (inSplash) {
                // Strictly silent entry animation (zero audio played)
                SilentSplashScreen(onFinished = { showSplash = false })
            } else {
                MainScaffoldContent(
                    viewModel = viewModel,
                    prefs = prefs,
                    todayLog = todayLog,
                    schedule = schedule,
                    dhikrCounts = dhikrCounts,
                    sebhaState = sebhaState,
                    audioState = audioState,
                    offlineDownloads = offlineDownloads,
                    offlineBytesUsed = offlineBytesUsed,
                    statusMessage = statusMessage,
                    syncMessage = syncMessage,
                    isRefreshingLocation = isRefreshingLocation,
                    currentUser = currentUser
                )
            }
        }
    }
}

@Composable
private fun MainScaffoldContent(
    viewModel: SalatiViewModel,
    prefs: com.example.domain.model.UserPreferences,
    todayLog: com.example.domain.model.DailyPrayerLog,
    schedule: com.example.ui.PrayerScheduleUi,
    dhikrCounts: Map<String, Int>,
    sebhaState: SebhaState,
    audioState: com.example.service.AudioPlaybackState,
    offlineDownloads: Map<String, com.example.service.AudioDownloadState>,
    offlineBytesUsed: Long,
    statusMessage: String?,
    syncMessage: String?,
    isRefreshingLocation: Boolean,
    currentUser: FirebaseUser?
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    var showContactChat by remember { mutableStateOf(false) }
    var savedProfileName by remember(currentUser?.uid) {
        mutableStateOf(currentUser?.uid?.let { ProfileNameStore.getSavedName(context, it) })
    }
    var showEditNameDialog by remember(currentUser?.uid) { mutableStateOf(false) }

    // Live server push listener: notify immediately when Admin publishes a new Forum post
    val forumRepo = remember(context) { runCatching { ForumRepository(context) }.getOrNull() }
    var latestSeenForumId by remember { mutableStateOf<String?>(null) }
    var forumInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(forumRepo) {
        forumRepo?.observePosts()
            ?.catch { }
            ?.collect { posts ->
                val newestId = posts.firstOrNull()?.id
                if (!forumInitialized) {
                    latestSeenForumId = newestId
                    forumInitialized = true
                } else if (newestId != null && newestId != latestSeenForumId) {
                    latestSeenForumId = newestId
                    val res = snackbarHostState.showSnackbar(
                        message = if (prefs.appLanguage == com.example.domain.model.AppLanguage.ENGLISH) {
                            "New post published in the Forum"
                        } else {
                            "تم نشر منشور جديد في المنتدى"
                        },
                        actionLabel = if (prefs.appLanguage == com.example.domain.model.AppLanguage.ENGLISH) {
                            "View"
                        } else {
                            "عرض"
                        },
                        duration = SnackbarDuration.Long
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        navController.navigate("forum") { launchSingleTop = true }
                    }
                }
            }
    }

    // Real-time User App presence & account directory sync (readable strictly by Primary Owner)
    com.example.data.TrackPresenceEffect(
        scope = com.example.data.PresenceScope.USER,
        user = currentUser,
        overrideName = savedProfileName.orEmpty()
    )

    // Live server push listener: notify signed-in user immediately when Admin replies
    val supportRepo = remember(context) { runCatching { SupportChatRepository(context) }.getOrNull() }
    var verifiedAdminUids by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(supportRepo) {
        supportRepo?.observeVerifiedAdminUids()
            ?.catch { }
            ?.collect { verifiedAdminUids = it }
    }
    var isServerVerifiedAdmin by remember { mutableStateOf(false) }
    LaunchedEffect(currentUser?.uid, currentUser?.isEmailVerified, verifiedAdminUids, supportRepo) {
        isServerVerifiedAdmin = if (currentUser != null && supportRepo != null) {
            supportRepo.isCurrentUserAdmin()
        } else {
            false
        }
    }
    val isVerifiedAdmin = currentUser != null && isServerVerifiedAdmin
    var lastSeenAdminMsgId by remember { mutableStateOf<String?>(null) }
    var supportInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(currentUser?.uid, supportRepo) {
        val uid = currentUser?.uid
        supportInitialized = false
        lastSeenAdminMsgId = null
        if (uid != null && supportRepo != null) {
            supportRepo.observeThreadMessages(uid)
                .catch { }
                .collect { msgs ->
                    val newestAdmin = msgs.lastOrNull { it.senderRole == "ADMIN" }
                    if (!supportInitialized) {
                        lastSeenAdminMsgId = newestAdmin?.id
                        supportInitialized = true
                    } else if (newestAdmin != null && newestAdmin.id != lastSeenAdminMsgId) {
                        lastSeenAdminMsgId = newestAdmin.id
                        if (!showContactChat) {
                            val res = snackbarHostState.showSnackbar(
                                message = if (prefs.appLanguage == com.example.domain.model.AppLanguage.ENGLISH) {
                                    "New reply from Salati Support"
                                } else {
                                    "وصل رد جديد من إدارة صلاتي"
                                },
                                actionLabel = if (prefs.appLanguage == com.example.domain.model.AppLanguage.ENGLISH) {
                                    "Open"
                                } else {
                                    "فتح"
                                },
                                duration = SnackbarDuration.Long
                            )
                            if (res == SnackbarResult.ActionPerformed) {
                                showContactChat = true
                            }
                        }
                    }
                }
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* handled gracefully via Settings status */ }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.refreshGpsLocation()
        }
    }

    val requestNotificationsIfNeeded = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val triggerGps = {
        val fineOk = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseOk = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (fineOk || coarseOk) {
            viewModel.refreshGpsLocation()
        } else {
            locationLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    val triggerAdhanPreview = {
        requestNotificationsIfNeeded()
        val nextType = schedule.nextPrayer?.type ?: PrayerType.FAJR
        AdhanForegroundService.startPreview(context, nextType, prefs.muezzinId, prefs.appLanguage)
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeStatusMessage()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val navigateToTab: (SalatiDestination) -> Unit = { dest ->
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .size(48.dp)
                        .border(1.5.dp, WarmGoldGlow.copy(alpha = 0.85f), CircleShape)
                        .clip(CircleShape)
                        .clickable { showContactChat = true }
                        .testTag("floating_contact_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.SupportAgent,
                            contentDescription = tr("تواصل معنا", "Contact us"),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        MiniAudioBar(
                            audioState = audioState,
                            onStop = viewModel::stopAudio
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 3.dp
                        ) {
                            SalatiDestination.entries.forEach { dest ->
                                val selected = currentDestination?.hierarchy?.any {
                                    it.route == dest.route
                                } == true
                                val label = tr(stringResource(dest.labelRes), dest.labelEn)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(dest) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        SalatiDestination.entries.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any {
                                it.route == dest.route
                            } == true
                            val label = tr(stringResource(dest.labelRes), dest.labelEn)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(dest) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("nav_rail_${dest.route}")
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    if (useRail) {
                        MiniAudioBar(
                            audioState = audioState,
                            onStop = viewModel::stopAudio
                        )
                    }
                    NavHost(
                        navController = navController,
                        startDestination = SalatiDestination.PRAYERS.route,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(SalatiDestination.PRAYERS.route) {
                            PrayersScreen(
                                prefs = prefs,
                                schedule = schedule,
                                todayLog = todayLog,
                                isRefreshingLocation = isRefreshingLocation,
                                onRefreshLocation = triggerGps,
                                onTogglePrayerAlert = { type ->
                                    requestNotificationsIfNeeded()
                                    viewModel.togglePrayerAlert(type, !prefs.isAlertEnabled(type))
                                },
                                onTogglePrayerDone = viewModel::togglePrayerCompleted,
                                onPreviewAdhan = triggerAdhanPreview,
                                isVerifiedAdmin = isVerifiedAdmin,
                                onOpenForum = {
                                    navController.navigate("forum") {
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }
                        composable("forum") {
                            ForumScreen(
                                onBack = { navController.popBackStack() },
                                verifiedAdminUids = verifiedAdminUids
                            )
                        }
                        composable(SalatiDestination.ADHKAR.route) {
                            AdhkarScreen(
                                prefs = prefs,
                                dhikrCounts = dhikrCounts,
                                audioState = audioState,
                                offlineDownloads = offlineDownloads,
                                onSelectReciter = viewModel::setAdhkarReciter,
                                onPlayMorningEvening = viewModel::playAdhkarAudio,
                                onStopAudio = viewModel::stopAudio,
                                onIncrementDhikr = viewModel::incrementDhikr,
                                onResetDhikr = viewModel::resetDhikr
                            )
                        }
                        composable(SalatiDestination.SEBHA.route) {
                            SebhaScreen(
                                state = sebhaState,
                                onTap = viewModel::tapSebha,
                                onReset = viewModel::resetSebha,
                                onSelectPreset = viewModel::selectSebhaPreset,
                                onSelectTarget = viewModel::selectSebhaTarget,
                                onSetCustomDhikr = viewModel::setCustomSebhaDhikr
                            )
                        }
                        composable(SalatiDestination.QIBLA.route) {
                            QiblaScreen(prefs = prefs)
                        }
                        composable(SalatiDestination.SETTINGS.route) {
                            SettingsScreen(
                                prefs = prefs,
                                currentUser = currentUser,
                                isVerifiedAdmin = isVerifiedAdmin,
                                displayNameOverride = savedProfileName,
                                onEditName = if (currentUser != null) { { showEditNameDialog = true } } else null,
                                syncMessage = syncMessage,
                                audioState = audioState,
                                offlineDownloads = offlineDownloads,
                                offlineBytesUsed = offlineBytesUsed,
                                onDownloadAdhkar = viewModel::downloadAdhkarAudio,
                                onDownloadAdhan = viewModel::downloadAdhanAudio,
                                onDeleteOfflineAudio = viewModel::deleteOfflineAudio,
                                onSelectCity = viewModel::selectCity,
                                onSelectMethod = viewModel::setCalculationMethod,
                                onSelectMadhab = viewModel::setAsrMadhab,
                                onSelectMuezzin = viewModel::setMuezzin,
                                onPreviewMuezzin = viewModel::previewMuezzinVoice,
                                onStopAudio = viewModel::stopAudio,
                                onToggleOverlay = viewModel::setOverlayEnabled,
                                onToggleAutoLocation = viewModel::setAutoLocationEnabled,
                                onTogglePreAdhanReminder = viewModel::setPreAdhanReminderEnabled,
                                onToggleIqamaReminder = viewModel::setIqamaReminderEnabled,
                                onToggleCheckIn40Reminder = viewModel::setCheckIn40ReminderEnabled,
                                onTestReminders = {
                                    requestNotificationsIfNeeded()
                                    val targetPrayer = schedule.nextPrayer?.type?.takeIf { it.isObligatory }
                                        ?: PrayerType.DHUHR
                                    com.example.receiver.PrayerReminderReceiver.showReminderNotification(
                                        context,
                                        targetPrayer,
                                        com.example.service.AlarmScheduler.REMINDER_PRE_ADHAN_15,
                                        prefs.appLanguage
                                    )
                                    com.example.receiver.PrayerReminderReceiver.showReminderNotification(
                                        context,
                                        targetPrayer,
                                        com.example.service.AlarmScheduler.REMINDER_IQAMA_10,
                                        prefs.appLanguage
                                    )
                                    com.example.receiver.PrayerReminderReceiver.showReminderNotification(
                                        context,
                                        targetPrayer,
                                        com.example.service.AlarmScheduler.REMINDER_CHECK_IN_40,
                                        prefs.appLanguage
                                    )
                                },
                                onUpdatePrayerOffset = viewModel::updatePrayerOffset,
                                onResetOffsets = viewModel::resetAllOffsets,
                                onSelectTheme = viewModel::setThemeMode,
                                onSelectLanguage = viewModel::setAppLanguage,
                                onTestOverlayAdhan = triggerAdhanPreview,
                                onRequestNotificationPermission = requestNotificationsIfNeeded,
                                onSignedOut = { viewModel.detachCloudSync() }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showContactChat) {
        ContactChatSheet(
            onDismiss = { showContactChat = false },
            verifiedAdminUids = verifiedAdminUids,
            isCurrentUserVerifiedAdmin = isVerifiedAdmin
        )
    }

    if (currentUser != null && (savedProfileName == null || showEditNameDialog)) {
        MandatoryNameDialog(
            context = context,
            user = currentUser,
            prefs = prefs,
            allowDismiss = savedProfileName != null,
            onDismiss = { showEditNameDialog = false },
            onSaved = { clean ->
                savedProfileName = clean
                showEditNameDialog = false
            }
        )
    }
}

@Composable
private fun MiniAudioBar(
    audioState: com.example.service.AudioPlaybackState,
    onStop: () -> Unit
) {
    AnimatedVisibility(
        visible = audioState.activeKey != null && audioState.errorMessage == null &&
            (audioState.isPlaying || audioState.isBuffering),
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("mini_audio_bar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                    if (audioState.isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp)
                ) {
                    Text(
                        text = audioState.title,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1
                    )
                    Text(
                        text = if (audioState.isBuffering) tr("جارٍ التحميل...", "Loading...") else audioState.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                        maxLines = 1
                    )
                }
                IconButton(
                    onClick = onStop,
                    modifier = Modifier.testTag("mini_audio_stop_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Stop,
                        contentDescription = tr(stringResource(R.string.cd_stop), "Stop"),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}
