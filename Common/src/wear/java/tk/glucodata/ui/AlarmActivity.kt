package tk.glucodata.ui

import androidx.compose.foundation.layout.offset
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import tk.glucodata.CurrentDisplaySource
import tk.glucodata.Log
import tk.glucodata.Notify
import tk.glucodata.R
import tk.glucodata.alerts.AlertRepository
import tk.glucodata.alerts.AlertType
import tk.glucodata.receivers.AlarmActionReceiver
import tk.glucodata.ui.screens.glucoseColor
import tk.glucodata.ui.screens.trendArrow
import tk.glucodata.ui.theme.WearJugglucoTheme
import tk.glucodata.ui.symbols.Symbols
import tk.glucodata.ui.theme.Cockpit
import tk.glucodata.ui.theme.PlexDataCondensed

class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        turnScreenOnAndKeyguard()
        showAlarmContent()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        turnScreenOnAndKeyguard()
        showAlarmContent()
    }

    override fun onStart() {
        super.onStart()
        if (closeIfAcknowledged()) return
        Notify.setAlarmUiVisible(true)
        observeAcknowledgement()
        turnScreenOnAndKeyguard()
    }

    override fun onStop() {
        AlarmActivityAccess.removeObserver(this)
        Notify.setAlarmUiVisible(false)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onStop()
    }

    private fun observeAcknowledgement() {
        AlarmActivityAccess.removeObserver(this)
        if (intent.getStringExtra(Notify.EXTRA_CUSTOM_ALERT_ID) == null) {
            AlarmActivityAccess.observeAcknowledgement(this, intent.getIntExtra(EXTRA_ALERT_TYPE_ID, -1)) { finish() }
        }
    }

    private fun closeIfAcknowledged(): Boolean {
        if (!AlarmActivityAccess.isAcknowledged(intent)) return false
        finish()
        return true
    }

    private fun showAlarmContent() {
        if (closeIfAcknowledged()) return
        observeAcknowledgement()
        val model = buildUiModel()
        Notify.cancelQueuedAlarmActivityLaunch(
            Notify.resolveAlertKind(model.alertTypeId),
            intent.getStringExtra(Notify.EXTRA_CUSTOM_ALERT_ID),
            "wear-alarm-activity-visible"
        )

        setContent {
            WearJugglucoTheme {
                AlarmContent(
                    model = model,
                    onSnooze = {
                        sendAlarmAction(
                            action = AlarmActionReceiver.ACTION_SNOOZE,
                            snoozeMinutes = model.snoozeMinutes
                        )
                    },
                    onDismiss = {
                        sendAlarmAction(action = AlarmActionReceiver.ACTION_DISMISS)
                    }
                )
            }
        }
    }

    internal fun buildUiModel(
        sourceIntent: Intent = intent,
        liveSnapshot: CurrentDisplaySource.Snapshot? = runCatching { CurrentDisplaySource.resolveCurrent() }.getOrNull(),
    ): AlarmUiModel {
        val alertTypeId = sourceIntent.getIntExtra(EXTRA_ALERT_TYPE_ID, -1)
        val alertType = AlertType.fromId(Notify.resolveAlertKind(alertTypeId))
        val isTest = sourceIntent.getBooleanExtra(Notify.EXTRA_ALARM_TEST, false)
        // A manual test carries its own sample value and direction arrow; keep them
        // instead of overwriting the screen with the live sensor reading.
        val snapshot = if (isTest) null else liveSnapshot
        val fallback = fallbackGlucose(sourceIntent)
        val rate = snapshot?.rate ?: sourceIntent.getFloatExtra(EXTRA_RATE, Float.NaN)
        val alertLabel = alertType?.let { getString(it.nameResId) }
            ?: sourceIntent.getStringExtra(EXTRA_ALARM_MESSAGE).orEmpty()
                .ifBlank { sourceIntent.getStringExtra(EXTRA_ALARM_TYPE).orEmpty() }
                .ifBlank { getString(R.string.alarms) }
        val snoozeMinutes = alertType?.let {
            runCatching { AlertRepository.loadConfig(it).defaultSnoozeMinutes }.getOrDefault(DEFAULT_SNOOZE_MINUTES)
        } ?: DEFAULT_SNOOZE_MINUTES

        return AlarmUiModel(
            alertTypeId = alertTypeId,
            alertLabel = alertLabel,
            primaryGlucose = snapshot?.primaryStr ?: fallback.primary,
            secondaryGlucose = snapshot?.secondaryStr ?: fallback.secondary,
            trend = trendArrow(rate),
            glucoseColor = snapshot?.let { glucoseColor(it) },
            snoozeMinutes = snoozeMinutes
        )
    }

    private fun fallbackGlucose(intent: Intent): FallbackGlucose {
        val source = intent.getStringExtra(EXTRA_GLUCOSE_VAL).orEmpty()
            .ifBlank { intent.getStringExtra(EXTRA_ALARM_MESSAGE).orEmpty() }
        val match = GLUCOSE_VALUE_REGEX.find(source)
        if (match == null) {
            return FallbackGlucose(primary = "---", secondary = null)
        }
        val value = match.value.trim()
        return FallbackGlucose(primary = value, secondary = null)
    }

    private fun sendAlarmAction(action: String, snoozeMinutes: Int? = null) {
        val alertTypeId = intent.getIntExtra(EXTRA_ALERT_TYPE_ID, -1)
        val customAlertId = intent.getStringExtra(Notify.EXTRA_CUSTOM_ALERT_ID)
        val actionIntent = Intent(this, AlarmActionReceiver::class.java).apply {
            this.action = action
            putExtra(AlarmActionReceiver.EXTRA_ALERT_TYPE_ID, alertTypeId)
            if (!customAlertId.isNullOrBlank()) {
                putExtra(Notify.EXTRA_CUSTOM_ALERT_ID, customAlertId)
            }
            if (snoozeMinutes != null) {
                putExtra(AlarmActionReceiver.EXTRA_SNOOZE_MINUTES, snoozeMinutes)
            }
        }
        try {
            sendBroadcast(actionIntent)
        } catch (t: Throwable) {
            Log.stack(LOG_ID, "send alarm action", t)
        } finally {
            finish()
        }
    }

    private fun turnScreenOnAndKeyguard() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            keyguardManager?.requestDismissKeyguard(this, null)
        }
    }

    data class AlarmUiModel(
        val alertTypeId: Int,
        val alertLabel: String,
        val primaryGlucose: String,
        val secondaryGlucose: String?,
        val trend: String,
        val glucoseColor: Color?,
        val snoozeMinutes: Int
    )

    private data class FallbackGlucose(
        val primary: String,
        val secondary: String?
    )

    companion object {
        private const val LOG_ID = "WearAlarmActivity"
        private const val DEFAULT_SNOOZE_MINUTES = 15
        private val GLUCOSE_VALUE_REGEX = Regex("\\d+(?:[.,]\\d+)?")

        const val EXTRA_GLUCOSE_VAL = "EXTRA_GLUCOSE_VAL"
        const val EXTRA_ALARM_TYPE = "EXTRA_ALARM_TYPE"
        const val EXTRA_ALARM_MESSAGE = "EXTRA_ALARM_MESSAGE"
        const val EXTRA_ALERT_TYPE_ID = "EXTRA_ALERT_TYPE_ID"
        const val EXTRA_RATE = "EXTRA_RATE"
    }
}

