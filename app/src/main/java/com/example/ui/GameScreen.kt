package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Skateboarding
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.GameCatalog
import com.example.data.PlayerProfile
import com.example.data.RunRecord
import com.example.game.GamePhase
import com.example.game.HudSnapshot
import com.example.game.MetroGameCanvas
import com.example.ui.theme.ArcadeGold
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.MidnightBg
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MidnightSurfaceVariant
import com.example.ui.theme.MintBoost
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OutlineSubtle
import kotlin.math.ceil

@Composable
fun GameScreen(
    viewModel: GameViewModel,
    onSignOut: () -> Unit
) {
    val hud by viewModel.hudState.collectAsStateWithLifecycle()
    val profileUi by viewModel.profileState.collectAsStateWithLifecycle()
    val runsUi by viewModel.recentRunsState.collectAsStateWithLifecycle()
    val isMuted by viewModel.isMuted.collectAsStateWithLifecycle()
    val isNewHigh by viewModel.isNewHighScore.collectAsStateWithLifecycle()
    val isShopOpen by viewModel.isShopOpen.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()

    val profile = (profileUi as? UiState.Success)?.data ?: PlayerProfile()
    val recentRuns = (runsUi as? UiState.Success)?.data ?: emptyList()

    Box(modifier = Modifier.fillMaxSize()) {
        // Live 3D OpenGL ES Subway World
        MetroGameCanvas(engine = viewModel.engine)

        // UI Overlays respecting notches and system navigation bars
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            when {
                isShopOpen -> {
                    ShopOverlay(
                        profile = profile,
                        recentRuns = recentRuns,
                        onClose = { viewModel.openShop(false) },
                        onSelectRunner = { viewModel.selectOrUnlockRunner(it) },
                        onSelectBoard = { viewModel.selectOrUnlockBoard(it) },
                        onUpgrade = { viewModel.upgradePowerUp(it) }
                    )
                }

                hud.phase == GamePhase.MENU -> {
                    MenuOverlay(
                        profile = profile,
                        isMuted = isMuted,
                        onToggleMute = { viewModel.toggleMute() },
                        onStartRun = { viewModel.startRun() },
                        onOpenShop = { viewModel.openShop(true) },
                        onSignOut = onSignOut
                    )
                }

                hud.phase == GamePhase.PLAYING -> {
                    PlayingHudOverlay(
                        hud = hud,
                        isMuted = isMuted,
                        onPause = { viewModel.pauseRun() },
                        onToggleMute = { viewModel.toggleMute() },
                        onActivateHoverboard = { viewModel.engine.activateHoverboard() }
                    )
                }

                hud.phase == GamePhase.PAUSED -> {
                    PauseOverlay(
                        hud = hud,
                        onResume = { viewModel.resumeRun() },
                        onRestart = { viewModel.startRun() },
                        onMenu = { viewModel.returnToMenu() }
                    )
                }

                hud.phase == GamePhase.GAME_OVER -> {
                    GameOverOverlay(
                        hud = hud,
                        highScore = maxOf(profile.highScore, hud.score),
                        isNewHighScore = isNewHigh,
                        onRunAgain = { viewModel.startRun() },
                        onMenu = { viewModel.returnToMenu() },
                        onOpenShop = {
                            viewModel.returnToMenu()
                            viewModel.openShop(true)
                        }
                    )
                }
            }

            if (actionMessage != null) {
                Snackbar(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp),
                    action = {
                        TextButton(onClick = { viewModel.dismissMessage() }) {
                            Text("OK", color = NeonCyan)
                        }
                    }
                ) {
                    Text(actionMessage!!)
                }
            }
        }
    }
}

