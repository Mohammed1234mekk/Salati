package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.ForumRepository
import com.example.data.SalatiCloudRepository
import com.example.data.ServerConfigDoc
import com.example.data.ServerConfigRepository
import com.example.data.SupportChatRepository
import com.example.domain.model.PrayerType
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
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
    val customAdhanTick by viewModel.customAdhanRefreshTick.collectAsStateWithLifecycle()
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

    SalatiTheme(darkTheme = isDark, appLanguage = prefs.appLanguage) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            var showSplash by rememberSaveable { mutableStateOf(true) }

            Crossfade(
                targetState = showSplash,
                label = "splashTransition"
            ) { inSplash ->
                if (inSplash) {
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
                        customAdhanTick = customAdhanTick,
                        statusMessage = statusMessage,
                        syncMessage = syncMessage,
                        isRefreshingLocation = isRefreshingLocation,
                        currentUser = currentUser
                    )
                }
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
    customAdhanTick: Int,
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
    var isCheckingSavedName by remember(currentUser?.uid) {
        mutableStateOf(currentUser != null && savedProfileName == null)
    }
    var showEditNameDialog by remember(currentUser?.uid) { mutableStateOf(false) }

    LaunchedEffect(currentUser?.uid) {
        val user = currentUser
        if (user == null) {
            isCheckingSavedName = false
            return@LaunchedEffect
        }
        val local = ProfileNameStore.getSavedName(context, user.uid)
        if (local != null) {
            savedProfileName = local
            isCheckingSavedName = false
            return@LaunchedEffect
        }
        isCheckingSavedName = true
        val cloudRepo = runCatching { SalatiCloudRepository(context) }.getOrNull()
        val fromCloud = cloudRepo?.fetchSavedDisplayName(user.uid)
        val fromAuth = user.displayName?.trim()?.takeIf { it.length >= 2 }
        val resolved = fromCloud ?: fromAuth
        if (resolved != null) {
            ProfileNameStore.saveName(context, user.uid, resolved)
            savedProfileName = resolved
            if (fromCloud == null) {
                runCatching { cloudRepo?.saveUserSettings(prefs, resolved) }
            }
        }
        isCheckingSavedName = false
    }
    val maintenanceScope = rememberCoroutineScope()
    val serverRepo = remember(context) { runCatching { ServerConfigRepository(context) }.getOrNull() }
    var serverConfig by remember { mutableStateOf(ServerConfigDoc()) }
    var adminBypassMaintenance by rememberSaveable { mutableStateOf(false) }
    var isRecheckingMaintenance by remember { mutableStateOf(false) }
    val serverLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(serverLifecycleOwner, serverRepo) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && serverRepo != null) {
                maintenanceScope.launch {
                    serverRepo.fetchConfigFromServer().onSuccess { fresh ->
                        serverConfig = fresh
                        if (!fresh.isGlobalMaintenanceActive()) {
                            adminBypassMaintenance = false
                        }
                    }
                }
            }
        }
        serverLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { serverLifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(serverRepo) {
        serverRepo?.observeConfig()
            ?.catch { }
            ?.collect { config ->
                serverConfig = config
                if (!config.isGlobalMaintenanceActive()) {
                    adminBypassMaintenance = false
                }
            }
    }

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
    var verifiedAdminRoles by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val verifiedAdminUids = remember(verifiedAdminRoles) { verifiedAdminRoles.keys }
    LaunchedEffect(supportRepo) {
        supportRepo?.observeVerifiedAdminRoles()
            ?.catch { }
            ?.collect { verifiedAdminRoles = it }
    }
    var serverVerifiedAdminCheck by remember { mutableStateOf<com.example.data.AdminAccessCheck.VerifiedAdmin?>(null) }
    LaunchedEffect(currentUser?.uid, currentUser?.isEmailVerified, verifiedAdminRoles, supportRepo) {
        serverVerifiedAdminCheck = if (currentUser != null && supportRepo != null) {
            supportRepo.verifyAdminAccessOnServer() as? com.example.data.AdminAccessCheck.VerifiedAdmin
        } else {
            null
        }
    }
    val isVerifiedAdmin = currentUser != null && serverVerifiedAdminCheck != null
    val currentUserAdminRole: String? = remember(currentUser?.uid, serverVerifiedAdminCheck, verifiedAdminRoles) {
        val check = serverVerifiedAdminCheck
        when {
            check == null -> null
            check.isPrimaryOwner -> "OWNER"
            check.isManager -> "MANAGER"
            else -> currentUser?.uid?.let { verifiedAdminRoles[it] } ?: "ADMIN"
        }
    }
    var lastSeenAdminReplyMarker by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var supportInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(currentUser?.uid, supportRepo) {
        val uid = currentUser?.uid
        supportInitialized = false
        lastSeenAdminReplyMarker = emptyMap()
        if (uid != null && supportRepo != null) {
            supportRepo.observeUserConversations(uid)
                .catch { }
                .collect { conversations ->
                    val currentMarkers: Map<String, Long> = conversations
                        .filter { it.lastSenderRole == "ADMIN" }
                        .associate { it.id to (it.updatedAt?.toDate()?.time ?: 0L) }
                    if (!supportInitialized) {
                        lastSeenAdminReplyMarker = currentMarkers
                        supportInitialized = true
                    } else {
                        val hasNewAdminReply = currentMarkers.any { (convId, updatedAt) ->
                            val prev = lastSeenAdminReplyMarker[convId]
                            prev == null || updatedAt > prev
                        }
                        lastSeenAdminReplyMarker = currentMarkers
                        if (hasNewAdminReply && !showContactChat) {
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

    var pendingAutoNotifPrompt by rememberSaveable { mutableStateOf(false) }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.refreshGpsLocation(silent = false)
        }
        if (pendingAutoNotifPrompt) {
            pendingAutoNotifPrompt = false
            requestNotificationsIfNeeded()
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
            viewModel.refreshGpsLocation(silent = false)
        } else {
            locationLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    // Pre-create Adhan (service + fallback sound) and reminder notification channels for every chosen voice
    LaunchedEffect(
        prefs.muezzinId,
        prefs.fajrMuezzinId,
        prefs.dhuhrMuezzinId,
        prefs.asrMuezzinId,
        prefs.maghribMuezzinId,
        prefs.ishaMuezzinId
    ) {
        PrayerType.entries.filter { it.isObligatory }.forEach { type ->
            AdhanForegroundService.ensureAllChannels(context, prefs.muezzinIdFor(type), type)
        }
        com.example.receiver.PrayerReminderReceiver.ensureChannel(context)
    }

    // Automatically request location permission right when entering the app and update location automatically.
    // Chain POST_NOTIFICATIONS sequentially after the location prompt so Android doesn't drop either dialog.
    var promptedStartupPermsOnce by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!promptedStartupPermsOnce) {
            promptedStartupPermsOnce = true
            val fineOk = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val coarseOk = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            if (fineOk || coarseOk) {
                if (prefs.autoLocationEnabled) {
                    viewModel.refreshGpsLocation(silent = true)
                }
                requestNotificationsIfNeeded()
            } else {
                pendingAutoNotifPrompt = true
                locationLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
        }
    }

    val triggerAdhanPreview = {
        requestNotificationsIfNeeded()
        val nextType = schedule.nextPrayer?.type?.takeIf { it != PrayerType.SUNRISE } ?: PrayerType.FAJR
        AdhanForegroundService.startPreview(context, nextType, prefs.muezzinIdFor(nextType), prefs.appLanguage)
    }

    val triggerBackgroundAdhanTest = {
        requestNotificationsIfNeeded()
        val nextType = schedule.nextPrayer?.type?.takeIf { it != PrayerType.SUNRISE } ?: PrayerType.FAJR
        com.example.service.AlarmScheduler.scheduleTestAdhanInSeconds(
            context = context,
            prayerType = nextType,
            muezzinId = prefs.muezzinIdFor(nextType),
            lang = prefs.appLanguage,
            delaySeconds = 10
        )
        maintenanceScope.launch {
            snackbarHostState.showSnackbar(
                if (prefs.appLanguage == com.example.domain.model.AppLanguage.ENGLISH) {
                    "Adhan scheduled in 10 seconds — close or lock the app now to test!"
                } else {
                    "سيعمل الأذان بعد 10 ثوانٍ — أغلق التطبيق أو اقفل الشاشة الآن للتجربة!"
                }
            )
        }
        Unit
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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 840.dp
        val density = LocalDensity.current
        val layoutDirection = LocalLayoutDirection.current
        val containerWidthPx = constraints.maxWidth
        val containerHeightPx = constraints.maxHeight
        val fabSizeDp = 48.dp
        val fabSizePx = with(density) { fabSizeDp.roundToPx() }
        val edgeMarginPx = with(density) { 10.dp.roundToPx() }
        val topInsetPx = WindowInsets.systemBars.getTop(density)
        val bottomInsetPx = WindowInsets.systemBars.getBottom(density)
        val leftInsetPx = WindowInsets.systemBars.getLeft(density, layoutDirection)
        val rightInsetPx = WindowInsets.systemBars.getRight(density, layoutDirection)

        val uiPrefs = remember(context) {
            context.getSharedPreferences("salati_ui_prefs", android.content.Context.MODE_PRIVATE)
        }
        var measuredBottomBarHeightPx by remember { mutableIntStateOf(0) }
        val fallbackBottomBarHeightPx = with(density) { if (useRail) 0 else 80.dp.roundToPx() + bottomInsetPx }
        val effectiveBottomBarTopInsetPx = if (useRail) {
            bottomInsetPx
        } else {
            maxOf(bottomInsetPx, measuredBottomBarHeightPx, fallbackBottomBarHeightPx)
        }
        val minXPx = (leftInsetPx + edgeMarginPx).toFloat()
        val maxXPx = (containerWidthPx - rightInsetPx - fabSizePx - edgeMarginPx).coerceAtLeast(minXPx.roundToInt()).toFloat()
        val minYPx = (topInsetPx + edgeMarginPx).toFloat()
        val maxYPx = (containerHeightPx - effectiveBottomBarTopInsetPx - fabSizePx - edgeMarginPx).coerceAtLeast(minYPx.roundToInt()).toFloat()
        val rangeXPx = (maxXPx - minXPx).coerceAtLeast(1f)
        val rangeYPx = (maxYPx - minYPx).coerceAtLeast(1f)

        val defaultFx = 1f
        val defaultFy = 1f
        var fabFracX by remember {
            mutableFloatStateOf(
                if (uiPrefs.contains("support_fab_fx")) uiPrefs.getFloat("support_fab_fx", defaultFx).coerceIn(0f, 1f)
                else defaultFx
            )
        }
        var fabFracY by remember {
            mutableFloatStateOf(
                if (uiPrefs.contains("support_fab_fy")) uiPrefs.getFloat("support_fab_fy", defaultFy).coerceIn(0f, 1f)
                else defaultFy
            )
        }
        val fabOffsetX = (minXPx + fabFracX.coerceIn(0f, 1f) * rangeXPx).roundToInt()
        val fabOffsetY = (minYPx + fabFracY.coerceIn(0f, 1f) * rangeYPx).roundToInt()

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.systemBars,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    key(data) {
                        val dismissState = rememberSwipeToDismissBoxState()
                        LaunchedEffect(dismissState.currentValue) {
                            if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
                                data.dismiss()
                            }
                        }
                        SwipeToDismissBox(
                            state = dismissState,
                            enableDismissFromStartToEnd = true,
                            enableDismissFromEndToStart = true,
                            backgroundContent = {},
                            modifier = Modifier.testTag("swipeable_snackbar")
                        ) {
                            Snackbar(snackbarData = data)
                        }
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { size ->
                                measuredBottomBarHeightPx = size.height
                            }
                    ) {
                        MiniAudioBar(
                            audioState = audioState,
                            onTogglePause = viewModel::toggleAudioPause,
                            onSeekBy = viewModel::seekAudioBy,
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
                    .imePadding()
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
                            onTogglePause = viewModel::toggleAudioPause,
                            onSeekBy = viewModel::seekAudioBy,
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
                                verifiedAdminRole = currentUserAdminRole,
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
                                verifiedAdminUids = verifiedAdminUids,
                                verifiedAdminRoles = verifiedAdminRoles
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
                                verifiedAdminRole = currentUserAdminRole,
                                displayNameOverride = savedProfileName,
                                onEditName = if (currentUser != null) { { showEditNameDialog = true } } else null,
                                syncMessage = syncMessage,
                                audioState = audioState,
                                offlineDownloads = offlineDownloads,
                                offlineBytesUsed = offlineBytesUsed,
                                customAdhanTick = customAdhanTick,
                                onDownloadAdhkar = viewModel::downloadAdhkarAudio,
                                onDownloadAdhan = viewModel::downloadAdhanAudio,
                                onDeleteOfflineAudio = viewModel::deleteOfflineAudio,
                                onImportCustomAdhan = viewModel::importCustomAdhanFromUri,
                                onDeleteCustomAdhan = viewModel::deleteCustomAdhan,
                                onSelectCity = viewModel::selectCity,
                                onSelectMethod = viewModel::setCalculationMethod,
                                onSelectMadhab = viewModel::setAsrMadhab,
                                onSelectMuezzin = viewModel::setMuezzin,
                                onSelectPrayerMuezzin = viewModel::setPrayerMuezzin,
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
                                onTestBackgroundAdhan = triggerBackgroundAdhanTest,
                                onRequestNotificationPermission = requestNotificationsIfNeeded,
                                onSignedOut = { viewModel.detachCloudSync() }
                            )
                        }
                    }
                }
            }
        }

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            shadowElevation = 6.dp,
            modifier = Modifier
                .align(AbsoluteAlignment.TopLeft)
                .absoluteOffset { IntOffset(fabOffsetX, fabOffsetY) }
                .zIndex(10f)
                .size(fabSizeDp)
                .border(1.5.dp, WarmGoldGlow.copy(alpha = 0.85f), CircleShape)
                .clip(CircleShape)
                .pointerInput(minXPx, maxXPx, minYPx, maxYPx, rangeXPx, rangeYPx) {
                    detectDragGestures(
                        onDragEnd = {
                            uiPrefs.edit()
                                .putFloat("support_fab_fx", fabFracX)
                                .putFloat("support_fab_fy", fabFracY)
                                .apply()
                        },
                        onDragCancel = {
                            uiPrefs.edit()
                                .putFloat("support_fab_fx", fabFracX)
                                .putFloat("support_fab_fy", fabFracY)
                                .apply()
                        }
                    ) { change, dragAmount ->
                        change.consume()
                        val nextX = (minXPx + fabFracX * rangeXPx + dragAmount.x).coerceIn(minXPx, maxXPx)
                        val nextY = (minYPx + fabFracY * rangeYPx + dragAmount.y).coerceIn(minYPx, maxYPx)
                        fabFracX = ((nextX - minXPx) / rangeXPx).coerceIn(0f, 1f)
                        fabFracY = ((nextY - minYPx) / rangeYPx).coerceIn(0f, 1f)
                    }
                }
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
    }

    // Full-screen live Maintenance Mode enforcement applying to ALL versions (old-version blocking removed)
    if (serverConfig.isGlobalMaintenanceActive() && !(isVerifiedAdmin && adminBypassMaintenance)) {
        MaintenanceModeOverlay(
            message = serverConfig.effectiveMaintenanceMessage().ifBlank {
                tr(
                    "التطبيق قيد تحديث وصيانة سريعة الآن، سنعود خلال لحظات إن شاء الله.",
                    "The app is currently undergoing quick maintenance. Please check back shortly."
                )
            },
            linkUrl = serverConfig.effectiveMaintenanceUrl().takeIf { it.isNotBlank() },
            isChecking = isRecheckingMaintenance,
            canAdminBypass = isVerifiedAdmin,
            onOpenLink = { url ->
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }
            },
            onRetry = {
                if (!isRecheckingMaintenance && serverRepo != null) {
                    isRecheckingMaintenance = true
                    maintenanceScope.launch {
                        serverRepo.fetchConfigFromServer()
                            .onSuccess { fresh ->
                                serverConfig = fresh
                                if (!fresh.isGlobalMaintenanceActive()) {
                                    adminBypassMaintenance = false
                                }
                            }
                        isRecheckingMaintenance = false
                    }
                }
            },
            onAdminBypass = { adminBypassMaintenance = true }
        )
    }

    if (showContactChat) {
        ContactChatSheet(
            onDismiss = { showContactChat = false },
            verifiedAdminUids = verifiedAdminUids,
            verifiedAdminRoles = verifiedAdminRoles,
            isCurrentUserVerifiedAdmin = isVerifiedAdmin,
            currentUserAdminRole = currentUserAdminRole
        )
    }

    if (currentUser != null && ((!isCheckingSavedName && savedProfileName == null) || showEditNameDialog)) {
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

    com.example.auth.PendingAccountLinkDialogHost(
        isEnglish = prefs.appLanguage == com.example.domain.model.AppLanguage.ENGLISH
    )
}

