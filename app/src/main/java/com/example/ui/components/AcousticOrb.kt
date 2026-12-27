package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldPulse
import com.example.ui.theme.IndigoAura
import com.example.ui.theme.OfflineAmber
import com.example.voice.VoiceStageState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AcousticOrb(
    stage: VoiceStageState,
    isOnline: Boolean,
    isSpeaking: Boolean,
    amplitude: Float,
    onOrbClick: () -> Unit,
    modifier: Modifier = Modifier,
    orbSize: Dp = 216.dp
) {
    val isListening = stage is VoiceStageState.Listening
    val isStreaming = stage is VoiceStageState.Streaming
    val isThinking = stage is VoiceStageState.Thinking
    val isError = stage is VoiceStageState.Error

    val targetPrimaryColor = when {
        isError -> CoralAlert
        isListening -> ElectricCyan
        isSpeaking || isStreaming -> EmeraldPulse
        isThinking -> IndigoAura
        !isOnline -> OfflineAmber
        else -> ElectricCyan
    }

    val primaryColor by animateColorAsState(
        targetValue = targetPrimaryColor,
        animationSpec = tween(durationMillis = 280),
        label = "orb_primary_color"
    )

    val secondaryColor by animateColorAsState(
        targetValue = when {
            isError -> CoralAlert.copy(alpha = 0.5f)
            isListening -> EmeraldPulse
            isSpeaking || isStreaming -> ElectricCyan
            !isOnline -> OfflineAmber.copy(alpha = 0.55f)
            else -> IndigoAura
        },
        animationSpec = tween(durationMillis = 320),
        label = "orb_secondary_color"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "orb_motion")
    val idleBreath by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idle_breath"
    )

    val orbitAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isThinking || isStreaming || isListening) 2600 else 7500,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit_angle"
    )

    val speakingPulse by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(360, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "speaking_pulse"
    )

    val smoothAmplitude by animateFloatAsState(
        targetValue = when {
            isListening -> amplitude.coerceIn(0.15f, 1f)
            isSpeaking || isStreaming -> speakingPulse
            isThinking -> 0.45f
            else -> 0.12f + (idleBreath * 0.1f)
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "smooth_amp"
    )

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .size(orbSize)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = primaryColor),
                role = Role.Button,
                onClick = onOrbClick
            )
            .testTag("voice_orb_button"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension / 2f

            // Outer ambient glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.24f + smoothAmplitude * 0.18f),
                        secondaryColor.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxRadius
                ),
                radius = maxRadius,
                center = center
            )

            // Concentric pulse rings
            val ringBase = maxRadius * 0.56f
            for (ringIdx in 0..2) {
                val expand = (ringIdx * 0.11f) + smoothAmplitude * (0.08f + ringIdx * 0.04f)
                val ringRadius = (ringBase * (1f + expand)).coerceAtMost(maxRadius * 0.96f)
                drawCircle(
                    color = primaryColor.copy(alpha = (0.34f - ringIdx * 0.09f).coerceAtLeast(0.06f)),
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = (2.2f - ringIdx * 0.4f).dp.toPx())
                )
            }

            // 24 radial harmonic equalizer ticks around core
            val tickCount = 24
            val innerTickR = maxRadius * 0.47f
            for (i in 0 until tickCount) {
                val rad = ((i * (360f / tickCount)) + orbitAngle * 0.4f) * (PI / 180.0)
                val harmonic = sin((i * 1.4) + (orbitAngle * 0.05)).toFloat() * 0.5f + 0.5f
                val tickLen = maxRadius * (0.05f + smoothAmplitude * 0.14f * harmonic)
                val start = Offset(
                    x = center.x + (cos(rad) * innerTickR).toFloat(),
                    y = center.y + (sin(rad) * innerTickR).toFloat()
                )
                val end = Offset(
                    x = center.x + (cos(rad) * (innerTickR + tickLen)).toFloat(),
                    y = center.y + (sin(rad) * (innerTickR + tickLen)).toFloat()
                )
                drawLine(
                    color = if (i % 2 == 0) primaryColor else secondaryColor,
                    start = start,
                    end = end,
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Rotating telemetry arc
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color.Transparent,
                        primaryColor.copy(alpha = 0.85f),
                        secondaryColor,
                        Color.Transparent
                    )
                ),
                startAngle = orbitAngle,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(center.x - maxRadius * 0.72f, center.y - maxRadius * 0.72f),
                size = androidx.compose.ui.geometry.Size(maxRadius * 1.44f, maxRadius * 1.44f),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )

            // Solid studio core sphere
            val coreRadius = maxRadius * (0.37f + smoothAmplitude * 0.04f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.95f),
                        secondaryColor.copy(alpha = 0.85f),
                        Color(0xFF0A162B)
                    ),
                    center = Offset(center.x - coreRadius * 0.25f, center.y - coreRadius * 0.25f),
                    radius = coreRadius * 1.4f
                ),
                radius = coreRadius,
                center = center
            )
        }

        val icon = when {
            isListening -> Icons.Rounded.Stop
            isSpeaking || isStreaming || isThinking -> Icons.Rounded.GraphicEq
            !isOnline -> Icons.Rounded.WifiOff
            else -> Icons.Rounded.Mic
        }

        Icon(
            imageVector = icon,
            contentDescription = stringResource(R.string.cd_voice_orb),
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(34.dp)
        )
    }
}
