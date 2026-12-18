package com.luminary.render

import com.luminary.core.model.BoardState
import com.luminary.core.solver.SolveResult
import java.util.concurrent.ConcurrentLinkedQueue

sealed interface RenderCommand {
    data class Present(val board: BoardState, val result: SolveResult) : RenderCommand
    data class SetResolutionScale(val scale: Float) : RenderCommand
}

internal typealias CommandQueue = ConcurrentLinkedQueue<RenderCommand>
