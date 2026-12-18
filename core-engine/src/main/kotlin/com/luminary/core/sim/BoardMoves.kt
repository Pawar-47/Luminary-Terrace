package com.luminary.core.sim

import com.luminary.core.model.BoardState
import com.luminary.core.model.Dir
import com.luminary.core.model.Move
import com.luminary.core.model.TileKind
import com.luminary.core.model.isMovableKind

/** Pure, reversible move application. The session is the only caller in production. */
object BoardMoves {

    fun apply(state: BoardState, move: Move): BoardState = when (move) {
        is Move.Rotate -> applyRotate(state, move)
        is Move.Slide -> applySlide(state, move)
    }

    fun applyAll(state: BoardState, moves: List<Move>): BoardState =
        moves.fold(state) { current, move -> apply(current, move) }

    fun legalMoves(state: BoardState): List<Move> {
        val result = ArrayList<Move>()
        val ordered = state.tiles.values.sortedWith(compareBy({ it.y }, { it.x }))
        for (tile in ordered) {
            if (tile.rotatable) {
                result.add(Move.Rotate(tile.x, tile.y, 1))
            }
            if (!tile.kind.isMovableKind() || tile.railMask == 0) continue
            for (dir in Dir.entries) {
                if (tile.railMask and dir.bit == 0) continue
                val nx = tile.x + dir.dx
                val ny = tile.y + dir.dy
                if (!state.inBounds(nx, ny)) continue
                val destination = state.tiles[nx to ny]
                if (destination == null || destination.kind == TileKind.EMPTY) {
                    result.add(Move.Slide(tile.x, tile.y, dir))
                }
            }
        }
        return result
    }

    private fun applyRotate(state: BoardState, move: Move.Rotate): BoardState {
        val pos = move.x to move.y
        val tile = state.tiles[pos] ?: return state
        if (!tile.rotatable) return state
        val oldRotation = Math.floorMod(tile.rotation, 4)
        val newRotation = Math.floorMod(oldRotation + move.quarterTurns, 4)
        if (newRotation == oldRotation) return state
        val updated = state.tiles.toMutableMap()
        updated[pos] = tile.copy(rotation = newRotation)
        return state.copy(tiles = updated)
    }

    private fun applySlide(state: BoardState, move: Move.Slide): BoardState {
        val from = move.x to move.y
        val tile = state.tiles[from] ?: return state
        if (!tile.kind.isMovableKind() || tile.railMask and move.dir.bit == 0) return state
        val nx = move.x + move.dir.dx
        val ny = move.y + move.dir.dy
        if (!state.inBounds(nx, ny)) return state
        val destinationPos = nx to ny
        val destination = state.tiles[destinationPos]
        if (destination != null && destination.kind != TileKind.EMPTY) return state

        val updated = state.tiles.toMutableMap()
        updated.remove(from)
        if (destination != null && destination.kind == TileKind.EMPTY) {
            updated.remove(destinationPos)
        }
        updated[destinationPos] = tile.copy(x = nx, y = ny)
        return state.copy(tiles = updated)
    }
}
