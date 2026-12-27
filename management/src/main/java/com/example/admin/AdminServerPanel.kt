package com.example.admin

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.ServerConfigDoc
import com.example.data.ServerConfigRepository
import com.example.data.VersionComparator
import com.example.ui.theme.SuccessJade
import com.example.ui.theme.WarmGoldGlow
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/**
 * Live Server Control Center ("السيرفر") inside «إدارة صلاتي».
 * Controls real-time Firestore status, forum/support switches, maintenance mode,
 * and instant broadcast banners pushed straight to the main Salati app.
 */
@Composable
fun AdminServerPanel(
    serverRepository: ServerConfigRepository?,
    threadsCount: Int,
    unreadCount: Int,
    forumPostsCount: Int,
    onRequestOwnerSignIn: () -> Unit = {},
    onChangePin: (() -> Unit)? = null,
    isPrimaryOwner: Boolean = false,
    onOpenPrayerAndDateControl: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val isCloudConnected = serverRepository != null

    var currentConfig by remember { mutableStateOf(ServerConfigDoc()) }
    var broadcastInput by remember { mutableStateOf("") }
    var maintenanceMsgInput by remember { mutableStateOf("") }
    var minAppVersionInput by remember { mutableStateOf("") }
    var minMgmtVersionInput by remember { mutableStateOf("") }
    var forceUpdateMsgInput by remember { mutableStateOf("") }
    var forceUpdateUrlInput by remember { mutableStateOf("") }
    var versionFieldsInitialized by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var isPinging by remember { mutableStateOf(false) }
    var lastPingMs by remember { mutableStateOf<Long?>(null) }
    var feedbackError by remember { mutableStateOf<String?>(null) }
    var feedbackSuccess by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(serverRepository) {
        if (serverRepository == null) return@LaunchedEffect
        serverRepository.observeConfig()
            .catch { feedbackError = it.localizedMessage ?: "تعذّر الاتصال بحالة السيرفر" }
            .collect { cfg ->
                currentConfig = cfg
                if (broadcastInput.isBlank() && cfg.broadcastMessage.isNotBlank()) {
                    broadcastInput = cfg.broadcastMessage
                }
                val effMaintMsg = cfg.effectiveMaintenanceMessage()
                if (maintenanceMsgInput.isBlank() && effMaintMsg.isNotBlank()) {
                    maintenanceMsgInput = effMaintMsg
                }
                if (!versionFieldsInitialized) {
                    minAppVersionInput = cfg.minAppVersionName
                    minMgmtVersionInput = cfg.minManagementVersionName
                    forceUpdateMsgInput = cfg.forceUpdateMessage
                    forceUpdateUrlInput = cfg.forceUpdateUrl
                    versionFieldsInitialized = true
                }
            }
    }

    val isMaintenanceOn = currentConfig.isGlobalMaintenanceActive()

    val statusColor by animateColorAsState(
        targetValue = when {
            !isCloudConnected -> WarmGoldGlow
            isMaintenanceOn -> MaterialTheme.colorScheme.error
            else -> SuccessJade
        },
        label = "serverStatusColor"
    )

    val saveConfig: (ServerConfigDoc, String) -> Unit = { nextCfg, okMsg ->
        if (serverRepository != null && !isSaving) {
            isSaving = true
            feedbackError = null
            feedbackSuccess = null
            scope.launch {
                serverRepository.updateConfig(
                    isMaintenanceMode = nextCfg.isMaintenanceMode,
                    maintenanceMessage = nextCfg.maintenanceMessage,
                    forumEnabled = nextCfg.forumEnabled,
                    supportEnabled = nextCfg.supportEnabled,
                    broadcastMessage = nextCfg.broadcastMessage,
                    maintenanceV2Enabled = nextCfg.maintenanceV2Enabled,
                    maintenanceV2Message = nextCfg.maintenanceV2Message,
                    minAppVersionCode = nextCfg.minAppVersionCode,
                    minManagementVersionCode = nextCfg.minManagementVersionCode,
                    minAppVersionName = nextCfg.minAppVersionName,
                    minManagementVersionName = nextCfg.minManagementVersionName,
                    forceUpdateMessage = nextCfg.forceUpdateMessage,
                    forceUpdateUrl = nextCfg.forceUpdateUrl
                ).onSuccess {
                    currentConfig = nextCfg
                    feedbackSuccess = okMsg
                }.onFailure {
                    feedbackError = it.localizedMessage ?: "تعذّر حفظ إعدادات السيرفر"
                }
                isSaving = false
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Live Server Status Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.2.dp, statusColor.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = statusColor.copy(alpha = 0.16f),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = when {
                                        !isCloudConnected -> Icons.Filled.CloudOff
                                        isMaintenanceOn -> Icons.Filled.Warning
                                        else -> Icons.Filled.CloudDone
                                    },
                                    contentDescription = null,
                                    tint = statusColor,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                                Text(
                                    text = when {
                                        !isCloudConnected -> "وضع محلي (السيرفر غير مربوط)"
                                        isMaintenanceOn -> "وضع الصيانة مُفعّل (جميع الإصدارات)"
                                        else -> "السيرفر السحابي يعمل مباشرة"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = when {
                                    !isCloudConnected -> "سجّل دخولك لتصل رسائل جميع المستخدمين ومنشورات المنتدى لحظياً"
                                    lastPingMs != null -> "مزامنة فورية مفعّلة · زمن الاستجابة: ${lastPingMs} ms"
                                    else -> "المزامنة اللحظية نشطة بين التطبيق الأصلي وإدارة صلاتي"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (!isCloudConnected) {
                        Button(
                            onClick = onRequestOwnerSignIn,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("server_connect_owner_button")
                        ) {
                            Icon(Icons.Filled.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("تفعيل السيرفر السحابي (Google)")
                        }
                    } else {
                        if (isMaintenanceOn) {
                            Button(
                                onClick = {
                                    saveConfig(
                                        currentConfig.copy(
                                            isMaintenanceMode = false,
                                            maintenanceV2Enabled = false
                                        ),
                                        "تم إيقاف وضع الصيانة وفتح التطبيق لجميع الإصدارات"
                                    )
                                },
                                enabled = !isSaving,
                                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                    containerColor = SuccessJade,
                                    contentColor = androidx.compose.ui.graphics.Color.White
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("server_disable_maintenance_quick_button")
                            ) {
                                Text("إيقاف وضع الصيانة وفتح التطبيق الآن", fontWeight = FontWeight.Bold)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                if (!isPinging) {
                                    isPinging = true
                                    feedbackError = null
                                    scope.launch {
                                        serverRepository.pingServerMillis()
                                            .onSuccess { ms ->
                                                lastPingMs = ms
                                                feedbackSuccess = "اتصال السيرفر ممتاز (${ms} ms)"
                                            }
                                            .onFailure {
                                                feedbackError = it.localizedMessage ?: "تعذّر فحص الاتصال"
                                            }
                                        isPinging = false
                                    }
                                }
                            },
                            enabled = !isPinging,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("server_ping_button")
                        ) {
                            if (isPinging) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("فحص سرعة السيرفر (Ping)")
                            }
                        }
                    }
                }
            }
        }

        // Live Counters Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ServerStatCard(
                    icon = Icons.Filled.MarkEmailUnread,
                    label = "محادثات",
                    value = "$threadsCount",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                ServerStatCard(
                    icon = Icons.Filled.SupportAgent,
                    label = "غير مقروءة",
                    value = "$unreadCount",
                    accent = if (unreadCount > 0) WarmGoldGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                ServerStatCard(
                    icon = Icons.Filled.Forum,
                    label = "المنتدى",
                    value = "$forumPostsCount",
                    accent = SuccessJade,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (isCloudConnected) {
            // Remote Feature Switches
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.7.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Dns, contentDescription = null, tint = WarmGoldGlow)
                            Text(
                                text = "التحكم الفوري في التطبيق الأصلي",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        ServerToggleRow(
                            title = "تفعيل المنتدى",
                            subtitle = "إظهار أو إيقاف المنتدى في التطبيق الأصلي لحظياً",
                            checked = currentConfig.forumEnabled,
                            enabled = !isSaving,
                            testTag = "server_toggle_forum",
                            onCheckedChange = { enabled ->
                                saveConfig(
                                    currentConfig.copy(forumEnabled = enabled),
                                    if (enabled) "تم تفعيل المنتدى للجميع" else "تم إيقاف المنتدى مؤقتاً"
                                )
                            }
                        )
                        HorizontalDivider()
                        ServerToggleRow(
                            title = "تفعيل رسائل المساعدة",
                            subtitle = "السماح أو إيقاف استقبال رسائل تواصل معنا",
                            checked = currentConfig.supportEnabled,
                            enabled = !isSaving,
                            testTag = "server_toggle_support",
                            onCheckedChange = { enabled ->
                                saveConfig(
                                    currentConfig.copy(supportEnabled = enabled),
                                    if (enabled) "تم تفعيل رسائل المساعدة" else "تم إيقاف رسائل المساعدة مؤقتاً"
                                )
                            }
                        )
                        HorizontalDivider()
                        ServerToggleRow(
                            title = "وضع الصيانة (جميع الإصدارات)",
                            subtitle = "يُفعّل وضع الصيانة لجميع إصدارات التطبيق القديمة والجديدة فوراً",
                            checked = isMaintenanceOn,
                            enabled = !isSaving,
                            testTag = "server_toggle_maintenance",
                            onCheckedChange = { enabled ->
                                val msg = maintenanceMsgInput.trim().ifBlank {
                                    "التطبيق قيد تحديث سريع الآن، سنعود خلال لحظات."
                                }
                                saveConfig(
                                    currentConfig.copy(
                                        isMaintenanceMode = enabled,
                                        maintenanceMessage = msg,
                                        maintenanceV2Enabled = enabled,
                                        maintenanceV2Message = msg
                                    ),
                                    if (enabled) "تم تفعيل وضع الصيانة لجميع الإصدارات" else "تم إيقاف وضع الصيانة وعاد التطبيق للعمل"
                                )
                            }
                        )

                        if (isMaintenanceOn) {
                            OutlinedTextField(
                                value = maintenanceMsgInput,
                                onValueChange = { if (it.length <= 400) maintenanceMsgInput = it },
                                label = { Text("رسالة الصيانة") },
                                maxLines = 3,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("server_maintenance_message_input")
                            )
                            Button(
                                onClick = {
                                    val msg = maintenanceMsgInput.trim().ifBlank {
                                        "التطبيق قيد تحديث سريع الآن، سنعود خلال لحظات."
                                    }
                                    saveConfig(
                                        currentConfig.copy(
                                            isMaintenanceMode = true,
                                            maintenanceMessage = msg,
                                            maintenanceV2Enabled = true,
                                            maintenanceV2Message = msg
                                        ),
                                        "تم تحديث رسالة الصيانة لجميع الإصدارات"
                                    )
                                },
                                enabled = !isSaving,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("server_save_maintenance_button")
                            ) {
                                Text("حفظ رسالة الصيانة", fontWeight = FontWeight.Bold)
                            }
                        }

                        if (feedbackError != null) {
                            Text(
                                text = feedbackError!!,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        if (feedbackSuccess != null) {
                            Text(
                                text = feedbackSuccess!!,
                                color = SuccessJade,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }

            // Live Broadcast Banner to Main App
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.7.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Campaign, contentDescription = null, tint = WarmGoldGlow)
                            Text(
                                text = "إشعار عاجل يظهر فوراً في التطبيق",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedTextField(
                            value = broadcastInput,
                            onValueChange = { if (it.length <= 400) broadcastInput = it },
                            placeholder = { Text("مثال: جمعة مباركة أو تنبيه مهم للجميع...") },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("server_broadcast_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    broadcastInput = ""
                                    saveConfig(
                                        currentConfig.copy(broadcastMessage = ""),
                                        "تم مسح الإشعار من التطبيق"
                                    )
                                },
                                enabled = !isSaving && (broadcastInput.isNotBlank() || currentConfig.broadcastMessage.isNotBlank()),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("server_broadcast_clear_button")
                            ) {
                                Text("مسح")
                            }
                            Button(
                                onClick = {
                                    saveConfig(
                                        currentConfig.copy(broadcastMessage = broadcastInput.trim()),
                                        "تم إرسال الإشعار الفوري للتطبيق الأصلي"
                                    )
                                },
                                enabled = !isSaving && broadcastInput.isNotBlank(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1.6f)
                                    .height(48.dp)
                                    .testTag("server_broadcast_send_button")
                            ) {
                                Text("إرسال للجميع الآن")
                            }
                        }
                    }
                }
            }
        }

        if (feedbackError != null) {
            item {
                Text(
                    text = feedbackError!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
        if (feedbackSuccess != null) {
            item {
                Text(
                    text = feedbackSuccess!!,
                    color = SuccessJade,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }

        // Owner-only: Stop legacy pre-V1.0.0 builds and enforce minimum version codes
        if (isCloudConnected && isPrimaryOwner) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.9.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                        .testTag("server_version_control_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Text(
                                text = "إيقاف الإصدارات القديمة والتحديث الإجباري",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(
                            text = "اكتب أقل رقم إصدار مسموح به لكل تطبيق (مثال: 1.0.0 لمنع دخول 1.0.0(Beta) والأقدم، واتركه فارغاً لعدم القفل):",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = minAppVersionInput,
                                onValueChange = { value ->
                                    if (value.length <= 40) minAppVersionInput = value
                                },
                                label = { Text("صلاتي") },
                                placeholder = { Text("1.0.0") },
                                supportingText = { Text("فارغ = بدون قفل") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("server_min_app_version_input")
                            )
                            OutlinedTextField(
                                value = minMgmtVersionInput,
                                onValueChange = { value ->
                                    if (value.length <= 40) minMgmtVersionInput = value
                                },
                                label = { Text("الإدارة") },
                                placeholder = { Text("1.0.0") },
                                supportingText = { Text("الحالي: ${BuildConfig.VERSION_NAME}") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("server_min_mgmt_version_input")
                            )
                        }

                        OutlinedTextField(
                            value = forceUpdateMsgInput,
                            onValueChange = { if (it.length <= 400) forceUpdateMsgInput = it },
                            label = { Text("رسالة التحديث الإجباري") },
                            placeholder = { Text("مثال: يرجى التحديث إلى أحدث إصدار للمتابعة") },
                            maxLines = 3,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("server_force_update_msg_input")
                        )

                        OutlinedTextField(
                            value = forceUpdateUrlInput,
                            onValueChange = { if (it.length <= 500) forceUpdateUrlInput = it },
                            label = { Text("رابط التحديث (HTTPS، اختياري)") },
                            placeholder = { Text("https://github.com/.../releases/latest") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("server_force_update_url_input")
                        )

                        Button(
                            onClick = {
                                val nextMinApp = minAppVersionInput.trim()
                                val nextMinMgmt = minMgmtVersionInput.trim()
                                if (!VersionComparator.isValidVersionInput(nextMinApp)) {
                                    feedbackError = "صيغة إصدار صلاتي غير صحيحة (مثال: 1.0.0 أو 1.0.0-beta)."
                                    return@Button
                                }
                                if (!VersionComparator.isValidVersionInput(nextMinMgmt)) {
                                    feedbackError = "صيغة إصدار الإدارة غير صحيحة (مثال: 1.0.0 أو 1.0.0-beta)."
                                    return@Button
                                }
                                if (nextMinMgmt.isNotEmpty()) {
                                    val cmp = VersionComparator.compareVersions(nextMinMgmt, BuildConfig.VERSION_NAME)
                                    if (cmp != null && cmp > 0) {
                                        feedbackError = "لا يمكن تعيين الحد الأدنى لتطبيق الإدارة أعلى من إصدارك الحالي (${BuildConfig.VERSION_NAME}) حتى لا يُقفل جهازك."
                                        return@Button
                                    }
                                }
                                val trimmedUrl = forceUpdateUrlInput.trim()
                                if (trimmedUrl.isNotEmpty() && !trimmedUrl.startsWith("https://")) {
                                    feedbackError = "رابط التحديث يجب أن يبدأ بـ https://"
                                    return@Button
                                }
                                saveConfig(
                                    currentConfig.copy(
                                        minAppVersionCode = 0,
                                        minManagementVersionCode = 0,
                                        minAppVersionName = nextMinApp,
                                        minManagementVersionName = nextMinMgmt,
                                        forceUpdateMessage = forceUpdateMsgInput.trim(),
                                        forceUpdateUrl = trimmedUrl
                                    ),
                                    "تم حفظ إعدادات قفل الإصدارات القديمة برقم الإصدار"
                                )
                            },
                            enabled = !isSaving,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("server_save_version_control_button")
                        ) {
                            Text("حفظ إعدادات الإصدارات", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Owner-only shortcut to Prayer Times & Hijri/Gregorian Date Overrides
        if (isPrimaryOwner && onOpenPrayerAndDateControl != null) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.9.dp, WarmGoldGlow.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                        .testTag("server_owner_prayer_date_shortcut_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = WarmGoldGlow,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "مواقيت الصلاة والتاريخ الهجري والميلادي",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "خاص بالمالك: تعديل الدقائق أو تثبيت وقت الصلاة أو تغيير اليوم الهجري والميلادي للجميع",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Button(
                            onClick = onOpenPrayerAndDateControl,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("server_open_prayer_date_control_button")
                        ) {
                            Text("فتح تعديل المواقيت والتاريخ", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        val signedInAdmin = com.google.firebase.Firebase.auth.currentUser
        if (signedInAdmin != null) {
            item {
                com.example.auth.LinkedSignInMethodsCard(
                    user = signedInAdmin,
                    isEnglish = false
                )
            }
        }

        // Owner security & PIN change card inside Admin App
        if (onChangePin != null) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.7.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                        .testTag("admin_security_pin_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Pin,
                                contentDescription = null,
                                tint = WarmGoldGlow,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "أمان الدخول والرقم السري",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "المالك الأساسي: ${AdminPinManager.ADMIN_EMAIL}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onChangePin,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("admin_server_change_pin_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Pin,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("تغيير الرقم السري")
                        }
                    }
                }
            }
        }

        // About App section inside Admin App
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.7.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                    .testTag("admin_about_app_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = WarmGoldGlow,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "حول التطبيق",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "إدارة صلاتي · الإصدار الرسمي",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        color = WarmGoldGlow.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50.dp),
                        modifier = Modifier.testTag("admin_app_version_badge")
                    ) {
                        Text(
                            text = BuildConfig.VERSION_NAME,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = WarmGoldGlow,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun ServerStatCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier.border(0.7.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ServerToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.testTag(testTag)
        )
    }
}
