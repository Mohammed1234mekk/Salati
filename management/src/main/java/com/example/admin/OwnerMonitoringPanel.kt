package com.example.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.AdminMemberDoc
import com.example.data.AdminRequestDoc
import com.example.data.PasswordResetRequestDoc
import com.example.data.PresenceDoc
import com.example.data.PresenceMonitoringRepository
import com.example.data.SecurityAuditLogDoc
import com.example.data.UserDirectoryDoc
import com.example.ui.theme.AdminBronze
import com.example.ui.theme.ManagerSilver
import com.example.ui.theme.OwnerGold
import com.example.ui.theme.SuccessJade
import com.example.ui.theme.VerifiedBlue
import com.example.ui.theme.WarmGoldGlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch

private data class AdminMonitorItem(
    val key: String,
    val isPrimaryOwner: Boolean,
    val role: String = AdminMemberDoc.ROLE_ADMIN,
    val displayName: String,
    val email: String,
    val phone: String,
    val photoUrl: String?,
    val suspended: Boolean,
    val requestUserId: String?,
    val effectiveUid: String?,
    val presence: PresenceDoc?,
    val isOnline: Boolean
)

private data class UserMonitorItem(
    val uid: String,
    val displayName: String,
    val email: String,
    val phone: String,
    val photoUrl: String?,
    val firstSignInMs: Long?,
    val lastSignInMs: Long?,
    val presence: PresenceDoc?,
    val isOnline: Boolean
)

/**
 * Owner-only "مراقبة النظام" (System Monitoring) dashboard inside the standalone Admin App.
 * Double-gated: rendered ONLY when `isPrimaryOwner == true` AND every backing collection
 * (`adminPresence`, `userPresence`, `userDirectory`, `admins`, `adminRequests`) is enforced
 * server-side by `isPrimaryOwner()` inside Firestore Security Rules.
 */
