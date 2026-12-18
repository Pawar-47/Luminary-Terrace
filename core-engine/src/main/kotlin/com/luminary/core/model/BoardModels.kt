package com.luminary.core.model

enum class Dir(val dx: Int, val dy: Int) {
    N(0, -1), E(1, 0), S(0, 1), W(-1, 0);

    fun opposite(): Dir = entries[(ordinal + 2) % 4]
    fun rotateCW(): Dir = entries[(ordinal + 1) % 4]
    fun rotateCCW(): Dir = entries[(ordinal + 3) % 4]
    val bit: Int get() = 1 shl ordinal
}

enum class TileKind {
    EMPTY, STONE, LANTERN, MIRROR_SLASH, MIRROR_BACK, PRISM,
    BASIN, AQUEDUCT_STRAIGHT, AQUEDUCT_CORNER, SHRINE_LIGHT, SHRINE_WATER, SHRINE_DUAL
}

enum class Biome(val title: String, val subtitle: String) {
    TERRACE_DAWN("Terrace Dawn", "Travertine and first light"),
    MONSOON_COURTYARD("Monsoon Courtyard", "Celadon channels in rain"),
    COPPER_FOUNDRY("Copper Foundry", "Warm metal and dark water"),
    MOONLIT_CLOISTER("Moonlit Cloister", "Lanterns under a quiet moon")
}

data class Tile(
    val x: Int,
    val y: Int,
    val elevation: Int = 0,
    val kind: TileKind,
    val rotation: Int = 0,
    val rotatable: Boolean = false,
    val railMask: Int = 0
)

data class BeamSegment(
    val x: Int,
    val y: Int,
    val enter: Dir,
    val exit: Dir
)

sealed interface Move {
    data class Rotate(val x: Int, val y: Int, val quarterTurns: Int = 1) : Move
    data class Slide(val x: Int, val y: Int, val dir: Dir) : Move
}

fun Move.inverse(): Move? = when (this) {
    is Move.Rotate -> Move.Rotate(x, y, -quarterTurns)
    is Move.Slide -> Move.Slide(x + dir.dx, y + dir.dy, dir.opposite())
}

data class BoardState(
    val width: Int,
    val height: Int,
    val tiles: Map<Pair<Int, Int>, Tile>
) {
    fun tileAt(x: Int, y: Int): Tile? = tiles[x to y]
    fun inBounds(x: Int, y: Int): Boolean = x in 0 until width && y in 0 until height
}

fun TileKind.isMovableKind(): Boolean = when (this) {
    TileKind.STONE, TileKind.MIRROR_SLASH, TileKind.MIRROR_BACK, TileKind.PRISM,
    TileKind.AQUEDUCT_STRAIGHT, TileKind.AQUEDUCT_CORNER -> true
    else -> false
}

fun TileKind.heft(): Float = when (this) {
    TileKind.STONE -> 1.0f
    TileKind.AQUEDUCT_STRAIGHT, TileKind.AQUEDUCT_CORNER -> 0.68f
    TileKind.MIRROR_SLASH, TileKind.MIRROR_BACK -> 0.52f
    TileKind.PRISM -> 0.84f
    TileKind.LANTERN -> 1.0f
    TileKind.BASIN, TileKind.SHRINE_LIGHT, TileKind.SHRINE_WATER, TileKind.SHRINE_DUAL -> 0.88f
    TileKind.EMPTY -> 0.25f
}

data class LevelSpec(
    val id: String,
    val title: String,
    val biome: Biome,
    val width: Int,
    val height: Int,
    val tiles: List<Tile>,
    val parMoves: Int,
    val parSolution: List<Move>,
    val seed: Long = 0L
) {
    fun initialBoard(): BoardState = BoardState(
        width = width,
        height = height,
        tiles = tiles.associateBy { it.x to it.y }
    )
}
