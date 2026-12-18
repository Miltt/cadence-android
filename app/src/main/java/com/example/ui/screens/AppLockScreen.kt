package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.security.AppLockManager
import com.example.ui.theme.MonoChipTextStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class PinFlowMode {
    UNLOCK,
    SETUP,
    CHANGE,
    DISABLE
}

private enum class PinStage {
    VERIFY_CURRENT,
    ENTER_NEW,
    CONFIRM_NEW
}

@Composable
fun AppLockScreen(
    mode: PinFlowMode,
    biometricEnabled: Boolean,
    lockoutUntilEpochMs: Long,
    onVerifyPin: suspend (String) -> Boolean,
    onSetNewPin: (String) -> Unit,
    onDisablePin: () -> Unit,
    onTriggerBiometric: () -> Unit,
    onCancel: (() -> Unit)? = null,
    externalError: String? = null,
    onClearExternalError: () -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var stage by remember(mode) {
        mutableStateOf(
            when (mode) {
                PinFlowMode.SETUP -> PinStage.ENTER_NEW
                PinFlowMode.UNLOCK, PinFlowMode.CHANGE, PinFlowMode.DISABLE -> PinStage.VERIFY_CURRENT
            }
        )
    }
    var enteredPin by remember { mutableStateOf("") }
    var firstNewPin by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }
    var shakeTrigger by remember { mutableIntStateOf(0) }
    val shakeOffset = remember { Animatable(0f) }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val remainingLockoutSec = ((lockoutUntilEpochMs - nowMs) / 1000L).coerceAtLeast(0L)
    val isLockedOut = stage == PinStage.VERIFY_CURRENT && remainingLockoutSec > 0L

    LaunchedEffect(lockoutUntilEpochMs) {
        while (System.currentTimeMillis() < lockoutUntilEpochMs) {
            nowMs = System.currentTimeMillis()
            delay(500L)
        }
        nowMs = System.currentTimeMillis()
    }

    // Auto-trigger biometric prompt once when opening the unlock screen
    LaunchedEffect(mode, biometricEnabled) {
        if (mode == PinFlowMode.UNLOCK && biometricEnabled && !isLockedOut) {
            delay(180L)
            onTriggerBiometric()
        }
    }

    LaunchedEffect(shakeTrigger) {
        if (shakeTrigger > 0) {
            val offsets = listOf(-18f, 18f, -14f, 14f, -8f, 8f, 0f)
            for (target in offsets) {
                shakeOffset.animateTo(target, animationSpec = tween(durationMillis = 38))
            }
        }
    }

    if (onCancel != null) {
        BackHandler(onBack = onCancel)
    }

    val title = when (mode) {
        PinFlowMode.UNLOCK -> "Cadence is Locked"
        PinFlowMode.SETUP -> when (stage) {
            PinStage.ENTER_NEW -> "Create a 4-Digit PIN"
            PinStage.CONFIRM_NEW -> "Confirm Your PIN"
            PinStage.VERIFY_CURRENT -> "Create a 4-Digit PIN"
        }
        PinFlowMode.CHANGE -> when (stage) {
            PinStage.VERIFY_CURRENT -> "Enter Current PIN"
            PinStage.ENTER_NEW -> "Enter New 4-Digit PIN"
            PinStage.CONFIRM_NEW -> "Confirm New PIN"
        }
        PinFlowMode.DISABLE -> "Verify PIN to Disable Lock"
    }

    val subtitle = when {
        isLockedOut -> "Too many attempts. Try again in ${remainingLockoutSec}s."
        !localError.isNullOrBlank() -> localError!!
        !externalError.isNullOrBlank() -> externalError
        mode == PinFlowMode.UNLOCK && biometricEnabled -> "Enter your PIN or use biometrics"
        mode == PinFlowMode.UNLOCK -> "Enter your 4-digit PIN to continue"
        stage == PinStage.CONFIRM_NEW -> "Re-enter the same PIN to confirm"
        else -> "Protect your subscriptions and spending insights"
    }

    val isErrorState = isLockedOut || !localError.isNullOrBlank() || !externalError.isNullOrBlank()

    fun handleCompletePin(pin: String) {
        if (isVerifying || isLockedOut) return
        scope.launch {
            isVerifying = true
            try {
                when (stage) {
                    PinStage.VERIFY_CURRENT -> {
                        val valid = onVerifyPin(pin)
                        if (valid) {
                            enteredPin = ""
                            localError = null
                            when (mode) {
                                PinFlowMode.UNLOCK -> Unit // ViewModel unlocks automatically
                                PinFlowMode.CHANGE -> stage = PinStage.ENTER_NEW
                                PinFlowMode.DISABLE -> onDisablePin()
                                PinFlowMode.SETUP -> stage = PinStage.ENTER_NEW
                            }
                        } else {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            enteredPin = ""
                            localError = "Incorrect PIN. Try again."
                            shakeTrigger++
                        }
                    }
                    PinStage.ENTER_NEW -> {
                        firstNewPin = pin
                        enteredPin = ""
                        localError = null
                        stage = PinStage.CONFIRM_NEW
                    }
                    PinStage.CONFIRM_NEW -> {
                        if (pin == firstNewPin) {
                            enteredPin = ""
                            localError = null
                            onSetNewPin(pin)
                        } else {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            enteredPin = ""
                            firstNewPin = ""
                            localError = "PINs didn't match. Please try again."
                            stage = PinStage.ENTER_NEW
                            shakeTrigger++
                        }
                    }
                }
            } finally {
                isVerifying = false
            }
        }
    }

    fun onDigitPressed(digit: Int) {
        if (isVerifying || isLockedOut || enteredPin.length >= AppLockManager.PIN_LENGTH) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        localError = null
        onClearExternalError()
        val next = enteredPin + digit.toString()
        enteredPin = next
        if (next.length == AppLockManager.PIN_LENGTH) {
            handleCompletePin(next)
        }
    }

    fun onBackspacePressed() {
        if (isVerifying || enteredPin.isEmpty()) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        enteredPin = enteredPin.dropLast(1)
    }

    val primaryGlow = MaterialTheme.colorScheme.primary
    val secondaryGlow = MaterialTheme.colorScheme.secondary

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("app_lock_screen"),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(primaryGlow.copy(alpha = 0.14f), Color.Transparent),
                            center = Offset(size.width * 0.5f, size.height * 0.16f),
                            radius = size.width * 0.75f
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(secondaryGlow.copy(alpha = 0.08f), Color.Transparent),
                            center = Offset(size.width * 0.85f, size.height * 0.85f),
                            radius = size.width * 0.65f
                        )
                    )
                }
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            if (onCancel != null) {
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                        .testTag("pin_cancel_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cancel PIN setup",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Column(
                modifier = Modifier
                    .widthIn(max = 380.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                            RoundedCornerShape(20.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "App lock",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = subtitle,
                    style = if (isErrorState) MonoChipTextStyle else MaterialTheme.typography.bodyMedium,
                    color = if (isErrorState) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier.height(38.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                // 4 PIN Dots
                Row(
                    modifier = Modifier
                        .offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
                        .testTag("pin_dots_row"),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(AppLockManager.PIN_LENGTH) { index ->
                        val filled = index < enteredPin.length
                        val dotSize by animateDpAsState(
                            targetValue = if (filled) 18.dp else 14.dp,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "pin_dot_size"
                        )
                        val dotColor by animateColorAsState(
                            targetValue = when {
                                isErrorState -> MaterialTheme.colorScheme.error
                                filled -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.outline
                            },
                            label = "pin_dot_color"
                        )
                        Box(
                            modifier = Modifier
                                .size(22.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(dotSize)
                                    .clip(CircleShape)
                                    .background(if (filled) dotColor else Color.Transparent)
                                    .border(2.dp, dotColor, CircleShape)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(34.dp))

                // 3x4 Tactile Numeric Keypad
                val rows = listOf(
                    listOf(1, 2, 3),
                    listOf(4, 5, 6),
                    listOf(7, 8, 9)
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    rows.forEach { rowDigits ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(22.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            rowDigits.forEach { digit ->
                                PinDigitKey(
                                    digit = digit,
                                    enabled = !isVerifying && !isLockedOut,
                                    onClick = { onDigitPressed(digit) }
                                )
                            }
                        }
                    }

                    // Bottom row: Biometric | 0 | Backspace
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (mode == PinFlowMode.UNLOCK && biometricEnabled) {
                            Surface(
                                onClick = onTriggerBiometric,
                                enabled = !isVerifying,
                                modifier = Modifier
                                    .size(72.dp)
                                    .testTag("pin_key_biometric"),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                )
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Fingerprint,
                                        contentDescription = "Unlock with biometrics",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.size(72.dp))
                        }

                        PinDigitKey(
                            digit = 0,
                            enabled = !isVerifying && !isLockedOut,
                            onClick = { onDigitPressed(0) }
                        )

                        Surface(
                            onClick = ::onBackspacePressed,
                            enabled = enteredPin.isNotEmpty() && !isVerifying,
                            modifier = Modifier
                                .size(72.dp)
                                .testTag("pin_key_backspace"),
                            shape = CircleShape,
                            color = Color.Transparent
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                                    contentDescription = "Delete last digit",
                                    tint = if (enteredPin.isNotEmpty()) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                    },
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }

                if (mode == PinFlowMode.UNLOCK && biometricEnabled) {
                    Spacer(modifier = Modifier.height(18.dp))
                    TextButton(
                        onClick = onTriggerBiometric,
                        modifier = Modifier.testTag("unlock_biometrics_text_button")
                    ) {
                        Text("Use Fingerprint / Face Unlock")
                    }
                }
            }
        }
    }
}

@Composable
private fun PinDigitKey(
    digit: Int,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(72.dp)
            .testTag("pin_key_$digit"),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = digit.toString(),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                }
            )
        }
    }
}
