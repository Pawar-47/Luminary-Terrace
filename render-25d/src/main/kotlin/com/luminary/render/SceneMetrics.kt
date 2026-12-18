package com.luminary.render

object SceneMetrics {
    const val SPACING = 1f
    const val BASE_TOP = 0.16f
    const val ELEVATION_STEP = 0.16f
    const val TILE_SIZE = 0.92f

    fun centerX(x: Int, width: Int): Float =
        (x - (width - 1) * 0.5f) * SPACING

    fun centerZ(y: Int, height: Int): Float =
        (y - (height - 1) * 0.5f) * SPACING

    fun top(elevation: Int): Float = BASE_TOP + elevation * ELEVATION_STEP
}
