package com.luminary.levels

import com.luminary.core.model.Biome
import com.luminary.core.sim.BoardMoves
import com.luminary.core.solver.BeamWaterSolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelSolvabilityTest {
    private val solver = BeamWaterSolver()

    @Test
    fun everyCatalogLevelHasAValidParSolution() {
        assertEquals(36, LevelCatalog.allLevels.size)
        assertTrue(LevelCatalog.allLevels.map { it.biome }.toSet().size == Biome.entries.size)

        for (level in LevelCatalog.allLevels) {
            val initial = level.initialBoard()
            assertFalse("${level.id} should start unsolved", solver.solve(level.width, level.height, initial.tiles).solved)
            assertEquals("${level.id} par count must match solution", level.parMoves, level.parSolution.size)

            val solvedBoard = BoardMoves.applyAll(initial, level.parSolution)
            val result = solver.solve(level.width, level.height, solvedBoard.tiles)
            assertTrue("${level.id} (${level.title}) failed par solution check", result.solved)
        }
    }

    @Test
    fun dailySeedIsDeterministicAndSolvable() {
        val first = LevelCatalog.daily(20_000L)
        val second = LevelCatalog.daily(20_000L)
        assertEquals(first.id, second.id)
        assertEquals(first.tiles, second.tiles)
        assertEquals(first.parSolution, second.parSolution)
        assertTrue(first.id == "daily-20000")

        val solvedBoard = BoardMoves.applyAll(first.initialBoard(), first.parSolution)
        assertTrue(solver.solve(first.width, first.height, solvedBoard.tiles).solved)
    }

    @Test
    fun dailyVariantsAreStableAcrossConsecutiveDays() {
        for (day in 20_000L..20_006L) {
            val level = LevelCatalog.daily(day)
            val solvedBoard = BoardMoves.applyAll(level.initialBoard(), level.parSolution)
            assertTrue("daily-$day failed", solver.solve(level.width, level.height, solvedBoard.tiles).solved)
        }
    }
}