@Composable
private fun MenuOverlay(
    profile: PlayerProfile,
    isMuted: Boolean,
    onToggleMute: () -> Unit,
    onStartRun: () -> Unit,
    onOpenShop: () -> Unit,
    onSignOut: () -> Unit
) {
    val runner = GameCatalog.runnerById(profile.selectedRunnerId)
    val board = GameCatalog.boardById(profile.selectedBoardId)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Stats & Controls Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // High Score + Coins pill
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatChip(
                    icon = Icons.Filled.EmojiEvents,
                    value = profile.highScore.toString(),
                    tint = NeonCyan
                )
                StatChip(
                    icon = Icons.Filled.MonetizationOn,
                    value = profile.totalCoins.toString(),
                    tint = ArcadeGold
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MidnightSurface.copy(alpha = 0.85f))
                        .testTag("menu_mute_button")
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (isMuted) "Unmute sound" else "Mute sound",
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MidnightSurface.copy(alpha = 0.85f))
                        .testTag("sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = stringResource(id = R.string.sign_out),
                        tint = ElectricCoral
                    )
                }
            }
        }

        // Title Banner
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "METRO DASH",
                style = MaterialTheme.typography.displayLarge,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Surface(
                color = NeonCyan.copy(alpha = 0.16f),
                shape = RoundedCornerShape(50.dp),
                modifier = Modifier.border(1.dp, NeonCyan.copy(alpha = 0.5f), RoundedCornerShape(50.dp))
            ) {
                Text(
                    text = "${profile.displayName} • ${runner.name} + ${board.name}",
                    style = MaterialTheme.typography.labelMedium,
                    color = NeonCyan,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // Bottom Launch Panel
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MidnightSurface.copy(alpha = 0.88f),
                            MidnightBg.copy(alpha = 0.94f)
                        )
                    )
                )
                .border(1.dp, OutlineSubtle, RoundedCornerShape(24.dp))
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(id = R.string.swipe_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))

            Button(
                onClick = onStartRun,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ArcadeGold,
                    contentColor = MidnightBg
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("start_run_button")
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(id = R.string.tap_to_run),
                    style = MaterialTheme.typography.headlineLarge
                )
            }

            Spacer(Modifier.height(10.dp))

            OutlinedButton(
                onClick = onOpenShop,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_shop_button")
            ) {
                Icon(Icons.Filled.ShoppingBag, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(id = R.string.shop_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = NeonCyan
                )
            }
        }
    }
}

