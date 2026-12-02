package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class PlayerProfile(
    val userId: String = "",
    val displayName: String = "Metro Runner",
    val highScore: Long = 0L,
    val totalCoins: Long = 100L,
    val totalDistanceMeters: Long = 0L,
    val totalRuns: Long = 0L,
    val selectedRunnerId: String = "bolt",
    val selectedBoardId: String = "cyan_blade",
    val unlockedRunners: List<String> = listOf("bolt"),
    val unlockedBoards: List<String> = listOf("cyan_blade"),
    val magnetLevel: Long = 1L,
    val jetpackLevel: Long = 1L,
    val multiplierLevel: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RunRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val score: Long = 0L,
    val distanceMeters: Long = 0L,
    val coinsCollected: Long = 0L,
    val runnerId: String = "bolt",
    val boardId: String = "cyan_blade",
    val maxCombo: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class RunnerSkin(
    val id: String,
    val name: String,
    val tagline: String,
    val cost: Long,
    val jacketRgb: Triple<Float, Float, Float>,
    val accentRgb: Triple<Float, Float, Float>,
    val capRgb: Triple<Float, Float, Float>,
    val badgeColorHex: Long
)

data class HoverboardSkin(
    val id: String,
    val name: String,
    val tagline: String,
    val cost: Long,
    val deckRgb: Triple<Float, Float, Float>,
    val glowRgb: Triple<Float, Float, Float>,
    val badgeColorHex: Long
)

enum class UpgradeType(val title: String, val subtitle: String, val baseCost: Long) {
    MAGNET("Coin Magnet", "Pulls coins from all 3 lanes", 150L),
    JETPACK("Turbo Jetpack", "Longer sky-high coin flights", 200L),
    MULTIPLIER("Score Boost", "Increases run score multiplier", 250L)
}

object GameCatalog {
    val runners = listOf(
        RunnerSkin(
            id = "bolt",
            name = "Bolt",
            tagline = "Street Sprinter",
            cost = 0L,
            jacketRgb = Triple(0.05f, 0.78f, 0.96f),
            accentRgb = Triple(1.0f, 0.84f, 0.0f),
            capRgb = Triple(1.0f, 0.22f, 0.42f),
            badgeColorHex = 0xFF00E5FF
        ),
        RunnerSkin(
            id = "nova",
            name = "Nova",
            tagline = "Neon Parkour Pro",
            cost = 250L,
            jacketRgb = Triple(0.98f, 0.18f, 0.45f),
            accentRgb = Triple(0.0f, 0.92f, 1.0f),
            capRgb = Triple(0.15f, 0.18f, 0.28f),
            badgeColorHex = 0xFFFF2E63
        ),
        RunnerSkin(
            id = "blaze",
            name = "Blaze",
            tagline = "Solar Dash Ace",
            cost = 500L,
            jacketRgb = Triple(1.0f, 0.56f, 0.05f),
            accentRgb = Triple(1.0f, 0.92f, 0.25f),
            capRgb = Triple(0.88f, 0.16f, 0.12f),
            badgeColorHex = 0xFFFF9100
        ),
        RunnerSkin(
            id = "zenith",
            name = "Zenith",
            tagline = "Cyber Phantom",
            cost = 900L,
            jacketRgb = Triple(0.54f, 0.24f, 0.98f),
            accentRgb = Triple(0.18f, 0.96f, 0.64f),
            capRgb = Triple(0.0f, 0.88f, 0.95f),
            badgeColorHex = 0xFF9D4EDD
        )
    )

    val boards = listOf(
        HoverboardSkin(
            id = "cyan_blade",
            name = "Cyan Blade",
            tagline = "Balanced Aero Deck",
            cost = 0L,
            deckRgb = Triple(0.08f, 0.22f, 0.36f),
            glowRgb = Triple(0.0f, 0.90f, 1.0f),
            badgeColorHex = 0xFF00E5FF
        ),
        HoverboardSkin(
            id = "solar_flare",
            name = "Solar Flare",
            tagline = "Gold Plasma Thrusters",
            cost = 200L,
            deckRgb = Triple(0.95f, 0.42f, 0.06f),
            glowRgb = Triple(1.0f, 0.88f, 0.12f),
            badgeColorHex = 0xFFFFD600
        ),
        HoverboardSkin(
            id = "phantom_x",
            name = "Phantom X",
            tagline = "Stealth Neon Edge",
            cost = 450L,
            deckRgb = Triple(0.16f, 0.14f, 0.24f),
            glowRgb = Triple(1.0f, 0.18f, 0.48f),
            badgeColorHex = 0xFFFF2E63
        ),
        HoverboardSkin(
            id = "hyper_neon",
            name = "Hyper Neon",
            tagline = "Emerald Overdrive",
            cost = 800L,
            deckRgb = Triple(0.06f, 0.28f, 0.24f),
            glowRgb = Triple(0.05f, 0.96f, 0.52f),
            badgeColorHex = 0xFF00E676
        )
    )

    fun runnerById(id: String): RunnerSkin = runners.firstOrNull { it.id == id } ?: runners.first()
    fun boardById(id: String): HoverboardSkin = boards.firstOrNull { it.id == id } ?: boards.first()
    fun upgradeCost(type: UpgradeType, currentLevel: Long): Long = type.baseCost * currentLevel
}
