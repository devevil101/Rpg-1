package com.example.ui.game

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SportsKabaddi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.HudSnapshot
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.ArcaneCyan
import com.example.ui.theme.CrimsonHp
import com.example.ui.theme.EmeraldStamina
import com.example.ui.theme.MistSilver
import com.example.ui.theme.ObsidianNight
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ParchmentWhite
import com.example.ui.theme.RadiantGold
import com.example.ui.theme.SlateGlass

@Composable
fun PauseSanctuarySheet(
    visible: Boolean,
    hud: HudSnapshot,
    syncStatus: SyncStatus,
    cameraSensitivity: Float,
    combatLogsState: CombatLogsUiState,
    onSensitivityChanged: (Float) -> Unit,
    onSaveNow: () -> Unit,
    onRespawnAtShrine: () -> Unit,
    onResume: () -> Unit,
    onSignOut: () -> Unit
) {
    if (visible) {
        BackHandler(onBack = onResume)
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(spring(dampingRatio = 0.8f), initialScale = 0.94f),
        exit = fadeOut() + scaleOut(targetScale = 0.94f)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xB8050811))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.5.dp, AntiqueGold.copy(alpha = 0.7f)),
                shadowElevation = 24.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    // Header
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.sanctuary_chronicle),
                                style = MaterialTheme.typography.headlineMedium,
                                color = RadiantGold
                            )
                            val syncLabel = when (syncStatus) {
                                SyncStatus.CLOUD_SYNCED -> stringResource(R.string.sync_cloud_synced)
                                SyncStatus.SYNCING -> stringResource(R.string.sync_in_progress)
                                SyncStatus.LOCAL_CACHED -> stringResource(R.string.sync_local_cached)
                            }
                            Text(
                                text = syncLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = ArcaneCyan
                            )
                        }

                        IconButton(
                            onClick = onResume,
                            modifier = Modifier.testTag("resume_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.cd_resume_game),
                                tint = ParchmentWhite
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Hero Summary Strip
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SlateGlass,
                        border = BorderStroke(1.dp, AntiqueGold.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceAround,
                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)
                        ) {
                            StatTile("LVL", "${hud.level}", RadiantGold)
                            StatTile("HP", "${hud.hp}/${hud.maxHp}", CrimsonHp)
                            StatTile("GOLD", "${hud.gold}", AntiqueGold)
                            StatTile("SLAIN", "${hud.enemiesDefeated}", EmeraldStamina)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Camera Sensitivity Slider
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.camera_sensitivity),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ParchmentWhite
                        )
                        Text(
                            text = "${"%.1f".format(cameraSensitivity)}x",
                            style = MaterialTheme.typography.labelLarge,
                            color = RadiantGold
                        )
                    }
                    Slider(
                        value = cameraSensitivity,
                        onValueChange = onSensitivityChanged,
                        valueRange = 0.4f..2.2f,
                        colors = SliderDefaults.colors(
                            thumbColor = RadiantGold,
                            activeTrackColor = AntiqueGold,
                            inactiveTrackColor = SlateGlass
                        )
                    )

                    // Action Buttons Row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = onSaveNow,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AntiqueGold,
                                contentColor = ObsidianNight
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_now_button")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.save_now), fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = onRespawnAtShrine,
                            border = BorderStroke(1.dp, ArcaneCyan),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ArcaneCyan),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("respawn_button")
                        ) {
                            Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.shrine_recall), fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = AntiqueGold.copy(alpha = 0.2f))
                    Spacer(modifier = Modifier.height(10.dp))

                    // Recent Combat Victories Feed
                    Text(
                        text = stringResource(R.string.recent_victories),
                        style = MaterialTheme.typography.titleMedium,
                        color = ParchmentWhite
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                    ) {
                        when (combatLogsState) {
                            CombatLogsUiState.Loading -> {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = RadiantGold, modifier = Modifier.size(24.dp))
                                }
                            }
                            is CombatLogsUiState.Error -> {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = combatLogsState.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = CrimsonHp
                                    )
                                }
                            }
                            is CombatLogsUiState.Success -> {
                                if (combatLogsState.logs.isEmpty()) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(
                                            text = stringResource(R.string.empty_combat_logs),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MistSilver
                                        )
                                    }
                                } else {
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(combatLogsState.logs, key = { it.id }) { log ->
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = SlateGlass,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(
                                                            imageVector = Icons.Filled.SportsKabaddi,
                                                            contentDescription = null,
                                                            tint = RadiantGold,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Text(
                                                            text = "${log.enemyType} (Lv.${log.heroLevelAtKill})",
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = ParchmentWhite
                                                        )
                                                    }
                                                    Text(
                                                        text = "+${log.xpEarned} XP  +${log.goldEarned}G",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = ArcaneCyan,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedButton(
                        onClick = onSignOut,
                        border = BorderStroke(1.dp, CrimsonHp.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonHp),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.sign_out), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MistSilver)
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = color,
            fontWeight = FontWeight.Bold
        )
    }
}
