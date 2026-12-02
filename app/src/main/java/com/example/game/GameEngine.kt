package com.example.game

import com.example.data.GameCatalog
import com.example.data.HoverboardSkin
import com.example.data.RunnerSkin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

enum class GamePhase {
    MENU,
    PLAYING,
    PAUSED,
    GAME_OVER
}

enum class ObstacleKind {
    LOW_BARRIER,
    HIGH_OVERHEAD,
    TRAIN_CAR,
    TRAIN_RAMP
}

enum class PowerUpKind {
    MAGNET,
    JETPACK,
    MULTIPLIER_2X,
    SNEAKERS
}

data class ObstacleEntity(
    val id: Int,
    var lane: Int,
    var zStart: Float,
    var zEnd: Float,
    val kind: ObstacleKind,
    val colorIndex: Int = 0,
    val speedTowardsPlayer: Float = 0f,
    var removed: Boolean = false
)

data class CoinEntity(
    var x: Float,
    var y: Float,
    var z: Float,
    var collected: Boolean = false
)

data class PowerUpEntity(
    val kind: PowerUpKind,
    val lane: Int,
    var y: Float,
    var z: Float,
    var collected: Boolean = false
)

data class ParticleEntity(
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    var life: Float,
    val maxLife: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    val size: Float
)

data class HudSnapshot(
    val phase: GamePhase = GamePhase.MENU,
    val score: Long = 0L,
    val distanceMeters: Long = 0L,
    val coins: Long = 0L,
    val multiplier: Int = 1,
    val comboCount: Int = 0,
    val comboPopupText: String = "",
    val hoverboardRemainingSec: Float = 0f,
    val hoverboardCooldownSec: Float = 0f,
    val magnetRemainingSec: Float = 0f,
    val jetpackRemainingSec: Float = 0f,
    val multiplierRemainingSec: Float = 0f,
    val sneakersRemainingSec: Float = 0f,
    val maxCombo: Int = 0,
    val speedKmh: Int = 45
)

