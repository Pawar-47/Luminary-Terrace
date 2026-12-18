package com.luminary.levels

import com.luminary.core.model.Biome
import com.luminary.core.model.BoardState
import com.luminary.core.model.Dir
import com.luminary.core.model.LevelSpec
import com.luminary.core.model.Move
import com.luminary.core.model.Tile
import com.luminary.core.model.TileKind
import com.luminary.core.model.inverse
import com.luminary.core.sim.BoardMoves
import com.luminary.core.solver.BeamWaterSolver
import kotlin.random.Random

/**
 * 36 deterministic levels: four biomes of nine escalating routing ideas. Every
 * solved layout is constructed first, then scrambled with legal reversible moves,
 * and the inverse scramble becomes the verified par solution.
 */
object LevelCatalog {
    const val LEVEL_COUNT = 36

    private val solver = BeamWaterSolver()
    private val titles = listOf(
        "First Light", "Brass Meridian", "Cistern Awakens", "Split Horizon",
        "Twin Refraction", "Lattice of Dawn", "Quiet Conduit", "Cascade Vigil", "Dawn's Prism",
        "Rain on Travertine", "Mirror in Monsoon", "Gutter Chorus", "Waterline",
        "Courtyard Dual", "Sluice and Shadow", "Runnel's Turn", "Monsoon Basin", "Storm-Split Shrine",
        "Copper Sluice", "Annealed Light", "Foundry Ledger", "Crucible Dual",
        "Smelted Beam", "Cinder Channel", "Pouring Gate", "Reservoir Ember", "Forge Prism",
        "Lanterns Under Moon", "Silver Aqueduct", "Cloister Mirror", "Moonwater",
        "Double Vigil", "Night Conduit", "Pale Cascade", "Moonlit Basin", "The Last Prism"
    )

    val allLevels: List<LevelSpec> by lazy {
        List(LEVEL_COUNT) { index -> buildLevel(index) }
    }

    fun daily(epochDay: Long): LevelSpec {
        val seed = epochDay * 6364136223846793005L + 1442695040888963407L
        val pattern = Math.floorMod(epochDay, 9L).toInt()
        return build(
            seed = seed,
            pattern = pattern,
            biome = Biome.MOONLIT_CLOISTER,
            title = "Daily #$epochDay",
            id = "daily-$epochDay"
        )
    }

    private fun buildLevel(index: Int): LevelSpec {
        val biomeIndex = index / 9
        val biome = Biome.entries[biomeIndex.coerceIn(0, Biome.entries.lastIndex)]
        val pattern = index % 9
        val seed = 0x4C554D494E415259L + index * 104_729L + biomeIndex * 7_919L
        return build(
            seed = seed,
            pattern = pattern,
            biome = biome,
            title = titles.getOrElse(index) { "Terrace ${index + 1}" },
            id = "terrace-${index + 1}"
        )
    }

    private fun build(
        seed: Long,
        pattern: Int,
        biome: Biome,
        title: String,
        id: String
    ): LevelSpec {
        val width = dimensions(pattern, seed).first
        val height = dimensions(pattern, seed).second
        val basinElevation = 1 + Math.floorMod(seed, 2L).toInt()
        val solved = buildSolved(pattern, width, height, basinElevation)
        require(solver.solve(width, height, solved.tiles).solved) {
            "Constructed solved layout for $id is not solved"
        }

        val scrambleBudget = 1 + Math.floorMod(seed ushr 8, 3L).toInt()
        val scramble = generateScramble(solved, seed, scrambleBudget)
        val parSolution = scramble.moves.asReversed().mapNotNull { it.inverse() }
        require(parSolution.isNotEmpty()) { "No scramble was generated for $id" }
        require(!solver.solve(width, height, scramble.board.tiles).solved) {
            "Scrambled level $id starts solved"
        }

        return LevelSpec(
            id = id,
            title = title,
            biome = biome,
            width = width,
            height = height,
            tiles = scramble.board.tiles.values.sortedWith(compareBy({ it.y }, { it.x })),
            parMoves = parSolution.size,
            parSolution = parSolution,
            seed = seed
        )
    }