@Composable
private fun AlarmContent(
    model: AlarmActivity.AlarmUiModel,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit
) {
    val glucoseColor = model.glucoseColor ?: Cockpit.Primary
    val displayTrend = remember(model.trend) { model.trend.takeIf { it.isNotBlank() } }
    // On small watches the hint would take the room the reading needs; the swipe
    // still works there, the buttons are the primary way out anyway.
    val showSwipeHint = LocalConfiguration.current.screenHeightDp >= SWIPE_HINT_MIN_SCREEN_DP
    var dragX by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Cockpit.Background)
            .pointerInput(model.alertLabel) {
                // Swipe the alarm away to dismiss it; the buttons stay as the
                // accessible alternative (and Snooze has no swipe equivalent).
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (abs(dragX) > 120f) onDismiss() else dragX = 0f
                    },
                    onDragCancel = { dragX = 0f },
                ) { _, amount ->
                    dragX += amount
                }
            }
            .offset { IntOffset(dragX.roundToInt(), 0) }
            .padding(start = 18.dp, top = 16.dp, end = 18.dp, bottom = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The action buttons keep their own height at the bottom. In the old single
        // Column the reading block used all height on small round watches and the
        // button Row was measured to zero height: only the tone played, with nothing
        // to tap. A weighted reading block above the buttons cannot squeeze them.
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = model.alertLabel,
                style = MaterialTheme.typography.titleMedium,
                color = Cockpit.Alarm,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = model.primaryGlucose,
                    fontFamily = PlexDataCondensed,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 50.sp,
                    lineHeight = 54.sp,
                    color = glucoseColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
                if (displayTrend != null) {
                    Text(
                        text = displayTrend,
                        style = MaterialTheme.typography.displaySmall,
                        color = Cockpit.TextPrimary,
                        modifier = Modifier.padding(start = 4.dp),
                        maxLines = 1,
                    )
                }
            }
            model.secondaryGlucose?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelMedium,
                    color = Cockpit.TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
                )
            }
            if (showSwipeHint) {
                Text(
                    text = stringResource(R.string.wear_alarm_swipe_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = Cockpit.TextMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        ) {
            AlarmActionButton(
                text = stringResource(R.string.snooze),
                onClick = onSnooze,
                leadingIcon = Symbols.SnoozeFilled,
                primary = true,
                modifier = Modifier.weight(1f),
            )
            AlarmActionButton(
                text = stringResource(R.string.notification_dismiss_action_dismiss),
                onClick = onDismiss,
                leadingIcon = Symbols.CloseFilled,
                primary = false,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Below this screen height (dp) the swipe hint is left out so the reading fits. */
private const val SWIPE_HINT_MIN_SCREEN_DP = 208

/**
 * Compact alarm action for the two-button row. The shared [CockpitButton] is built
 * for full-width rows: its 16dp side padding and 18dp icon leave no room for the
 * label when two buttons share a small round watch. This keeps the same pill look
 * with a readable label and a 44dp touch height.
 */
@Composable
private fun AlarmActionButton(
    text: String,
    onClick: () -> Unit,
    leadingIcon: ImageVector,
    primary: Boolean,
    modifier: Modifier = Modifier,
) {
    val background = if (primary) Cockpit.Primary else Cockpit.SurfaceRaised
    val contentColor = if (primary) Cockpit.OnPrimary else Cockpit.TextPrimary
    Row(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(CircleShape)
            .background(background)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(3.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 14.sp),
            color = contentColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
