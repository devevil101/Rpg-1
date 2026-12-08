package com.example.ui.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.HudSnapshot
import com.example.engine.PopupStyle
import com.example.engine.RadarBlip
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.ArcaneBlue
import com.example.ui.theme.ArcaneCyan
import com.example.ui.theme.BronzeTrim
import com.example.ui.theme.CrimsonDeep
import com.example.ui.theme.CrimsonHp
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldStamina
import com.example.ui.theme.MistSilver
import com.example.ui.theme.ObsidianNight
import com.example.ui.theme.ParchmentWhite
import com.example.ui.theme.RadiantGold
import com.example.ui.theme.SlateGlass
import com.example.ui.theme.VioletXp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun GameHudOverlay(
    hud: HudSnapshot,
    syncStatus: SyncStatus,
    saveToast: String?,
    onMoveJoystick: (Float, Float) -> Unit,
    onAttack: () -> Unit,
    onDodge: () -> Unit,
    onJump: () -> Unit,
    onGuardChanged: (Boolean) -> Unit,
    onOpenPause: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Screen Hurt Vignette
        if (hud.screenHurtFlash > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color.Transparent,
                                CrimsonHp.copy(alpha = (hud.screenHurtFlash * 0.45f).coerceIn(0f, 0.45f))
                            )
                        )
                    )
            )
        }

        // 3D-Projected Floating Enemy HP Bars & Damage Popups
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val wPx = constraints.maxWidth.toFloat()
            val hPx = constraints.maxHeight.toFloat()

            for (marker in hud.enemyMarkers) {
                val px = (marker.screenX * wPx).roundToInt()
                val py = (marker.screenY * hPx).roundToInt()
                Box(
                    modifier = Modifier
                        .offset { IntOffset(px - 64, py - 38) }
                        .width(128.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (marker.isWindingUp) {
                                Text(
                                    text = "!",
                                    color = RadiantGold,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    modifier = Modifier
                                        .background(CrimsonHp, CircleShape)
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = marker.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (marker.isBoss) RadiantGold else ParchmentWhite,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        val frac = (marker.hp.toFloat() / marker.maxHp.coerceAtLeast(1)).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .width(if (marker.isBoss) 118.dp else 88.dp)
                                .height(if (marker.isBoss) 8.dp else 6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(ObsidianNight.copy(alpha = 0.85f))
                                .border(1.dp, AntiqueGold.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(frac)
                                    .background(
                                        Brush.horizontalGradient(
                                            if (marker.isBoss) listOf(RadiantGold, CrimsonHp)
                                            else listOf(CrimsonDeep, CrimsonHp)
                                        )
                                    )
                            )
                        }
                    }
                }
            }

            for (pop in hud.popups) {
                val px = (pop.screenX * wPx).roundToInt()
                val py = (pop.screenY * hPx).roundToInt()
                val alpha = (1f - pop.progress).coerceIn(0f, 1f)
                val popColor = when (pop.style) {
                    PopupStyle.DAMAGE -> ParchmentWhite
                    PopupStyle.CRIT -> RadiantGold
                    PopupStyle.HERO_HURT -> CrimsonHp
                    PopupStyle.XP_GOLD -> ArcaneCyan
                    PopupStyle.LEVEL_UP -> RadiantGold
                }
                val fontSize = when (pop.style) {
                    PopupStyle.LEVEL_UP -> 20.sp
                    PopupStyle.CRIT -> 18.sp
                    else -> 14.sp
                }
                Text(
                    text = pop.text,
                    color = popColor,
                    fontSize = fontSize,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .offset { IntOffset(px - 60, py - 18) }
                        .alpha(alpha)
                )
            }
        }

        // Main Safe-Area HUD Chrome
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            // Top Bar: Status Crest (Left) + Radar & Pause (Right)
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                HeroStatusCrest(
                    hud = hud,
                    syncStatus = syncStatus,
                    modifier = Modifier.widthIn(max = 265.dp)
                )

                RadarAndMenuCluster(
                    hud = hud,
                    onOpenPause = onOpenPause
                )
            }

            // Center-Top Banners (Level Up + Save Toast)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                AnimatedVisibility(
                    visible = hud.levelUpBannerTimer > 0f,
                    enter = fadeIn() + scaleIn(spring(dampingRatio = 0.65f)),
                    exit = fadeOut() + scaleOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ObsidianNight.copy(alpha = 0.88f),
                        border = BorderStroke(2.dp, RadiantGold),
                        shadowElevation = 14.dp
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = RadiantGold,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "LEVEL ${hud.level} REACHED!",
                                style = MaterialTheme.typography.titleLarge,
                                color = RadiantGold
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = !saveToast.isNullOrBlank(),
                    enter = fadeIn(tween(220)),
                    exit = fadeOut(tween(300))
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = SlateGlass,
                        border = BorderStroke(1.dp, ArcaneCyan.copy(alpha = 0.6f)),
                        modifier = Modifier.padding(top = 6.dp)
                    ) {
                        Text(
                            text = saveToast.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = ParchmentWhite,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Bottom Controls Row: Virtual Joystick (Left) + Combat Buttons (Right)
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                VirtualJoystick(
                    isSprinting = hud.isSprinting,
                    onMoveChanged = onMoveJoystick
                )

                CombatActionCluster(
                    comboStage = hud.comboStage,
                    dodgeCooldownFraction = hud.dodgeCooldownFraction,
                    isGuarding = hud.isGuarding,
                    onAttack = onAttack,
                    onDodge = onDodge,
                    onJump = onJump,
                    onGuardChanged = onGuardChanged
                )
            }
        }
    }
}