    private fun dimensions(pattern: Int, seed: Long): Pair<Int, Int> = when (pattern) {
        2, 3, 6, 8 -> 7 to 7
        else -> {
            val width = 5 + Math.floorMod(seed, 3L).toInt()
            val height = 5 + Math.floorMod(seed / 3L, 3L).toInt()
            width to height
        }
    }

    private fun buildSolved(
        pattern: Int,
        width: Int,
        height: Int,
        basinElevation: Int
    ): BoardState {
        val builder = BoardBuilder(width, height)
        when (pattern) {
            0 -> {
                val x = width - 2
                builder.place(1, 1, TileKind.LANTERN, rotation = 1)
                builder.place(x, 1, TileKind.MIRROR_BACK, rotatable = true, railMask = 15)
                builder.place(x, height - 2, TileKind.SHRINE_LIGHT)
            }

            1 -> {
                val x = width - 2
                val y = height - 2
                builder.place(1, 1, TileKind.LANTERN, rotation = 1)
                builder.place(x, 1, TileKind.MIRROR_BACK, rotatable = true, railMask = 15)
                builder.place(x, y, TileKind.MIRROR_SLASH, rotatable = true, railMask = 15)
                builder.place(width - 4, y, TileKind.SHRINE_LIGHT)
            }

            2 -> {
                builder.place(1, 1, TileKind.LANTERN, rotation = 1)
                builder.place(5, 1, TileKind.MIRROR_BACK, rotatable = true, railMask = 15)
                builder.place(5, 5, TileKind.MIRROR_SLASH, rotatable = true, railMask = 15)
                builder.place(1, 5, TileKind.MIRROR_BACK, rotatable = true, railMask = 15)
                builder.place(1, 3, TileKind.SHRINE_LIGHT)
            }

            3 -> {
                builder.place(1, 3, TileKind.LANTERN, rotation = 1)
                builder.place(3, 3, TileKind.PRISM)
                builder.place(3, 1, TileKind.MIRROR_SLASH, rotatable = true, railMask = 15)
                builder.place(3, 5, TileKind.MIRROR_BACK, rotatable = true, railMask = 15)
                builder.place(5, 1, TileKind.SHRINE_LIGHT)
                builder.place(5, 5, TileKind.SHRINE_LIGHT)
            }

            4 -> {
                val x = width - 2
                builder.place(1, 2, TileKind.LANTERN, rotation = 1)
                builder.place(x, 2, TileKind.SHRINE_DUAL)
                builder.place(x, 0, TileKind.BASIN, elevation = basinElevation)
                builder.place(
                    x, 1, TileKind.AQUEDUCT_STRAIGHT, rotation = 0,
                    rotatable = true, railMask = 15
                )
            }

            5 -> {
                val x = width - 2
                builder.place(1, 1, TileKind.LANTERN, rotation = 1)
                builder.place(x, 1, TileKind.MIRROR_BACK, rotatable = true, railMask = 15)
                builder.place(x, 3, TileKind.SHRINE_DUAL)
                builder.place(x - 2, 3, TileKind.BASIN, elevation = basinElevation)
                builder.place(
                    x - 1, 3, TileKind.AQUEDUCT_STRAIGHT, rotation = 1,
                    rotatable = true, railMask = 15
                )
            }

            6 -> {
                builder.place(1, 1, TileKind.LANTERN, rotation = 1)
                builder.place(5, 1, TileKind.MIRROR_BACK, rotatable = true, railMask = 15)
                builder.place(5, 5, TileKind.MIRROR_SLASH, rotatable = true, railMask = 15)
                builder.place(3, 5, TileKind.SHRINE_DUAL)
                builder.place(3, 3, TileKind.BASIN, elevation = basinElevation)
                builder.place(
                    3, 4, TileKind.AQUEDUCT_STRAIGHT, rotation = 0,
                    rotatable = true, railMask = 15
                )
            }

            7 -> {
                builder.place(1, 1, TileKind.BASIN, elevation = basinElevation)
                builder.place(
                    2, 1, TileKind.AQUEDUCT_STRAIGHT, rotation = 1,
                    rotatable = true, railMask = 15
                )
                builder.place(
                    3, 1, TileKind.AQUEDUCT_CORNER, rotation = 2,
                    rotatable = true, railMask = 15
                )
                builder.place(3, 2, TileKind.SHRINE_WATER)
            }

            else -> {
                builder.place(1, 3, TileKind.LANTERN, rotation = 1)
                builder.place(3, 3, TileKind.PRISM)
                builder.place(3, 1, TileKind.MIRROR_SLASH, rotatable = true, railMask = 15)
                builder.place(3, 5, TileKind.MIRROR_BACK, rotatable = true, railMask = 15)
                builder.place(5, 1, TileKind.SHRINE_DUAL)
                builder.place(5, 5, TileKind.SHRINE_DUAL)
                builder.place(5, 3, TileKind.BASIN, elevation = basinElevation)
                builder.place(
                    5, 2, TileKind.AQUEDUCT_STRAIGHT, rotation = 0,
                    rotatable = true, railMask = 15
                )
                builder.place(
                    5, 4, TileKind.AQUEDUCT_STRAIGHT, rotation = 0,
                    rotatable = true, railMask = 15
                )
            }
        }
        builder.place(0, 0, TileKind.STONE, railMask = 15)
        return builder.build()
    }

