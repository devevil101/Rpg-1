package com.example.ui.game

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsKabaddi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.ArcaneCyan
import com.example.ui.theme.BronzeTrim
import com.example.ui.theme.CrimsonDeep
import com.example.ui.theme.CrimsonHp
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldStamina
import com.example.ui.theme.ObsidianNight
import com.example.ui.theme.ParchmentWhite
import com.example.ui.theme.RadiantGold
import com.example.ui.theme.RoyalAzure
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun CameraGestureLayer(
    onOrbitDrag: (dx: Float, dy: Float) -> Unit,
    onPinchZoom: (zoomFactor: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    if (pan.x != 0f || pan.y != 0f) {
                        onOrbitDrag(pan.x, pan.y)
                    }
                    if (zoom != 1f) {
                        onPinchZoom(zoom)
                    }
                }
            }
    )
}

@Composable
fun VirtualJoystick(
    isSprinting: Boolean,
    onMoveChanged: (x: Float, y: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val outerDiameter = 136.dp
    val knobDiameter = 56.dp
    val density = LocalDensity.current
    val maxRadiusPx = with(density) { (outerDiameter - knobDiameter).toPx() * 0.55f }

    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    val ringColor = if (isSprinting) RadiantGold else ArcaneCyan

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(outerDiameter)
            .testTag("virtual_joystick")
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { start ->
                        val center = Offset(size.width * 0.5f, size.height * 0.5f)
                        val delta = start - center
                        val dist = hypot(delta.x, delta.y)
                        val clamped = if (dist > maxRadiusPx && dist > 0.001f) {
                            delta * (maxRadiusPx / dist)
                        } else delta
                        knobOffset = clamped
                        onMoveChanged(clamped.x / maxRadiusPx, -clamped.y / maxRadiusPx)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val next = knobOffset + dragAmount
                        val dist = hypot(next.x, next.y)
                        val clamped = if (dist > maxRadiusPx && dist > 0.001f) {
                            next * (maxRadiusPx / dist)
                        } else next
                        knobOffset = clamped
                        onMoveChanged(clamped.x / maxRadiusPx, -clamped.y / maxRadiusPx)
                    },
                    onDragEnd = {
                        knobOffset = Offset.Zero
                        onMoveChanged(0f, 0f)
                    },
                    onDragCancel = {
                        knobOffset = Offset.Zero
                        onMoveChanged(0f, 0f)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension * 0.5f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x660B101B), Color(0xAA131C2E))
                ),
                radius = radius - 2.dp.toPx()
            )
            // Outer Sprint Threshold Ring
            drawCircle(
                color = ringColor.copy(alpha = if (isSprinting) 0.9f else 0.45f),
                radius = radius - 3.dp.toPx(),
                style = Stroke(width = 2.5.dp.toPx())
            )
            drawCircle(
                color = AntiqueGold.copy(alpha = 0.25f),
                radius = radius * 0.72f,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        // Tactile 3D Knob
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset { IntOffset(knobOffset.x.roundToInt(), knobOffset.y.roundToInt()) }
                .size(knobDiameter)
                .shadow(10.dp, CircleShape)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = if (isSprinting) {
                            listOf(RadiantGold, BronzeTrim)
                        } else {
                            listOf(Color(0xFF334155), ObsidianNight)
                        }
                    )
                )
                .border(2.dp, if (isSprinting) ParchmentWhite else AntiqueGold, CircleShape)
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(ringColor.copy(alpha = 0.85f))
            )
        }

        if (isSprinting) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = RadiantGold,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-8).dp)
            ) {
                Text(
                    text = stringResource(R.string.hud_sprint),
                    style = MaterialTheme.typography.labelSmall,
                    color = ObsidianNight,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
fun CombatActionCluster(
    comboStage: Int,
    dodgeCooldownFraction: Float,
    isGuarding: Boolean,
    onAttack: () -> Unit,
    onDodge: () -> Unit,
    onJump: () -> Unit,
    onGuardChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
    ) {
        // Upper Arc: Jump & Guard Shield
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HoldGuardButton(
                isGuarding = isGuarding,
                onGuardChanged = onGuardChanged
            )
            Tactile3DActionButton(
                size = 58.dp,
                icon = Icons.Filled.ArrowUpward,
                contentDescription = stringResource(R.string.cd_jump),
                topColor = Color(0xFF2563EB),
                bottomColor = RoyalAzure,
                borderColor = ArcaneCyan,
                onClick = onJump,
                testTag = "jump_button"
            )
        }

        // Lower Row: Dodge Roll + Primary Sword Attack Orb
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Box(contentAlignment = Alignment.Center) {
                Tactile3DActionButton(
                    size = 64.dp,
                    icon = Icons.Filled.Bolt,
                    contentDescription = stringResource(R.string.cd_dodge),
                    topColor = EmeraldStamina,
                    bottomColor = EmeraldDeep,
                    borderColor = if (dodgeCooldownFraction <= 0f) ParchmentWhite else Color.Gray,
                    onClick = onDodge,
                    testTag = "dodge_button"
                )
                if (dodgeCooldownFraction > 0f) {
                    Canvas(modifier = Modifier.size(64.dp)) {
                        drawArc(
                            color = ObsidianNight.copy(alpha = 0.65f),
                            startAngle = -90f,
                            sweepAngle = 360f * dodgeCooldownFraction,
                            useCenter = false,
                            style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
            }

            // Primary Sword Attack Button with Combo Stage Ring
            AttackComboOrb(
                comboStage = comboStage,
                onAttack = onAttack
            )
        }
    }
}

@Composable
private fun AttackComboOrb(
    comboStage: Int,
    onAttack: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "attack_scale"
    )

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (comboStage > 0) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = RadiantGold,
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                Text(
                    text = "COMBO $comboStage/3",
                    style = MaterialTheme.typography.labelSmall,
                    color = ObsidianNight,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(86.dp)
                .scale(scale)
                .shadow(14.dp, CircleShape)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(CrimsonHp, CrimsonDeep)
                    )
                )
                .border(3.dp, RadiantGold, CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onAttack
                )
                .testTag("attack_button")
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Filled.SportsKabaddi,
                    contentDescription = stringResource(R.string.cd_sword_attack),
                    tint = ParchmentWhite,
                    modifier = Modifier.size(34.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.hud_slash),
                    style = MaterialTheme.typography.labelSmall,
                    color = RadiantGold,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun HoldGuardButton(
    isGuarding: Boolean,
    onGuardChanged: (Boolean) -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (isGuarding) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.65f),
        label = "guard_scale"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(58.dp)
            .scale(scale)
            .shadow(if (isGuarding) 16.dp else 8.dp, CircleShape)
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(
                    colors = if (isGuarding) {
                        listOf(ArcaneCyan, RoyalAzure)
                    } else {
                        listOf(Color(0xFF334155), ObsidianNight)
                    }
                )
            )
            .border(
                width = if (isGuarding) 2.5.dp else 1.5.dp,
                color = if (isGuarding) ParchmentWhite else ArcaneCyan,
                shape = CircleShape
            )
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val anyDown = event.changes.any { it.pressed }
                        onGuardChanged(anyDown)
                    }
                }
            }
            .testTag("guard_button")
    ) {
        Icon(
            imageVector = Icons.Filled.Shield,
            contentDescription = stringResource(R.string.cd_guard),
            tint = ParchmentWhite,
            modifier = Modifier.size(26.dp)
        )
    }
}

@Composable
fun Tactile3DActionButton(
    size: Dp,
    icon: ImageVector,
    contentDescription: String,
    topColor: Color,
    bottomColor: Color,
    borderColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "btn_scale"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .scale(scale)
            .shadow(10.dp, CircleShape)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
            .border(2.dp, borderColor, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = ParchmentWhite,
            modifier = Modifier.size(size * 0.45f)
        )
    }
}