@Composable
private fun PlayingHudOverlay(
    hud: HudSnapshot,
    isMuted: Boolean,
    onPause: () -> Unit,
    onToggleMute: () -> Unit,
    onActivateHoverboard: () -> Unit
) {
    BackHandler { onPause() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Top HUD row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = onPause,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MidnightSurface.copy(alpha = 0.80f))
                        .border(1.dp, OutlineSubtle, CircleShape)
                        .testTag("pause_button")
                ) {
                    Icon(Icons.Filled.Pause, contentDescription = "Pause", tint = Color.White)
                }

                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MidnightSurface.copy(alpha = 0.80f))
                        .border(1.dp, OutlineSubtle, CircleShape)
                        .testTag("hud_mute_button")
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (isMuted) "Unmute" else "Mute",
                        tint = Color.White
                    )
                }
            }

            // Score & Coin Cluster
            Column(horizontalAlignment = Alignment.End) {
                Surface(
                    color = MidnightSurface.copy(alpha = 0.84f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.border(1.dp, NeonCyan.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "x${hud.multiplier}",
                            style = MaterialTheme.typography.labelLarge,
                            color = NeonCyan,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(NeonCyan.copy(alpha = 0.16f))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = hud.score.toString().padStart(6, '0'),
                            style = MaterialTheme.typography.headlineLarge,
                            color = Color.White
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip(
                        icon = Icons.Filled.MonetizationOn,
                        value = hud.coins.toString(),
                        tint = ArcadeGold
                    )
                    Surface(
                        color = MidnightSurface.copy(alpha = 0.82f),
                        shape = RoundedCornerShape(50.dp)
                    ) {
                        Text(
                            text = "${hud.distanceMeters}m",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Active Power-Up Timers (top-left below pause button)
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = 60.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (hud.hoverboardRemainingSec > 0f) {
                PowerUpPill(Icons.Filled.Skateboarding, "BOARD ${ceil(hud.hoverboardRemainingSec).toInt()}s", NeonCyan)
            }
            if (hud.magnetRemainingSec > 0f) {
                PowerUpPill(Icons.Filled.Bolt, "MAGNET ${ceil(hud.magnetRemainingSec).toInt()}s", ElectricCoral)
            }
            if (hud.jetpackRemainingSec > 0f) {
                PowerUpPill(Icons.Filled.RocketLaunch, "JETPACK ${ceil(hud.jetpackRemainingSec).toInt()}s", ArcadeGold)
            }
            if (hud.multiplierRemainingSec > 0f) {
                PowerUpPill(Icons.Filled.Star, "2X SCORE ${ceil(hud.multiplierRemainingSec).toInt()}s", MintBoost)
            }
            if (hud.sneakersRemainingSec > 0f) {
                PowerUpPill(Icons.Filled.Bolt, "SNEAKERS ${ceil(hud.sneakersRemainingSec).toInt()}s", MintBoost)
            }
        }

        // Center Combo / Event Popup
        AnimatedVisibility(
            visible = hud.comboPopupText.isNotEmpty() || hud.comboCount >= 5,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 92.dp)
        ) {
            val label = hud.comboPopupText.ifEmpty { "COIN STREAK x${hud.comboCount}" }
            Surface(
                color = MidnightBg.copy(alpha = 0.85f),
                shape = RoundedCornerShape(50.dp),
                modifier = Modifier.border(1.5.dp, ArcadeGold, RoundedCornerShape(50.dp))
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    color = ArcadeGold,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 7.dp)
                )
            }
        }

        // Bottom-Right Quick Hoverboard Button
        val boardActive = hud.hoverboardRemainingSec > 0f
        val boardCooling = hud.hoverboardCooldownSec > 0f
        Button(
            onClick = onActivateHoverboard,
            enabled = !boardActive && !boardCooling && hud.jetpackRemainingSec <= 0f,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (boardActive) MintBoost else MidnightSurface.copy(alpha = 0.88f),
                contentColor = if (boardActive) MidnightBg else NeonCyan
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .height(48.dp)
                .border(1.dp, NeonCyan.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                .testTag("hoverboard_button")
        ) {
            Icon(Icons.Filled.Skateboarding, contentDescription = "Hoverboard", modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = when {
                    boardActive -> "SHIELD ON"
                    boardCooling -> "${ceil(hud.hoverboardCooldownSec).toInt()}s"
                    else -> "BOARD"
                },
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun PauseOverlay(
    hud: HudSnapshot,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onMenu: () -> Unit
) {
    BackHandler { onResume() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MidnightBg.copy(alpha = 0.78f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(MidnightSurface)
                .border(1.5.dp, NeonCyan.copy(alpha = 0.45f), RoundedCornerShape(26.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(id = R.string.pause_title),
                style = MaterialTheme.typography.displayMedium,
                color = Color.White
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Score ${hud.score} • ${hud.distanceMeters}m • ${hud.coins} coins",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(22.dp))

            Button(
                onClick = onResume,
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = MidnightBg),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("resume_button")
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(id = R.string.resume_game), style = MaterialTheme.typography.titleMedium)
            }

            Spacer(Modifier.height(10.dp))

            OutlinedButton(
                onClick = onRestart,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("restart_button")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, tint = ArcadeGold)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(id = R.string.restart_game), color = ArcadeGold)
            }

            Spacer(Modifier.height(10.dp))

            TextButton(
                onClick = onMenu,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("pause_menu_button")
            ) {
                Text(stringResource(id = R.string.home_menu), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun GameOverOverlay(
    hud: HudSnapshot,
    highScore: Long,
    isNewHighScore: Boolean,
    onRunAgain: () -> Unit,
    onMenu: () -> Unit,
    onOpenShop: () -> Unit
) {
    BackHandler { onMenu() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MidnightBg.copy(alpha = 0.82f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(MidnightSurface)
                .border(1.5.dp, if (isNewHighScore) ArcadeGold else ElectricCoral, RoundedCornerShape(28.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(id = R.string.game_over_title),
                style = MaterialTheme.typography.displayMedium,
                color = ElectricCoral
            )

            if (isNewHighScore) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = ArcadeGold,
                    shape = RoundedCornerShape(50.dp)
                ) {
                    Text(
                        text = stringResource(id = R.string.new_best_badge),
                        style = MaterialTheme.typography.labelLarge,
                        color = MidnightBg,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // Score summary box
            Surface(
                color = MidnightSurfaceVariant,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryRow("FINAL SCORE", hud.score.toString(), ArcadeGold)
                    SummaryRow("BEST SCORE", highScore.toString(), NeonCyan)
                    SummaryRow("DISTANCE", "${hud.distanceMeters} m", Color.White)
                    SummaryRow("COINS COLLECTED", "+${hud.coins}", ArcadeGold)
                    SummaryRow("MAX COMBO", "${hud.maxCombo}x", MintBoost)
                }
            }

            Spacer(Modifier.height(20.dp))

            Button(
                onClick = onRunAgain,
                colors = ButtonDefaults.buttonColors(containerColor = ArcadeGold, contentColor = MidnightBg),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("run_again_button")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(id = R.string.run_again), style = MaterialTheme.typography.headlineLarge)
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenShop,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("game_over_shop_button")
                ) {
                    Text("GEAR SHOP", color = NeonCyan)
                }
                OutlinedButton(
                    onClick = onMenu,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("game_over_menu_button")
                ) {
                    Text("MENU", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = valueColor
        )
    }
}

@Composable
private fun StatChip(icon: ImageVector, value: String, tint: Color) {
    Surface(
        color = MidnightSurface.copy(alpha = 0.85f),
        shape = RoundedCornerShape(50.dp),
        modifier = Modifier.border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(50.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(text = value, style = MaterialTheme.typography.labelMedium, color = Color.White)
        }
    }
}

@Composable
private fun PowerUpPill(icon: ImageVector, text: String, tint: Color) {
    Surface(
        color = MidnightBg.copy(alpha = 0.84f),
        shape = RoundedCornerShape(50.dp),
        modifier = Modifier.border(1.dp, tint, RoundedCornerShape(50.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
            Text(text = text, style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
    }
}
