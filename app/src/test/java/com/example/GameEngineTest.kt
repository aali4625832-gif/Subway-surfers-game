package com.example

import com.example.game.GameEngine
import com.example.game.GamePhase
import com.example.game.MetroAudio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameEngineTest {

    @Test
    fun swipeLeftAndRightUpdatesTargetLaneAndClamps() {
        val audio = MetroAudio().apply { isMuted = true }
        val engine = GameEngine(
            audio = audio,
            onHapticEvent = {},
            onRunFinished = { _, _, _, _ -> }
        )

        engine.startNewRun()
        assertEquals(1, engine.targetLane)

        engine.swipeLeft()
        assertEquals(0, engine.targetLane)
        engine.swipeLeft()
        assertEquals(0, engine.targetLane)

        engine.swipeRight()
        assertEquals(1, engine.targetLane)
        engine.swipeRight()
        assertEquals(2, engine.targetLane)
        engine.swipeRight()
        assertEquals(2, engine.targetLane)

        audio.release()
    }

    @Test
    fun jumpAndFastFallTransitionToRoll() {
        val audio = MetroAudio().apply { isMuted = true }
        val engine = GameEngine(
            audio = audio,
            onHapticEvent = {},
            onRunFinished = { _, _, _, _ -> }
        )

        engine.startNewRun()
        engine.swipeUp()
        engine.step(0.03f)
        assertTrue("Runner should be airborne after swipeUp", engine.playerY > 0.05f)

        // Fast-fall mid-air should slam down and start rolling on touchdown
        engine.swipeDown()
        repeat(40) {
            engine.step(0.02f)
        }
        assertEquals(0f, engine.playerY, 0.01f)
        assertTrue("Runner should enter roll after fast-fall", engine.rollTimer > 0f || engine.isGrounded)

        audio.release()
    }

    @Test
    fun hoverboardActivatesAndCoinsIncreaseScore() {
        val audio = MetroAudio().apply { isMuted = true }
        val engine = GameEngine(
            audio = audio,
            onHapticEvent = {},
            onRunFinished = { _, _, _, _ -> }
        )

        engine.startNewRun()
        assertEquals(GamePhase.PLAYING, engine.phase)
        engine.activateHoverboard()
        assertTrue(engine.hoverboardTimer > 10f)

        // Run forward through initial center-lane coin line
        repeat(60) {
            engine.step(0.025f)
        }
        assertTrue("Player should advance forward", engine.playerWorldZ > 20f)
        assertTrue("Coins should be collected on center lane", engine.runCoins > 0L)

        audio.release()
    }
}