@Composable
private fun HeroStatusCrest(
    hud: HudSnapshot,
    syncStatus: SyncStatus,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SlateGlass,
        border = BorderStroke(1.2.dp, AntiqueGold.copy(alpha = 0.55f)),
        shadowElevation = 10.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(11.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Brush.verticalGradient(listOf(RadiantGold, BronzeTrim)))
                            .border(1.5.dp, ParchmentWhite, CircleShape)
                    ) {
                        Text(
                            text = "${hud.level}",
                            style = MaterialTheme.typography.labelLarge,
                            color = ObsidianNight,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = hud.heroName,
                            style = MaterialTheme.typography.titleMedium,
                            color = ParchmentWhite,
                            maxLines = 1
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.MonetizationOn,
                                contentDescription = null,
                                tint = RadiantGold,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "${hud.gold}G  •  ${hud.enemiesDefeated} Slain",
                                style = MaterialTheme.typography.labelSmall,
                                color = MistSilver
                            )
                        }
                    }
                }

                // Sync Pill
                val (syncIcon, syncTint) = when (syncStatus) {
                    SyncStatus.CLOUD_SYNCED -> Icons.Filled.CloudDone to ArcaneCyan
                    SyncStatus.SYNCING -> Icons.Filled.CloudSync to RadiantGold
                    SyncStatus.LOCAL_CACHED -> Icons.Filled.Save to EmeraldStamina
                }
                Icon(
                    imageVector = syncIcon,
                    contentDescription = stringResource(R.string.cd_sync_status),
                    tint = syncTint,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            AnimatedStatBar(
                label = "HP",
                valueText = "${hud.hp}/${hud.maxHp}",
                fraction = hud.hp.toFloat() / hud.maxHp.coerceAtLeast(1),
                brush = Brush.horizontalGradient(listOf(CrimsonDeep, CrimsonHp)),
                height = 9.dp
            )
            Spacer(modifier = Modifier.height(5.dp))
            AnimatedStatBar(
                label = "SP",
                valueText = "${hud.stamina.roundToInt()}/${hud.maxStamina.roundToInt()}",
                fraction = hud.stamina / hud.maxStamina.coerceAtLeast(1f),
                brush = Brush.horizontalGradient(listOf(EmeraldDeep, EmeraldStamina)),
                height = 7.dp
            )
            Spacer(modifier = Modifier.height(5.dp))
            AnimatedStatBar(
                label = "MP",
                valueText = "${hud.mp}/${hud.maxMp}",
                fraction = hud.mp.toFloat() / hud.maxMp.coerceAtLeast(1),
                brush = Brush.horizontalGradient(listOf(ArcaneBlue, ArcaneCyan)),
                height = 6.dp
            )
            Spacer(modifier = Modifier.height(5.dp))
            AnimatedStatBar(
                label = "XP",
                valueText = "${hud.xp}/${hud.xpToNext}",
                fraction = hud.xp.toFloat() / hud.xpToNext.coerceAtLeast(1),
                brush = Brush.horizontalGradient(listOf(VioletXp, RadiantGold)),
                height = 5.dp
            )
        }
    }
}

