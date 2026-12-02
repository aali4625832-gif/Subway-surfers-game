package com.example.game

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.GestureDetector
import android.view.MotionEvent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.math.abs

class MetroGLSurfaceView(
    context: Context,
    private val engine: GameEngine
) : GLSurfaceView(context) {

    private var downX = 0f
    private var downY = 0f
    private var gestureHandledInStroke = false
    private val swipeThresholdPx = 28f * resources.displayMetrics.density

    private val doubleTapDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                engine.activateHoverboard()
                return true
            }
        }
    )

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        setRenderer(MetroRenderer(engine))
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        doubleTapDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                gestureHandledInStroke = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!gestureHandledInStroke) {
                    val dx = event.x - downX
                    val dy = event.y - downY
                    if (abs(dx) >= swipeThresholdPx || abs(dy) >= swipeThresholdPx) {
                        if (abs(dx) > abs(dy)) {
                            if (dx < 0f) engine.swipeLeft() else engine.swipeRight()
                        } else {
                            if (dy < 0f) engine.swipeUp() else engine.swipeDown()
                        }
                        // Allow chaining consecutive swipes cleanly by resetting anchor
                        downX = event.x
                        downY = event.y
                        gestureHandledInStroke = true
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                gestureHandledInStroke = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}

@Composable
fun MetroGameCanvas(
    engine: GameEngine,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val glView = remember(engine) {
        MetroGLSurfaceView(context, engine)
    }

    DisposableEffect(lifecycleOwner, glView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView.onResume()
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glView.onPause()
        }
    }

    AndroidView(
        factory = { glView },
        modifier = modifier
            .fillMaxSize()
            .testTag("game_3d_canvas")
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown) {
                    when (keyEvent.key) {
                        Key.DirectionLeft, Key.A -> {
                            engine.swipeLeft(); true
                        }
                        Key.DirectionRight, Key.D -> {
                            engine.swipeRight(); true
                        }
                        Key.DirectionUp, Key.W -> {
                            engine.swipeUp(); true
                        }
                        Key.DirectionDown, Key.S -> {
                            engine.swipeDown(); true
                        }
                        Key.Spacebar -> {
                            engine.activateHoverboard(); true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
    )
}
