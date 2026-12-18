package com.luminary.render

import android.content.Context
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.util.AttributeSet
import android.view.Choreographer
import android.view.MotionEvent
import android.view.ViewConfiguration
import com.luminary.core.model.BoardState
import com.luminary.core.model.Dir
import com.luminary.core.sim.GameState
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs

interface TileGestureListener {
    fun onTileTap(x: Int, y: Int)
    fun onTileSwipe(x: Int, y: Int, dir: Dir)
}

class TerraceSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : GLSurfaceView(context, attrs) {

    var gestureListener: TileGestureListener? = null

    private val commands = ConcurrentLinkedQueue<RenderCommand>()
    private val renderer = TerraceRenderer(context.applicationContext, commands)
    private val choreographer = Choreographer.getInstance()
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var submittedRevision = -1L
    private var lastBoard: BoardState? = null
    private var attached = false
    private var looping = false
    private var thermalListener: Any? = null

    private var downX = 0f
    private var downY = 0f
    private var downTile: Pair<Int, Int>? = null
    private var moved = false

    private val frameCallback: Choreographer.FrameCallback = Choreographer.FrameCallback { _ ->
        if (attached && looping) {
            requestRender()
            choreographer.postFrameCallback(frameCallback)
        }
    }

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 24, 0)
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    fun submit(state: GameState) {
        if (state.revision == submittedRevision) return
        submittedRevision = state.revision
        lastBoard = state.board
        commands.add(RenderCommand.Present(state.board, state.result))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        startLoop()
        registerThermal()
    }

    override fun onDetachedFromWindow() {
        attached = false
        stopLoop()
        unregisterThermal()
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) {
            startLoop()
        } else {
            stopLoop()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val board = lastBoard ?: return super.onTouchEvent(event)
                downX = event.x
                downY = event.y
                moved = false
                downTile = SceneCamera.pickTile(board, event.x, event.y, width, height)
                return downTile != null || super.onTouchEvent(event)
            }

            MotionEvent.ACTION_MOVE -> {
                if (abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop) {
                    moved = true
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                val tile = downTile
                if (tile != null) {
                    val duration = SystemClock.uptimeMillis() - event.downTime
                    if (!moved && duration <= 450L) {
                        performClick()
                        gestureListener?.onTileTap(tile.first, tile.second)
                    } else if (moved) {
                        val dx = event.x - downX
                        val dy = event.y - downY
                        if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                            val dir = if (abs(dx) >= abs(dy)) {
                                if (dx > 0f) Dir.E else Dir.W
                            } else {
                                if (dy > 0f) Dir.S else Dir.N
                            }
                            gestureListener?.onTileSwipe(tile.first, tile.second, dir)
                        }
                    }
                }
                downTile = null
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                downTile = null
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun startLoop() {
        if (!attached || looping) return
        looping = true
        choreographer.removeFrameCallback(frameCallback)
        choreographer.postFrameCallback(frameCallback)
    }

    private fun stopLoop() {
        looping = false
        choreographer.removeFrameCallback(frameCallback)
    }

    private fun registerThermal() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val powerManager = context.getSystemService(PowerManager::class.java) ?: return
        val listener = PowerManager.OnThermalStatusChangedListener { status ->
            applyThermalStatus(status)
        }
        thermalListener = listener
        powerManager.addThermalStatusListener(listener)
        applyThermalStatus(powerManager.currentThermalStatus)
    }

    private fun unregisterThermal() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val powerManager = context.getSystemService(PowerManager::class.java) ?: return
        val listener = thermalListener as? PowerManager.OnThermalStatusChangedListener ?: return
        powerManager.removeThermalStatusListener(listener)
        thermalListener = null
    }

    private fun applyThermalStatus(status: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val scale = when (status) {
            PowerManager.THERMAL_STATUS_MODERATE -> 0.92f
            PowerManager.THERMAL_STATUS_SEVERE,
            PowerManager.THERMAL_STATUS_CRITICAL,
            PowerManager.THERMAL_STATUS_EMERGENCY,
            PowerManager.THERMAL_STATUS_SHUTDOWN -> 0.85f

            else -> 1f
        }
        commands.add(RenderCommand.SetResolutionScale(scale))
    }
}