class GameEngine(
    private val audio: MetroAudio,
    private val onHapticEvent: (HapticKind) -> Unit,
    private val onRunFinished: (score: Long, distanceMeters: Long, coins: Long, maxCombo: Int) -> Unit
) {
    enum class HapticKind { SWIPE, POWERUP, SHIELD_BREAK, CRASH }

    companion object {
        const val LANE_SPACING = 2.4f
        val LANE_X = floatArrayOf(-LANE_SPACING, 0f, LANE_SPACING)
        const val TRAIN_HEIGHT = 3.05f
        const val GRAVITY = -38.0f
        const val JUMP_VEL = 14.8f
        const val SUPER_JUMP_VEL = 19.4f
    }

    val stateLock = Any()

    private val _hudState = MutableStateFlow(HudSnapshot())
    val hudState: StateFlow<HudSnapshot> = _hudState.asStateFlow()

    // Equipped cosmetics & upgrade levels
    @Volatile var equippedRunner: RunnerSkin = GameCatalog.runners.first()
    @Volatile var equippedBoard: HoverboardSkin = GameCatalog.boards.first()
    @Volatile var magnetLevel: Int = 1
    @Volatile var jetpackLevel: Int = 1
    @Volatile var baseMultiplierBonus: Int = 1

    // Simulation state (accessed under stateLock)
    var phase: GamePhase = GamePhase.MENU
        private set

    var playerWorldZ: Float = 0f
        private set
    var playerX: Float = 0f
        private set
    var playerY: Float = 0f
        private set
    var playerVy: Float = 0f
        private set
    var targetLane: Int = 1
        private set
    var laneLean: Float = 0f
        private set
    var runPhase: Float = 0f
        private set
    var rollTimer: Float = 0f
        private set
    var coyoteTimer: Float = 0f
        private set
    var jumpBufferTimer: Float = 0f
        private set
    var rollOnLand: Boolean = false
        private set
    var isGrounded: Boolean = true
        private set

    var speed: Float = 19.5f
        private set
    var scoreAccumulator: Double = 0.0
        private set
    var runCoins: Long = 0L
        private set
    var comboCount: Int = 0
        private set
    var maxCombo: Int = 0
        private set
    var comboResetTimer: Float = 0f
        private set
    var comboPopupText: String = ""
        private set
    var comboPopupTimer: Float = 0f
        private set

    // Power-up timers
    var hoverboardTimer: Float = 0f
        private set
    var hoverboardCooldown: Float = 0f
        private set
    var invulnTimer: Float = 0f
        private set
    var magnetTimer: Float = 0f
        private set
    var jetpackTimer: Float = 0f
        private set
    var multiplierTimer: Float = 0f
        private set
    var sneakersTimer: Float = 0f
        private set

    // Camera shake
    var cameraShake: Float = 0f
        private set

    val obstacles = ArrayList<ObstacleEntity>(64)
    val coins = ArrayList<CoinEntity>(256)
    val powerUps = ArrayList<PowerUpEntity>(16)
    val particles = ArrayList<ParticleEntity>(160)

    private var nextObstacleId = 1
    private var nextSpawnZ = 42f
    private var hudPublishTimer = 0f
    private val rng = Random(System.currentTimeMillis())

    fun applyProfileConfig(
        runnerId: String,
        boardId: String,
        magnetLvl: Int,
        jetpackLvl: Int,
        multiplierLvl: Int
    ) {
        equippedRunner = GameCatalog.runnerById(runnerId)
        equippedBoard = GameCatalog.boardById(boardId)
        magnetLevel = magnetLvl.coerceIn(1, 5)
        jetpackLevel = jetpackLvl.coerceIn(1, 5)
        baseMultiplierBonus = multiplierLvl.coerceIn(1, 5)
        publishHud()
    }

    fun startNewRun() {
        synchronized(stateLock) {
            phase = GamePhase.PLAYING
            playerWorldZ = 0f
            playerX = 0f
            playerY = 0f
            playerVy = 0f
            targetLane = 1
            laneLean = 0f
            runPhase = 0f
            rollTimer = 0f
            coyoteTimer = 0f
            jumpBufferTimer = 0f
            rollOnLand = false
            isGrounded = true

            speed = 20.0f
            scoreAccumulator = 0.0
            runCoins = 0L
            comboCount = 0
            maxCombo = 0
            comboResetTimer = 0f
            comboPopupText = ""
            comboPopupTimer = 0f

            hoverboardTimer = 0f
            hoverboardCooldown = 0f
            invulnTimer = 0f
            magnetTimer = 0f
            jetpackTimer = 0f
            multiplierTimer = 0f
            sneakersTimer = 0f
            cameraShake = 0f

            obstacles.clear()
            coins.clear()
            powerUps.clear()
            particles.clear()

            nextSpawnZ = 36f
            // Spawn initial safe coin line so player starts with immediate reward
            for (i in 0 until 6) {
                coins.add(CoinEntity(LANE_X[1], 0.9f, 12f + i * 2.8f))
            }
            while (nextSpawnZ < 155f) {
                spawnNextPattern()
            }
            publishHud()
        }
    }

    fun pauseGame() {
        synchronized(stateLock) {
            if (phase == GamePhase.PLAYING) {
                phase = GamePhase.PAUSED
                publishHud()
            }
        }
    }

    fun resumeGame() {
        synchronized(stateLock) {
            if (phase == GamePhase.PAUSED) {
                phase = GamePhase.PLAYING
                publishHud()
            }
        }
    }

    fun returnToMenu() {
        synchronized(stateLock) {
            phase = GamePhase.MENU
            playerWorldZ = 0f
            playerX = 0f
            playerY = 0f
            playerVy = 0f
            targetLane = 1
            rollTimer = 0f
            hoverboardTimer = 0f
            jetpackTimer = 0f
            magnetTimer = 0f
            multiplierTimer = 0f
            sneakersTimer = 0f
            obstacles.clear()
            coins.clear()
            powerUps.clear()
            particles.clear()
            publishHud()
        }
    }

    fun swipeLeft() {
        synchronized(stateLock) {
            if (phase != GamePhase.PLAYING) return
            if (targetLane > 0) {
                targetLane--
                audio.playSwipe()
                onHapticEvent(HapticKind.SWIPE)
            }
        }
    }

    fun swipeRight() {
        synchronized(stateLock) {
            if (phase != GamePhase.PLAYING) return
            if (targetLane < 2) {
                targetLane++
                audio.playSwipe()
                onHapticEvent(HapticKind.SWIPE)
            }
        }
    }

    fun swipeUp() {
        synchronized(stateLock) {
            if (phase != GamePhase.PLAYING || jetpackTimer > 0f) return
            jumpBufferTimer = 0.14f
            tryConsumeJump()
        }
    }

    fun swipeDown() {
        synchronized(stateLock) {
            if (phase != GamePhase.PLAYING || jetpackTimer > 0f) return
            if (!isGrounded) {
                // Fast-fall slam into immediate roll
                playerVy = min(playerVy, -29.0f)
                rollOnLand = true
                audio.playSwipe()
                onHapticEvent(HapticKind.SWIPE)
            } else if (rollTimer <= 0.1f) {
                rollTimer = 0.62f
                audio.playSwipe()
                onHapticEvent(HapticKind.SWIPE)
                spawnDustBurst(playerX, playerY, playerWorldZ, 6)
            }
        }
    }

    fun activateHoverboard() {
        synchronized(stateLock) {
            if (phase != GamePhase.PLAYING) return
            if (hoverboardTimer <= 0f && hoverboardCooldown <= 0f && jetpackTimer <= 0f) {
                hoverboardTimer = 15.0f
                audio.playPowerUp()
                onHapticEvent(HapticKind.POWERUP)
                val glow = equippedBoard.glowRgb
                spawnBurst(playerX, playerY + 0.4f, playerWorldZ, 18, glow.first, glow.second, glow.third)
                comboPopupText = "HOVERBOARD ACTIVE!"
                comboPopupTimer = 1.4f
                publishHud()
            }
        }
    }

    private fun tryConsumeJump() {
        if (jumpBufferTimer > 0f && (isGrounded || coyoteTimer > 0f)) {
            val jumpPower = if (sneakersTimer > 0f) SUPER_JUMP_VEL else JUMP_VEL
            playerVy = jumpPower
            isGrounded = false
            coyoteTimer = 0f
            jumpBufferTimer = 0f
            rollTimer = 0f
            rollOnLand = false
            audio.playJump()
            onHapticEvent(HapticKind.SWIPE)
            spawnDustBurst(playerX, playerY, playerWorldZ, 8)
        }
    }

    fun step(rawDt: Float) {
        val dt = rawDt.coerceIn(0.001f, 0.045f)
        var finishedRunData: Triple<Long, Long, Long>? = null
        var finishedMaxCombo = 0

        synchronized(stateLock) {
            if (phase == GamePhase.MENU) {
                // Scenic live attract mode
                playerWorldZ += 12.5f * dt
                runPhase += 9.5f * dt
                playerX += (0f - playerX) * min(1f, 10f * dt)
                return
            }
            if (phase != GamePhase.PLAYING) {
                updateParticles(dt)
                cameraShake = max(0f, cameraShake - dt * 3.5f)
                return
            }

            // Ramp speed smoothly from 20 -> 44 units/s
            val distanceMeters = (playerWorldZ / 1.8f)
            val targetSpeed = min(44.5f, 20.0f + distanceMeters * 0.015f)
            val jetpackBoost = if (jetpackTimer > 0f) 11.0f else 0f
            speed += ((targetSpeed + jetpackBoost) - speed) * min(1f, 3.0f * dt)

            val prevZ = playerWorldZ
            playerWorldZ += speed * dt
            runPhase += speed * 0.56f * dt

            // Timers
            if (jumpBufferTimer > 0f) jumpBufferTimer = max(0f, jumpBufferTimer - dt)
            if (coyoteTimer > 0f) coyoteTimer = max(0f, coyoteTimer - dt)
            if (rollTimer > 0f) rollTimer = max(0f, rollTimer - dt)
            if (invulnTimer > 0f) invulnTimer = max(0f, invulnTimer - dt)
            if (magnetTimer > 0f) magnetTimer = max(0f, magnetTimer - dt)
            if (multiplierTimer > 0f) multiplierTimer = max(0f, multiplierTimer - dt)
            if (sneakersTimer > 0f) sneakersTimer = max(0f, sneakersTimer - dt)
            if (comboPopupTimer > 0f) comboPopupTimer = max(0f, comboPopupTimer - dt)
            if (cameraShake > 0f) cameraShake = max(0f, cameraShake - dt * 3.5f)

            if (comboResetTimer > 0f) {
                comboResetTimer -= dt
                if (comboResetTimer <= 0f) comboCount = 0
            }

            if (hoverboardTimer > 0f) {
                hoverboardTimer = max(0f, hoverboardTimer - dt)
                if (hoverboardTimer == 0f) {
                    hoverboardCooldown = 14.0f
                }
                // Hoverboard trail particles
                if (rng.nextFloat() < 0.7f) {
                    val glow = equippedBoard.glowRgb
                    particles.add(
                        ParticleEntity(
                            x = playerX + (rng.nextFloat() - 0.5f) * 0.35f,
                            y = playerY + 0.16f,
                            z = playerWorldZ - 0.55f,
                            vx = (rng.nextFloat() - 0.5f) * 0.8f,
                            vy = 0.5f + rng.nextFloat() * 0.8f,
                            vz = -4f,
                            life = 0.28f,
                            maxLife = 0.28f,
                            r = glow.first,
                            g = glow.second,
                            b = glow.third,
                            size = 0.18f
                        )
                    )
                }
            } else if (hoverboardCooldown > 0f) {
                hoverboardCooldown = max(0f, hoverboardCooldown - dt)
            }

            // Lateral lane movement + smooth banking lean
            val desiredX = LANE_X[targetLane]
            val dx = desiredX - playerX
            playerX += dx * min(1f, 16.5f * dt)
            val targetLean = (-dx * 16f).coerceIn(-26f, 26f)
            laneLean += (targetLean - laneLean) * min(1f, 14f * dt)

            // Move oncoming trains
            for (i in 0 until obstacles.size) {
                val obs = obstacles[i]
                if (!obs.removed && obs.speedTowardsPlayer > 0f) {
                    val shift = obs.speedTowardsPlayer * dt
                    obs.zStart -= shift
                    obs.zEnd -= shift
                }
            }

            // Vertical physics: Jetpack vs Normal Gravity + Ground/Train support
            if (jetpackTimer > 0f) {
                jetpackTimer = max(0f, jetpackTimer - dt)
                val targetJetY = 6.2f
                playerY += (targetJetY - playerY) * min(1f, 5.5f * dt)
                playerVy = 0f
                isGrounded = false
                // Jetpack flame particles
                repeat(2) {
                    val side = if (it == 0) -0.22f else 0.22f
                    particles.add(
                        ParticleEntity(
                            x = playerX + side,
                            y = playerY + 0.55f,
                            z = playerWorldZ - 0.45f,
                            vx = (rng.nextFloat() - 0.5f) * 0.7f,
                            vy = -3.2f - rng.nextFloat() * 1.8f,
                            vz = -5f,
                            life = 0.24f,
                            maxLife = 0.24f,
                            r = 1.0f,
                            g = 0.45f + rng.nextFloat() * 0.45f,
                            b = 0.08f,
                            size = 0.22f
                        )
                    )
                }
            } else {
                val supportY = computeSupportHeight(playerX, playerWorldZ)
                playerVy += GRAVITY * dt
                playerY += playerVy * dt

                if (playerY <= supportY) {
                    val justLanded = !isGrounded && playerVy < -6f
                    playerY = supportY
                    playerVy = 0f
                    isGrounded = true
                    coyoteTimer = 0.11f
                    if (justLanded) {
                        spawnDustBurst(playerX, playerY, playerWorldZ, 6)
                        if (rollOnLand) {
                            rollTimer = 0.60f
                            rollOnLand = false
                        }
                    }
                    tryConsumeJump()
                } else {
                    if (isGrounded) {
                        // Just stepped off a train roof
                        isGrounded = false
                        coyoteTimer = 0.11f
                    }
                    tryConsumeJump()
                }
            }

            // Score progression
            val activeMult = currentMultiplier()
            scoreAccumulator += (playerWorldZ - prevZ) * 1.45 * activeMult

            // Check collisions with obstacles (unless jetpacking or invulnerable)
            if (jetpackTimer <= 0f && invulnTimer <= 0f) {
                val hitObs = checkObstacleCollision()
                if (hitObs != null) {
                    if (hoverboardTimer > 0f) {
                        // Hoverboard absorbs hit!
                        hoverboardTimer = 0f
                        hoverboardCooldown = 14.0f
                        invulnTimer = 1.6f
                        cameraShake = 0.55f
                        audio.playShieldBreak()
                        onHapticEvent(HapticKind.SHIELD_BREAK)
                        clearNearbyObstacles(playerWorldZ + 22f)
                        val glow = equippedBoard.glowRgb
                        spawnBurst(playerX, playerY + 0.8f, playerWorldZ, 28, glow.first, glow.second, glow.third)
                        comboPopupText = "BOARD SAVED YOU!"
                        comboPopupTimer = 1.5f
                    } else {
                        // Wipeout!
                        phase = GamePhase.GAME_OVER
                        cameraShake = 0.85f
                        audio.playCrash()
                        onHapticEvent(HapticKind.CRASH)
                        spawnBurst(playerX, playerY + 0.9f, playerWorldZ, 30, 1.0f, 0.25f, 0.20f)
                        finishedRunData = Triple(
                            scoreAccumulator.toLong(),
                            (playerWorldZ / 1.8f).toLong(),
                            runCoins
                        )
                        finishedMaxCombo = maxCombo
                    }
                }
            }

            // Collect coins & magnet pull
            updateCoinsAndPickups(dt)

            // Spawn new chunks ahead & prune passed entities
            while (nextSpawnZ < playerWorldZ + 150f) {
                spawnNextPattern()
            }
            prunePassedEntities()
            updateParticles(dt)

            hudPublishTimer += dt
            if (hudPublishTimer >= 0.05f || finishedRunData != null) {
                hudPublishTimer = 0f
                publishHud()
            }
        }

        if (finishedRunData != null) {
            val (finalScore, finalDist, finalCoins) = finishedRunData!!
            onRunFinished(finalScore, finalDist, finalCoins, finishedMaxCombo)
        }
    }

    private fun computeSupportHeight(px: Float, pz: Float): Float {
        var maxFloor = 0f
        val halfWidth = 1.05f
        for (i in 0 until obstacles.size) {
            val obs = obstacles[i]
            if (obs.removed) continue
            val obsX = LANE_X[obs.lane]
            if (abs(px - obsX) > halfWidth) continue
            if (pz < obs.zStart - 0.3f || pz > obs.zEnd + 0.3f) continue

            when (obs.kind) {
                ObstacleKind.TRAIN_CAR -> {
                    if (playerY >= TRAIN_HEIGHT - 0.55f) {
                        maxFloor = max(maxFloor, TRAIN_HEIGHT)
                    }
                }
                ObstacleKind.TRAIN_RAMP -> {
                    val t = ((pz - obs.zStart) / max(0.5f, obs.zEnd - obs.zStart)).coerceIn(0f, 1f)
                    val rampY = t * TRAIN_HEIGHT
                    if (playerY >= rampY - 0.75f) {
                        maxFloor = max(maxFloor, rampY)
                    }
                }
                else -> Unit
            }
        }
        return maxFloor
    }

    private fun checkObstacleCollision(): ObstacleEntity? {
        val playerHalfW = 0.42f
        val playerHalfZ = 0.40f
        val playerBottom = playerY
        val playerTop = if (rollTimer > 0f) playerY + 0.85f else playerY + 1.85f

        for (i in 0 until obstacles.size) {
            val obs = obstacles[i]
            if (obs.removed) continue
            val obsX = LANE_X[obs.lane]
            if (abs(playerX - obsX) > (playerHalfW + 0.72f)) continue
            if (playerWorldZ + playerHalfZ < obs.zStart || playerWorldZ - playerHalfZ > obs.zEnd) continue

            when (obs.kind) {
                ObstacleKind.LOW_BARRIER -> {
                    // Barrier goes from y = 0.0 to y = 1.08
                    if (playerBottom < 1.02f) return obs
                }
                ObstacleKind.HIGH_OVERHEAD -> {
                    // Crossbar occupies y = 1.10 to y = 2.90
                    if (playerTop > 1.12f && playerBottom < 2.85f) return obs
                }
                ObstacleKind.TRAIN_CAR -> {
                    // Train occupies y = 0.0 to TRAIN_HEIGHT (3.05)
                    if (playerBottom < TRAIN_HEIGHT - 0.45f) return obs
                }
                ObstacleKind.TRAIN_RAMP -> {
                    // Ramps are climbable, not fatal unless hitting from side at top? Safe to ride!
                }
            }
        }
        return null
    }

    private fun clearNearbyObstacles(upToZ: Float) {
        for (i in 0 until obstacles.size) {
            val obs = obstacles[i]
            if (obs.zStart < upToZ && obs.zEnd > playerWorldZ - 4f) {
                obs.removed = true
            }
        }
    }

    private fun updateCoinsAndPickups(dt: Float) {
        val magnetActive = magnetTimer > 0f
        for (i in 0 until coins.size) {
            val c = coins[i]
            if (c.collected) continue

            if (magnetActive) {
                val dz = c.z - playerWorldZ
                if (dz in -2.5f..21.0f) {
                    val pullRate = min(1f, 15.0f * dt)
                    c.x += (playerX - c.x) * pullRate
                    c.y += ((playerY + 1.0f) - c.y) * pullRate
                    c.z += (playerWorldZ - c.z) * pullRate
                }
            }

            val dx = abs(c.x - playerX)
            val dy = abs(c.y - (playerY + 0.95f))
            val dz = abs(c.z - playerWorldZ)
            if (dx < 1.05f && dy < 1.35f && dz < 1.25f) {
                c.collected = true
                runCoins++
                comboCount++
                if (comboCount > maxCombo) maxCombo = comboCount
                comboResetTimer = 1.6f
                scoreAccumulator += 15.0 * currentMultiplier()
                audio.playCoin(comboCount)
                spawnBurst(c.x, c.y, c.z, 6, 1.0f, 0.85f, 0.1f)
            }
        }

        for (i in 0 until powerUps.size) {
            val p = powerUps[i]
            if (p.collected) continue
            val px = LANE_X[p.lane]
            if (abs(px - playerX) < 1.15f && abs(p.y - (playerY + 1.0f)) < 1.55f && abs(p.z - playerWorldZ) < 1.4f) {
                p.collected = true
                audio.playPowerUp()
                onHapticEvent(HapticKind.POWERUP)
                when (p.kind) {
                    PowerUpKind.MAGNET -> {
                        magnetTimer = 8.0f + magnetLevel * 1.6f
                        comboPopupText = "COIN MAGNET!"
                    }
                    PowerUpKind.JETPACK -> {
                        jetpackTimer = 5.5f + jetpackLevel * 0.9f
                        comboPopupText = "TURBO JETPACK!"
                        spawnJetpackCoinStream(playerWorldZ + 18f, playerWorldZ + speed * jetpackTimer)
                    }
                    PowerUpKind.MULTIPLIER_2X -> {
                        multiplierTimer = 10.0f + baseMultiplierBonus * 1.5f
                        comboPopupText = "2X SCORE BOOST!"
                    }
                    PowerUpKind.SNEAKERS -> {
                        sneakersTimer = 9.0f
                        comboPopupText = "SUPER SNEAKERS!"
                    }
                }
                comboPopupTimer = 1.6f
                spawnBurst(px, p.y, p.z, 16, 0.0f, 0.92f, 1.0f)
            }
        }
    }

    private fun spawnJetpackCoinStream(startZ: Float, endZ: Float) {
        var z = startZ
        var lane = rng.nextInt(3)
        var stepCount = 0
        while (z < endZ) {
            if (stepCount % 5 == 0) lane = rng.nextInt(3)
            coins.add(CoinEntity(LANE_X[lane], 6.9f, z))
            z += 3.0f
            stepCount++
        }
    }

    private fun spawnNextPattern() {
        val patternRoll = rng.nextInt(100)
        val zBase = nextSpawnZ

        when {
            patternRoll < 25 -> {
                // Pattern 1: Mixed Low/High barriers across 2-3 lanes + coin jump arcs
                val safeLane = rng.nextInt(3)
                for (lane in 0..2) {
                    if (lane == safeLane) {
                        spawnCoinLine(lane, zBase, 5, 2.8f, 0.9f)
                    } else {
                        val kind = if (rng.nextBoolean()) ObstacleKind.LOW_BARRIER else ObstacleKind.HIGH_OVERHEAD
                        obstacles.add(
                            ObstacleEntity(nextObstacleId++, lane, zBase + 3f, zBase + 4.3f, kind)
                        )
                        if (kind == ObstacleKind.LOW_BARRIER) {
                            spawnJumpCoinArc(lane, zBase + 3.65f, 0.9f, 2.75f)
                        } else {
                            coins.add(CoinEntity(LANE_X[lane], 0.7f, zBase + 3.65f))
                        }
                    }
                }
                nextSpawnZ = zBase + 25f
            }

            patternRoll < 52 -> {
                // Pattern 2: Train Canyon with boarding ramp + roof coins!
                val rampLane = rng.nextInt(3)
                val otherTrainLane = (rampLane + 1 + rng.nextInt(2)) % 3
                val colorA = rng.nextInt(4)
                val colorB = (colorA + 1) % 4

                // Ramp + Train on rampLane
                obstacles.add(
                    ObstacleEntity(nextObstacleId++, rampLane, zBase, zBase + 5.8f, ObstacleKind.TRAIN_RAMP, colorA)
                )
                obstacles.add(
                    ObstacleEntity(nextObstacleId++, rampLane, zBase + 5.8f, zBase + 24.0f, ObstacleKind.TRAIN_CAR, colorA)
                )
                // Coins climbing the ramp and running along the train roof
                for (i in 0..2) {
                    val t = (i + 1) / 3.5f
                    coins.add(CoinEntity(LANE_X[rampLane], t * TRAIN_HEIGHT + 0.8f, zBase + t * 5.8f))
                }
                spawnCoinLine(rampLane, zBase + 7.5f, 5, 3.0f, TRAIN_HEIGHT + 0.9f)

                // Stationary train on second lane
                obstacles.add(
                    ObstacleEntity(nextObstacleId++, otherTrainLane, zBase + 2.0f, zBase + 20.0f, ObstacleKind.TRAIN_CAR, colorB)
                )

                // Third lane has a barrier or clear coin path
                val thirdLane = 3 - rampLane - otherTrainLane
                if (rng.nextBoolean()) {
                    obstacles.add(
                        ObstacleEntity(nextObstacleId++, thirdLane, zBase + 9.0f, zBase + 10.3f, ObstacleKind.HIGH_OVERHEAD)
                    )
                }
                spawnCoinLine(thirdLane, zBase + 2.0f, 4, 3.4f, 0.85f)

                nextSpawnZ = zBase + 32f
            }

            patternRoll < 78 -> {
                // Pattern 3: Oncoming Express Train + Dodging Barriers!
                val movingLane = rng.nextInt(3)
                val color = rng.nextInt(4)
                obstacles.add(
                    ObstacleEntity(
                        id = nextObstacleId++,
                        lane = movingLane,
                        zStart = zBase + 18f,
                        zEnd = zBase + 36f,
                        kind = ObstacleKind.TRAIN_CAR,
                        colorIndex = color,
                        speedTowardsPlayer = 11.5f
                    )
                )
                val coinLane = (movingLane + 1) % 3
                val altLane = (movingLane + 2) % 3
                spawnCoinLine(coinLane, zBase + 2f, 5, 2.8f, 0.9f)
                obstacles.add(
                    ObstacleEntity(nextObstacleId++, altLane, zBase + 6f, zBase + 7.3f, ObstacleKind.LOW_BARRIER)
                )
                nextSpawnZ = zBase + 28f
            }

            else -> {
                // Pattern 4: Slalom Barriers + PowerUp Spawn!
                val lane1 = rng.nextInt(3)
                val lane2 = (lane1 + 1) % 3
                val lane3 = (lane1 + 2) % 3
                obstacles.add(
                    ObstacleEntity(nextObstacleId++, lane1, zBase + 2f, zBase + 3.2f, ObstacleKind.LOW_BARRIER)
                )
                obstacles.add(
                    ObstacleEntity(nextObstacleId++, lane2, zBase + 11f, zBase + 12.2f, ObstacleKind.HIGH_OVERHEAD)
                )
                obstacles.add(
                    ObstacleEntity(nextObstacleId++, lane3, zBase + 19f, zBase + 20.2f, ObstacleKind.LOW_BARRIER)
                )

                val pKind = PowerUpKind.entries[rng.nextInt(PowerUpKind.entries.size)]
                val pLane = lane2
                powerUps.add(PowerUpEntity(pKind, pLane, 1.05f, zBase + 5.5f))
                spawnCoinLine(lane3, zBase + 2f, 4, 2.8f, 0.9f)

                nextSpawnZ = zBase + 28f
            }
        }
    }

    private fun spawnCoinLine(lane: Int, startZ: Float, count: Int, spacing: Float, y: Float) {
        val x = LANE_X[lane]
        for (i in 0 until count) {
            coins.add(CoinEntity(x, y, startZ + i * spacing))
        }
    }

    private fun spawnJumpCoinArc(lane: Int, centerZ: Float, baseY: Float, peakY: Float) {
        val x = LANE_X[lane]
        coins.add(CoinEntity(x, baseY + (peakY - baseY) * 0.45f, centerZ - 2.2f))
        coins.add(CoinEntity(x, peakY, centerZ))
        coins.add(CoinEntity(x, baseY + (peakY - baseY) * 0.45f, centerZ + 2.2f))
    }

    private fun spawnDustBurst(x: Float, y: Float, z: Float, count: Int) {
        spawnBurst(x, y + 0.15f, z, count, 0.78f, 0.82f, 0.92f)
    }

    private fun spawnBurst(x: Float, y: Float, z: Float, count: Int, r: Float, g: Float, b: Float) {
        for (i in 0 until count) {
            if (particles.size > 140) break
            particles.add(
                ParticleEntity(
                    x = x + (rng.nextFloat() - 0.5f) * 0.5f,
                    y = y + (rng.nextFloat() - 0.5f) * 0.4f,
                    z = z + (rng.nextFloat() - 0.5f) * 0.4f,
                    vx = (rng.nextFloat() - 0.5f) * 6.5f,
                    vy = 1.5f + rng.nextFloat() * 5.5f,
                    vz = (rng.nextFloat() - 0.5f) * 6.5f,
                    life = 0.45f,
                    maxLife = 0.45f,
                    r = r,
                    g = g,
                    b = b,
                    size = 0.22f
                )
            )
        }
    }

    private fun updateParticles(dt: Float) {
        var i = particles.size - 1
        while (i >= 0) {
            val p = particles[i]
            p.life -= dt
            if (p.life <= 0f) {
                particles.removeAt(i)
            } else {
                p.vy -= 14f * dt
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.z += p.vz * dt
            }
            i--
        }
    }

    private fun prunePassedEntities() {
        val cutoffZ = playerWorldZ - 16f
        obstacles.removeAll { it.removed || it.zEnd < cutoffZ }
        coins.removeAll { it.collected || it.z < cutoffZ }
        powerUps.removeAll { it.collected || it.z < cutoffZ }
    }

    private fun currentMultiplier(): Int {
        val multBoost = if (multiplierTimer > 0f) 2 else 1
        return baseMultiplierBonus * multBoost
    }

    private fun publishHud() {
        _hudState.value = HudSnapshot(
            phase = phase,
            score = scoreAccumulator.toLong(),
            distanceMeters = (playerWorldZ / 1.8f).toLong(),
            coins = runCoins,
            multiplier = currentMultiplier(),
            comboCount = comboCount,
            comboPopupText = if (comboPopupTimer > 0f) comboPopupText else "",
            hoverboardRemainingSec = hoverboardTimer,
            hoverboardCooldownSec = hoverboardCooldown,
            magnetRemainingSec = magnetTimer,
            jetpackRemainingSec = jetpackTimer,
            multiplierRemainingSec = multiplierTimer,
            sneakersRemainingSec = sneakersTimer,
            maxCombo = maxCombo,
            speedKmh = (speed * 2.4f).toInt()
        )
    }
}
