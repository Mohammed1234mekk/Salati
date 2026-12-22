package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.annotation.Keep
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Keep
@IgnoreExtraProperties
data class PresenceDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val state: String = "offline",
    val connected: Boolean = false,
    val signedIn: Boolean = false,
    val displayName: String = "",
    val email: String = "",
    val phone: String = "",
    val photoUrl: String? = null,
    val onlineSince: Timestamp? = null,
    val offlineSince: Timestamp? = null,
    val lastSeenAt: Timestamp? = null,
    val lastActiveAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserDirectoryDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val phone: String = "",
    val photoUrl: String? = null,
    val firstSignInAt: Timestamp? = null,
    val lastSignInAt: Timestamp? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

enum class PresenceScope(val collectionName: String) {
    USER("userPresence"),
    ADMIN("adminPresence")
}

/**
 * Manages live online/offline presence using Cloud Firestore server timestamps,
 * periodic foreground heartbeats, Android lifecycle observers, and network state callbacks.
 *
 * All reads of other users' presence/directory documents are strictly locked to the
 * Primary Owner inside Firestore Security Rules.
 */
class PresenceMonitoringRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun safePhotoUrl(user: FirebaseUser): String {
        val raw = user.photoUrl?.toString()?.trim().orEmpty()
        return if (raw.startsWith("https://") && raw.length <= 500) raw else ""
    }

    private fun safePhone(raw: String): String {
        val cleaned = raw.trim().replace(Regex("\\s+"), " ")
        return if (cleaned.matches(Regex("^\\+?[0-9\\s\\-]{7,24}$"))) cleaned else ""
    }

    private fun safeName(user: FirebaseUser, overrideName: String = ""): String {
        return (overrideName.trim().takeIf { it.isNotBlank() }
            ?: user.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: "مستخدم صلاتي").take(100)
    }

    suspend fun upsertUserDirectory(
        user: FirebaseUser,
        overrideName: String = "",
        phone: String = "",
        markSignIn: Boolean = false
    ) {
        try {
            val ref = db.collection(USER_DIRECTORY_COLLECTION).document(user.uid)
            val snap = ref.get().await()
            val name = safeName(user, overrideName)
            val email = user.email?.trim().orEmpty().take(160)
            val cleanPhone = safePhone(phone)
            val photo = safePhotoUrl(user)

            if (!snap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to user.uid,
                    "displayName" to name,
                    "email" to email,
                    "phone" to cleanPhone,
                    "photoUrl" to photo,
                    "firstSignInAt" to FieldValue.serverTimestamp(),
                    "lastSignInAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to name,
                    "email" to email,
                    "phone" to cleanPhone.ifBlank { snap.getString("phone").orEmpty() },
                    "photoUrl" to photo.ifBlank { snap.getString("photoUrl").orEmpty() },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (markSignIn) {
                    updates["lastSignInAt"] = FieldValue.serverTimestamp()
                }
                ref.update(updates).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Presence/directory sync must never block app navigation
        }
    }

    suspend fun setOnline(
        scope: PresenceScope,
        user: FirebaseUser,
        overrideName: String = "",
        phone: String = "",
        isTransitionFromOffline: Boolean = false,
        recordActivity: Boolean = true
    ) {
        try {
            val ref = db.collection(scope.collectionName).document(user.uid)
            val payload = mutableMapOf<String, Any>(
                "userId" to user.uid,
                "state" to "online",
                "connected" to true,
                "signedIn" to true,
                "displayName" to safeName(user, overrideName),
                "email" to user.email?.trim().orEmpty().take(160),
                "phone" to safePhone(phone),
                "photoUrl" to safePhotoUrl(user),
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isTransitionFromOffline) {
                payload["onlineSince"] = FieldValue.serverTimestamp()
            }
            if (recordActivity) {
                payload["lastActiveAt"] = FieldValue.serverTimestamp()
            }
            ref.set(payload, SetOptions.merge()).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Ignore transient network errors; next heartbeat retries automatically
        }
    }

    suspend fun setOffline(
        scope: PresenceScope,
        user: FirebaseUser,
        signedIn: Boolean,
        connected: Boolean = true,
        overrideName: String = "",
        phone: String = ""
    ) {
        try {
            val ref = db.collection(scope.collectionName).document(user.uid)
            val payload = mapOf<String, Any>(
                "userId" to user.uid,
                "state" to "offline",
                "connected" to connected,
                "signedIn" to signedIn,
                "displayName" to safeName(user, overrideName),
                "email" to user.email?.trim().orEmpty().take(160),
                "phone" to safePhone(phone),
                "photoUrl" to safePhotoUrl(user),
                "offlineSince" to FieldValue.serverTimestamp(),
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload, SetOptions.merge()).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Heartbeat staleness threshold automatically marks offline server-side view
        }
    }

    fun observeAdminPresence(): Flow<List<PresenceDoc>> = observePresenceCollection(PresenceScope.ADMIN.collectionName)

    fun observeUserPresence(): Flow<List<PresenceDoc>> = observePresenceCollection(PresenceScope.USER.collectionName)

    private fun observePresenceCollection(path: String): Flow<List<PresenceDoc>> = flow {
        val uid = auth.currentUser?.uid ?: throw IllegalStateException("Owner sign-in required")
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        doc.toObject(
                            PresenceDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(
                            error as? Exception ?: Exception(error),
                            OperationType.LIST,
                            path
                        )
                    }
                    throw error
                }
        )
    }

    fun observeUserDirectory(): Flow<List<UserDirectoryDoc>> = flow {
        val uid = auth.currentUser?.uid ?: throw IllegalStateException("Owner sign-in required")
        emitAll(
            db.collection(USER_DIRECTORY_COLLECTION)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        doc.toObject(
                            UserDirectoryDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(
                            error as? Exception ?: Exception(error),
                            OperationType.LIST,
                            USER_DIRECTORY_COLLECTION
                        )
                    }
                    throw error
                }
        )
    }

    companion object {
        const val USER_DIRECTORY_COLLECTION = "userDirectory"
        const val HEARTBEAT_INTERVAL_MS = 30_000L
        /**
         * A session is only counted as strictly Online if state == "online", connected == true,
         * AND its server-stamped lastSeenAt heartbeat arrived within the last 95 seconds.
         */
        const val ONLINE_STALE_THRESHOLD_MS = 95_000L

        fun isNetworkAvailable(context: Context): Boolean {
            return try {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    ?: return true
                val net = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(net) ?: return false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            } catch (_: Exception) {
                true
            }
        }

        fun isEffectivelyOnline(
            presence: PresenceDoc?,
            nowMillis: Long = System.currentTimeMillis()
        ): Boolean {
            if (presence == null) return false
            if (presence.state != "online" || !presence.connected || !presence.signedIn) return false
            val lastSeen = presence.lastSeenAt?.toDate()?.time ?: return false
            return (nowMillis - lastSeen) <= ONLINE_STALE_THRESHOLD_MS
        }

        fun formatDurationAr(durationMillis: Long): String {
            val totalSeconds = (durationMillis / 1000L).coerceAtLeast(0L)
            val minutes = totalSeconds / 60L
            val hours = minutes / 60L
            val days = hours / 24L
            return when {
                totalSeconds < 45L -> "أقل من دقيقة"
                minutes < 60L -> "$minutes د"
                hours < 24L -> {
                    val remMin = minutes % 60L
                    if (remMin > 0) "$hours س و$remMin د" else "$hours س"
                }
                else -> {
                    val remHours = hours % 24L
                    if (remHours > 0) "$days يوم و$remHours س" else "$days يوم"
                }
            }
        }

        fun formatLastSeenAr(timestampMs: Long?, nowMillis: Long = System.currentTimeMillis()): String {
            if (timestampMs == null || timestampMs <= 0L) return "غير متاح"
            val diff = (nowMillis - timestampMs).coerceAtLeast(0L)
            return if (diff < 45_000L) "الآن" else "منذ ${formatDurationAr(diff)}"
        }

        fun formatDateTimeAr(timestampMs: Long?): String {
            if (timestampMs == null || timestampMs <= 0L) return "—"
            val fmt = SimpleDateFormat("d MMM yyyy · h:mm a", Locale("ar"))
            return fmt.format(Date(timestampMs))
        }

        fun startOfTodayMillis(nowMillis: Long = System.currentTimeMillis()): Long {
            val cal = Calendar.getInstance()
            cal.timeInMillis = nowMillis
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            return cal.timeInMillis
        }

        fun startOfWeekMillis(nowMillis: Long = System.currentTimeMillis()): Long {
            return nowMillis - 7L * 24L * 60L * 60L * 1000L
        }

        fun markOfflineBeforeSignOut(
            context: Context,
            scope: PresenceScope,
            coroutineScope: CoroutineScope,
            user: FirebaseUser?,
            overrideName: String = "",
            phone: String = "",
            onFinished: () -> Unit
        ) {
            if (user == null) {
                onFinished()
                return
            }
            val repo = runCatching { PresenceMonitoringRepository(context) }.getOrNull()
            if (repo == null) {
                onFinished()
                return
            }
            coroutineScope.launch {
                repo.setOffline(
                    scope = scope,
                    user = user,
                    signedIn = false,
                    connected = isNetworkAvailable(context),
                    overrideName = overrideName,
                    phone = phone
                )
                onFinished()
            }
        }
    }
}

