package com.example.ui.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.LocalPreferencesStore
import com.example.domain.model.AppLanguage
import com.example.domain.model.AudioCatalog
import com.example.domain.model.PrayerType
import com.example.domain.model.UserPreferences
import com.example.service.AdhanForegroundService
import com.example.service.AlarmScheduler
import com.example.ui.i18n.displayName
import com.example.ui.i18n.tr
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.DeepMosqueEmerald
import com.example.ui.theme.NightSkyDeep
import com.example.ui.theme.SalatiTheme
import com.example.ui.theme.SoftCream
import com.example.ui.theme.WarmGoldGlow

class AdhanAlertActivity : ComponentActivity() {
    private var activePrayerType by mutableStateOf(PrayerType.FAJR)
    private var activeMuezzinId by mutableStateOf("alafasy")

    private fun wakeAndShowOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun applyIntentExtras(intent: Intent?) {
        val prayerName = intent?.getStringExtra(AlarmScheduler.EXTRA_PRAYER_TYPE)
        activePrayerType = enumValues<PrayerType>().firstOrNull { it.name == prayerName }
            ?: PrayerType.FAJR
        activeMuezzinId = intent?.getStringExtra(AlarmScheduler.EXTRA_MUEZZIN_ID) ?: "alafasy"
    }

    private var hasObservedActive = false
    private val finishedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AdhanForegroundService.ACTION_ADHAN_FINISHED) {
                closeAndReleaseScreen()
            }
        }
    }

    private fun closeAndReleaseScreen() {
        if (isFinishing || isDestroyed) return
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            runCatching { finishAndRemoveTask() }.onFailure { finish() }
        } else {
            finish()
        }
    }

    private fun registerAdhanLifecycleObservers() {
        ContextCompat.registerReceiver(
            this,
            finishedReceiver,
            IntentFilter(AdhanForegroundService.ACTION_ADHAN_FINISHED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        lifecycleScope.launch {
            AdhanForegroundService.isAdhanActive.collect { active ->
                if (active) {
                    hasObservedActive = true
                } else if (hasObservedActive) {
                    closeAndReleaseScreen()
                }
            }
        }
        // Fallback safety guard in case AdhanAlertActivity was opened from a sound-only fallback
        // notification without an active foreground service: never keep the screen on forever.
        lifecycleScope.launch {
            delay(AdhanForegroundService.MAX_ADHAN_DURATION_MS)
            closeAndReleaseScreen()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        wakeAndShowOverLockScreen()
        applyIntentExtras(intent)
    }

    override fun onDestroy() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        runCatching { unregisterReceiver(finishedReceiver) }
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        wakeAndShowOverLockScreen()
        enableEdgeToEdge()
        applyIntentExtras(intent)
        registerAdhanLifecycleObservers()

        setContent {
            val prayerType = activePrayerType
            val voice = AudioCatalog.findMuezzin(activeMuezzinId)
            val prefs by androidx.compose.runtime.remember {
                LocalPreferencesStore(applicationContext).preferencesFlow
            }.collectAsStateWithLifecycle(initialValue = UserPreferences())
            val lang = prefs.appLanguage
            SalatiTheme(darkTheme = true, appLanguage = lang) {
                val pulse = rememberInfiniteTransition(label = "adhanPulse")
                val scale by pulse.animateFloat(
                    initialValue = 1f,
                    targetValue = 1.25f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1600, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "pulseScale"
                )
                val ringAlpha by pulse.animateFloat(
                    initialValue = 0.4f,
                    targetValue = 0.08f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1600, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "pulseAlpha"
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(NightSkyDeep, DeepMosqueEmerald, NightSkyDeep)
                            )
                        )
                        .safeDrawingPadding()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(160.dp)
                                    .scale(scale)
                                    .alpha(ringAlpha)
                                    .clip(CircleShape)
                                    .background(WarmGoldGlow)
                            )
                            Image(
                                painter = painterResource(R.drawable.ic_salati_logo),
                                contentDescription = stringResource(R.string.cd_app_logo),
                                modifier = Modifier
                                    .size(116.dp)
                                    .clip(CircleShape)
                            )
                        }

                        Spacer(Modifier.height(28.dp))

                        Text(
                            text = tr(stringResource(R.string.adhan_now_title), "It is time for prayer"),
                            style = MaterialTheme.typography.titleMedium,
                            color = WarmGoldGlow
                        )

                        Spacer(Modifier.height(8.dp))

                        Text(
                            text = tr("صلاة ${prayerType.arabicName}", "${prayerType.displayName(AppLanguage.ENGLISH)} Prayer"),
                            fontFamily = AmiriFontFamily,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.displayLarge,
                            color = SoftCream,
                            textAlign = TextAlign.Center
                        )

                        Spacer(Modifier.height(8.dp))

                        Text(
                            text = tr("بصوت الشيخ ${voice.name}", "By ${voice.displayName(AppLanguage.ENGLISH)}"),
                            style = MaterialTheme.typography.bodyLarge,
                            color = SoftCream.copy(alpha = 0.8f)
                        )

                        Spacer(Modifier.height(48.dp))

                        Button(
                            onClick = {
                                AdhanForegroundService.stop(this@AdhanAlertActivity)
                                closeAndReleaseScreen()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = WarmGoldGlow,
                                contentColor = DeepMosqueEmerald
                            ),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("stop_adhan_fullscreen_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsOff,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = tr(stringResource(R.string.stop_adhan), "Stop Adhan"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