@Composable
private fun AnimatedStatBar(
    label: String,
    valueText: String,
    fraction: Float,
    brush: Brush,
    height: androidx.compose.ui.unit.Dp
) {
    val animatedFill by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
        label = "${label}_fill"
    )
    val ghostFill by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 550),
        label = "${label}_ghost"
    )

    Column {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MistSilver)
            Text(text = valueText, style = MaterialTheme.typography.labelSmall, color = ParchmentWhite)
        }
        Spacer(modifier = Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(999.dp))
                .background(ObsidianNight.copy(alpha = 0.8f))
        ) {
            if (ghostFill > animatedFill) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(ghostFill)
                        .background(Color.White.copy(alpha = 0.55f))
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animatedFill)
                    .background(brush)
            )
        }
    }
}

@Composable
private fun RadarAndMenuCluster(
    hud: HudSnapshot,
    onOpenPause: () -> Unit
) {
    Column(horizontalAlignment = Alignment.End) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Zone & Compass Pill
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SlateGlass,
                border = BorderStroke(1.dp, AntiqueGold.copy(alpha = 0.45f))
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = hud.zoneName,
                        style = MaterialTheme.typography.labelSmall,
                        color = RadiantGold,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${cardinalDirection(hud.cameraYaw)}  •  ${hud.fps} FPS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MistSilver
                    )
                }
            }

            // Pause / Sanctuary Menu Button (48dp minimum touch target)
            Surface(
                shape = CircleShape,
                color = SlateGlass,
                border = BorderStroke(1.5.dp, AntiqueGold),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenPause)
                    .testTag("pause_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Menu,
                        contentDescription = stringResource(R.string.cd_pause_menu),
                        tint = RadiantGold,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Mini-Radar
        MiniRadar(
            cameraYaw = hud.cameraYaw,
            blips = hud.radarBlips
        )
    }
}

@Composable
private fun MiniRadar(
    cameraYaw: Float,
    blips: List<RadarBlip>
) {
    val radarSize = 74.dp
    Surface(
        shape = CircleShape,
        color = SlateGlass,
        border = BorderStroke(1.5.dp, AntiqueGold.copy(alpha = 0.65f)),
        shadowElevation = 8.dp,
        modifier = Modifier.size(radarSize)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val radius = size.minDimension * 0.44f
            val maxRange = 42f

            drawCircle(
                color = AntiqueGold.copy(alpha = 0.22f),
                radius = radius * 0.5f,
                style = Stroke(width = 1.dp.toPx())
            )

            // Rotate world blips into camera-facing radar coordinates
            val cosY = cos(-cameraYaw)
            val sinY = sin(-cameraYaw)

            for (b in blips) {
                val rx = b.relX * cosY - b.relZ * sinY
                val rz = b.relX * sinY + b.relZ * cosY
                val sx = (rx / maxRange).coerceIn(-0.92f, 0.92f) * radius
                val sy = (rz / maxRange).coerceIn(-0.92f, 0.92f) * radius
                val pos = Offset(cx + sx, cy + sy)
                when {
                    b.isShrine -> drawCircle(color = ArcaneCyan, radius = 3.5.dp.toPx(), center = pos)
                    b.isBoss -> drawCircle(color = RadiantGold, radius = 4.2.dp.toPx(), center = pos)
                    else -> drawCircle(color = CrimsonHp, radius = 2.8.dp.toPx(), center = pos)
                }
            }

            // Center Hero Arrow pointing up
            val arrow = Path().apply {
                moveTo(cx, cy - 5.dp.toPx())
                lineTo(cx + 4.dp.toPx(), cy + 4.dp.toPx())
                lineTo(cx, cy + 1.5.dp.toPx())
                lineTo(cx - 4.dp.toPx(), cy + 4.dp.toPx())
                close()
            }
            drawPath(arrow, color = ParchmentWhite)
        }
    }
}

private fun cardinalDirection(cameraYaw: Float): String {
    var deg = ((-cameraYaw * 180f) / PI.toFloat()) % 360f
    if (deg < 0f) deg += 360f
    val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    return dirs[(deg / 45f).roundToInt() % 8]
}
