package com.luminary.core.sim

import com.luminary.core.model.BoardState
import com.luminary.core.model.LevelSpec
import com.luminary.core.model.Move
import com.luminary.core.model.heft
import com.luminary.core.solver.BeamWaterSolver
import com.luminary.core.solver.SolveResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class GameActionKind {
    NONE, LOAD_LEVEL, ROTATE, SLIDE, UNDO, REDO, RESET, TOGGLE_ZEN, TOGGLE_PRECISION
}

data class GameState(
    val levelId: String,
    val board: BoardState,
    val moves: Int,
    val result: SolveResult,
    val solved: Boolean,
    val harmonicChain: Int,
    val zenMode: Boolean,
    val precisionMode: Boolean,
    val revision: Long,
    val historySize: Int,
    val redoSize: Int,
    val lastAction: GameActionKind = GameActionKind.NONE,
    val lastMove: Move? = null,
    val lastMoveMass: Float = 0f,
    val newlyAwakened: Int = 0
)

/**
 * The single source of truth for a run. Every mutation produces a new immutable
 * snapshot on the StateFlow; undo stores the board and the harmonic chain so a
 * restored run is exactly the state the player had before the move.
 */
class GameSession(
    initialLevel: LevelSpec,
    private val solver: BeamWaterSolver = BeamWaterSolver()
) {
    private var level: LevelSpec = initialLevel
    private var revision: Long = 0L
    private val history = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()

    private var current: GameState = stateFor(
        level = initialLevel,
        board = initialLevel.initialBoard(),
        moves = 0,
        harmonicChain = 0,
        zen = false,
        precision = false,
        lastAction = GameActionKind.NONE,
        lastMove = null,
        lastMoveMass = 0f,
        newlyAwakened = 0
    )

    private val _state = MutableStateFlow(current)
    val state: StateFlow<GameState> = _state.asStateFlow()

    val currentLevel: LevelSpec get() = level

    fun apply(move: Move): Boolean {
        val old = current
        if (old.solved) return false
        val nextBoard = BoardMoves.apply(old.board, move)
        if (nextBoard == old.board) return false

        if (history.size >= MAX_HISTORY) history.removeFirst()
        history.addLast(Snapshot(old.board, old.harmonicChain))
        redoStack.clear()

        val nextResult = solver.solve(level.width, level.height, nextBoard.tiles)
        val oldAwake = old.result.litShrines + old.result.wetShrines
        val nextAwake = nextResult.litShrines + nextResult.wetShrines
        val newly = (nextAwake - oldAwake).size
        val chain = if (newly > 0) old.harmonicChain + newly else 0
        val origin = when (move) {
            is Move.Rotate -> move.x to move.y
            is Move.Slide -> move.x to move.y
        }
        val mass = old.board.tiles[origin]?.kind?.heft() ?: 0f

        revision += 1
        current = stateFor(
            level = level,
            board = nextBoard,
            moves = old.moves + 1,
            harmonicChain = chain,
            zen = old.zenMode,
            precision = old.precisionMode,
            lastAction = when (move) {
                is Move.Rotate -> GameActionKind.ROTATE
                is Move.Slide -> GameActionKind.SLIDE
            },
            lastMove = move,
            lastMoveMass = mass,
            newlyAwakened = newly
        )
        _state.value = current
        return true
    }

    fun rotate(x: Int, y: Int): Boolean = apply(Move.Rotate(x, y, 1))

    fun slide(x: Int, y: Int, dir: com.luminary.core.model.Dir): Boolean =
        apply(Move.Slide(x, y, dir))

    fun undo(): Boolean {
        if (history.isEmpty()) return false
        val old = current
        redoStack.addLast(Snapshot(old.board, old.harmonicChain))
        val snapshot = history.removeLast()
        val result = solver.solve(level.width, level.height, snapshot.board.tiles)
        revision += 1
        current = stateFor(
            level = level,
            board = snapshot.board,
            moves = (old.moves - 1).coerceAtLeast(0),
            harmonicChain = snapshot.harmonicChain,
            zen = old.zenMode,
            precision = old.precisionMode,
            lastAction = GameActionKind.UNDO,
            lastMove = null,
            lastMoveMass = 0f,
            newlyAwakened = 0,
            redoSize = redoStack.size
        )
        _state.value = current
        return true
    }

    fun redo(): Boolean {
        if (redoStack.isEmpty()) return false
        val old = current
        if (history.size >= MAX_HISTORY) history.removeFirst()
        history.addLast(Snapshot(old.board, old.harmonicChain))
        val snapshot = redoStack.removeLast()
        val result = solver.solve(level.width, level.height, snapshot.board.tiles)
        revision += 1
        current = stateFor(
            level = level,
            board = snapshot.board,
            moves = old.moves + 1,
            harmonicChain = snapshot.harmonicChain,
            zen = old.zenMode,
            precision = old.precisionMode,
            lastAction = GameActionKind.REDO,
            lastMove = null,
            lastMoveMass = 0f,
            newlyAwakened = 0
        )
        _state.value = current
        return true
    }

    fun reset() {
        val old = current
        history.clear()
        redoStack.clear()
        revision += 1
        current = stateFor(
            level = level,
            board = level.initialBoard(),
            moves = 0,
            harmonicChain = 0,
            zen = old.zenMode,
            precision = old.precisionMode,
            lastAction = GameActionKind.RESET,
            lastMove = null,
            lastMoveMass = 0f,
            newlyAwakened = 0
        )
        _state.value = current
    }

    fun loadLevel(nextLevel: LevelSpec) {
        val old = current
        level = nextLevel
        history.clear()
        redoStack.clear()
        revision += 1
        current = stateFor(
            level = nextLevel,
            board = nextLevel.initialBoard(),
            moves = 0,
            harmonicChain = 0,
            zen = old.zenMode,
            precision = old.precisionMode,
            lastAction = GameActionKind.LOAD_LEVEL,
            lastMove = null,
            lastMoveMass = 0f,
            newlyAwakened = 0
        )
        _state.value = current
    }

    fun setZenMode(enabled: Boolean) {
        if (current.zenMode == enabled) return
        revision += 1
        current = current.copy(
            zenMode = enabled,
            revision = revision,
            lastAction = GameActionKind.TOGGLE_ZEN,
            lastMove = null,
            lastMoveMass = 0f,
            newlyAwakened = 0
        )
        _state.value = current
    }

    fun setPrecisionMode(enabled: Boolean) {
        if (current.precisionMode == enabled) return
        revision += 1
        current = current.copy(
            precisionMode = enabled,
            revision = revision,
            lastAction = GameActionKind.TOGGLE_PRECISION,
            lastMove = null,
            lastMoveMass = 0f,
            newlyAwakened = 0
        )
        _state.value = current
    }

    private fun stateFor(
        level: LevelSpec,
        board: BoardState,
        moves: Int,
        harmonicChain: Int,
        zen: Boolean,
        precision: Boolean,
        lastAction: GameActionKind,
        lastMove: Move?,
        lastMoveMass: Float,
        newlyAwakened: Int,
        redoSize: Int = redoStack.size
    ): GameState {
        val result = solver.solve(level.width, level.height, board.tiles)
        return GameState(
            levelId = level.id,
            board = board,
            moves = moves,
            result = result,
            solved = result.solved,
            harmonicChain = harmonicChain,
            zenMode = zen,
            precisionMode = precision,
            revision = revision,
            historySize = history.size,
            redoSize = redoSize,
            lastAction = lastAction,
            lastMove = lastMove,
            lastMoveMass = lastMoveMass,
            newlyAwakened = newlyAwakened
        )
    }

    private data class Snapshot(
        val board: BoardState,
        val harmonicChain: Int
    )

    private companion object {
        const val MAX_HISTORY = 256
    }
}
