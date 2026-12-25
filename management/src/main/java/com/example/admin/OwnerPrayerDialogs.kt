package com.example.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.PrayerOverridesDoc
import com.example.domain.model.AppLanguage
import com.example.domain.model.AsrMadhab
import com.example.domain.model.CalculationMethod
import com.example.domain.model.CityPreset
import com.example.domain.model.PresetCities
import com.example.domain.prayer.HijriDateHelper
import com.example.ui.theme.SuccessJade
import com.example.ui.theme.WarmGoldGlow
import java.util.TimeZone

/**
 * Dialog triggered by «تعديل التاريخ الهجري» allowing the Primary Owner to inspect the
 * current Hijri date, pick exact Day / Month / Year, step ±1 day, use -3..+3 quick offsets,
 * reset to automatic, and save without ever altering the Gregorian date.
 */
@Composable
fun HijriDateEditDialog(
    initialOffsetDays: Int,
    nowMillis: Long,
    timeZone: TimeZone,
    onDismiss: () -> Unit,
    onSaveOffset: (Int) -> Unit
) {
    val autoParts = remember(nowMillis, timeZone) {
        HijriDateHelper.currentParts(nowMillis = nowMillis, dayOffset = 0, timeZone = timeZone)
    }
    var offsetDays by remember(initialOffsetDays) {
        mutableIntStateOf(
            initialOffsetDays.coerceIn(
                PrayerOverridesDoc.MIN_HIJRI_OFFSET,
                PrayerOverridesDoc.MAX_HIJRI_OFFSET
            )
        )
    }
    var monthMenuExpanded by remember { mutableStateOf(false) }

    val adjustedParts = remember(nowMillis, offsetDays, timeZone) {
        HijriDateHelper.currentParts(nowMillis = nowMillis, dayOffset = offsetDays, timeZone = timeZone)
    }
    val adjustedText = remember(adjustedParts) {
        HijriDateHelper.formatParts(adjustedParts, AppLanguage.ARABIC)
    }
    val autoText = remember(autoParts) {
        HijriDateHelper.formatParts(autoParts, AppLanguage.ARABIC)
    }

    val applyTargetDate: (Int, Int, Int) -> Unit = { y, m, d ->
        offsetDays = HijriDateHelper.offsetDaysForTargetHijri(
            targetYear = y,
            targetMonth = m,
            targetDay = d,
            nowMillis = nowMillis,
            timeZone = timeZone,
            minOffset = PrayerOverridesDoc.MIN_HIJRI_OFFSET,
            maxOffset = PrayerOverridesDoc.MAX_HIJRI_OFFSET
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "تعديل التاريخ الهجري",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "التاريخ الهجري الحالي بعد التعديل",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = adjustedText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = WarmGoldGlow,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "التلقائي: $autoText · الفرق: ${formatSignedOffsetLabel(offsetDays)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Quick ±1 day buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            offsetDays = (offsetDays - 1).coerceIn(
                                PrayerOverridesDoc.MIN_HIJRI_OFFSET,
                                PrayerOverridesDoc.MAX_HIJRI_OFFSET
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("hijri_dialog_minus1")
                    ) {
                        Text("تأخير يوم (-1)")
                    }
                    OutlinedButton(
                        onClick = {
                            offsetDays = (offsetDays + 1).coerceIn(
                                PrayerOverridesDoc.MIN_HIJRI_OFFSET,
                                PrayerOverridesDoc.MAX_HIJRI_OFFSET
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("hijri_dialog_plus1")
                    ) {
                        Text("تقديم يوم (+1)")
                    }
                }

                // Quick -3..+3 day offset chips
                Text(
                    text = "ضبط سريع للفرق (-3 إلى +3 أيام)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    (-3..3).forEach { value ->
                        val selected = offsetDays == value
                        Surface(
                            onClick = { offsetDays = value },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) WarmGoldGlow.copy(alpha = 0.2f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .border(
                                    width = if (selected) 1.dp else 0.5.dp,
                                    color = if (selected) WarmGoldGlow else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .testTag("hijri_dialog_quick_$value")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (value > 0) "+$value" else value.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) WarmGoldGlow else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()

                // Day picker
                Text(
                    text = "تحديد اليوم والشهر والسنة الهجرية",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                HijriStepperRow(
                    label = "اليوم",
                    valueText = adjustedParts.day.toString(),
                    onDecrement = {
                        val nextDay = if (adjustedParts.day > 1) adjustedParts.day - 1 else 30
                        applyTargetDate(adjustedParts.year, adjustedParts.month, nextDay)
                    },
                    onIncrement = {
                        val nextDay = if (adjustedParts.day < 30) adjustedParts.day + 1 else 1
                        applyTargetDate(adjustedParts.year, adjustedParts.month, nextDay)
                    },
                    testTagPrefix = "hijri_dialog_day"
                )

                // Month dropdown selector
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { monthMenuExpanded = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("hijri_dialog_month_button")
                    ) {
                        Text(
                            text = "الشهر الهجري: ${HijriDateHelper.arabicMonthNames.getOrElse(adjustedParts.month - 1) { "محرم" }}",
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Start
                        )
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "اختيار الشهر")
                    }
                    DropdownMenu(
                        expanded = monthMenuExpanded,
                        onDismissRequest = { monthMenuExpanded = false }
                    ) {
                        HijriDateHelper.arabicMonthNames.forEachIndexed { idx, monthName ->
                            val monthNum = idx + 1
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "$monthNum - $monthName",
                                        fontWeight = if (monthNum == adjustedParts.month) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                trailingIcon = if (monthNum == adjustedParts.month) {
                                    { Icon(Icons.Filled.Check, contentDescription = null, tint = WarmGoldGlow) }
                                } else null,
                                onClick = {
                                    monthMenuExpanded = false
                                    applyTargetDate(adjustedParts.year, monthNum, adjustedParts.day)
                                }
                            )
                        }
                    }
                }

                // Year picker
                HijriStepperRow(
                    label = "السنة الهجرية",
                    valueText = "${adjustedParts.year} هـ",
                    onDecrement = {
                        applyTargetDate((adjustedParts.year - 1).coerceAtLeast(1300), adjustedParts.month, adjustedParts.day)
                    },
                    onIncrement = {
                        applyTargetDate((adjustedParts.year + 1).coerceAtMost(1600), adjustedParts.month, adjustedParts.day)
                    },
                    testTagPrefix = "hijri_dialog_year"
                )

                Text(
                    text = "لا يتغيّر التاريخ الميلادي، ويستمر التاريخ الهجري بالتقدّم تلقائياً مع مرور الأيام بنفس الفرق المحفوظ.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = { offsetDays = 0 },
                    enabled = offsetDays != 0,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("hijri_dialog_reset_auto")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("إعادة التاريخ إلى الوضع التلقائي")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        },
        confirmButton = {
            Button(
                onClick = { onSaveOffset(offsetDays) },
                modifier = Modifier.testTag("hijri_dialog_save_button")
            ) {
                Text("حفظ التعديلات", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun HijriStepperRow(
    label: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    testTagPrefix: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 4.dp)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = onDecrement,
                modifier = Modifier.testTag("${testTagPrefix}_dec")
            ) {
                Icon(Icons.Filled.Remove, contentDescription = "إنقاص $label")
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = WarmGoldGlow,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            IconButton(
                onClick = onIncrement,
                modifier = Modifier.testTag("${testTagPrefix}_inc")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "زيادة $label")
            }
        }
    }
}

/**
 * Dialog triggered by «إعدادات تحديث مواقيت الصلاة» covering auto-update toggle,
 * default City/Country context, calculation method, Asr madhab, and immediate manual refresh.
 */
@Composable
fun PrayerAutoUpdateSettingsDialog(
    initialDoc: PrayerOverridesDoc,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (PrayerOverridesDoc) -> Unit,
    onManualRefresh: (PrayerOverridesDoc) -> Unit
) {
    var autoUpdateEnabled by remember(initialDoc) { mutableStateOf(initialDoc.autoUpdateEnabled) }
    var cityName by remember(initialDoc) { mutableStateOf(initialDoc.defaultCityName) }
    var countryName by remember(initialDoc) { mutableStateOf(initialDoc.defaultCountryName) }
    var methodCode by remember(initialDoc) { mutableStateOf(initialDoc.defaultCalculationMethod) }
    var madhabCode by remember(initialDoc) { mutableStateOf(initialDoc.defaultAsrMadhab) }

    var showCityPicker by remember { mutableStateOf(false) }
    var methodMenuExpanded by remember { mutableStateOf(false) }
    var madhabMenuExpanded by remember { mutableStateOf(false) }

    val buildUpdated: () -> PrayerOverridesDoc = {
        initialDoc.copy(
            autoUpdateEnabled = autoUpdateEnabled,
            defaultCityName = cityName,
            defaultCountryName = countryName,
            defaultCalculationMethod = methodCode,
            defaultAsrMadhab = madhabCode
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إعدادات تحديث مواقيت الصلاة", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "التحديث التلقائي لمواقيت الصلاة",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (autoUpdateEnabled) "مفعّل يومياً حسب موقع كل مستخدم" else "متوقف مؤقتاً (تُستخدم آخر مواقيت محفوظة)",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (autoUpdateEnabled) SuccessJade else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoUpdateEnabled,
                        onCheckedChange = { autoUpdateEnabled = it },
                        modifier = Modifier.testTag("prayer_dialog_auto_switch")
                    )
                }

                // City & Country picker
                OutlinedButton(
                    onClick = { showCityPicker = true },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("prayer_dialog_city_button")
                ) {
                    Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (cityName.isNotBlank()) "المدينة: $cityName — $countryName" else "المدينة الافتراضية: القاهرة — مصر",
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Start
                    )
                }

                // Calculation method dropdown
                val methodLabel = enumValues<CalculationMethod>().firstOrNull { it.name == methodCode }?.arabicName
                    ?: "حسب اختيار كل مستخدم"
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { methodMenuExpanded = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("prayer_dialog_method_button")
                    ) {
                        Text(
                            text = "طريقة الحساب: $methodLabel",
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Start,
                            maxLines = 1
                        )
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = methodMenuExpanded,
                        onDismissRequest = { methodMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("حسب اختيار كل مستخدم (الافتراضي)") },
                            trailingIcon = if (methodCode.isEmpty()) {
                                { Icon(Icons.Filled.Check, contentDescription = null, tint = WarmGoldGlow) }
                            } else null,
                            onClick = {
                                methodCode = ""
                                methodMenuExpanded = false
                            }
                        )
                        enumValues<CalculationMethod>().forEach { method ->
                            DropdownMenuItem(
                                text = { Text(method.arabicName) },
                                trailingIcon = if (methodCode == method.name) {
                                    { Icon(Icons.Filled.Check, contentDescription = null, tint = WarmGoldGlow) }
                                } else null,
                                onClick = {
                                    methodCode = method.name
                                    methodMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                // Asr madhab dropdown
                val madhabLabel = enumValues<AsrMadhab>().firstOrNull { it.name == madhabCode }?.arabicName
                    ?: "حسب اختيار كل مستخدم"
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { madhabMenuExpanded = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("prayer_dialog_madhab_button")
                    ) {
                        Text(
                            text = "مذهب العصر: $madhabLabel",
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Start,
                            maxLines = 1
                        )
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = madhabMenuExpanded,
                        onDismissRequest = { madhabMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("حسب اختيار كل مستخدم (الافتراضي)") },
                            trailingIcon = if (madhabCode.isEmpty()) {
                                { Icon(Icons.Filled.Check, contentDescription = null, tint = WarmGoldGlow) }
                            } else null,
                            onClick = {
                                madhabCode = ""
                                madhabMenuExpanded = false
                            }
                        )
                        enumValues<AsrMadhab>().forEach { madhab ->
                            DropdownMenuItem(
                                text = { Text(madhab.arabicName) },
                                trailingIcon = if (madhabCode == madhab.name) {
                                    { Icon(Icons.Filled.Check, contentDescription = null, tint = WarmGoldGlow) }
                                } else null,
                                onClick = {
                                    madhabCode = madhab.name
                                    madhabMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                Text(
                    text = "لا يفرض اختيار المدينة مواقيت مدينة واحدة على جميع المستخدمين؛ بل يُحفظ كمرجع افتراضي للمعاينة بينما يحسب التطبيق المواقيت حسب موقع كل مستخدم.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = { onManualRefresh(buildUpdated()) },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("prayer_dialog_manual_refresh_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("تحديث المواقيت الآن")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        },
        confirmButton = {
            Button(
                onClick = { onSave(buildUpdated()) },
                enabled = !isBusy,
                modifier = Modifier.testTag("prayer_dialog_save_button")
            ) {
                Text("حفظ التعديلات", fontWeight = FontWeight.Bold)
            }
        }
    )

    if (showCityPicker) {
        CityPresetPickerDialog(
            selectedCityName = cityName,
            onDismiss = { showCityPicker = false },
            onSelectCity = { city ->
                cityName = city.name
                countryName = city.country
                showCityPicker = false
            }
        )
    }
}

@Composable
fun CityPresetPickerDialog(
    selectedCityName: String,
    onDismiss: () -> Unit,
    onSelectCity: (CityPreset) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("اختيار المدينة والدولة", fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(PresetCities.all, key = { "${it.name}_${it.country}" }) { city ->
                    val isSelected = city.name == selectedCityName
                    Surface(
                        onClick = { onSelectCity(city) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) WarmGoldGlow.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("city_picker_item_${city.englishName.lowercase().replace(" ", "_")}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${city.name} — ${city.country}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) WarmGoldGlow else MaterialTheme.colorScheme.onSurface
                            )
                            if (isSelected) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = WarmGoldGlow, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

internal fun formatSignedOffsetLabel(offset: Int): String = when {
    offset > 0 -> "+$offset يوم"
    offset < 0 -> "$offset يوم"
    else -> "تلقائي (0)"
}