/**
 * Lifecycle-aware presence tracker composable. Attach once at the root of the User App
 * ([PresenceScope.USER]) and once at the root of the Admin App ([PresenceScope.ADMIN]).
 */
@Composable
fun TrackPresenceEffect(
    scope: PresenceScope,
    user: FirebaseUser?,
    overrideName: String = "",
    phone: String = ""
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val repo = remember(context) { runCatching { PresenceMonitoringRepository(context) }.getOrNull() }
    val bgScope = remember { CoroutineScope(Dispatchers.IO) }

    // Record sign-in & initial user directory entry whenever the signed-in UID changes
    LaunchedEffect(user?.uid, repo, overrideName, phone) {
        val activeUser = user ?: return@LaunchedEffect
        val activeRepo = repo ?: return@LaunchedEffect
        if (scope == PresenceScope.USER) {
            activeRepo.upsertUserDirectory(
                user = activeUser,
                overrideName = overrideName,
                phone = phone,
                markSignIn = true
            )
        }
        val connected = PresenceMonitoringRepository.isNetworkAvailable(context)
        if (connected) {
            activeRepo.setOnline(
                scope = scope,
                user = activeUser,
                overrideName = overrideName,
                phone = phone,
                isTransitionFromOffline = true,
                recordActivity = true
            )
        }
    }

    // Periodic 30s heartbeat while foreground & signed in
    LaunchedEffect(user?.uid, repo, overrideName, phone) {
        val activeUser = user ?: return@LaunchedEffect
        val activeRepo = repo ?: return@LaunchedEffect
        while (true) {
            delay(PresenceMonitoringRepository.HEARTBEAT_INTERVAL_MS)
            val isStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            if (isStarted && PresenceMonitoringRepository.isNetworkAvailable(context)) {
                activeRepo.setOnline(
                    scope = scope,
                    user = activeUser,
                    overrideName = overrideName,
                    phone = phone,
                    isTransitionFromOffline = false,
                    recordActivity = false
                )
            }
        }
    }

    // Lifecycle & network transitions (app open / close / internet drop / internet restore)
    DisposableEffect(user?.uid, repo, lifecycleOwner, overrideName, phone) {
        val activeUser = user
        val activeRepo = repo
        if (activeUser == null || activeRepo == null) {
            return@DisposableEffect onDispose { }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> {
                    if (PresenceMonitoringRepository.isNetworkAvailable(context)) {
                        bgScope.launch {
                            activeRepo.setOnline(
                                scope = scope,
                                user = activeUser,
                                overrideName = overrideName,
                                phone = phone,
                                isTransitionFromOffline = event == Lifecycle.Event.ON_START,
                                recordActivity = true
                            )
                        }
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    bgScope.launch {
                        activeRepo.setOffline(
                            scope = scope,
                            user = activeUser,
                            signedIn = true,
                            connected = PresenceMonitoringRepository.isNetworkAvailable(context),
                            overrideName = overrideName,
                            phone = phone
                        )
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    bgScope.launch {
                        activeRepo.setOnline(
                            scope = scope,
                            user = activeUser,
                            overrideName = overrideName,
                            phone = phone,
                            isTransitionFromOffline = true,
                            recordActivity = true
                        )
                    }
                }
            }

            override fun onLost(network: Network) {
                bgScope.launch {
                    activeRepo.setOffline(
                        scope = scope,
                        user = activeUser,
                        signedIn = true,
                        connected = false,
                        overrideName = overrideName,
                        phone = phone
                    )
                }
            }
        }
        val registered = try {
            cm?.registerNetworkCallback(NetworkRequest.Builder().build(), networkCallback)
            true
        } catch (_: Exception) {
            false
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (registered) {
                runCatching { cm?.unregisterNetworkCallback(networkCallback) }
            }
        }
    }
}
