package com.example.admin

import android.app.TimePickerDialog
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.PrayerOverridesDoc
import com.example.data.PrayerOverridesRepository
import com.example.data.SecurityAuditLogDoc
import com.example.domain.model.AppLanguage
import com.example.domain.model.AsrMadhab
import com.example.domain.model.CalculationMethod
import com.example.domain.model.PrayerType
import com.example.domain.model.PresetCities
import com.example.domain.prayer.HijriDateHelper
import com.example.domain.prayer.PrayerTimeCalculator
import com.example.ui.theme.SuccessJade
import com.example.ui.theme.VerifiedBlue
import com.example.ui.theme.WarmGoldGlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Primary Owner-only «إعدادات مواقيت الصلاة والتاريخ الهجري» control center organized into
 * 5 dedicated cards plus a live append-only change history log. Double-gated in UI
 * (isPrimaryOwner) and enforced server-side in Cloud Functions & Firestore Security Rules.
 */
@Composable
fun OwnerPrayerAndDatePanel(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember(context) { runCatching { PrayerOverridesRepository(context) }.getOrNull() }

    var serverDoc by remember { mutableStateOf(PrayerOverridesDoc()) }
    var draft by remember { mutableStateOf(PrayerOverridesDoc()) }
    var changeHistory by remember { mutableStateOf<List<SecurityAuditLogDoc>>(emptyList()) }
    var hasLoadedOnce by remember { mutableStateOf(false) }
    var hasUnsavedChanges by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var feedbackError by remember { mutableStateOf<String?>(null) }
    var feedbackSuccess by remember { mutableStateOf<String?>(null) }

    var showHijriDialog by remember { mutableStateOf(false) }
    var showAutoUpdateDialog by remember { mutableStateOf(false) }
    var showCityPicker by remember { mutableStateOf(false) }
    var methodMenuExpanded by remember { mutableStateOf(false) }
    var madhabMenuExpanded by remember { mutableStateOf(false) }
    var showResetPrayersConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(repo) {
        if (repo == null) return@LaunchedEffect
        repo.observeOverrides()
            .catch { feedbackError = it.localizedMessage ?: "تعذّر قراءة إعدادات المواقيت والتاريخ" }
            .collect { remote ->
                serverDoc = remote
                if (!hasLoadedOnce || !hasUnsavedChanges) {
                    draft = remote
                    hasLoadedOnce = true
                }
            }
    }

    LaunchedEffect(repo) {
        if (repo == null) return@LaunchedEffect
        repo.observeChangeHistory(30L)
            .catch { /* Keep panel usable even if history query fails */ }
            .collect { changeHistory = it }
    }

    val now = System.currentTimeMillis()
    val previewCity = remember(draft.defaultCityName) {
        PresetCities.findByName(draft.defaultCityName) ?: PresetCities.all.first()
    }
    val previewTz = remember(previewCity) { TimeZone.getTimeZone(previewCity.timeZoneId) }
    val previewMethod = remember(draft.defaultCalculationMethod, previewCity) {
        draft.effectiveCalculationMethod(previewCity.defaultMethod)
    }
    val previewMadhab = remember(draft.defaultAsrMadhab) {
        draft.effectiveAsrMadhab(AsrMadhab.SHAFI)
    }

    // Calculate original astronomical prayer times separately from Owner-adjusted times
    val (basePrayerTimes, adjustedPrayerTimes) = remember(
        now / 60_000L,
        previewCity,
        previewMethod,
        previewMadhab,
        draft.fajrOffsetMin, draft.sunriseOffsetMin, draft.dhuhrOffsetMin,
        draft.asrOffsetMin, draft.maghribOffsetMin, draft.ishaOffsetMin,
        draft.fajrFixedTime, draft.sunriseFixedTime, draft.dhuhrFixedTime,
        draft.asrFixedTime, draft.maghribFixedTime, draft.ishaFixedTime
    ) {
        val cal = Calendar.getInstance(previewTz).apply { timeInMillis = now }
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        val original = PrayerTimeCalculator.calculateDay(
            year = y, month = m, day = d,
            latitude = previewCity.latitude,
            longitude = previewCity.longitude,
            method = previewMethod,
            madhab = previewMadhab,
            timeZone = previewTz,
            ownerOverrides = PrayerOverridesDoc()
        )
        val adjusted = PrayerTimeCalculator.calculateDay(
            year = y, month = m, day = d,
            latitude = previewCity.latitude,
            longitude = previewCity.longitude,
            method = previewMethod,
            madhab = previewMadhab,
            timeZone = previewTz,
            ownerOverrides = draft
        )
        original to adjusted
    }

    val autoHijriText = remember(now / 60_000L, previewTz) {
        HijriDateHelper.formatTodayArabic(nowMillis = now, lang = AppLanguage.ARABIC, dayOffset = 0, timeZone = previewTz)
    }
    val previewHijriText = remember(now / 60_000L, draft.hijriDayOffset, previewTz) {
        HijriDateHelper.formatTodayArabic(nowMillis = now, lang = AppLanguage.ARABIC, dayOffset = draft.hijriDayOffset, timeZone = previewTz)
    }
    // Gregorian date is intentionally kept unchanged
    val gregorianText = remember(now / 60_000L, previewTz) {
        PrayerTimeCalculator.formatGregorianArabic(nowMillis = now, timeZone = previewTz, english = false, dayOffset = 0)
    }

    val dateFmt = remember { SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US) }

    val updateDraft: (PrayerOverridesDoc) -> Unit = { next ->
        draft = next
        hasUnsavedChanges = true
        feedbackError = null
        feedbackSuccess = null
    }

    val saveToServer: (PrayerOverridesDoc, String, String, String) -> Unit = { target, action, summary, okMsg ->
        if (repo != null && !isSaving) {
            isSaving = true
            feedbackError = null
            feedbackSuccess = null
            scope.launch {
                repo.saveOverrides(target, auditAction = action, auditSummary = summary)
                    .onSuccess {
                        serverDoc = target
                        draft = target
                        hasUnsavedChanges = false
                        feedbackSuccess = okMsg
                    }
                    .onFailure {
                        feedbackError = it.localizedMessage ?: "تعذّر حفظ التعديلات (تأكد من صلاحية المالك الأساسي)"
                    }
                isSaving = false
            }
        }
    }

    val hasPendingDiff = hasUnsavedChanges || !draft.hasSameSettingsAs(serverDoc)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("owner_prayer_date_panel"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Section header
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = WarmGoldGlow.copy(alpha = 0.16f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = WarmGoldGlow,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "إعدادات مواقيت الصلاة والتاريخ الهجري",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "للمالك الأساسي فقط · المزامنة فورية لجميع المستخدمين",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    color = if (draft.hasAnyOverride()) WarmGoldGlow.copy(alpha = 0.18f)
                    else SuccessJade.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(50.dp)
                ) {
                    Text(
                        text = if (draft.hasAnyOverride()) "معدّل" else "تلقائي",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (draft.hasAnyOverride()) WarmGoldGlow else SuccessJade,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // 1) بطاقة التاريخ الهجري
        item {
            OwnerSectionCard(testTag = "owner_card_hijri") {
                CardTitleRow(
                    icon = Icons.Filled.NightsStay,
                    title = "التاريخ الهجري",
                    subtitle = if (draft.hijriDayOffset == 0) "متوافق مع الحساب التلقائي" else "معدّل بمقدار ${formatSignedOffsetLabel(draft.hijriDayOffset)}",
                    highlighted = draft.hijriDayOffset != 0
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f))
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = previewHijriText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = WarmGoldGlow,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "التاريخ التلقائي: $autoHijriText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
                Button(
                    onClick = { showHijriDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("owner_edit_hijri_dialog_button")
                ) {
                    Icon(Icons.Filled.EditCalendar, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("تعديل التاريخ الهجري", fontWeight = FontWeight.Bold)
                }
            }
        }

        // 2) بطاقة ضبط التاريخ
        item {
            OwnerSectionCard(testTag = "owner_card_date_offset") {
                CardTitleRow(
                    icon = Icons.Filled.CalendarMonth,
                    title = "ضبط التاريخ",
                    subtitle = "تقديم أو تأخير الهجري من -3 إلى +3 أيام دون تغيير الميلادي",
                    highlighted = draft.hijriDayOffset != 0
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DayStepChip(
                        label = "-1 يوم",
                        onClick = {
                            updateDraft(
                                draft.copy(
                                    hijriDayOffset = (draft.hijriDayOffset - 1).coerceIn(
                                        PrayerOverridesDoc.MIN_HIJRI_OFFSET,
                                        PrayerOverridesDoc.MAX_HIJRI_OFFSET
                                    )
                                )
                            )
                        },
                        testTag = "owner_hijri_minus1",
                        modifier = Modifier.weight(1f)
                    )
                    DayStepChip(
                        label = "تلقائي (0)",
                        onClick = { updateDraft(draft.copy(hijriDayOffset = 0)) },
                        highlighted = draft.hijriDayOffset == 0,
                        testTag = "owner_hijri_reset",
                        modifier = Modifier.weight(1f)
                    )
                    DayStepChip(
                        label = "+1 يوم",
                        onClick = {
                            updateDraft(
                                draft.copy(
                                    hijriDayOffset = (draft.hijriDayOffset + 1).coerceIn(
                                        PrayerOverridesDoc.MIN_HIJRI_OFFSET,
                                        PrayerOverridesDoc.MAX_HIJRI_OFFSET
                                    )
                                )
                            )
                        },
                        testTag = "owner_hijri_plus1",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    (PrayerOverridesDoc.MIN_HIJRI_QUICK_OFFSET..PrayerOverridesDoc.MAX_HIJRI_QUICK_OFFSET).forEach { value ->
                        DayStepChip(
                            label = if (value > 0) "+$value" else value.toString(),
                            onClick = { updateDraft(draft.copy(hijriDayOffset = value)) },
                            highlighted = draft.hijriDayOffset == value,
                            testTag = "owner_hijri_quick_$value",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "الميلادي (لا يتغير):",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = gregorianText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // 3) بطاقة التحديث التلقائي للمواقيت
        item {
            OwnerSectionCard(testTag = "owner_card_auto_update") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Autorenew, contentDescription = null, tint = if (draft.autoUpdateEnabled) SuccessJade else WarmGoldGlow)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "التحديث التلقائي للمواقيت",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (draft.autoUpdateEnabled) "مفعّل يومياً حسب موقع كل مستخدم" else "متوقف (تُستخدم آخر مواقيت محفوظة)",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (draft.autoUpdateEnabled) SuccessJade else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = draft.autoUpdateEnabled,
                        onCheckedChange = { enabled -> updateDraft(draft.copy(autoUpdateEnabled = enabled)) },
                        modifier = Modifier.testTag("owner_auto_update_switch")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showAutoUpdateDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1.25f)
                            .height(48.dp)
                            .testTag("owner_open_auto_update_settings_button")
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("إعدادات تحديث مواقيت الصلاة", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = {
                            val next = draft.copy(manualRefreshSeq = (serverDoc.manualRefreshSeq.coerceAtLeast(draft.manualRefreshSeq)) + 1L)
                            saveToServer(
                                next,
                                PrayerOverridesRepository.ACTION_PRAYER_MANUAL_REFRESH,
                                "تحديث يدوي فوري لمواقيت الصلاة لجميع المستخدمين",
                                "تم إرسال أمر تحديث المواقيت لجميع المستخدمين"
                            )
                        },
                        enabled = repo != null && !isSaving,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("owner_manual_refresh_prayers_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("تحديث المواقيت الآن", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // 4) بطاقة التعديل اليدوي لمواقيت الصلاة
        item {
            OwnerSectionCard(testTag = "owner_card_manual_prayers") {
                CardTitleRow(
                    icon = Icons.Filled.Schedule,
                    title = "التعديل اليدوي لمواقيت الصلاة",
                    subtitle = "يُحفظ الوقت الأصلي وتُطبَّق الدقائق فوقه (معاينة: ${previewCity.name})",
                    highlighted = draft.hasPrayerAdjustments()
                )
                PrayerType.entries.forEachIndexed { index, type ->
                    if (index > 0) HorizontalDivider()
                    val offset = draft.offsetMinutes(type)
                    val fixed = draft.fixedTime(type)
                    val baseTimeStr = PrayerTimeCalculator.formatTimeArabic(
                        basePrayerTimes.times[type] ?: now, previewTz, false
                    )
                    val adjustedTimeStr = PrayerTimeCalculator.formatTimeArabic(
                        adjustedPrayerTimes.times[type] ?: now, previewTz, false
                    )
                    PrayerOverrideRow(
                        type = type,
                        originalTimeText = baseTimeStr,
                        adjustedTimeText = adjustedTimeStr,
                        offsetMinutes = offset,
                        fixedTime = fixed,
                        onChangeOffset = { nextOffset -> updateDraft(draft.withOffset(type, nextOffset)) },
                        onPickFixedTime = {
                            val parsed = PrayerOverridesDoc.parseFixedTime(fixed)
                            val defaultHour = parsed?.first ?: defaultHourFor(type)
                            val defaultMinute = parsed?.second ?: 0
                            TimePickerDialog(
                                context,
                                { _, hourOfDay, minute ->
                                    val hhMm = String.format(Locale.US, "%02d:%02d", hourOfDay, minute)
                                    updateDraft(draft.withFixedTime(type, hhMm))
                                },
                                defaultHour, defaultMinute, false
                            ).show()
                        },
                        onClearFixedTime = { updateDraft(draft.withFixedTime(type, "")) }
                    )
                }
                HorizontalDivider()
                OutlinedButton(
                    onClick = { showResetPrayersConfirm = true },
                    enabled = repo != null && !isSaving && (draft.hasPrayerAdjustments() || serverDoc.hasPrayerAdjustments()),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("owner_reset_prayer_adjustments_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("إعادة جميع التعديلات إلى الوضع التلقائي")
                }
            }
        }

        // 5) بطاقة إعدادات المدينة وطريقة الحساب
        item {
            OwnerSectionCard(testTag = "owner_card_city_method") {
                CardTitleRow(
                    icon = Icons.Filled.LocationOn,
                    title = "إعدادات المدينة وطريقة الحساب",
                    subtitle = "تُستخدم كإعدادات افتراضية دون إلغاء مواقع المستخدمين الجغرافية",
                    highlighted = draft.defaultCalculationMethod.isNotBlank() || draft.defaultAsrMadhab.isNotBlank()
                )
                OutlinedButton(
                    onClick = { showCityPicker = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("owner_city_selector_button")
                ) {
                    Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "المدينة والدولة: ${previewCity.name} — ${previewCity.country}",
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val selectedMethodLabel = enumValues<CalculationMethod>()
                    .firstOrNull { it.name == draft.defaultCalculationMethod }?.arabicName
                    ?: "حسب اختيار كل مستخدم"
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { methodMenuExpanded = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("owner_method_selector_button")
                    ) {
                        Text(
                            text = "طريقة الحساب: $selectedMethodLabel",
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Start,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = methodMenuExpanded,
                        onDismissRequest = { methodMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("حسب اختيار كل مستخدم (الافتراضي)") },
                            trailingIcon = if (draft.defaultCalculationMethod.isEmpty()) {
                                { Icon(Icons.Filled.Check, contentDescription = null, tint = WarmGoldGlow) }
                            } else null,
                            onClick = {
                                updateDraft(draft.copy(defaultCalculationMethod = ""))
                                methodMenuExpanded = false
                            }
                        )
                        enumValues<CalculationMethod>().forEach { method ->
                            DropdownMenuItem(
                                text = { Text(method.arabicName) },
                                trailingIcon = if (draft.defaultCalculationMethod == method.name) {
                                    { Icon(Icons.Filled.Check, contentDescription = null, tint = WarmGoldGlow) }
                                } else null,
                                onClick = {
                                    updateDraft(draft.copy(defaultCalculationMethod = method.name))
                                    methodMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                val selectedMadhabLabel = enumValues<AsrMadhab>()
                    .firstOrNull { it.name == draft.defaultAsrMadhab }?.arabicName
                    ?: "حسب اختيار كل مستخدم"
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { madhabMenuExpanded = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("owner_madhab_selector_button")
                    ) {
                        Text(
                            text = "مذهب العصر: $selectedMadhabLabel",
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Start,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = madhabMenuExpanded,
                        onDismissRequest = { madhabMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("حسب اختيار كل مستخدم (الافتراضي)") },
                            trailingIcon = if (draft.defaultAsrMadhab.isEmpty()) {
                                { Icon(Icons.Filled.Check, contentDescription = null, tint = WarmGoldGlow) }
                            } else null,
                            onClick = {
                                updateDraft(draft.copy(defaultAsrMadhab = ""))
                                madhabMenuExpanded = false
                            }
                        )
                        enumValues<AsrMadhab>().forEach { madhab ->
                            DropdownMenuItem(
                                text = { Text(madhab.arabicName) },
                                trailingIcon = if (draft.defaultAsrMadhab == madhab.name) {
                                    { Icon(Icons.Filled.Check, contentDescription = null, tint = WarmGoldGlow) }
                                } else null,
                                onClick = {
                                    updateDraft(draft.copy(defaultAsrMadhab = madhab.name))
                                    madhabMenuExpanded = false
                                }
                            )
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SuccessJade, modifier = Modifier.size(18.dp))
                    Text(
                        text = feedbackSuccess!!,
                        color = SuccessJade,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Primary Save action
        item {
            Button(
                onClick = {
                    val hijriChanged = draft.hijriDayOffset != serverDoc.hijriDayOffset
                    val action = if (hijriChanged && draft.withoutPrayerAdjustments() == serverDoc.withoutPrayerAdjustments()) {
                        PrayerOverridesRepository.ACTION_HIJRI_DATE_UPDATED
                    } else {
                        PrayerOverridesRepository.ACTION_PRAYER_SETTINGS_UPDATED
                    }
                    saveToServer(
                        draft,
                        action,
                        buildChangeSummary(draft),
                        "تم حفظ ومزامنة الإعدادات لجميع المستخدمين"
                    )
                },
                enabled = repo != null && !isSaving && hasPendingDiff,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("owner_save_prayer_overrides_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(
                        text = if (hasPendingDiff) "حفظ التعديلات ومزامنتها الآن *" else "حفظ التعديلات ومزامنتها الآن",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Change History Log
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 6.dp)
            ) {
                Icon(Icons.Filled.History, contentDescription = null, tint = WarmGoldGlow, modifier = Modifier.size(20.dp))
                Text(
                    text = "سجل التعديلات السابقة (${changeHistory.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (changeHistory.isEmpty()) {
            item {
                Text(
                    text = "لا توجد تعديلات مسجّلة على مواقيت الصلاة أو التاريخ الهجري بعد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }
        } else {
            items(changeHistory, key = { it.id.ifBlank { "${it.requestId}_${it.createdAt?.seconds}" } }) { entry ->
                PrayerChangeHistoryRow(
                    entry = entry,
                    timeText = entry.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "الآن"
                )
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showHijriDialog) {
        HijriDateEditDialog(
            initialOffsetDays = draft.hijriDayOffset,
            nowMillis = now,
            timeZone = previewTz,
            onDismiss = { showHijriDialog = false },
            onSaveOffset = { newOffset ->
                showHijriDialog = false
                val target = draft.copy(hijriDayOffset = newOffset)
                saveToServer(
                    target,
                    PrayerOverridesRepository.ACTION_HIJRI_DATE_UPDATED,
                    "تعديل التاريخ الهجري: ${formatSignedOffsetLabel(newOffset)} (الميلادي لم يتغير)",
                    if (newOffset == 0) "تمت إعادة التاريخ الهجري إلى الوضع التلقائي" else "تم حفظ تعديل التاريخ الهجري ومزامنته لجميع المستخدمين"
                )
            }
        )
    }

    if (showAutoUpdateDialog) {
        PrayerAutoUpdateSettingsDialog(
            initialDoc = draft,
            isBusy = isSaving,
            onDismiss = { showAutoUpdateDialog = false },
            onSave = { updated ->
                showAutoUpdateDialog = false
                saveToServer(
                    updated,
                    PrayerOverridesRepository.ACTION_PRAYER_SETTINGS_UPDATED,
                    buildChangeSummary(updated),
                    "تم حفظ إعدادات تحديث مواقيت الصلاة"
                )
            },
            onManualRefresh = { updated ->
                showAutoUpdateDialog = false
                val refreshed = updated.copy(manualRefreshSeq = serverDoc.manualRefreshSeq.coerceAtLeast(updated.manualRefreshSeq) + 1L)
                saveToServer(
                    refreshed,
                    PrayerOverridesRepository.ACTION_PRAYER_MANUAL_REFRESH,
                    "تحديث يدوي لمواقيت الصلاة (${refreshed.defaultCityName.ifBlank { "القاهرة" }})",
                    "تم تحديث مواقيت الصلاة لجميع المستخدمين"
                )
            }
        )
    }

    if (showCityPicker) {
        CityPresetPickerDialog(
            selectedCityName = previewCity.name,
            onDismiss = { showCityPicker = false },
            onSelectCity = { city ->
                updateDraft(draft.copy(defaultCityName = city.name, defaultCountryName = city.country))
                showCityPicker = false
            }
        )
    }

    if (showResetPrayersConfirm) {
        AlertDialog(
            onDismissRequest = { showResetPrayersConfirm = false },
            title = { Text("إعادة تعديلات الصلاة للتلقائي", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "سيتم مسح تعديلات الدقائق والأوقات الثابتة للصلوات الست فقط، مع بقاء التاريخ الهجري وإعدادات التحديث التلقائي كما هي.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            dismissButton = {
                TextButton(onClick = { showResetPrayersConfirm = false }) { Text("إلغاء") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetPrayersConfirm = false
                        saveToServer(
                            draft.withoutPrayerAdjustments(),
                            PrayerOverridesRepository.ACTION_PRAYER_TIMES_RESET,
                            "إعادة جميع تعديلات مواقيت الصلاة إلى الوضع التلقائي",
                            "تمت إعادة جميع تعديلات الصلاة إلى الوضع التلقائي"
                        )
                    },
                    modifier = Modifier.testTag("owner_reset_prayer_confirm_button")
                ) {
                    Text("إعادة للتلقائي")
                }
            }
        )
    }
}

@Composable
private fun OwnerSectionCard(
    testTag: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(0.7.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun CardTitleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    highlighted: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = if (highlighted) WarmGoldGlow else MaterialTheme.colorScheme.primary)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (highlighted) WarmGoldGlow else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PrayerOverrideRow(
    type: PrayerType,
    originalTimeText: String,
    adjustedTimeText: String,
    offsetMinutes: Int,
    fixedTime: String,
    onChangeOffset: (Int) -> Unit,
    onPickFixedTime: () -> Unit,
    onClearFixedTime: () -> Unit
) {
    val hasFixed = fixedTime.isNotBlank()
    val hasDiff = hasFixed || offsetMinutes != 0
    val deltaText = when {
        hasFixed -> "وقت ثابت"
        offsetMinutes > 0 -> "+$offsetMinutes د"
        offsetMinutes < 0 -> "$offsetMinutes د"
        else -> "تلقائي"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag("owner_prayer_row_${type.name.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = type.arabicName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                Text(
                    text = if (hasDiff) "الأصلي: $originalTimeText  ←  بعد التعديل: $adjustedTimeText ($deltaText)"
                    else "الوقت الأصلي: $originalTimeText (تلقائي)",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hasDiff) WarmGoldGlow else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (hasFixed) {
                OutlinedButton(
                    onClick = onClearFixedTime,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("owner_prayer_clear_fixed_${type.name.lowercase()}")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "إلغاء الوقت الثابت", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("تلقائي", style = MaterialTheme.typography.labelMedium)
                }
            }
            OutlinedButton(
                onClick = onPickFixedTime,
                contentPadding = PaddingValues(horizontal = 10.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("owner_prayer_pick_fixed_${type.name.lowercase()}")
            ) {
                Text(
                    text = if (hasFixed) adjustedTimeText else "ضبط وقت",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        if (!hasFixed) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DayStepChip("-5 د", { onChangeOffset(offsetMinutes - 5) }, "owner_prayer_m5_${type.name.lowercase()}", Modifier.weight(1f))
                DayStepChip("-1 د", { onChangeOffset(offsetMinutes - 1) }, "owner_prayer_m1_${type.name.lowercase()}", Modifier.weight(1f))
                DayStepChip("0", { onChangeOffset(0) }, "owner_prayer_reset_${type.name.lowercase()}", Modifier.weight(0.8f), highlighted = offsetMinutes == 0)
                DayStepChip("+1 د", { onChangeOffset(offsetMinutes + 1) }, "owner_prayer_p1_${type.name.lowercase()}", Modifier.weight(1f))
                DayStepChip("+5 د", { onChangeOffset(offsetMinutes + 5) }, "owner_prayer_p5_${type.name.lowercase()}", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PrayerChangeHistoryRow(
    entry: SecurityAuditLogDoc,
    timeText: String
) {
    val (label, color) = when (entry.action) {
        PrayerOverridesRepository.ACTION_HIJRI_DATE_UPDATED -> "تعديل الهجري" to WarmGoldGlow
        PrayerOverridesRepository.ACTION_PRAYER_TIMES_RESET -> "إعادة تلقائية" to SuccessJade
        PrayerOverridesRepository.ACTION_PRAYER_MANUAL_REFRESH -> "تحديث يدوي" to VerifiedBlue
        else -> "تعديل مواقيت" to VerifiedBlue
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(50.dp), color = color.copy(alpha = 0.16f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = color,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(text = entry.details, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            Text(
                text = "بواسطة المالك: ${entry.actorEmail}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DayStepChip(
    label: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (highlighted) WarmGoldGlow.copy(alpha = 0.2f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = modifier
            .height(48.dp)
            .border(
                width = if (highlighted) 1.dp else 0.5.dp,
                color = if (highlighted) WarmGoldGlow else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(10.dp)
            )
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
                color = if (highlighted) WarmGoldGlow else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private fun buildChangeSummary(doc: PrayerOverridesDoc): String {
    val parts = mutableListOf<String>()
    if (doc.hijriDayOffset != 0) parts += "الهجري ${formatSignedOffsetLabel(doc.hijriDayOffset)}"
    parts += if (doc.autoUpdateEnabled) "تحديث تلقائي: مفعّل" else "تحديث تلقائي: متوقف"
    val prayerDiffs = PrayerType.entries.mapNotNull { type ->
        val fix = doc.fixedTime(type)
        val off = doc.offsetMinutes(type)
        when {
            fix.isNotBlank() -> "${type.arabicName}=$fix"
            off > 0 -> "${type.arabicName}+$off"
            off < 0 -> "${type.arabicName}$off"
            else -> null
        }
    }
    if (prayerDiffs.isNotEmpty()) parts += prayerDiffs.joinToString("، ")
    if (doc.defaultCalculationMethod.isNotBlank()) parts += "الطريقة: ${doc.defaultCalculationMethod}"
    if (doc.defaultAsrMadhab.isNotBlank()) parts += "العصر: ${doc.defaultAsrMadhab}"
    return parts.joinToString(" · ").take(280).ifBlank { "تحديث إعدادات مواقيت الصلاة والتاريخ الهجري" }
}

private fun defaultHourFor(type: PrayerType): Int = when (type) {
    PrayerType.FAJR -> 5
    PrayerType.SUNRISE -> 6
    PrayerType.DHUHR -> 12
    PrayerType.ASR -> 15
    PrayerType.MAGHRIB -> 18
    PrayerType.ISHA -> 19
}