    private data class Scramble(val board: BoardState, val moves: List<Move>)

    private fun generateScramble(
        solved: BoardState,
        seed: Long,
        budget: Int
    ): Scramble {
        val random = Random(seed)
        var board = solved
        val moves = ArrayList<Move>()
        val targetSteps = budget.coerceAtLeast(1)
        var guard = 0

        while (moves.size < targetSteps && guard++ < 64) {
            val options = BoardMoves.legalMoves(board)
            if (options.isEmpty()) break
            val shuffled = options.shuffled(random)
            var chosen: Move? = null
            for (option in shuffled) {
                val candidate = BoardMoves.apply(board, option)
                if (candidate == board) continue
                if (moves.isEmpty() && solver.solve(board.width, board.height, candidate.tiles).solved) {
                    continue
                }
                chosen = option
                board = candidate
                break
            }
            if (chosen == null) break
            moves.add(chosen)
        }

        var extraGuard = 0
        while (solver.solve(board.width, board.height, board.tiles).solved && extraGuard++ < 64) {
            var changed = false
            for (option in BoardMoves.legalMoves(board).shuffled(random)) {
                val candidate = BoardMoves.apply(board, option)
                if (candidate == board) continue
                if (solver.solve(board.width, board.height, candidate.tiles).solved) continue
                board = candidate
                moves.add(option)
                changed = true
                break
            }
            if (!changed) break
        }
        return Scramble(board, moves)
    }

    private class BoardBuilder(
        private val width: Int,
        private val height: Int
    ) {
        private val tiles = LinkedHashMap<Pair<Int, Int>, Tile>()

        fun place(
            x: Int,
            y: Int,
            kind: TileKind,
            rotation: Int = 0,
            elevation: Int = 0,
            rotatable: Boolean = false,
            railMask: Int = 0
        ) {
            require(x in 0 until width && y in 0 until height) {
                "Tile ($x,$y) outside ${width}x$height"
            }
            val pos = x to y
            require(!tiles.containsKey(pos)) { "Duplicate tile at $pos" }
            tiles[pos] = Tile(
                x = x,
                y = y,
                elevation = elevation,
                kind = kind,
                rotation = rotation,
                rotatable = rotatable,
                railMask = railMask
            )
        }

        fun build(): BoardState = BoardState(width, height, tiles)
    }
}
