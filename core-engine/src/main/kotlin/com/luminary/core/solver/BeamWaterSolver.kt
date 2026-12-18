package com.luminary.core.solver

import com.luminary.core.model.BeamSegment
import com.luminary.core.model.BoardState
import com.luminary.core.model.Dir
import com.luminary.core.model.Tile
import com.luminary.core.model.TileKind
import java.util.ArrayDeque

data class SolveResult(
    val litShrines: Set<Pair<Int, Int>>,
    val wetShrines: Set<Pair<Int, Int>>,
    val beams: List<BeamSegment>,
    val waterTiles: Set<Pair<Int, Int>>,
    val totalShrines: Int,
    val solved: Boolean
)

/**
 * Deterministic beam + water evaluator. It is intentionally stateless: the same
 * board always produces the same result, which keeps undo, hints and tests exact.
 */
class BeamWaterSolver {

    fun solve(width: Int, height: Int, tiles: Map<Pair<Int, Int>, Tile>): SolveResult {
        val beams = mutableListOf<BeamSegment>()
        val visitedRays = mutableSetOf<Triple<Int, Int, Dir>>()
        val litShrines = mutableSetOf<Pair<Int, Int>>()

        val rayQueue = ArrayDeque<Pair<Pair<Int, Int>, Dir>>()
        tiles.values.filter { it.kind == TileKind.LANTERN }.sortedBy { it.y * width + it.x }.forEach { lantern ->
            val outDir = Dir.entries[Math.floorMod(lantern.rotation, 4)]
            val targetX = lantern.x + outDir.dx
            val targetY = lantern.y + outDir.dy
            if (targetX in 0 until width && targetY in 0 until height) {
                beams.add(BeamSegment(lantern.x, lantern.y, outDir.opposite(), outDir))
                rayQueue.add((targetX to targetY) to outDir.opposite())
            }
        }

        while (rayQueue.isNotEmpty()) {
            val (pos, enterDir) = rayQueue.removeFirst()
            val (x, y) = pos
            if (x !in 0 until width || y !in 0 until height) continue
            if (!visitedRays.add(Triple(x, y, enterDir))) continue

            val tile = tiles[pos]
            if (tile == null) {
                val outDir = enterDir.opposite()
                beams.add(BeamSegment(x, y, enterDir, outDir))
                rayQueue.add((x + outDir.dx to y + outDir.dy) to outDir.opposite())
                continue
            }

            val exits = routeLight(tile, enterDir)
            if (tile.kind == TileKind.SHRINE_LIGHT || tile.kind == TileKind.SHRINE_DUAL) {
                litShrines.add(pos)
            }
            for (outDir in exits) {
                beams.add(BeamSegment(x, y, enterDir, outDir))
                rayQueue.add((x + outDir.dx to y + outDir.dy) to outDir.opposite())
            }
        }

        val wetTiles = mutableSetOf<Pair<Int, Int>>()
        val wetShrines = mutableSetOf<Pair<Int, Int>>()
        val waterQueue = ArrayDeque<Pair<Int, Int>>()

        tiles.values.filter { it.kind == TileKind.BASIN }.sortedBy { it.y * width + it.x }.forEach { basin ->
            val pos = basin.x to basin.y
            if (wetTiles.add(pos)) waterQueue.add(pos)
        }

        while (waterQueue.isNotEmpty()) {
            val pos = waterQueue.removeFirst()
            val tile = tiles[pos] ?: continue
            for (outDir in openWaterPorts(tile)) {
                val nPos = (pos.first + outDir.dx) to (pos.second + outDir.dy)
                val neighbor = tiles[nPos] ?: continue
                if (neighbor.elevation > tile.elevation) continue
                if (outDir.opposite() !in openWaterPorts(neighbor)) continue
                if (!wetTiles.add(nPos)) continue
                if (neighbor.kind == TileKind.SHRINE_WATER || neighbor.kind == TileKind.SHRINE_DUAL) {
                    wetShrines.add(nPos)
                }
                waterQueue.add(nPos)
            }
        }

        val requiredLight = tiles.values.filter {
            it.kind == TileKind.SHRINE_LIGHT || it.kind == TileKind.SHRINE_DUAL
        }.map { it.x to it.y }.toSet()
        val requiredWater = tiles.values.filter {
            it.kind == TileKind.SHRINE_WATER || it.kind == TileKind.SHRINE_DUAL
        }.map { it.x to it.y }.toSet()

        return SolveResult(
            litShrines = litShrines,
            wetShrines = wetShrines,
            beams = beams.sortedWith(compareBy({ it.y }, { it.x }, { it.enter.ordinal }, { it.exit.ordinal })),
            waterTiles = wetTiles,
            totalShrines = (requiredLight + requiredWater).size,
            solved = litShrines.containsAll(requiredLight) && wetShrines.containsAll(requiredWater)
        )
    }

    private fun routeLight(tile: Tile, enter: Dir): List<Dir> {
        val rot = Math.floorMod(tile.rotation, 4)
        return when (tile.kind) {
            TileKind.EMPTY, TileKind.AQUEDUCT_STRAIGHT, TileKind.AQUEDUCT_CORNER, TileKind.BASIN ->
                listOf(enter.opposite())

            TileKind.MIRROR_SLASH -> listOf(if (rot % 2 == 0) slashPass(enter) else backPass(enter))
            TileKind.MIRROR_BACK -> listOf(if (rot % 2 == 0) backPass(enter) else slashPass(enter))
            TileKind.PRISM -> {
                val base = listOf(enter.rotateCW(), enter.opposite().rotateCW())
                base.map { dir -> Dir.entries[Math.floorMod(dir.ordinal + rot, 4)] }
            }
            TileKind.STONE, TileKind.LANTERN -> emptyList()
            TileKind.SHRINE_LIGHT, TileKind.SHRINE_WATER, TileKind.SHRINE_DUAL -> emptyList()
        }
    }

    private fun openWaterPorts(tile: Tile): Set<Dir> {
        val rot = Math.floorMod(tile.rotation, 4)
        val base = when (tile.kind) {
            TileKind.BASIN, TileKind.SHRINE_WATER, TileKind.SHRINE_DUAL ->
                setOf(Dir.N, Dir.E, Dir.S, Dir.W)

            TileKind.AQUEDUCT_STRAIGHT -> setOf(Dir.N, Dir.S)
            TileKind.AQUEDUCT_CORNER -> setOf(Dir.N, Dir.E)
            else -> emptySet()
        }
        return base.mapTo(mutableSetOf()) { dir -> Dir.entries[Math.floorMod(dir.ordinal + rot, 4)] }
    }

    private fun slashPass(enter: Dir): Dir = when (enter) {
        Dir.S -> Dir.E
        Dir.E -> Dir.S
        Dir.N -> Dir.W
        Dir.W -> Dir.N
    }

    private fun backPass(enter: Dir): Dir = when (enter) {
        Dir.S -> Dir.W
        Dir.W -> Dir.S
        Dir.N -> Dir.E
        Dir.E -> Dir.N
    }
}
