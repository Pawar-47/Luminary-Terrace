package com.luminary.core.sim

import com.luminary.core.model.Biome
import com.luminary.core.model.Dir
import com.luminary.core.model.LevelSpec
import com.luminary.core.model.Move
import com.luminary.core.model.Tile
import com.luminary.core.model.TileKind
import com.luminary.core.motion.SpringValue
import com.luminary.core.solver.BeamWaterSolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameSessionTest {

    @Test
    fun undoRestoresFullRunStateAfterRandomLegalMoves() {
        val session = GameSession(testLevel())
        val random = Random(7)
        repeat(1_000) {
            val before = session.state.value
            val legal = BoardMoves.legalMoves(before.board)
            assertTrue("Level must always have a legal move", legal.isNotEmpty())
            val move = legal[random.nextInt(legal.size)]
            val changed = session.apply(move)
            if (changed) {
                assertTrue("Applied move must be undoable", session.undo())
                val after = session.state.value
                assertEquals(fingerprint(before), fingerprint(after))
                assertFalse(after.solved)
            }
        }
    }

    @Test
    fun undoAndRedoPreserveBoardAndHarmonicChain() {
        val session = GameSession(testLevel())
        val tile = session.state.value.board.tiles.values.first { it.rotatable }
        assertTrue(session.rotate(tile.x, tile.y))
        val afterMove = session.state.value
        assertTrue(session.undo())
        val afterUndo = session.state.value
        assertEquals(0, afterUndo.moves)
        assertEquals(0, afterUndo.harmonicChain)
        assertTrue(session.redo())
        val afterRedo = session.state.value
        assertEquals(afterMove.board, afterRedo.board)
        assertEquals(afterMove.moves, afterRedo.moves)
        assertEquals(afterMove.harmonicChain, afterRedo.harmonicChain)
    }

    @Test
    fun springSettlesWithoutOvershoot() {
        val spring = SpringValue(value = 0f, frequencyHz = 8f, target = 1f)
        var previous = spring.value
        repeat(240) {
            spring.update(1f / 120f)
            assertTrue("Critically damped spring must not overshoot", spring.value <= 1.0001f)
            assertTrue("Critically damped spring must not move backwards", spring.value >= previous - 0.0001f)
            previous = spring.value
        }
        assertEquals(1f, spring.value, 0.001f)
    }

    private fun fingerprint(state: GameState): Int = listOf(
        state.board,
        state.moves,
        state.harmonicChain,
        state.solved,
        state.result,
        state.zenMode,
        state.precisionMode
    ).hashCode()

    private fun testLevel(): LevelSpec {
        val width = 5
        val height = 5
        val tiles = listOf(
            Tile(1, 1, kind = TileKind.LANTERN, rotation = 1),
            Tile(3, 1, kind = TileKind.MIRROR_BACK, rotation = 1, rotatable = true),
            Tile(3, 3, kind = TileKind.SHRINE_LIGHT),
            Tile(1, 3, kind = TileKind.STONE, railMask = 15),
            Tile(2, 3, kind = TileKind.MIRROR_SLASH, rotation = 0, rotatable = true)
        )
        val level = LevelSpec(
            id = "session-test",
            title = "Session Test",
            biome = Biome.TERRACE_DAWN,
            width = width,
            height = height,
            tiles = tiles,
            parMoves = 1,
            parSolution = listOf(Move.Rotate(3, 1, 1)),
            seed = 1L
        )
        val solver = BeamWaterSolver()
        val initial = level.initialBoard()
        assertFalse(solver.solve(width, height, initial.tiles).solved)
        val solved = BoardMoves.applyAll(initial, level.parSolution)
        assertTrue(solver.solve(width, height, solved.tiles).solved)
        return level
    }
}