@Composable
fun OwnerMonitoringPanel(
    cloudAdmins: List<AdminMemberDoc>,
    allRequests: List<AdminRequestDoc>,
    ownerEmail: String,
    ownerDisplayName: String,
    ownerPhone: String,
    ownerPhotoUrl: String?,
    ownerUid: String = "",
    isPrimaryOwner: Boolean = false,
    isActionBusy: Boolean,
    actionError: String?,
    initialSubTab: Int = 0,
    onApproveRequest: (AdminRequestDoc, String) -> Unit,
    onRejectRequest: (AdminRequestDoc) -> Unit,
    onToggleAdminSuspended: (email: String, suspended: Boolean, requestUserId: String?) -> Unit,
    onChangeAdminRole: (email: String, newRole: String, uid: String?) -> Unit = { _, _, _ -> },
    onRevokeAdmin: (email: String, reassignToUid: String?, reassignToName: String?) -> Unit = { _, _, _ -> },
    onDeleteRequest: (AdminRequestDoc) -> Unit = {},
    loadOpenThreadsCount: suspend (String?) -> Int = { 0 },
    passwordResetRequests: List<PasswordResetRequestDoc> = emptyList(),
    securityAuditLogs: List<SecurityAuditLogDoc> = emptyList(),
    isResetBusy: Boolean = false,
    resetErrorMsg: String? = null,
    onApprovePasswordReset: (PasswordResetRequestDoc) -> Unit = {},
    onRejectPasswordReset: (PasswordResetRequestDoc, String) -> Unit = { _, _ -> },
    onAddApprovedEmail: (displayName: String, email: String, phone: String, role: String) -> Unit = { _, _, _, _ -> },
    onEditApprovedEmail: (oldEmail: String, newEmail: String, displayName: String, phone: String, role: String?) -> Unit = { _, _, _, _, _ -> },
    onDeleteApprovedEmail: (email: String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val monitoringRepo = remember(context) {
        runCatching { PresenceMonitoringRepository(context) }.getOrNull()
    }

    var subTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab) }
    var adminPresenceList by remember { mutableStateOf<List<PresenceDoc>>(emptyList()) }
    var userPresenceList by remember { mutableStateOf<List<PresenceDoc>>(emptyList()) }
    var userDirectoryList by remember { mutableStateOf<List<UserDirectoryDoc>>(emptyList()) }
    var monitoringError by remember { mutableStateOf<String?>(null) }

    // Periodic UI tick every 10s so Online/Offline durations and >95s stale detection stay live
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    LaunchedEffect(monitoringRepo) {
        monitoringRepo?.observeAdminPresence()
            ?.catch { monitoringError = it.localizedMessage }
            ?.collect { adminPresenceList = it }
    }
    LaunchedEffect(monitoringRepo) {
        monitoringRepo?.observeUserPresence()
            ?.catch { monitoringError = it.localizedMessage }
            ?.collect { userPresenceList = it }
    }
    LaunchedEffect(monitoringRepo) {
        monitoringRepo?.observeUserDirectory()
            ?.catch { monitoringError = it.localizedMessage }
            ?.collect { userDirectoryList = it }
    }

    val adminPresenceByEmail = remember(adminPresenceList) {
        adminPresenceList.associateBy { it.email.trim().lowercase() }
    }
    val reqByEmail = remember(allRequests) {
        allRequests.associateBy { it.email.trim().lowercase() }
    }

    val adminItems = remember(
        cloudAdmins,
        adminPresenceByEmail,
        reqByEmail,
        nowMillis,
        ownerEmail,
        ownerDisplayName,
        ownerPhone,
        ownerPhotoUrl
    ) {
        val ownerEmailKey = com.example.data.SupportChatRepository.PRIMARY_OWNER_EMAIL.trim().lowercase()
        val ownerPresence = adminPresenceByEmail[ownerEmailKey]
        val ownerItem = AdminMonitorItem(
            key = "owner_$ownerEmailKey",
            isPrimaryOwner = true,
            role = "OWNER",
            displayName = if (isPrimaryOwner) {
                ownerDisplayName.ifBlank { ownerPresence?.displayName ?: "المالك الأساسي" }
            } else {
                ownerPresence?.displayName?.takeIf { it.isNotBlank() } ?: "المالك الأساسي"
            },
            email = ownerEmailKey,
            phone = if (isPrimaryOwner) ownerPhone.ifBlank { ownerPresence?.phone.orEmpty() } else ownerPresence?.phone.orEmpty(),
            photoUrl = if (isPrimaryOwner) {
                ownerPhotoUrl?.takeIf { it.isNotBlank() } ?: ownerPresence?.photoUrl
            } else {
                ownerPresence?.photoUrl
            },
            suspended = false,
            requestUserId = null,
            effectiveUid = if (isPrimaryOwner) ownerUid.takeIf { it.isNotBlank() } else ownerPresence?.userId?.takeIf { it.isNotBlank() },
            presence = ownerPresence,
            isOnline = PresenceMonitoringRepository.isEffectivelyOnline(ownerPresence, nowMillis)
        )
        val coItems = cloudAdmins.map { doc ->
            val p = adminPresenceByEmail[doc.email.trim().lowercase()]
            val req = reqByEmail[doc.email.trim().lowercase()]
            val resolvedUid = doc.activatedUid.takeIf { it.isNotBlank() }
                ?: req?.userId?.takeIf { it.isNotBlank() }
                ?: p?.userId?.takeIf { it.isNotBlank() }
            AdminMonitorItem(
                key = doc.email,
                isPrimaryOwner = false,
                role = doc.effectiveRole(),
                displayName = doc.displayName.ifBlank { p?.displayName ?: doc.email.substringBefore("@") },
                email = doc.email,
                phone = doc.phone.ifBlank { p?.phone.orEmpty() },
                photoUrl = doc.photoUrl?.takeIf { it.isNotBlank() } ?: p?.photoUrl,
                suspended = doc.suspended,
                requestUserId = req?.userId,
                effectiveUid = resolvedUid,
                presence = p,
                isOnline = !doc.suspended && PresenceMonitoringRepository.isEffectivelyOnline(p, nowMillis)
            )
        }
        (listOf(ownerItem) + coItems).sortedWith(
            compareByDescending<AdminMonitorItem> { it.isOnline }
                .thenByDescending { it.isPrimaryOwner }
                .thenBy { it.suspended }
                .thenByDescending { it.presence?.lastSeenAt?.toDate()?.time ?: 0L }
        )
    }

    val userPresenceByUid = remember(userPresenceList) {
        userPresenceList.associateBy { it.userId.ifBlank { it.id } }
    }
    val userItems = remember(userDirectoryList, userPresenceByUid, nowMillis) {
        val allUids = (userDirectoryList.map { it.userId.ifBlank { it.id } } + userPresenceByUid.keys).toSet()
        val dirMap = userDirectoryList.associateBy { it.userId.ifBlank { it.id } }
        allUids.map { uid ->
            val d = dirMap[uid]
            val p = userPresenceByUid[uid]
            UserMonitorItem(
                uid = uid,
                displayName = d?.displayName?.takeIf { it.isNotBlank() }
                    ?: p?.displayName?.takeIf { it.isNotBlank() }
                    ?: d?.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                    ?: "مستخدم صلاتي",
                email = d?.email?.takeIf { it.isNotBlank() } ?: p?.email.orEmpty(),
                phone = d?.phone?.takeIf { it.isNotBlank() } ?: p?.phone.orEmpty(),
                photoUrl = d?.photoUrl?.takeIf { it.isNotBlank() } ?: p?.photoUrl,
                firstSignInMs = d?.firstSignInAt?.toDate()?.time ?: d?.createdAt?.toDate()?.time,
                lastSignInMs = d?.lastSignInAt?.toDate()?.time ?: p?.lastSeenAt?.toDate()?.time,
                presence = p,
                isOnline = PresenceMonitoringRepository.isEffectivelyOnline(p, nowMillis)
            )
        }.sortedWith(
            compareByDescending<UserMonitorItem> { it.isOnline }
                .thenByDescending { it.presence?.lastSeenAt?.toDate()?.time ?: it.lastSignInMs ?: 0L }
        )
    }

    val totalApprovedAdmins = adminItems.count { !it.suspended }
    val onlineAdminsCount = adminItems.count { it.isOnline }
    val offlineAdminsCount = adminItems.count { !it.isOnline && !it.suspended }
    val pendingRequestsCount = allRequests.count { it.status == "PENDING" }
    val pendingResetCount = passwordResetRequests.count {
        it.effectiveStatus(nowMillis) == PasswordResetRequestDoc.STATUS_PENDING
    }
    val suspendedAdminsCount = cloudAdmins.count { it.suspended }

    val startOfToday = remember(nowMillis / 60_000L) {
        PresenceMonitoringRepository.startOfTodayMillis(nowMillis)
    }
    val startOfWeek = remember(nowMillis / 60_000L) {
        PresenceMonitoringRepository.startOfWeekMillis(nowMillis)
    }
    val totalUsersCount = userItems.size
    val signedInUsersCount = userItems.count { it.presence?.signedIn == true }
    val onlineUsersCount = userItems.count { it.isOnline }
    val offlineUsersCount = (totalUsersCount - onlineUsersCount).coerceAtLeast(0)
    val newTodayCount = userItems.count { (it.firstSignInMs ?: 0L) >= startOfToday }
    val newWeekCount = userItems.count { (it.firstSignInMs ?: 0L) >= startOfWeek }

    var selectedAdminDetail by remember { mutableStateOf<AdminMonitorItem?>(null) }
    var revokeCandidate by remember { mutableStateOf<AdminRevokeCandidate?>(null) }
    var selectedUserDetail by remember { mutableStateOf<UserMonitorItem?>(null) }
    var requestFilter by remember { mutableStateOf("ALL") }
    var userSearchQuery by remember { mutableStateOf("") }

    val reassignTargets = remember(adminItems) {
        adminItems
            .filter { !it.suspended && !it.effectiveUid.isNullOrBlank() }
            .map {
                AdminReassignTarget(
                    uid = it.effectiveUid.orEmpty(),
                    displayName = it.displayName,
                    email = it.email,
                    isPrimaryOwner = it.isPrimaryOwner
                )
            }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Dedicated Owner-only sub-navigation
        ScrollableTabRow(
            selectedTabIndex = subTab,
            edgePadding = 8.dp,
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ) {
            Tab(
                selected = subTab == 0,
                onClick = { subTab = 0 },
                text = { Text("الأدمن", maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.testTag("monitor_subtab_admins")
            )
            Tab(
                selected = subTab == 1,
                onClick = { subTab = 1 },
                text = {
                    Text(
                        text = if (pendingRequestsCount > 0) "الطلبات ($pendingRequestsCount)" else "الطلبات",
                        maxLines = 1,
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                modifier = Modifier.testTag("monitor_subtab_requests")
            )
            Tab(
                selected = subTab == 2,
                onClick = { subTab = 2 },
                text = { Text("المستخدمون ($totalUsersCount)", maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.testTag("monitor_subtab_users")
            )
            Tab(
                selected = subTab == 3,
                onClick = { subTab = 3 },
                text = {
                    Text(
                        text = if (pendingResetCount > 0) "المرور ($pendingResetCount)" else "المرور",
                        maxLines = 1,
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                modifier = Modifier.testTag("monitor_subtab_password_resets")
            )
            Tab(
                selected = subTab == 4,
                onClick = { subTab = 4 },
                text = {
                    Text(
                        text = "الإيميلات (${cloudAdmins.size})",
                        maxLines = 1,
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                modifier = Modifier.testTag("monitor_subtab_admin_emails")
            )
            Tab(
                selected = subTab == 5,
                onClick = { subTab = 5 },
                text = {
                    Text(
                        text = "مواقيت الصلاة والهجري",
                        maxLines = 1,
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                modifier = Modifier.testTag("monitor_subtab_prayer_dates")
            )
        }

        val combinedErr = actionError ?: monitoringError
        if (combinedErr != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = combinedErr,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        when (subTab) {
            0 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    SectionHeading("إحصائيات الأدمن المباشرة", Icons.Filled.AdminPanelSettings)
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MonitorStatCard(
                                label = "الأدمن المعتمدون",
                                value = totalApprovedAdmins.toString(),
                                accent = WarmGoldGlow,
                                modifier = Modifier.weight(1f)
                            )
                            MonitorStatCard(
                                label = "Online الآن",
                                value = onlineAdminsCount.toString(),
                                accent = SuccessJade,
                                modifier = Modifier.weight(1f)
                            )
                            MonitorStatCard(
                                label = "Offline",
                                value = offlineAdminsCount.toString(),
                                accent = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MonitorStatCard(
                                label = "طلبات معلقة",
                                value = pendingRequestsCount.toString(),
                                accent = WarmGoldGlow,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { subTab = 1 }
                            )
                            MonitorStatCard(
                                label = "حسابات موقوفة",
                                value = suspendedAdminsCount.toString(),
                                accent = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        SectionHeading("ملخص التطبيق الأصلي", Icons.Filled.Group)
                        TextButton(onClick = { subTab = 2 }) {
                            Text("عرض الكل")
                        }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MonitorStatCard("المسجلون", totalUsersCount.toString(), VerifiedBlue, Modifier.weight(1f))
                            MonitorStatCard("مسجل دخول", signedInUsersCount.toString(), WarmGoldGlow, Modifier.weight(1f))
                            MonitorStatCard("Online", onlineUsersCount.toString(), SuccessJade, Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MonitorStatCard("Offline", offlineUsersCount.toString(), MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
                            MonitorStatCard("جدد اليوم", newTodayCount.toString(), SuccessJade, Modifier.weight(1f))
                            MonitorStatCard("هذا الأسبوع", newWeekCount.toString(), VerifiedBlue, Modifier.weight(1f))
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(4.dp))
                    SectionHeading("إدارة الأدمن (المتصلون أولاً)", Icons.Filled.Verified)
                }

                items(adminItems, key = { it.key }) { item ->
                    AdminPresenceCard(
                        item = item,
                        nowMillis = nowMillis,
                        isActionBusy = isActionBusy,
                        onClick = { selectedAdminDetail = item },
                        onRevokeClick = if (isPrimaryOwner && !item.isPrimaryOwner) {
                            {
                                revokeCandidate = AdminRevokeCandidate(
                                    email = item.email,
                                    displayName = item.displayName,
                                    uid = item.effectiveUid
                                )
                            }
                        } else null
                    )
                }

                item {
                    Text(
                        text = "ملاحظة: يعتمد مؤشر Online على نبضات حضور نشطة وموقّتة من الخادم (كل 30 ثانية) مع مراقبة الشبكة ودورة حياة التطبيق، ويتحول إلى Offline تلقائياً عند انقطاع الإشارة لأكثر من 95 ثانية.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }

            1 -> {
                val filteredRequests = remember(allRequests, requestFilter) {
                    if (requestFilter == "ALL") allRequests
                    else allRequests.filter { it.status.equals(requestFilter, ignoreCase = true) }
                }
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val filters = listOf(
                            "ALL" to "الكل (${allRequests.size})",
                            "PENDING" to "معلقة ($pendingRequestsCount)",
                            "APPROVED" to "مقبولة (${allRequests.count { it.status == "APPROVED" }})",
                            "REJECTED" to "مرفوضة (${allRequests.count { it.status == "REJECTED" }})",
                            "SUSPENDED" to "موقوفة (${allRequests.count { it.status == "SUSPENDED" }})"
                        )
                        filters.forEach { (key, label) ->
                            FilterChip(
                                selected = requestFilter == key,
                                onClick = { requestFilter = key },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.testTag("request_filter_$key")
                            )
                        }
                    }

                    if (filteredRequests.isEmpty()) {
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
                                    imageVector = Icons.Filled.HowToReg,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = "لا توجد طلبات ضمن هذا التصنيف",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredRequests, key = { it.userId }) { req ->
                                ApprovalRequestCard(
                                    req = req,
                                    isPrimaryOwner = isPrimaryOwner,
                                    isBusy = isActionBusy,
                                    onApprove = { role -> onApproveRequest(req, role) },
                                    onReject = { onRejectRequest(req) },
                                    onSuspend = {
                                        onToggleAdminSuspended(req.email, true, req.userId)
                                    },
                                    onReactivate = {
                                        onToggleAdminSuspended(req.email, false, req.userId)
                                    },
                                    onDelete = {
                                        if (req.status.equals("APPROVED", ignoreCase = true) ||
                                            req.status.equals("SUSPENDED", ignoreCase = true)
                                        ) {
                                            revokeCandidate = AdminRevokeCandidate(
                                                email = req.email,
                                                displayName = req.displayName.ifBlank { req.email.substringBefore("@") },
                                                uid = req.userId
                                            )
                                        } else {
                                            onDeleteRequest(req)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            2 -> {
                val query = userSearchQuery.trim().lowercase()
                val filteredUsers = remember(userItems, query) {
                    if (query.isEmpty()) userItems
                    else userItems.filter { u ->
                        u.displayName.lowercase().contains(query) ||
                            u.email.lowercase().contains(query) ||
                            u.phone.lowercase().contains(query)
                    }
                }
                Column(modifier = Modifier.fillMaxSize()) {
                    OutlinedTextField(
                        value = userSearchQuery,
                        onValueChange = { userSearchQuery = it },
                        placeholder = { Text("ابحث بالاسم أو البريد أو رقم الهاتف...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (userSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { userSearchQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "مسح البحث")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("monitor_users_search_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MonitorStatCard("الإجمالي", totalUsersCount.toString(), VerifiedBlue, Modifier.weight(1f))
                        MonitorStatCard("Online", onlineUsersCount.toString(), SuccessJade, Modifier.weight(1f))
                        MonitorStatCard("Offline", offlineUsersCount.toString(), MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
                        MonitorStatCard("اليوم", newTodayCount.toString(), WarmGoldGlow, Modifier.weight(1f))
                    }

                    Spacer(Modifier.height(8.dp))

                    if (filteredUsers.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (query.isEmpty()) "لا يوجد مستخدمون مسجلون في التطبيق الأصلي بعد."
                                else "لا توجد نتائج مطابقة للبحث.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filteredUsers, key = { it.uid }) { user ->
                                UserDirectoryCard(
                                    item = user,
                                    nowMillis = nowMillis,
                                    onClick = { selectedUserDetail = user }
                                )
                            }
                        }
                    }
                }
            }
            3 -> OwnerPasswordResetPanel(
                requests = passwordResetRequests,
                auditLogs = securityAuditLogs,
                cloudAdmins = cloudAdmins,
                allAdminRequests = allRequests,
                isBusy = isResetBusy,
                errorMsg = resetErrorMsg,
                onApprove = onApprovePasswordReset,
                onReject = onRejectPasswordReset,
                modifier = Modifier.weight(1f)
            )
            4 -> OwnerAdminEmailsPanel(
                cloudAdmins = cloudAdmins,
                isActionBusy = isActionBusy,
                isPrimaryOwner = isPrimaryOwner,
                onAddEmail = onAddApprovedEmail,
                onEditEmail = onEditApprovedEmail,
                onDeleteEmail = { email ->
                    val match = cloudAdmins.firstOrNull { it.email.equals(email, ignoreCase = true) }
                    val resolvedUid = match?.activatedUid?.takeIf { it.isNotBlank() }
                        ?: reqByEmail[email.trim().lowercase()]?.userId
                    revokeCandidate = AdminRevokeCandidate(
                        email = email,
                        displayName = match?.displayName?.ifBlank { email.substringBefore("@") }
                            ?: email.substringBefore("@"),
                        uid = resolvedUid
                    )
                },
                onToggleSuspended = { email, suspended ->
                    onToggleAdminSuspended(email, suspended, reqByEmail[email.trim().lowercase()]?.userId)
                },
                modifier = Modifier.weight(1f)
            )
            5 -> OwnerPrayerAndDatePanel(
                modifier = Modifier.weight(1f)
            )
        }
    }

    selectedAdminDetail?.let { detail ->
        val fresh = adminItems.firstOrNull { it.key == detail.key } ?: detail
        AlertDialog(
            onDismissRequest = { selectedAdminDetail = null },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AvatarWithPresence(
                        photoUrl = fresh.photoUrl,
                        isOnline = fresh.isOnline,
                        sizeDp = 44
                    )
                    Column {
                        Text(fresh.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = when {
                                fresh.isPrimaryOwner -> "المالك الأساسي (Owner)"
                                fresh.suspended -> "حساب موقوف (Suspended)"
                                fresh.role == AdminMemberDoc.ROLE_MANAGER && fresh.isOnline -> "مدير · متصل الآن"
                                fresh.role == AdminMemberDoc.ROLE_MANAGER -> "مدير · غير متصل"
                                fresh.isOnline -> "مشرف · متصل الآن"
                                else -> "مشرف · غير متصل"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                fresh.suspended -> MaterialTheme.colorScheme.error
                                fresh.isOnline -> SuccessJade
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailRow("البريد الإلكتروني", fresh.email)
                    DetailRow("رقم الهاتف", fresh.phone.ifBlank { "غير مسجل" })
                    DetailRow(
                        "الصلاحية",
                        when {
                            fresh.isPrimaryOwner -> "المالك الأساسي"
                            fresh.role == AdminMemberDoc.ROLE_MANAGER -> "مدير"
                            else -> "مشرف (عادي)"
                        }
                    )
                    HorizontalDivider()
                    val onlineSinceMs = fresh.presence?.onlineSince?.toDate()?.time
                    val offlineSinceMs = fresh.presence?.offlineSince?.toDate()?.time
                    val lastSeenMs = fresh.presence?.lastSeenAt?.toDate()?.time
                    val lastActiveMs = fresh.presence?.lastActiveAt?.toDate()?.time
                    DetailRow(
                        "حالة الاتصال",
                        if (fresh.isOnline) "Online (متصل)" else "Offline (غير متصل)"
                    )
                    if (fresh.isOnline && onlineSinceMs != null) {
                        DetailRow("متصل منذ", "${PresenceMonitoringRepository.formatDurationAr(nowMillis - onlineSinceMs)} (${PresenceMonitoringRepository.formatDateTimeAr(onlineSinceMs)})")
                    } else if (offlineSinceMs != null) {
                        DetailRow("غير متصل منذ", "${PresenceMonitoringRepository.formatDurationAr(nowMillis - offlineSinceMs)} (${PresenceMonitoringRepository.formatDateTimeAr(offlineSinceMs)})")
                    }
                    DetailRow("آخر ظهور", PresenceMonitoringRepository.formatLastSeenAr(lastSeenMs, nowMillis))
                    DetailRow("آخر نشاط", PresenceMonitoringRepository.formatDateTimeAr(lastActiveMs))

                    if (isPrimaryOwner && !fresh.isPrimaryOwner) {
                        HorizontalDivider()
                        val targetRole = if (fresh.role == AdminMemberDoc.ROLE_MANAGER) {
                            AdminMemberDoc.ROLE_ADMIN
                        } else {
                            AdminMemberDoc.ROLE_MANAGER
                        }
                        OutlinedButton(
                            onClick = {
                                onChangeAdminRole(fresh.email, targetRole, fresh.effectiveUid)
                                selectedAdminDetail = null
                            },
                            enabled = !isActionBusy,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_detail_toggle_role_button")
                        ) {
                            Text(
                                text = if (targetRole == AdminMemberDoc.ROLE_MANAGER) {
                                    "ترقية إلى مدير"
                                } else {
                                    "تحويل إلى مشرف عادي"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedAdminDetail = null }) { Text("إغلاق") }
            },
            confirmButton = {
                if (isPrimaryOwner && !fresh.isPrimaryOwner) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                onToggleAdminSuspended(fresh.email, !fresh.suspended, fresh.requestUserId)
                                selectedAdminDetail = null
                            },
                            enabled = !isActionBusy,
                            modifier = Modifier.testTag("admin_detail_toggle_suspend_button")
                        ) {
                            Icon(
                                imageVector = if (fresh.suspended) Icons.Filled.CheckCircle else Icons.Filled.Block,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (fresh.suspended) "إعادة تفعيل" else "إيقاف مؤقت")
                        }
                        Button(
                            onClick = {
                                selectedAdminDetail = null
                                revokeCandidate = AdminRevokeCandidate(
                                    email = fresh.email,
                                    displayName = fresh.displayName,
                                    uid = fresh.effectiveUid
                                )
                            },
                            enabled = !isActionBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.testTag("admin_detail_revoke_button")
                        ) {
                            Icon(Icons.Filled.PersonRemove, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إلغاء الأدمن")
                        }
                    }
                }
            }
        )
    }

    revokeCandidate?.let { target ->
        RevokeAdminConfirmationDialog(
            candidate = target,
            reassignTargets = reassignTargets,
            isBusy = isActionBusy,
            loadOpenThreadsCount = loadOpenThreadsCount,
            onConfirm = { email, reassignToUid, reassignToName ->
                onRevokeAdmin(email, reassignToUid, reassignToName)
                revokeCandidate = null
            },
            onDismiss = { revokeCandidate = null }
        )
    }

    selectedUserDetail?.let { detail ->
        val fresh = userItems.firstOrNull { it.uid == detail.uid } ?: detail
        AlertDialog(
            onDismissRequest = { selectedUserDetail = null },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AvatarWithPresence(
                        photoUrl = fresh.photoUrl,
                        isOnline = fresh.isOnline,
                        sizeDp = 44
                    )
                    Column {
                        Text(fresh.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (fresh.isOnline) "متصل الآن (Online)" else "غير متصل (Offline)",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (fresh.isOnline) SuccessJade else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailRow("البريد الإلكتروني", fresh.email.ifBlank { "غير متوفر" })
                    DetailRow("رقم الهاتف", fresh.phone.ifBlank { "غير متوفر" })
                    HorizontalDivider()
                    DetailRow("آخر ظهور", PresenceMonitoringRepository.formatLastSeenAr(fresh.presence?.lastSeenAt?.toDate()?.time, nowMillis))
                    DetailRow("آخر نشاط", PresenceMonitoringRepository.formatDateTimeAr(fresh.presence?.lastActiveAt?.toDate()?.time))
                    DetailRow("تاريخ أول تسجيل دخول", PresenceMonitoringRepository.formatDateTimeAr(fresh.firstSignInMs))
                    DetailRow("تاريخ آخر تسجيل دخول", PresenceMonitoringRepository.formatDateTimeAr(fresh.lastSignInMs))
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedUserDetail = null }) { Text("إغلاق") }
            }
        )
    }
}

@Composable
private fun SectionHeading(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = WarmGoldGlow, modifier = Modifier.size(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun MonitorStatCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accent.copy(alpha = 0.12f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AvatarWithPresence(
    photoUrl: String?,
    isOnline: Boolean,
    sizeDp: Int = 46
) {
    Box(modifier = Modifier.size(sizeDp.dp)) {
        if (!photoUrl.isNullOrBlank()) {
            AsyncImage(
                model = photoUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            )
        } else {
            Icon(
                imageVector = Icons.Filled.AccountCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .size(13.dp)
                .align(Alignment.BottomEnd)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .padding(2.dp)
                .clip(CircleShape)
                .background(if (isOnline) SuccessJade else Color.Gray)
        )
    }
}

@Composable
private fun AdminPresenceCard(
    item: AdminMonitorItem,
    nowMillis: Long,
    isActionBusy: Boolean = false,
    onClick: () -> Unit,
    onRevokeClick: (() -> Unit)? = null
) {
    val onlineSinceMs = item.presence?.onlineSince?.toDate()?.time
    val offlineSinceMs = item.presence?.offlineSince?.toDate()?.time
    val lastSeenMs = item.presence?.lastSeenAt?.toDate()?.time
    val statusBorderColor = when {
        item.suspended -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
        item.isOnline -> SuccessJade.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, statusBorderColor, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("monitor_admin_card_${item.email}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AvatarWithPresence(photoUrl = item.photoUrl, isOnline = item.isOnline)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (item.suspended) {
                        Surface(
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(50.dp)
                        ) {
                            Text(
                                text = "موقوف",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    } else {
                        val badgeText = when {
                            item.isPrimaryOwner -> "المالك"
                            item.role == AdminMemberDoc.ROLE_MANAGER -> "مدير"
                            else -> "مشرف"
                        }
                        val badgeRole = when {
                            item.isPrimaryOwner -> "OWNER"
                            item.role == AdminMemberDoc.ROLE_MANAGER -> "MANAGER"
                            else -> "ADMIN"
                        }
                        com.example.ui.components.MetallicRolePill(
                            label = badgeText,
                            role = badgeRole,
                            horizontalPadding = 8.dp,
                            verticalPadding = 2.dp
                        )
                    }
                }
                Text(
                    text = item.email,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.phone.isNotBlank()) {
                    Text(
                        text = item.phone,
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmGoldGlow
                    )
                }
                Text(
                    text = when {
                        item.suspended -> "الحساب موقوف حالياً"
                        item.isOnline && onlineSinceMs != null ->
                            "متصل منذ ${PresenceMonitoringRepository.formatDurationAr(nowMillis - onlineSinceMs)}"
                        offlineSinceMs != null ->
                            "غير متصل منذ ${PresenceMonitoringRepository.formatDurationAr(nowMillis - offlineSinceMs)}"
                        lastSeenMs != null ->
                            "آخر ظهور: ${PresenceMonitoringRepository.formatLastSeenAr(lastSeenMs, nowMillis)}"
                        else -> "لم يسجل اتصالاً بعد"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        item.suspended -> MaterialTheme.colorScheme.error
                        item.isOnline -> SuccessJade
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            if (onRevokeClick != null) {
                OutlinedButton(
                    onClick = onRevokeClick,
                    enabled = !isActionBusy,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("admin_card_revoke_${item.email}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PersonRemove,
                        contentDescription = "إلغاء الأدمن",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "إلغاء الأدمن",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ApprovalRequestCard(
    req: AdminRequestDoc,
    isPrimaryOwner: Boolean = false,
    isBusy: Boolean,
    onApprove: (role: String) -> Unit,
    onReject: () -> Unit,
    onSuspend: () -> Unit,
    onReactivate: () -> Unit,
    onDelete: () -> Unit = {}
) {
    val status = req.status.uppercase()
    val (statusLabel, statusColor) = when (status) {
        "PENDING" -> "قيد المراجعة" to WarmGoldGlow
        "APPROVED" -> "مقبول" to SuccessJade
        "REJECTED" -> "مرفوض" to MaterialTheme.colorScheme.error
        "SUSPENDED" -> "موقوف" to MaterialTheme.colorScheme.error
        else -> status to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .testTag("monitor_request_card_${req.userId}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AvatarWithPresence(photoUrl = req.photoUrl, isOnline = false, sizeDp = 42)
                Column(modifier = Modifier.weight(1f)) {
                    Text(req.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = req.email,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (req.phone.isNotBlank()) {
                        Text(req.phone, style = MaterialTheme.typography.labelSmall, color = SuccessJade)
                    }
                }
                Surface(
                    color = statusColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(50.dp)
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = "تاريخ الطلب: ${PresenceMonitoringRepository.formatDateTimeAr(req.createdAt?.toDate()?.time)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (status) {
                    "PENDING" -> {
                        if (isPrimaryOwner) {
                            Button(
                                onClick = { onApprove(AdminMemberDoc.ROLE_ADMIN) },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("monitor_approve_${req.userId}")
                            ) {
                                Text("قبول مشرف", fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onApprove(AdminMemberDoc.ROLE_MANAGER) },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("monitor_approve_manager_${req.userId}")
                            ) {
                                Text("قبول مدير", color = ManagerSilver, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        } else {
                            Button(
                                onClick = { onApprove(AdminMemberDoc.ROLE_ADMIN) },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("monitor_approve_${req.userId}")
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("قبول كمشرف", fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onReject,
                                enabled = !isBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("monitor_reject_${req.userId}")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("رفض", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    "REJECTED" -> if (isPrimaryOwner) {
                        Button(
                            onClick = { onApprove(AdminMemberDoc.ROLE_ADMIN) },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("monitor_approve_${req.userId}")
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("قبول مشرف", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onApprove(AdminMemberDoc.ROLE_MANAGER) },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("monitor_approve_manager_${req.userId}")
                        ) {
                            Text("قبول مدير", color = ManagerSilver, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                    "APPROVED" -> if (isPrimaryOwner) {
                        OutlinedButton(
                            onClick = onSuspend,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("monitor_suspend_${req.userId}")
                        ) {
                            Icon(Icons.Filled.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إيقاف مؤقت", color = MaterialTheme.colorScheme.error, maxLines = 1)
                        }
                        Button(
                            onClick = onDelete,
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("monitor_delete_${req.userId}")
                        ) {
                            Icon(Icons.Filled.PersonRemove, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إزالة الأدمن", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                    "SUSPENDED" -> if (isPrimaryOwner) {
                        Button(
                            onClick = onReactivate,
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = SuccessJade),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("monitor_reactivate_${req.userId}")
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إعادة تفعيل", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onDelete,
                            enabled = !isBusy,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("monitor_delete_${req.userId}")
                        ) {
                            Icon(Icons.Filled.PersonRemove, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إزالة نهائية", maxLines = 1)
                        }
                    }
                }
            }
            if (isPrimaryOwner && status == "PENDING") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onReject,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("monitor_reject_${req.userId}")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("رفض", color = MaterialTheme.colorScheme.error)
                    }
                    OutlinedButton(
                        onClick = onDelete,
                        enabled = !isBusy,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("monitor_delete_${req.userId}")
                    ) {
                        Icon(Icons.Filled.PersonRemove, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("حذف الطلب", maxLines = 1)
                    }
                }
            } else if (isPrimaryOwner && status == "REJECTED") {
                OutlinedButton(
                    onClick = onDelete,
                    enabled = !isBusy,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("monitor_delete_${req.userId}")
                ) {
                    Icon(Icons.Filled.PersonRemove, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("حذف الطلب", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun UserDirectoryCard(
    item: UserMonitorItem,
    nowMillis: Long,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (item.isOnline) SuccessJade.copy(alpha = 0.4f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .testTag("monitor_user_card_${item.uid}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AvatarWithPresence(photoUrl = item.photoUrl, isOnline = item.isOnline, sizeDp = 42)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.email.isNotBlank()) {
                    Text(
                        text = item.email,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (item.phone.isNotBlank()) {
                    Text(item.phone, style = MaterialTheme.typography.labelSmall, color = WarmGoldGlow)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (item.isOnline) "Online · الآن"
                        else "آخر ظهور: ${PresenceMonitoringRepository.formatLastSeenAr(item.presence?.lastSeenAt?.toDate()?.time, nowMillis)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.isOnline) SuccessJade else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (!item.isOnline && item.presence?.signedIn != true) {
                Icon(
                    imageVector = Icons.Filled.PersonOff,
                    contentDescription = "سجّل الخروج",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