@Composable
private fun MaintenanceModeOverlay(
    message: String,
    linkUrl: String?,
    isChecking: Boolean,
    canAdminBypass: Boolean,
    onOpenLink: (String) -> Unit,
    onRetry: () -> Unit,
    onAdminBypass: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("maintenance_mode_overlay"),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .border(
                        1.dp,
                        WarmGoldGlow.copy(alpha = 0.55f),
                        RoundedCornerShape(28.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = WarmGoldGlow.copy(alpha = 0.16f),
                        modifier = Modifier.size(76.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Build,
                                contentDescription = tr("وضع الصيانة", "Maintenance mode"),
                                tint = WarmGoldGlow,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }

                    Text(
                        text = tr("التطبيق في وضع الصيانة", "Under Maintenance"),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    if (!linkUrl.isNullOrBlank()) {
                        Surface(
                            onClick = { onOpenLink(linkUrl) },
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    0.8.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                                    RoundedCornerShape(14.dp)
                                )
                                .testTag("maintenance_link_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = tr("الرابط المرفق:", "Attached link:"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = linkUrl,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline
                                )
                            }
                        }

                        Button(
                            onClick = { onOpenLink(linkUrl) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("maintenance_open_link_button")
                        ) {
                            Text(
                                text = tr("فتح الرابط", "Open Link"),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    if (!linkUrl.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = onRetry,
                            enabled = !isChecking,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("maintenance_retry_button")
                        ) {
                            if (isChecking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    text = tr("إعادة التحقق", "Check again"),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else {
                        Button(
                            onClick = onRetry,
                            enabled = !isChecking,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("maintenance_retry_button")
                        ) {
                            if (isChecking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    text = tr("إعادة التحقق", "Check again"),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (canAdminBypass) {
                        OutlinedButton(
                            onClick = onAdminBypass,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("maintenance_admin_bypass_button")
                        ) {
                            Text(
                                text = tr("دخول مؤقت (إدارة)", "Admin Preview Bypass"),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniAudioBar(
    audioState: com.example.service.AudioPlaybackState,
    onTogglePause: () -> Unit,
    onSeekBy: (Int) -> Unit,
    onStop: () -> Unit
) {
    AnimatedVisibility(
        visible = audioState.activeKey != null && audioState.errorMessage == null &&
            (audioState.isPlaying || audioState.isPaused || audioState.isBuffering),
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        val showSeekControls = audioState.isSeekable
        val hasDuration = audioState.durationMs > 0
        val progress = if (hasDuration) {
            (audioState.positionMs.toFloat() / audioState.durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("mini_audio_bar")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (showSeekControls && hasDuration) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = if (showSeekControls) 2.dp else 8.dp),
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
                            text = when {
                                audioState.isBuffering -> tr("جارٍ التحميل...", "Loading...")
                                showSeekControls && hasDuration ->
                                    "${audioState.subtitle} · ${formatAudioTime(audioState.positionMs)} / ${formatAudioTime(audioState.durationMs)}"
                                audioState.isPaused -> tr("${audioState.subtitle} · متوقف مؤقتاً", "${audioState.subtitle} · Paused")
                                else -> audioState.subtitle
                            },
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
                            imageVector = if (showSeekControls) Icons.Filled.Close else Icons.Filled.Stop,
                            contentDescription = tr(stringResource(R.string.cd_stop), "Stop"),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                if (showSeekControls) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = { onSeekBy(-10_000) },
                                enabled = !audioState.isBuffering,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("mini_audio_rewind_10_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Replay10,
                                    contentDescription = tr("ترجيع 10 ثوانٍ", "Rewind 10 seconds"),
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.size(4.dp))
                                Text(
                                    text = tr("-10ث", "-10s"),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.primary,
                                shape = CircleShape,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = !audioState.isBuffering, onClick = onTogglePause)
                                    .testTag("mini_audio_play_pause_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    when {
                                        audioState.isBuffering -> CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        audioState.isPlaying -> Icon(
                                            imageVector = Icons.Filled.Pause,
                                            contentDescription = tr(stringResource(R.string.cd_pause), "Pause"),
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(26.dp)
                                        )
                                        else -> Icon(
                                            imageVector = Icons.Filled.PlayArrow,
                                            contentDescription = tr(stringResource(R.string.cd_play), "Play"),
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                            }

                            TextButton(
                                onClick = { onSeekBy(10_000) },
                                enabled = !audioState.isBuffering,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("mini_audio_forward_10_button")
                            ) {
                                Text(
                                    text = tr("+10ث", "+10s"),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.size(4.dp))
                                Icon(
                                    imageVector = Icons.Filled.Forward10,
                                    contentDescription = tr("تقديم 10 ثوانٍ", "Forward 10 seconds"),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}

private fun formatAudioTime(ms: Int): String {
    val totalSec = ms.coerceAtLeast(0) / 1000
    val hours = totalSec / 3600
    val minutes = (totalSec % 3600) / 60
    val seconds = totalSec % 60
    return if (hours > 0) {
        String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
    }
}
