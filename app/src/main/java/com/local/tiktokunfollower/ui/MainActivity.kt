package com.local.tiktokunfollower.ui

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.local.tiktokunfollower.data.AppPreferences
import com.local.tiktokunfollower.service.TikTokUnfollowService
import com.local.tiktokunfollower.state.AutomationStatus
import com.local.tiktokunfollower.state.UnfollowState
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            // Optional permission: automation works regardless of notification grant.
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = AppPreferences(applicationContext)
        UnfollowState.loadFromPreferences(prefs)
        requestNotificationPermissionIfNeeded()

        setContent {
            TikTokUnfollowerTheme {
                DashboardScreen(prefs = prefs)
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

private val BgCharcoal = Color(0xFF0B0D12)
private val CardSurface = Color(0xFF151822)
private val CardBorder = Color(0xFF232838)
private val AccentCyan = Color(0xFF25F4EE)
private val DangerCoral = Color(0xFFFE2C55)
private val SuccessEmerald = Color(0xFF22C55E)
private val WarningAmber = Color(0xFFF59E0B)
private val TextPrimary = Color(0xFFF1F5F9)
private val TextMuted = Color(0xFF94A3B8)

private val AppDarkColorScheme = darkColorScheme(
    primary = AccentCyan,
    onPrimary = Color(0xFF051317),
    background = BgCharcoal,
    surface = CardSurface,
    surfaceVariant = Color(0xFF1E2332),
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextMuted,
    error = DangerCoral,
    onError = Color.White
)

@Composable
private fun TikTokUnfollowerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppDarkColorScheme,
        content = content
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DashboardScreen(prefs: AppPreferences) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isServiceEnabled by remember { mutableStateOf(isAccessibilityServiceEnabled(context)) }
    var whitelistInput by remember { mutableStateOf("") }

    val status by UnfollowState.status.collectAsStateWithLifecycle()
    val unfollowedCount by UnfollowState.unfollowedCount.collectAsStateWithLifecycle()
    val maxLimit by UnfollowState.maxLimit.collectAsStateWithLifecycle()
    val minDelay by UnfollowState.minDelaySeconds.collectAsStateWithLifecycle()
    val maxDelay by UnfollowState.maxDelaySeconds.collectAsStateWithLifecycle()
    val floatingEnabled by UnfollowState.floatingControlEnabled.collectAsStateWithLifecycle()
    val statusMessage by UnfollowState.statusMessage.collectAsStateWithLifecycle()
    val whitelist by UnfollowState.whitelist.collectAsStateWithLifecycle()

    val isActive = status != AutomationStatus.IDLE
    val isPaused = status == AutomationStatus.PAUSED

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isServiceEnabled = isAccessibilityServiceEnabled(context)
                UnfollowState.resetIfIdle()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        containerColor = BgCharcoal,
        bottomBar = {
            Surface(
                color = BgCharcoal,
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isActive) {
                        OutlinedButton(
                            onClick = { UnfollowState.togglePause() },
                            border = BorderStroke(1.dp, if (isPaused) AccentCyan else WarningAmber),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                        ) {
                            Text(
                                text = if (isPaused) "RESUME" else "PAUSE",
                                color = if (isPaused) AccentCyan else WarningAmber,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (isActive) {
                                UnfollowState.stopSession("Stopped manually by user.")
                            } else if (!isServiceEnabled) {
                                UnfollowState.updateStatus("Enable Accessibility Service before starting.")
                            } else {
                                UnfollowState.startSession()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isActive) DangerCoral else AccentCyan,
                            contentColor = if (isActive) Color.White else Color(0xFF051317)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(if (isActive) 1.3f else 1f)
                            .height(52.dp)
                    ) {
                        Text(
                            text = if (isActive) "STOP AUTOMATION" else "START AUTOMATION",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Compact Header + Tappable Accessibility Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TikTok Unfollower",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                StatusPill(
                    label = if (isServiceEnabled) "Accessibility: ON" else "Accessibility: OFF",
                    tint = if (isServiceEnabled) SuccessEmerald else WarningAmber,
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                )
            }

            // Conditional Setup Card (hidden when Accessibility is ON)
            if (!isServiceEnabled) {
                DashboardCard {
                    Text(
                        text = "Accessibility Permission Required",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = WarningAmber
                    )
                    Text(
                        text = "Enable \"TikTok Unfollower Automation\" in Accessibility settings so the app can read TikTok's Following list.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                    OutlinedButton(
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        },
                        border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Accessibility Settings", color = AccentCyan)
                    }
                    Text(
                        text = "Android 13+: If the toggle is grayed out, open App Info > top-right menu (⋮) > Allow restricted settings.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }

            // Hero Progress Card
            DashboardCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Session Progress",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextMuted
                    )
                    val (stateLabel, stateColor) = when (status) {
                        AutomationStatus.RUNNING -> "RUNNING" to AccentCyan
                        AutomationStatus.PAUSED -> "PAUSED" to WarningAmber
                        AutomationStatus.IDLE -> "IDLE" to TextMuted
                    }
                    StatusPill(label = stateLabel, tint = stateColor)
                }

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "$unfollowedCount",
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = "/ $maxLimit",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextMuted,
                        modifier = Modifier.padding(bottom = 5.dp)
                    )
                }

                LinearProgressIndicator(
                    progress = { (unfollowedCount.toFloat() / maxLimit.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = if (isPaused) WarningAmber else AccentCyan,
                    trackColor = CardBorder
                )

                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }

            // Refined Session Settings Card
            DashboardCard {
                Text(
                    text = "Session Settings",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )

                StepperSliderRow(
                    label = "Max Unfollow Limit",
                    valueText = "$maxLimit",
                    value = maxLimit.toFloat(),
                    valueRange = AppPreferences.MIN_LIMIT.toFloat()..AppPreferences.MAX_LIMIT.toFloat(),
                    enabled = !isActive,
                    onDecrement = { UnfollowState.setMaxLimit(maxLimit - 5, prefs) },
                    onIncrement = { UnfollowState.setMaxLimit(maxLimit + 5, prefs) },
                    onValueChange = { UnfollowState.setMaxLimit(it.roundToInt(), prefs) }
                )

                HorizontalDivider(color = CardBorder)

                StepperSliderRow(
                    label = "Min Delay",
                    valueText = String.format(Locale.US, "%.1fs", minDelay),
                    value = minDelay,
                    valueRange = AppPreferences.MIN_DELAY_MIN..AppPreferences.MIN_DELAY_MAX,
                    enabled = !isActive,
                    onDecrement = {
                        val next = ((minDelay - 0.2f) * 10f).roundToInt() / 10f
                        UnfollowState.setDelayRange(next, maxDelay.coerceAtLeast(next), prefs)
                    },
                    onIncrement = {
                        val next = ((minDelay + 0.2f) * 10f).roundToInt() / 10f
                        UnfollowState.setDelayRange(next, maxDelay.coerceAtLeast(next), prefs)
                    },
                    onValueChange = { raw ->
                        val snapped = (raw * 10f).roundToInt() / 10f
                        UnfollowState.setDelayRange(snapped, maxDelay.coerceAtLeast(snapped), prefs)
                    }
                )

                StepperSliderRow(
                    label = "Max Delay",
                    valueText = String.format(Locale.US, "%.1fs", maxDelay),
                    value = maxDelay,
                    valueRange = AppPreferences.MAX_DELAY_MIN..AppPreferences.MAX_DELAY_MAX,
                    enabled = !isActive,
                    onDecrement = {
                        val next = ((maxDelay - 0.2f) * 10f).roundToInt() / 10f
                        UnfollowState.setDelayRange(minDelay.coerceAtMost(next), next, prefs)
                    },
                    onIncrement = {
                        val next = ((maxDelay + 0.2f) * 10f).roundToInt() / 10f
                        UnfollowState.setDelayRange(minDelay.coerceAtMost(next), next, prefs)
                    },
                    onValueChange = { raw ->
                        val snapped = (raw * 10f).roundToInt() / 10f
                        UnfollowState.setDelayRange(minDelay.coerceAtMost(snapped), snapped, prefs)
                    }
                )

                HorizontalDivider(color = CardBorder)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Floating Overlay Control",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Draggable counter + Pause/Stop pill over TikTok",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                    Switch(
                        checked = floatingEnabled,
                        onCheckedChange = { UnfollowState.setFloatingControlEnabled(it, prefs) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF051317),
                            checkedTrackColor = AccentCyan,
                            uncheckedTrackColor = CardBorder
                        )
                    )
                }
            }

            // Whitelist Card
            DashboardCard {
                Text(
                    text = "Whitelist (${whitelist.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = whitelistInput,
                        onValueChange = { whitelistInput = it },
                        placeholder = { Text("@username or name", color = TextMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentCyan,
                            unfocusedBorderColor = CardBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (UnfollowState.addToWhitelist(whitelistInput, prefs)) {
                                whitelistInput = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentCyan,
                            contentColor = Color(0xFF051317)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text("Add", fontWeight = FontWeight.Bold)
                    }
                }

                if (whitelist.isEmpty()) {
                    Text(
                        text = "No protected accounts yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        whitelist.sorted().forEach { entry ->
                            InputChip(
                                selected = false,
                                onClick = { UnfollowState.removeFromWhitelist(entry, prefs) },
                                label = { Text(entry, color = TextPrimary) },
                                shape = RoundedCornerShape(999.dp),
                                colors = InputChipDefaults.inputChipColors(
                                    containerColor = Color(0xFF1E2332)
                                ),
                                border = InputChipDefaults.inputChipBorder(
                                    enabled = true,
                                    selected = false,
                                    borderColor = CardBorder
                                ),
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove $entry",
                                        tint = TextMuted,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardCard(content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun StatusPill(
    label: String,
    tint: Color,
    onClick: (() -> Unit)? = null
) {
    Surface(
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(999.dp),
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    ) {
        Text(
            text = label,
            color = tint,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun StepperSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SmallStepButton(text = "−", enabled = enabled, onClick = onDecrement)
                Surface(
                    color = AccentCyan.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = valueText,
                        color = AccentCyan,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                SmallStepButton(text = "+", enabled = enabled, onClick = onIncrement)
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = AccentCyan,
                activeTrackColor = AccentCyan,
                inactiveTrackColor = CardBorder
            )
        )
    }
}

@Composable
private fun SmallStepButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.size(28.dp)
    ) {
        Text(
            text = text,
            color = if (enabled) TextPrimary else TextMuted,
            fontWeight = FontWeight.Bold
        )
    }
}

private fun isAccessibilityServiceEnabled(context: Context): Boolean {
    val expectedComponent = ComponentName(context, TikTokUnfollowService::class.java)
    val enabledServices = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ) ?: return false

    return enabledServices.split(':').any { entry ->
        val component = ComponentName.unflattenFromString(entry)
        component != null && component == expectedComponent
    }
}
