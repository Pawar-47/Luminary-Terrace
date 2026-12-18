package com.luminary.render

import android.opengl.Matrix
import com.luminary.core.model.BoardState
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.sqrt

object SceneCamera {
    private const val CAM_X = 0f
    private const val CAM_Y = 9.2f
    private const val CAM_Z = 11.5f
    private const val FOV_Y = 38f
    private const val NEAR = 0.5f
    private const val FAR = 50f

    fun viewProjection(width: Int, height: Int, out: FloatArray) {
        val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        val view = FloatArray(16)
        val projection = FloatArray(16)
        Matrix.setLookAtM(view, 0, CAM_X, CAM_Y, CAM_Z, 0f, 0f, 0f, 0f, 1f, 0f)
        Matrix.perspectiveM(projection, 0, FOV_Y, aspect, NEAR, FAR)
        Matrix.multiplyMM(out, 0, projection, 0, view, 0)
    }

    fun cameraPosition(): FloatArray = floatArrayOf(CAM_X, CAM_Y, CAM_Z)

    /**
     * Picks the first visible tile under the touch. Higher elevations are tested
     * first so an elevated basin or shrine is never masked by the ground beneath.
     */
    fun pickTile(board: BoardState, screenX: Float, screenY: Float, width: Int, height: Int): Pair<Int, Int>? {
        val ray = rayFromScreen(screenX, screenY, width, height) ?: return null
        val maxElevation = board.tiles.values.maxOfOrNull { it.elevation } ?: 0
        for (elevation in maxElevation downTo 0) {
            val planeY = SceneMetrics.top(elevation) + 0.015f
            val dirY = ray[4]
            if (abs(dirY) < 1e-6f) continue
            val t = (planeY - ray[1]) / dirY
            if (t <= 0f) continue
            val worldX = ray[0] + ray[3] * t
            val worldZ = ray[2] + ray[5] * t
            val gridX = round(worldX / SceneMetrics.SPACING + (board.width - 1) * 0.5f).toInt()
            val gridY = round(worldZ / SceneMetrics.SPACING + (board.height - 1) * 0.5f).toInt()
            if (gridX !in 0 until board.width || gridY !in 0 until board.height) continue
            val tile = board.tiles[gridX to gridY] ?: continue
            if (tile.elevation != elevation) continue
            val dx = worldX - SceneMetrics.centerX(gridX, board.width)
            val dz = worldZ - SceneMetrics.centerZ(gridY, board.height)
            if (abs(dx) <= SceneMetrics.TILE_SIZE * 0.5f && abs(dz) <= SceneMetrics.TILE_SIZE * 0.5f) {
                return gridX to gridY
            }
        }
        return null
    }

    private fun rayFromScreen(screenX: Float, screenY: Float, width: Int, height: Int): FloatArray? {
        if (width <= 0 || height <= 0) return null
        val vp = FloatArray(16)
        viewProjection(width, height, vp)
        val inverse = FloatArray(16)
        if (!Matrix.invertM(inverse, 0, vp, 0)) return null
        val ndcX = 2f * screenX / width - 1f
        val ndcY = 1f - 2f * screenY / height
        val near = unproject(inverse, ndcX, ndcY, -1f) ?: return null
        val far = unproject(inverse, ndcX, ndcY, 1f) ?: return null
        val dx = far[0] - near[0]
        val dy = far[1] - near[1]
        val dz = far[2] - near[2]
        val length = sqrt(dx * dx + dy * dy + dz * dz)
        if (length < 1e-5f) return null
        return floatArrayOf(near[0], near[1], near[2], dx / length, dy / length, dz / length)
    }

    private fun unproject(inverse: FloatArray, x: Float, y: Float, z: Float): FloatArray? {
        val input = floatArrayOf(x, y, z, 1f)
        val output = FloatArray(4)
        Matrix.multiplyMV(output, 0, inverse, 0, input, 0)
        if (abs(output[3]) < 1e-6f) return null
        return floatArrayOf(output[0] / output[3], output[1] / output[3], output[2] / output[3])
    }
}
