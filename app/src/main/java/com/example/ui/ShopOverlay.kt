package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Skateboarding
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GameCatalog
import com.example.data.PlayerProfile
import com.example.data.RunRecord
import com.example.data.UpgradeType
import com.example.ui.theme.ArcadeGold
import com.example.ui.theme.MidnightBg
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MidnightSurfaceVariant
import com.example.ui.theme.MintBoost
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OutlineSubtle

@Composable
fun ShopOverlay(
    profile: PlayerProfile,
    recentRuns: List<RunRecord>,
    onClose: () -> Unit,
    onSelectRunner: (com.example.data.RunnerSkin) -> Unit,
    onSelectBoard: (com.example.data.HoverboardSkin) -> Unit,
    onUpgrade: (UpgradeType) -> Unit
) {
    BackHandler { onClose() }

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Runners", "Boards", "Upgrades", "Runs")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MidnightBg.copy(alpha = 0.94f))
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_shop_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(id = R.string.shop_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White
                    )
                }

                // Coin Wallet Badge
                Surface(
                    color = MidnightSurfaceVariant,
                    shape = RoundedCornerShape(50.dp),
                    modifier = Modifier.border(1.dp, ArcadeGold.copy(alpha = 0.6f), RoundedCornerShape(50.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MonetizationOn,
                            contentDescription = "Coins",
                            tint = ArcadeGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = profile.totalCoins.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = ArcadeGold
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MidnightSurface,
                contentColor = NeonCyan,
                modifier = Modifier.clip(RoundedCornerShape(14.dp))
            ) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        items(GameCatalog.runners, key = { it.id }) { runner ->
                            val unlocked = profile.unlockedRunners.contains(runner.id)
                            val equipped = profile.selectedRunnerId == runner.id
                            val canAfford = profile.totalCoins >= runner.cost
                            GearCard(
                                title = runner.name,
                                subtitle = runner.tagline,
                                accentColor = Color(runner.badgeColorHex),
                                icon = Icons.Filled.DirectionsRun,
                                unlocked = unlocked,
                                equipped = equipped,
                                cost = runner.cost,
                                canAfford = canAfford,
                                buttonTag = "runner_btn_${runner.id}",
                                onClick = { onSelectRunner(runner) }
                            )
                        }
                    }
                    1 -> {
                        items(GameCatalog.boards, key = { it.id }) { board ->
                            val unlocked = profile.unlockedBoards.contains(board.id)
                            val equipped = profile.selectedBoardId == board.id
                            val canAfford = profile.totalCoins >= board.cost
                            GearCard(
                                title = board.name,
                                subtitle = board.tagline,
                                accentColor = Color(board.badgeColorHex),
                                icon = Icons.Filled.Skateboarding,
                                unlocked = unlocked,
                                equipped = equipped,
                                cost = board.cost,
                                canAfford = canAfford,
                                buttonTag = "board_btn_${board.id}",
                                onClick = { onSelectBoard(board) }
                            )
                        }
                    }
                    2 -> {
                        items(UpgradeType.entries, key = { it.name }) { upgrade ->
                            val level = when (upgrade) {
                                UpgradeType.MAGNET -> profile.magnetLevel
                                UpgradeType.JETPACK -> profile.jetpackLevel
                                UpgradeType.MULTIPLIER -> profile.multiplierLevel
                            }
                            val isMax = level >= 5L
                            val cost = GameCatalog.upgradeCost(upgrade, level)
                            val canAfford = !isMax && profile.totalCoins >= cost
                            val icon = when (upgrade) {
                                UpgradeType.MAGNET -> Icons.Filled.Bolt
                                UpgradeType.JETPACK -> Icons.Filled.RocketLaunch
                                UpgradeType.MULTIPLIER -> Icons.Filled.Star
                            }
                            UpgradeCard(
                                title = upgrade.title,
                                subtitle = upgrade.subtitle,
                                level = level.toInt(),
                                isMax = isMax,
                                cost = cost,
                                canAfford = canAfford,
                                icon = icon,
                                buttonTag = "upgrade_btn_${upgrade.name.lowercase()}",
                                onClick = { onUpgrade(upgrade) }
                            )
                        }
                    }
                    else -> {
                        if (recentRuns.isEmpty()) {
                            item {
                                Surface(
                                    color = MidnightSurface,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(28.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.History,
                                            contentDescription = null,
                                            tint = NeonCyan,
                                            modifier = Modifier.size(36.dp)
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        Text(
                                            text = "No completed runs yet",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "Hit the tracks and your top scores will sync here.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(recentRuns, key = { it.id }) { run ->
                                Surface(
                                    color = MidnightSurface,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, OutlineSubtle, RoundedCornerShape(16.dp))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(
                                                text = "SCORE ${run.score}",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = ArcadeGold
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = "${run.distanceMeters}m • Max Combo ${run.maxCombo}x • ${GameCatalog.runnerById(run.runnerId).name}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Filled.MonetizationOn,
                                                contentDescription = null,
                                                tint = ArcadeGold,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = "+${run.coinsCollected}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GearCard(
    title: String,
    subtitle: String,
    accentColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    unlocked: Boolean,
    equipped: Boolean,
    cost: Long,
    canAfford: Boolean,
    buttonTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = MidnightSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (equipped) 1.5.dp else 1.dp,
                color = if (equipped) NeonCyan else OutlineSubtle,
                shape = RoundedCornerShape(18.dp)
            )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.20f))
                        .border(1.5.dp, accentColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.width(10.dp))

            Button(
                onClick = onClick,
                enabled = equipped || unlocked || canAfford,
                colors = ButtonDefaults.buttonColors(
                    containerColor = when {
                        equipped -> MintBoost
                        unlocked -> NeonCyan
                        else -> ArcadeGold
                    },
                    contentColor = MidnightBg
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag(buttonTag)
            ) {
                when {
                    equipped -> {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("EQUIPPED", style = MaterialTheme.typography.labelLarge)
                    }
                    unlocked -> {
                        Text("EQUIP", style = MaterialTheme.typography.labelLarge)
                    }
                    else -> {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("$cost", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun UpgradeCard(
    title: String,
    subtitle: String,
    level: Int,
    isMax: Boolean,
    cost: Long,
    canAfford: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    buttonTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = MidnightSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, OutlineSubtle, RoundedCornerShape(18.dp))
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(NeonCyan.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = title, tint = NeonCyan, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        text = "$title (Lv $level/5)",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (pip in 1..5) {
                            Box(
                                modifier = Modifier
                                    .width(22.dp)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (pip <= level) NeonCyan else OutlineSubtle)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.width(10.dp))

            Button(
                onClick = onClick,
                enabled = !isMax && canAfford,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isMax) MintBoost else ArcadeGold,
                    contentColor = MidnightBg
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag(buttonTag)
            ) {
                Text(
                    text = if (isMax) "MAX" else "$cost",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}
