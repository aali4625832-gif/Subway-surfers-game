package com.example.game

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.data.HoverboardSkin
import com.example.data.RunnerSkin
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

class MetroRenderer(private val engine: GameEngine) : GLSurfaceView.Renderer {

    private lateinit var shader: MetroShader
    private lateinit var cubeMesh: MeshBuffer
    private lateinit var coinMesh: MeshBuffer
    private lateinit var rampMesh: MeshBuffer

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var lastFrameNs = System.nanoTime()
    private var camX = 0f
    private var camY = 4.5f

    // Deep twilight-sunset atmospheric fog color matching sky horizon
    private val fogR = 0.08f
    private val fogG = 0.13f
    private val fogB = 0.28f

    override fun onSurfaceCreated(unused: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(fogR, fogG, fogB, 1.0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        shader = MetroShader()
        cubeMesh = GlMeshLibrary.createUnitCube()
        coinMesh = GlMeshLibrary.createCoinDisc(12)
        rampMesh = GlMeshLibrary.createRampWedge()
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(unused: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val aspect = if (height > 0) width.toFloat() / height.toFloat() else 1f
        Matrix.perspectiveM(projMatrix, 0, 56f, aspect, 0.3f, 165f)
    }

    override fun onDrawFrame(unused: GL10?) {
        val nowNs = System.nanoTime()
        val dt = ((nowNs - lastFrameNs) / 1_000_000_000.0).toFloat()
        lastFrameNs = nowNs

        engine.step(dt)

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(shader.programId)

        // Snapshot render state quickly
        var pz = 0f
        var px = 0f
        var py = 0f
        var lean = 0f
        var runPh = 0f
        var rolling = false
        var grounded = true
        var hoverActive = false
        var jetActive = false
        var invuln = false
        var shake = 0f
        var runner: RunnerSkin
        var board: HoverboardSkin

        val obsCopy: List<ObstacleEntity>
        val coinCopy: List<CoinEntity>
        val powerCopy: List<PowerUpEntity>
        val partCopy: List<ParticleEntity>

        synchronized(engine.stateLock) {
            pz = engine.playerWorldZ
            px = engine.playerX
            py = engine.playerY
            lean = engine.laneLean
            runPh = engine.runPhase
            rolling = engine.rollTimer > 0f
            grounded = engine.isGrounded
            hoverActive = engine.hoverboardTimer > 0f
            jetActive = engine.jetpackTimer > 0f
            invuln = engine.invulnTimer > 0f
            shake = engine.cameraShake
            runner = engine.equippedRunner
            board = engine.equippedBoard

            obsCopy = engine.obstacles.map { it.copy() }
            coinCopy = engine.coins.map { it.copy() }
            powerCopy = engine.powerUps.map { it.copy() }
            partCopy = engine.particles.map { it.copy() }
        }

        // Smooth camera follow
        val targetCamX = px * 0.58f
        val targetCamY = py + 4.35f + (if (jetActive) 0.8f else 0f)
        camX += (targetCamX - camX) * (dt * 9f).coerceAtMost(1f)
        camY += (targetCamY - camY) * (dt * 7.5f).coerceAtMost(1f)

        val shakeX = if (shake > 0f) sin(nowNs * 0.00004f) * shake * 0.4f else 0f
        val shakeY = if (shake > 0f) cos(nowNs * 0.00005f) * shake * 0.3f else 0f

        val eyeX = camX + shakeX
        val eyeY = camY + shakeY
        val eyeZ = pz - 7.4f

        Matrix.setLookAtM(
            viewMatrix, 0,
            eyeX, eyeY, eyeZ,
            px * 0.45f, py + 1.45f, pz + 14.0f,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES20.glUniform3f(shader.uFogColorLoc, fogR, fogG, fogB)
        GLES20.glUniform3f(shader.uCamPosLoc, eyeX, eyeY, eyeZ)

        // 1. Render glowing horizon sun/neon portal
        drawBox(0f, 18f, pz + 118f, 18f, 18f, 1f, 1.0f, 0.45f, 0.25f, emissive = 0.85f)

        // 2. Render scrolling track bed, rails, ties, side platforms & skyline
        renderEnvironment(pz)

        // 3. Render obstacles & trains
        for (obs in obsCopy) {
            if (obs.removed) continue
            renderObstacle(obs, pz)
        }

        // 4. Render spinning gold coins
        val coinSpin = ((nowNs / 1_000_000L) % 3600L) * 0.22f
        for (c in coinCopy) {
            if (c.collected) continue
            val bob = sin(c.z * 0.4f + coinSpin * 0.03f) * 0.12f
            drawCoin(c.x, c.y + bob, c.z, coinSpin + c.z * 14f)
        }

        // 5. Render power-ups
        for (p in powerCopy) {
            if (p.collected) continue
            renderPowerUp(p, coinSpin)
        }

        // 6. Render 3D particles
        for (pt in partCopy) {
            val scale = pt.size * (pt.life / pt.maxLife).coerceIn(0.15f, 1f)
            drawBox(pt.x, pt.y, pt.z, scale, scale, scale, pt.r, pt.g, pt.b, emissive = 0.75f)
        }

        // 7. Render 3D Runner (flicker softly during invulnerability)
        val showPlayer = !invuln || ((nowNs / 60_000_000L) % 2L == 0L)
        if (showPlayer) {
            renderRunner(px, py, pz, lean, runPh, rolling, grounded, hoverActive, jetActive, runner, board)
        }
    }

    private fun renderEnvironment(pz: Float) {
        // Main subway floor spanning forward
        drawBox(0f, -0.35f, pz + 52f, 12.6f, 0.7f, 145f, 0.11f, 0.14f, 0.22f, emissive = 0.0f)

        // Left & Right concrete raised platforms
        drawBox(-5.6f, 0.55f, pz + 52f, 2.2f, 1.8f, 145f, 0.18f, 0.22f, 0.34f, emissive = 0.02f)
        drawBox(5.6f, 0.55f, pz + 52f, 2.2f, 1.8f, 145f, 0.18f, 0.22f, 0.34f, emissive = 0.02f)

        // Glowing neon curb trim along track edges
        drawBox(-4.45f, 1.48f, pz + 52f, 0.18f, 0.12f, 145f, 0.0f, 0.90f, 1.0f, emissive = 0.65f)
        drawBox(4.45f, 1.48f, pz + 52f, 0.18f, 0.12f, 145f, 1.0f, 0.18f, 0.45f, emissive = 0.65f)

        // Continuous twin steel rails for all 3 lanes
        for (laneIdx in 0..2) {
            val lx = GameEngine.LANE_X[laneIdx]
            drawBox(lx - 0.65f, 0.04f, pz + 52f, 0.12f, 0.09f, 145f, 0.64f, 0.72f, 0.84f, emissive = 0.15f)
            drawBox(lx + 0.65f, 0.04f, pz + 52f, 0.12f, 0.09f, 145f, 0.64f, 0.72f, 0.84f, emissive = 0.15f)
        }

        // Repeating wooden railroad sleepers
        val tieStep = 2.4f
        val firstTie = floor((pz - 10f) / tieStep) * tieStep
        var tz = firstTie
        while (tz < pz + 115f) {
            for (laneIdx in 0..2) {
                val lx = GameEngine.LANE_X[laneIdx]
                drawBox(lx, 0.0f, tz, 1.75f, 0.06f, 0.34f, 0.30f, 0.22f, 0.18f, emissive = 0.0f)
            }
            tz += tieStep
        }

        // Overhead metro arches & city skyline buildings
        val archStep = 22f
        val firstArch = floor((pz - 12f) / archStep) * archStep
        var az = firstArch
        var idx = (firstArch / archStep).toInt()
        while (az < pz + 125f) {
            // Left & right arch pillars + crossbeam
            drawBox(-4.6f, 4.2f, az, 0.45f, 8.4f, 0.55f, 0.22f, 0.28f, 0.42f, emissive = 0.05f)
            drawBox(4.6f, 4.2f, az, 0.45f, 8.4f, 0.55f, 0.22f, 0.28f, 0.42f, emissive = 0.05f)
            drawBox(0f, 8.2f, az, 9.6f, 0.42f, 0.50f, 0.22f, 0.28f, 0.42f, emissive = 0.05f)

            // Neon light strip on arch
            val isCyan = (idx and 1) == 0
            if (isCyan) {
                drawBox(0f, 7.95f, az, 7.8f, 0.14f, 0.18f, 0.0f, 0.90f, 1.0f, emissive = 0.85f)
            } else {
                drawBox(0f, 7.95f, az, 7.8f, 0.14f, 0.18f, 1.0f, 0.84f, 0.0f, emissive = 0.85f)
            }

            // Skyline towers flanking the tracks
            val hLeft = 10f + (abs(idx * 7) % 14)
            val hRight = 12f + (abs(idx * 11) % 16)
            drawBox(-10.8f, hLeft * 0.5f, az + 5f, 6.2f, hLeft, 10.5f, 0.12f, 0.17f, 0.30f, emissive = 0.02f)
            drawBox(10.8f, hRight * 0.5f, az + 8f, 6.2f, hRight, 10.5f, 0.14f, 0.16f, 0.28f, emissive = 0.02f)

            // Lit neon rooftop bands on buildings
            drawBox(-8.2f, hLeft - 0.8f, az + 5f, 1.1f, 0.4f, 8.5f, 0.0f, 0.85f, 1.0f, emissive = 0.8f)
            drawBox(8.2f, hRight - 0.8f, az + 8f, 1.1f, 0.4f, 8.5f, 1.0f, 0.22f, 0.52f, emissive = 0.8f)

            az += archStep
            idx++
        }
    }

    private fun renderObstacle(obs: ObstacleEntity, pz: Float) {
        val x = GameEngine.LANE_X[obs.lane]
        val zCenter = (obs.zStart + obs.zEnd) * 0.5f
        val zLen = (obs.zEnd - obs.zStart).coerceAtLeast(0.4f)

        when (obs.kind) {
            ObstacleKind.LOW_BARRIER -> {
                // Two concrete/steel legs + bright yellow/amber striped hazard beam
                drawBox(x - 0.72f, 0.45f, zCenter, 0.18f, 0.9f, 0.24f, 0.25f, 0.28f, 0.36f)
                drawBox(x + 0.72f, 0.45f, zCenter, 0.18f, 0.9f, 0.24f, 0.25f, 0.28f, 0.36f)
                drawBox(x, 0.82f, zCenter, 1.85f, 0.42f, 0.32f, 1.0f, 0.78f, 0.0f, emissive = 0.25f)
                // Red accent stripe
                drawBox(x, 0.82f, zCenter - 0.02f, 0.95f, 0.18f, 0.35f, 1.0f, 0.16f, 0.22f, emissive = 0.35f)
            }

            ObstacleKind.HIGH_OVERHEAD -> {
                // Tall side posts + overhead coral-red crossbar sign (roll underneath!)
                drawBox(x - 0.85f, 1.45f, zCenter, 0.16f, 2.9f, 0.22f, 0.35f, 0.42f, 0.54f)
                drawBox(x + 0.85f, 1.45f, zCenter, 0.16f, 2.9f, 0.22f, 0.35f, 0.42f, 0.54f)
                drawBox(x, 1.95f, zCenter, 1.92f, 1.35f, 0.30f, 1.0f, 0.18f, 0.34f, emissive = 0.30f)
                // Bottom downward arrow / chevron bar
                drawBox(x, 1.36f, zCenter - 0.03f, 1.55f, 0.18f, 0.32f, 0.0f, 0.92f, 1.0f, emissive = 0.7f)
            }

            ObstacleKind.TRAIN_CAR -> {
                val (r, g, b) = when (obs.colorIndex % 4) {
                    0 -> Triple(0.06f, 0.65f, 0.92f) // Electric Cyan Metro
                    1 -> Triple(0.95f, 0.24f, 0.38f) // Coral Express
                    2 -> Triple(0.98f, 0.62f, 0.08f) // Amber Gold Line
                    else -> Triple(0.56f, 0.28f, 0.94f) // Neon Violet
                }
                // Undercarriage
                drawBox(x, 0.28f, zCenter, 1.88f, 0.56f, zLen - 0.2f, 0.14f, 0.16f, 0.22f)
                // Main painted train body
                drawBox(x, 1.70f, zCenter, 2.02f, 2.40f, zLen, r, g, b, emissive = 0.08f)
                // Metallic silver roof deck (climbable!)
                drawBox(x, 2.98f, zCenter, 1.94f, 0.16f, zLen - 0.15f, 0.76f, 0.82f, 0.90f, emissive = 0.12f)
                // Dark tinted side window strip
                drawBox(x, 1.98f, zCenter, 2.06f, 0.68f, zLen * 0.86f, 0.08f, 0.11f, 0.18f)

                // Front face windshield & bright glowing headlights (if facing player)
                val frontZ = obs.zStart
                if (frontZ > pz - 3f) {
                    drawBox(x, 2.02f, frontZ - 0.02f, 1.52f, 0.72f, 0.10f, 0.07f, 0.10f, 0.16f)
                    val headlightBoost = if (obs.speedTowardsPlayer > 0f) 0.95f else 0.65f
                    drawBox(x - 0.58f, 1.05f, frontZ - 0.04f, 0.36f, 0.26f, 0.10f, 1.0f, 0.92f, 0.35f, emissive = headlightBoost)
                    drawBox(x + 0.58f, 1.05f, frontZ - 0.04f, 0.36f, 0.26f, 0.10f, 1.0f, 0.92f, 0.35f, emissive = headlightBoost)
                }
            }

            ObstacleKind.TRAIN_RAMP -> {
                // Sloped yellow/cyan boarding ramp leading up onto train roof
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, x, GameEngine.TRAIN_HEIGHT * 0.5f, zCenter)
                Matrix.scaleM(modelMatrix, 0, 1.92f, GameEngine.TRAIN_HEIGHT, zLen)
                drawMesh(rampMesh, 1.0f, 0.78f, 0.12f, emissive = 0.22f)
            }
        }
    }

    private fun renderPowerUp(p: PowerUpEntity, spin: Float) {
        val x = GameEngine.LANE_X[p.lane]
        val y = p.y + sin(spin * 0.05f) * 0.18f
        val z = p.z
        val rot = spin * 1.4f

        when (p.kind) {
            PowerUpKind.MAGNET -> {
                // Glowing U-shaped magnet
                drawRotatedBox(x, y + 0.2f, z, 0.75f, 0.24f, 0.24f, rot, 0.95f, 0.15f, 0.25f, 0.65f)
                drawRotatedBox(x - 0.28f, y - 0.1f, z, 0.22f, 0.55f, 0.24f, rot, 0.85f, 0.88f, 0.95f, 0.45f)
                drawRotatedBox(x + 0.28f, y - 0.1f, z, 0.22f, 0.55f, 0.24f, rot, 0.85f, 0.88f, 0.95f, 0.45f)
            }
            PowerUpKind.JETPACK -> {
                drawRotatedBox(x - 0.18f, y, z, 0.26f, 0.72f, 0.26f, rot, 0.0f, 0.90f, 1.0f, 0.7f)
                drawRotatedBox(x + 0.18f, y, z, 0.26f, 0.72f, 0.26f, rot, 1.0f, 0.45f, 0.10f, 0.7f)
            }
            PowerUpKind.MULTIPLIER_2X -> {
                drawRotatedBox(x, y, z, 0.65f, 0.65f, 0.24f, rot, 1.0f, 0.85f, 0.0f, 0.85f)
            }
            PowerUpKind.SNEAKERS -> {
                drawRotatedBox(x, y, z, 0.70f, 0.42f, 0.36f, rot, 0.05f, 0.96f, 0.52f, 0.75f)
            }
        }
    }

    private fun renderRunner(
        px: Float,
        py: Float,
        pz: Float,
        leanDeg: Float,
        runPhase: Float,
        rolling: Boolean,
        grounded: Boolean,
        hoverActive: Boolean,
        jetActive: Boolean,
        runner: RunnerSkin,
        board: HoverboardSkin
    ) {
        val j = runner.jacketRgb
        val a = runner.accentRgb
        val c = runner.capRgb

        // Ground shadow indicator directly beneath runner
        if (py > 0.05f) {
            val shadowSize = (1.0f - py * 0.09f).coerceIn(0.35f, 1.0f)
            drawBox(px, 0.05f, pz, 0.85f * shadowSize, 0.02f, 0.85f * shadowSize, 0.02f, 0.03f, 0.08f)
        }

        // Hoverboard under feet
        if (hoverActive) {
            val deck = board.deckRgb
            val glow = board.glowRgb
            drawRotatedBox(px, py + 0.14f, pz, 0.72f, 0.12f, 1.75f, leanDeg * 0.7f, deck.first, deck.second, deck.third, 0.25f)
            drawRotatedBox(px, py + 0.09f, pz - 0.65f, 0.58f, 0.08f, 0.48f, leanDeg * 0.7f, glow.first, glow.second, glow.third, 0.90f)
        }

        val yOffset = if (hoverActive) 0.22f else 0f

        if (rolling) {
            // Compact tucked forward-roll ball
            val rollSpin = (runPhase * 120f) % 360f
            drawRotatedBox(px, py + 0.48f + yOffset, pz, 0.68f, 0.68f, 0.72f, rollSpin, j.first, j.second, j.third, 0.2f)
            drawRotatedBox(px, py + 0.48f + yOffset, pz, 0.52f, 0.52f, 0.78f, rollSpin, a.first, a.second, a.third, 0.35f)
            return
        }

        val legSwing = when {
            hoverActive -> 0.15f
            jetActive -> -0.25f
            !grounded -> 0.55f
            else -> sin(runPhase) * 0.62f
        }
        val armSwing = -legSwing * 0.85f
        val bob = if (grounded && !hoverActive) abs(cos(runPhase)) * 0.11f else 0f

        val base = py + yOffset + bob

        // Left & Right Legs + Sneakers
        drawLimb(px - 0.18f, base + 0.52f, pz, 0.22f, 0.62f, 0.24f, legSwing, 0.16f, 0.20f, 0.32f)
        drawLimb(px + 0.18f, base + 0.52f, pz, 0.22f, 0.62f, 0.24f, -legSwing, 0.16f, 0.20f, 0.32f)

        // Sneakers
        drawLimb(px - 0.18f, base + 0.16f, pz + sin(legSwing) * 0.18f, 0.24f, 0.20f, 0.36f, legSwing * 0.4f, a.first, a.second, a.third, 0.25f)
        drawLimb(px + 0.18f, base + 0.16f, pz - sin(legSwing) * 0.18f, 0.24f, 0.20f, 0.36f, -legSwing * 0.4f, a.first, a.second, a.third, 0.25f)

        // Torso Jacket
        drawRotatedBox(px, base + 1.12f, pz, 0.58f, 0.68f, 0.36f, leanDeg * 0.45f, j.first, j.second, j.third, 0.15f)

        // Backpack / Jetpack thrusters
        if (jetActive) {
            drawBox(px - 0.18f, base + 1.14f, pz - 0.28f, 0.20f, 0.56f, 0.22f, 0.0f, 0.90f, 1.0f, 0.65f)
            drawBox(px + 0.18f, base + 1.14f, pz - 0.28f, 0.20f, 0.56f, 0.22f, 1.0f, 0.48f, 0.08f, 0.65f)
        } else {
            drawBox(px, base + 1.14f, pz - 0.24f, 0.40f, 0.48f, 0.18f, a.first, a.second, a.third, 0.18f)
        }

        // Left & Right Arms
        drawLimb(px - 0.38f, base + 1.10f, pz, 0.18f, 0.56f, 0.20f, armSwing, j.first, j.second, j.third, 0.12f)
        drawLimb(px + 0.38f, base + 1.10f, pz, 0.18f, 0.56f, 0.20f, -armSwing, j.first, j.second, j.third, 0.12f)

        // Head + Cap + Neon Visor
        drawBox(px, base + 1.68f, pz, 0.40f, 0.40f, 0.40f, 0.96f, 0.80f, 0.68f)
        drawBox(px, base + 1.88f, pz - 0.03f, 0.44f, 0.18f, 0.46f, c.first, c.second, c.third, 0.25f)
        drawBox(px, base + 1.70f, pz + 0.20f, 0.34f, 0.12f, 0.06f, 0.0f, 0.92f, 1.0f, 0.75f)
    }

    private fun drawLimb(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        angleRad: Float,
        r: Float, g: Float, b: Float,
        emissive: Float = 0f
    ) {
        val deg = (angleRad * 180f / PI).toFloat()
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, deg, 1f, 0f, 0f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawMesh(cubeMesh, r, g, b, emissive)
    }

    private fun drawCoin(x: Float, y: Float, z: Float, angleDeg: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, angleDeg, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, 0.76f, 0.76f, 0.76f)
        drawMesh(coinMesh, 1.0f, 0.84f, 0.06f, emissive = 0.55f)
    }

    private fun drawBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        emissive: Float = 0f
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawMesh(cubeMesh, r, g, b, emissive)
    }

    private fun drawRotatedBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        rotDeg: Float,
        r: Float, g: Float, b: Float,
        emissive: Float = 0f
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, rotDeg, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawMesh(cubeMesh, r, g, b, emissive)
    }

    private fun drawMesh(mesh: MeshBuffer, r: Float, g: Float, b: Float, emissive: Float) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(shader.uMvpLoc, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(shader.uModelLoc, 1, false, modelMatrix, 0)
        GLES20.glUniform3f(shader.uColorLoc, r, g, b)
        GLES20.glUniform1f(shader.uEmissiveLoc, emissive)

        val fb = mesh.vertexBuffer
        fb.position(0)
        GLES20.glEnableVertexAttribArray(shader.aPosLoc)
        GLES20.glVertexAttribPointer(shader.aPosLoc, 3, GLES20.GL_FLOAT, false, MeshBuffer.STRIDE_BYTES, fb)

        fb.position(3)
        GLES20.glEnableVertexAttribArray(shader.aNormalLoc)
        GLES20.glVertexAttribPointer(shader.aNormalLoc, 3, GLES20.GL_FLOAT, false, MeshBuffer.STRIDE_BYTES, fb)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
    }
}
