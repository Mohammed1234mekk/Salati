package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.auth.GitHubLogoVector
import com.example.auth.onGitHubSignInClicked
import com.example.auth.onGoogleSignInClicked
import com.example.data.ServerConfigDoc
import com.example.data.ServerConfigRepository
import com.example.data.SupportChatRepository
import com.example.data.SupportThreadDoc
import com.example.domain.model.AppLanguage
import com.example.ui.components.VerifiedAdminRoleTag
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.VerifiedBlue
import com.example.ui.theme.WarmGoldGlow
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class ChatMediaKind { NONE, IMAGE, VIDEO }

data class SupportChatMessage(
    val id: String,
    val senderId: String = "",
    val isFromUser: Boolean,
    val text: String,
    val mediaPath: String? = null,
    val mediaBase64: String? = null,
    val mediaFileName: String? = null,
    val mediaKind: ChatMediaKind = ChatMediaKind.NONE,
    val timestampMillis: Long = System.currentTimeMillis(),
    val isAdminReply: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactChatSheet(
    onDismiss: () -> Unit,
    verifiedAdminUids: Set<String> = emptySet(),
    verifiedAdminRoles: Map<String, String> = emptyMap(),
    isCurrentUserVerifiedAdmin: Boolean = false,
    currentUserAdminRole: String? = null
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    val credentialManager = remember { CredentialManager.create(context) }

    var currentUser by remember {
        mutableStateOf<FirebaseUser?>(
            runCatching { Firebase.auth.currentUser }.getOrNull()
        )
    }
    DisposableEffect(Unit) {
        val auth = runCatching { Firebase.auth }.getOrNull()
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth?.addAuthStateListener(listener)
        onDispose { auth?.removeAuthStateListener(listener) }
    }

    val repo = remember(context) {
        runCatching { SupportChatRepository(context) }.getOrNull()
    }
    val serverRepo = remember(context) {
        runCatching { ServerConfigRepository(context) }.getOrNull()
    }
    var serverConfig by remember { mutableStateOf(ServerConfigDoc()) }
    LaunchedEffect(serverRepo) {
        serverRepo?.observeConfig()
            ?.catch { }
            ?.collect { serverConfig = it }
    }
    var liveVerifiedAdminRoles by remember { mutableStateOf(verifiedAdminRoles) }
    var hasLiveBadgesEmission by remember { mutableStateOf(false) }
    LaunchedEffect(repo) {
        repo?.observeVerifiedAdminRoles()
            ?.catch { }
            ?.collect {
                liveVerifiedAdminRoles = it
                hasLiveBadgesEmission = true
            }
    }
    val activeVerifiedRoles = if (hasLiveBadgesEmission) liveVerifiedAdminRoles else verifiedAdminRoles
    val activeVerifiedUids = if (hasLiveBadgesEmission) activeVerifiedRoles.keys else verifiedAdminUids
    val isCloudMode = currentUser != null && repo != null

    val messages = remember { mutableStateListOf<SupportChatMessage>() }
    var conversations by remember { mutableStateOf<List<SupportThreadDoc>>(emptyList()) }
    var activeConversationId by remember { mutableStateOf<String?>(null) }
    val activeConversation = remember(conversations, activeConversationId) {
        conversations.firstOrNull { it.id == activeConversationId }
    }
    val isConversationClosed = activeConversation?.isClosed() == true

    var inputText by remember { mutableStateOf("") }
    var pendingMediaPath by remember { mutableStateOf<String?>(null) }
    var pendingMediaKind by remember { mutableStateOf(ChatMediaKind.NONE) }
    var isCopyingMedia by remember { mutableStateOf(false) }
    var isSending by remember { mutableStateOf(false) }
    var isSigningIn by remember { mutableStateOf(false) }
    var isGitHubSigningIn by remember { mutableStateOf(false) }
    var showAuthDialog by remember { mutableStateOf(false) }
    var statusError by remember { mutableStateOf<String?>(null) }

    var previewImagePath by remember { mutableStateOf<String?>(null) }
    var previewImageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewVideoPath by remember { mutableStateOf<String?>(null) }

    // Stream all conversations owned strictly by this user (most recent first)
    var syncedConversationIds by remember(currentUser?.uid) { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(currentUser?.uid, repo) {
        val uid = currentUser?.uid
        if (uid != null && repo != null) {
            repo.observeUserConversations(uid)
                .catch { }
                .collect { list ->
                    val currentIds = list.map { it.id }.toSet()
                    val curActive = activeConversationId
                    val wasDeletedRemotely = curActive != null &&
                        curActive in syncedConversationIds &&
                        curActive !in currentIds
                    syncedConversationIds = currentIds
                    conversations = list
                    if (curActive == null || wasDeletedRemotely) {
                        val openFirst = list.firstOrNull { !it.isClosed() }
                        activeConversationId = openFirst?.id ?: list.firstOrNull()?.id ?: repo.newConversationId(uid)
                    }
                }
        } else {
            syncedConversationIds = emptySet()
            conversations = emptyList()
            activeConversationId = null
        }
    }

    // Stream messages for the currently selected conversation ID
    LaunchedEffect(currentUser?.uid, activeConversationId, lang) {
        statusError = null
        val uid = currentUser?.uid
        val convId = activeConversationId
        if (uid != null && repo != null && !convId.isNullOrBlank()) {
            scope.launch { repo.markRepliesReadByUser(convId) }
            repo.observeThreadMessages(convId)
                .catch {
                    statusError = if (lang == AppLanguage.ENGLISH) {
                        "Unable to sync messages right now. Please try again."
                    } else {
                        "تعذّر مزامنة الرسائل حالياً، حاول مرة أخرى."
                    }
                }
                .collect { docs ->
                    val mapped = buildList {
                        if (docs.isEmpty()) {
                            add(welcomeBubble(lang))
                        } else {
                            docs.forEach { doc ->
                                val kind = enumValues<ChatMediaKind>()
                                    .firstOrNull { it.name == doc.mediaKind }
                                    ?: ChatMediaKind.NONE
                                val localFile = doc.mediaFileName?.let { name ->
                                    val candidate = File(context.filesDir, "support_media/$name")
                                    candidate.takeIf { it.exists() }?.absolutePath
                                }
                                add(
                                    SupportChatMessage(
                                        id = doc.id,
                                        senderId = doc.senderId,
                                        isFromUser = doc.senderRole != "ADMIN",
                                        isAdminReply = doc.senderRole == "ADMIN",
                                        text = doc.text,
                                        mediaPath = localFile,
                                        mediaBase64 = doc.mediaPreviewBase64,
                                        mediaFileName = doc.mediaFileName,
                                        mediaKind = kind,
                                        timestampMillis = doc.createdAt?.toDate()?.time
                                            ?: System.currentTimeMillis()
                                    )
                                )
                            }
                        }
                    }
                    messages.clear()
                    messages.addAll(mapped)
                    if (messages.isNotEmpty()) {
                        listState.scrollToItem(messages.lastIndex)
                    }
                    if (docs.any { it.senderRole == "ADMIN" }) {
                        repo.markRepliesReadByUser(convId)
                    }
                }
        } else {
            messages.clear()
            pendingMediaPath = null
            pendingMediaKind = ChatMediaKind.NONE
            inputText = ""
        }
    }

    // Zero-permission Google Play Policy compliant Photo/Video Picker
    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isCopyingMedia = true
            statusError = null
            val copied = copyUriToPrivateMedia(context, uri)
            isCopyingMedia = false
            if (copied != null) {
                pendingMediaPath = copied.first.absolutePath
                pendingMediaKind = copied.second
            } else {
                statusError = if (lang == AppLanguage.ENGLISH) {
                    "Could not attach this file."
                } else {
                    "تعذّر إرفاق هذا الملف."
                }
            }
        }
    }

    val sendMessage = {
        val trimmed = SupportChatRepository.sanitizeSupportText(inputText)
        val media = pendingMediaPath
        val kind = pendingMediaKind
        val uid = currentUser?.uid
        if (!isSending && !isConversationClosed && (trimmed.isNotEmpty() || media != null)) {
            statusError = null
            if (!isCloudMode || repo == null || uid == null) {
                statusError = if (lang == AppLanguage.ENGLISH) {
                    "Please sign in first to send a support message."
                } else {
                    "يجب تسجيل الدخول أولاً لإرسال رسالة للدعم الفني."
                }
            } else {
                isSending = true
                val targetConvId = activeConversationId ?: repo.newConversationId(uid)
                activeConversationId = targetConvId
                scope.launch {
                    val fileObj = media?.let { File(it) }
                    val b64 = if (kind == ChatMediaKind.IMAGE && fileObj != null && fileObj.exists()) {
                        SupportChatRepository.compressFileToBase64(fileObj)
                    } else {
                        null
                    }
                    val savedName = ProfileNameStore.getSavedName(context, uid)
                    val result = repo.sendUserMessage(
                        text = trimmed,
                        mediaKind = kind.name,
                        mediaPreviewBase64 = b64,
                        mediaFileName = fileObj?.name,
                        overrideName = savedName,
                        conversationId = targetConvId
                    )
                    isSending = false
                    result.onSuccess {
                        inputText = ""
                        pendingMediaPath = null
                        pendingMediaKind = ChatMediaKind.NONE
                    }.onFailure { err ->
                        statusError = err.localizedMessage ?: if (lang == AppLanguage.ENGLISH) {
                            "Failed to send message. Check your connection and try again."
                        } else {
                            "تعذّر إرسال الرسالة، تأكد من الاتصال وحاول مجدداً."
                        }
                    }
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .heightIn(min = 340.dp, max = 560.dp)
                .padding(bottom = 8.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.SupportAgent,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = tr("الدعم الفني", "Support"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (isCloudMode) {
                            Icon(
                                imageVector = Icons.Filled.CloudDone,
                                contentDescription = tr("متصل بالدعم المباشر", "Live support connected"),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    val convStatus = activeConversation?.effectiveStatus()
                    val waitingForReplyHeader = isCloudMode && !isConversationClosed &&
                        messages.any { it.isFromUser } &&
                        messages.lastOrNull()?.isFromUser == true
                    Text(
                        text = when {
                            !isCloudMode -> tr(
                                "يتطلب تسجيل الدخول للتواصل مع الدعم الفني",
                                "Sign-in required to contact support"
                            )
                            isConversationClosed -> tr(
                                "الحالة: مغلقة · يمكنك فتح محادثة جديدة",
                                "Status: Closed · Start a new conversation"
                            )
                            isSending -> tr("جارٍ إرسال رسالتك...", "Sending your message...")
                            waitingForReplyHeader || convStatus == SupportThreadDoc.STATUS_WAITING -> tr(
                                "الحالة: بانتظار رد فريق الدعم...",
                                "Status: Waiting for support reply..."
                            )
                            convStatus == SupportThreadDoc.STATUS_REPLIED -> tr(
                                "الحالة: تم الرد من فريق الدعم",
                                "Status: Replied by support"
                            )
                            else -> tr(
                                "محادثة مباشرة ومستقلة مع فريق الدعم الفني",
                                "Private live chat with support team"
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            isConversationClosed -> MaterialTheme.colorScheme.error
                            waitingForReplyHeader || isSending -> WarmGoldGlow
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("contact_chat_close")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = tr("إغلاق", "Close")
                    )
                }
            }

            AnimatedVisibility(visible = statusError != null) {
                Text(
                    text = statusError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (!serverConfig.supportEnabled) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("contact_support_paused_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = tr("رسائل المساعدة متوقفة مؤقتاً", "Support chat is paused"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = tr(
                                    "تم إيقاف استقبال الرسائل مؤقتاً من لوحة الإدارة. يُرجى المحاولة لاحقاً.",
                                    "Support messaging is temporarily paused by the admin. Please try again shortly."
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else if (!isCloudMode) {
                // Hard sign-in gate: nobody can send help messages without Google Sign-In
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                                RoundedCornerShape(22.dp)
                            )
                            .testTag("contact_sign_in_gate_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                            Text(
                                text = tr("تسجيل الدخول مطلوب", "Sign in required"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = tr(
                                    "يجب تسجيل الدخول بالبريد الإلكتروني وكلمة المرور أو بحساب Google لإرسال رسالة للمساعدة وإرفاق الصور أو الفيديوهات واستقبال رد الإدارة.",
                                    "Please sign in with email & password or Google to send a help message, attach photos or videos, and receive support replies."
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                lineHeight = 22.sp
                            )
                            statusError?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = {
                                    statusError = null
                                    showAuthDialog = true
                                },
                                enabled = !isSigningIn,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("contact_email_signin_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Login,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = tr("تسجيل الدخول أو إنشاء حساب", "Sign in or create account"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            androidx.compose.material3.OutlinedButton(
                                onClick = {
                                    if (!isSigningIn) {
                                        isSigningIn = true
                                        statusError = null
                                        onGoogleSignInClicked(
                                            context = context,
                                            credentialManager = credentialManager,
                                            scope = scope,
                                            onAuthSuccess = { isSigningIn = false },
                                            onAuthError = { msg ->
                                                isSigningIn = false
                                                statusError = msg
                                            },
                                            onAuthCancelled = { isSigningIn = false }
                                        )
                                    }
                                },
                                enabled = !isSigningIn,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("contact_google_signin_button")
                            ) {
                                if (isSigningIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Text(
                                        text = tr("المتابعة بحساب Google", "Continue with Google"),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            androidx.compose.material3.OutlinedButton(
                                onClick = {
                                    if (!isSigningIn && !isGitHubSigningIn) {
                                        isGitHubSigningIn = true
                                        statusError = null
                                        onGitHubSignInClicked(
                                            context = context,
                                            scope = scope,
                                            isEnglish = lang == AppLanguage.ENGLISH,
                                            onAuthSuccess = { isGitHubSigningIn = false },
                                            onAuthError = { msg ->
                                                isGitHubSigningIn = false
                                                statusError = msg
                                            },
                                            onAuthCancelled = { isGitHubSigningIn = false }
                                        )
                                    }
                                },
                                enabled = !isSigningIn && !isGitHubSigningIn,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("contact_github_signin_button")
                            ) {
                                if (isGitHubSigningIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Icon(
                                        imageVector = GitHubLogoVector,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = tr("المتابعة بحساب GitHub", "Continue with GitHub"),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            } else {

            // Multi-conversation selector strip + New Conversation button
            if (isCloudMode && currentUser != null && repo != null) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "new_conversation_chip") {
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(50.dp),
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(50.dp))
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                    RoundedCornerShape(50.dp)
                                )
                                .clickable {
                                    activeConversationId = repo.newConversationId(currentUser!!.uid)
                                    messages.clear()
                                    pendingMediaPath = null
                                    pendingMediaKind = ChatMediaKind.NONE
                                    inputText = ""
                                }
                                .testTag("contact_new_conversation_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = tr("محادثة جديدة", "New chat"),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    items(conversations, key = { it.id }) { conv ->
                        val isSelected = conv.id == activeConversationId
                        val convClosed = conv.isClosed()
                        val badgeColor = when {
                            convClosed -> MaterialTheme.colorScheme.error
                            conv.effectiveUnreadUserCount() > 0 -> Color(0xFFE53935)
                            else -> MaterialTheme.colorScheme.primary
                        }
                        Surface(
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(50.dp),
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(50.dp))
                                .border(
                                    width = if (isSelected) 1.2.dp else 0.6.dp,
                                    color = if (isSelected) badgeColor else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(50.dp)
                                )
                                .clickable { activeConversationId = conv.id }
                                .testTag("contact_conv_chip_${conv.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(badgeColor)
                                )
                                Text(
                                    text = conv.lastMessage.take(16).ifBlank { tr("محادثة", "Chat") } +
                                        if (convClosed) tr(" (مغلقة)", " (Closed)") else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }

            // Messages list
            val isWaitingForAdminReply = !isConversationClosed && messages.any { it.isFromUser } &&
                messages.lastOrNull()?.isFromUser == true
            LaunchedEffect(messages.size, isSending, isWaitingForAdminReply) {
                val extra = (if (isWaitingForAdminReply || isSending) 1 else 0)
                val targetIndex = (messages.size + extra - 1).coerceAtLeast(0)
                if (messages.isNotEmpty() || isSending) {
                    runCatching { listState.animateScrollToItem(targetIndex) }
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    val isSenderVerified = when {
                        msg.isAdminReply -> msg.senderId.isNotBlank() && msg.senderId in activeVerifiedUids
                        msg.isFromUser -> isCurrentUserVerifiedAdmin ||
                            (msg.senderId.isNotBlank() && msg.senderId in activeVerifiedUids)
                        else -> false
                    }
                    val senderRole = when {
                        msg.isAdminReply -> activeVerifiedRoles[msg.senderId]
                        msg.isFromUser -> currentUserAdminRole ?: activeVerifiedRoles[msg.senderId]
                        else -> null
                    }
                    ChatBubble(
                        message = msg,
                        isSenderVerified = isSenderVerified,
                        senderRole = senderRole,
                        userDisplayName = currentUser?.displayName?.takeIf { it.isNotBlank() }
                            ?: tr("أنت", "You"),
                        onOpenImagePath = { previewImagePath = it },
                        onOpenImageBitmap = { previewImageBitmap = it },
                        onOpenVideo = { previewVideoPath = it }
                    )
                }
                if (isSending) {
                    item(key = "sending_status_bubble") {
                        SendingStatusBubble()
                    }
                } else if (isWaitingForAdminReply) {
                    item(key = "waiting_for_admin_indicator") {
                        WaitingForAdminBubble()
                    }
                }
            }

            // Pending media preview strip
            AnimatedVisibility(visible = pendingMediaPath != null || isCopyingMedia) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isCopyingMedia) {
                            Text(
                                text = tr("جارٍ تجهيز الملف...", "Preparing attachment..."),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                        } else if (pendingMediaPath != null) {
                            val p = pendingMediaPath!!
                            if (pendingMediaKind == ChatMediaKind.IMAGE) {
                                AsyncImage(
                                    model = File(p),
                                    contentDescription = tr("صورة مرفقة", "Attached image"),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            } else {
                                VideoThumbnailBox(
                                    path = p,
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (pendingMediaKind == ChatMediaKind.VIDEO) {
                                        tr("فيديو جاهز للإرسال", "Video ready to send")
                                    } else {
                                        tr("صورة جاهزة للإرسال", "Image ready to send")
                                    },
                                    style = MaterialTheme.typography.labelLarge
                                )
                                if (pendingMediaKind == ChatMediaKind.VIDEO && isCloudMode) {
                                    Text(
                                        text = tr(
                                            "سيصل اسم الفيديو للإدارة ويظل محفوظاً على جهازك",
                                            "Filename is sent to support; playback stays local"
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    pendingMediaPath = null
                                    pendingMediaKind = ChatMediaKind.NONE
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = tr("إزالة المرفق", "Remove attachment")
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (isConversationClosed && currentUser != null && repo != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("contact_conversation_closed_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = tr(
                                    "تم إنهاء هذه المحادثة من قِبل فريق الدعم الفني. يمكنك بدء محادثة جديدة للتواصل.",
                                    "This conversation was closed by support. Start a new conversation to message us."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                    Button(
                        onClick = {
                            activeConversationId = repo.newConversationId(currentUser!!.uid)
                            messages.clear()
                            pendingMediaPath = null
                            pendingMediaKind = ChatMediaKind.NONE
                            inputText = ""
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("contact_start_new_after_close_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = tr("بدء محادثة جديدة", "Start New Conversation"),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                // Composer bar
                val canSend = !isSending && (
                    SupportChatRepository.sanitizeSupportText(inputText).isNotEmpty() ||
                        pendingMediaPath != null
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            mediaPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        enabled = !isSending,
                        modifier = Modifier.testTag("contact_attach_media_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddPhotoAlternate,
                            contentDescription = tr("رفع صورة أو فيديو", "Attach photo or video"),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { next ->
                            if (next.length <= 1000) {
                                inputText = if (next.isNotEmpty() &&
                                    SupportChatRepository.sanitizeSupportText(next).isEmpty()
                                ) {
                                    ""
                                } else {
                                    next
                                }
                            }
                        },
                        placeholder = {
                            Text(
                                text = tr("اكتب رسالتك هنا...", "Write your message..."),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        enabled = !isSending,
                        maxLines = 3,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("contact_message_input")
                    )

                    Spacer(Modifier.width(6.dp))

                    Surface(
                        color = if (canSend) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(enabled = canSend) { sendMessage() }
                            .testTag("contact_send_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isSending) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = tr("إرسال", "Send"),
                                    tint = if (canSend) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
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

    // Full-screen image preview dialog (local file or cloud bitmap)
    if (previewImagePath != null || previewImageBitmap != null) {
        Dialog(
            onDismissRequest = {
                previewImagePath = null
                previewImageBitmap = null
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .clickable {
                        previewImagePath = null
                        previewImageBitmap = null
                    }
            ) {
                val bmp = previewImageBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = tr("معاينة الصورة", "Image preview"),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    )
                } else {
                    AsyncImage(
                        model = File(previewImagePath!!),
                        contentDescription = tr("معاينة الصورة", "Image preview"),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    )
                }
                IconButton(
                    onClick = {
                        previewImagePath = null
                        previewImageBitmap = null
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(18.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = tr("إغلاق", "Close"),
                        tint = Color.White
                    )
                }
            }
        }
    }

    // In-app video preview dialog
    previewVideoPath?.let { vidPath ->
        Dialog(
            onDismissRequest = { previewVideoPath = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            val controller = MediaController(ctx)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            setVideoPath(vidPath)
                            setOnPreparedListener { start() }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center)
                )
                IconButton(
                    onClick = { previewVideoPath = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(18.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = tr("إغلاق", "Close"),
                        tint = Color.White
                    )
                }
            }
        }
    }

    if (showAuthDialog) {
        SalatiAuthDialog(
            credentialManager = credentialManager,
            isEnglish = lang == AppLanguage.ENGLISH,
            onDismiss = { showAuthDialog = false },
            onAuthSuccess = { showAuthDialog = false }
        )
    }
}

@Composable
private fun ChatBubble(
    message: SupportChatMessage,
    isSenderVerified: Boolean,
    senderRole: String? = null,
    userDisplayName: String,
    onOpenImagePath: (String) -> Unit,
    onOpenImageBitmap: (Bitmap) -> Unit,
    onOpenVideo: (String) -> Unit
) {
    val lang = LocalAppLanguage.current
    val timeFormatter = remember(lang) {
        SimpleDateFormat("h:mm a", if (lang == AppLanguage.ENGLISH) Locale.ENGLISH else Locale("ar"))
    }
    val decodedBitmap = remember(message.mediaBase64) {
        message.mediaBase64?.takeIf { it.isNotBlank() }?.let {
            SupportChatRepository.decodeBase64Bitmap(it)
        }
    }
    val bubbleColor = if (message.isFromUser) {
        MaterialTheme.colorScheme.primary
    } else if (message.isAdminReply) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = if (message.isFromUser) {
        MaterialTheme.colorScheme.onPrimary
    } else if (message.isAdminReply) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isFromUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = bubbleColor,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (message.isFromUser) 18.dp else 4.dp,
                bottomEnd = if (message.isFromUser) 4.dp else 18.dp
            ),
            modifier = Modifier.widthIn(max = 278.dp)
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (message.isAdminReply) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = tr("رد إدارة صلاتي", "Salati Support"),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (isSenderVerified) {
                            VerifiedAdminRoleTag(
                                role = senderRole ?: "ADMIN",
                                size = 14.dp,
                                testTag = "chat_admin_verified_badge_${message.id}"
                            )
                        }
                    }
                } else if (message.isFromUser && isSenderVerified) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = userDisplayName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = contentColor.copy(alpha = 0.92f)
                        )
                        VerifiedAdminRoleTag(
                            role = senderRole ?: "ADMIN",
                            onDarkBubble = true,
                            size = 13.dp,
                            testTag = "chat_user_verified_badge_${message.id}"
                        )
                    }
                }

                val localFile = message.mediaPath?.let { File(it) }?.takeIf { it.exists() }
                if (message.mediaKind == ChatMediaKind.IMAGE) {
                    if (localFile != null) {
                        AsyncImage(
                            model = localFile,
                            contentDescription = tr("صورة مرفقة", "Attached photo"),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenImagePath(localFile.absolutePath) }
                        )
                    } else if (decodedBitmap != null) {
                        Image(
                            bitmap = decodedBitmap.asImageBitmap(),
                            contentDescription = tr("صورة مرفقة", "Attached photo"),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenImageBitmap(decodedBitmap) }
                        )
                    }
                } else if (message.mediaKind == ChatMediaKind.VIDEO) {
                    if (localFile != null) {
                        VideoThumbnailBox(
                            path = localFile.absolutePath,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenVideo(localFile.absolutePath) }
                        )
                    } else {
                        Surface(
                            color = Color.Black.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Videocam,
                                    contentDescription = tr("فيديو مرفق", "Attached video"),
                                    tint = contentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = message.mediaFileName ?: tr("فيديو مرفق", "Attached video"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = contentColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (message.text.isNotBlank()) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor,
                        lineHeight = 20.sp
                    )
                }

                Text(
                    text = timeFormatter.format(Date(message.timestampMillis)),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = contentColor.copy(alpha = 0.72f),
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}

@Composable
private fun SendingStatusBubble() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("contact_sending_indicator"),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            shape = RoundedCornerShape(16.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = tr("جارٍ إرسال رسالتك...", "Sending your message..."),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun WaitingForAdminBubble() {
    val infiniteTransition = rememberInfiniteTransition(label = "supportWaitingDots")
    val dot1 by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot1"
    )
    val dot2 by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, delayMillis = 200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot2"
    )
    val dot3 by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, delayMillis = 400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot3"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("contact_waiting_for_admin_indicator"),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier
                .size(28.dp)
                .border(1.dp, WarmGoldGlow.copy(alpha = 0.45f), CircleShape)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = null,
                    tint = WarmGoldGlow,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp),
            modifier = Modifier
                .widthIn(max = 278.dp)
                .border(
                    1.dp,
                    WarmGoldGlow.copy(alpha = 0.35f),
                    RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp)
                )
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = tr("في انتظار رد إدارة صلاتي", "Waiting for Salati Support"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        listOf(dot1, dot2, dot3).forEach { alpha ->
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(WarmGoldGlow.copy(alpha = alpha))
                            )
                        }
                    }
                }
                Text(
                    text = tr(
                        "تم استلام رسالتك وسيصلك الرد هنا مباشرة.",
                        "Your message was received. A reply will appear here live."
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun VideoThumbnailBox(
    path: String,
    modifier: Modifier = Modifier
) {
    val thumb by produceState<Bitmap?>(initialValue = null, path) {
        value = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(path)
                retriever.getFrameAtTime(0)
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    Box(
        modifier = modifier.background(Color(0xFF0E2A22)),
        contentAlignment = Alignment.Center
    ) {
        if (thumb != null) {
            Image(
                bitmap = thumb!!.asImageBitmap(),
                contentDescription = tr("فيديو مرفق", "Attached video"),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
            )
        } else {
            Icon(
                imageVector = Icons.Filled.Videocam,
                contentDescription = tr("فيديو مرفق", "Attached video"),
                tint = WarmGoldGlow.copy(alpha = 0.65f),
                modifier = Modifier.size(30.dp)
            )
        }

        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.58f),
            modifier = Modifier
                .size(36.dp)
                .border(1.dp, WarmGoldGlow.copy(alpha = 0.7f), CircleShape)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = tr("تشغيل الفيديو", "Play video"),
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

private fun welcomeBubble(lang: AppLanguage): SupportChatMessage = SupportChatMessage(
    id = "welcome",
    isFromUser = false,
    text = if (lang == AppLanguage.ENGLISH) {
        "Welcome to Salati Support. Write your message or attach a photo/video and we'll reply right here."
    } else {
        "أهلاً بك في دعم صلاتي. اكتب رسالتك أو ارفع صورة أو فيديو وسيصلك الرد مباشرة هنا."
    },
    timestampMillis = System.currentTimeMillis()
)

private suspend fun copyUriToPrivateMedia(context: Context, uri: Uri): Pair<File, ChatMediaKind>? =
    withContext(Dispatchers.IO) {
        try {
            val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
            val isVideo = mime.startsWith("video/")
            val ext = when {
                mime.contains("mp4") -> "mp4"
                mime.contains("webm") -> "webm"
                mime.contains("png") -> "png"
                mime.contains("webp") -> "webp"
                isVideo -> "mp4"
                else -> "jpg"
            }
            val dir = File(context.filesDir, "support_media").apply { if (!exists()) mkdirs() }
            val outFile = File(dir, "msg_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null

            val kind = if (isVideo) ChatMediaKind.VIDEO else ChatMediaKind.IMAGE
            outFile to kind
        } catch (_: Exception) {
            null
        }
    }
