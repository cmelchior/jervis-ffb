package com.jervisffb.ui.game.state.indicators

import com.jervisffb.engine.ActionRequest
import com.jervisffb.engine.common.context.ScatterRollContext
import com.jervisffb.engine.common.procedures.ScatterRoll
import com.jervisffb.engine.fsm.ActionNode
import com.jervisffb.engine.model.Game
import com.jervisffb.engine.model.context.getContextOrNull
import com.jervisffb.ui.game.UiSnapshotAccumulator

/**
 * Show the rolled Scatter direction while the coach decides whether to
 * re-roll it (e.g. using Bullseye), i.e. where the Scatter goes if the
 * direction is kept.
 */
object ScatterDirectionArrowIndicator : PitchStatusIndicator {
    override fun decorate(
        node: ActionNode,
        state: Game,
        request: ActionRequest,
        acc: UiSnapshotAccumulator
    ) {
        if (node != ScatterRoll.ChooseReroll) return
        val context = state.getContextOrNull<ScatterRollContext>() ?: return
        val roll = context.pendingRoll ?: return
        val direction = state.rules.direction(roll.result)
        val origin = context.position
        val destination = origin.move(direction, steps = 1)
        // Crowd squares are not rendered; show an outward arrow on the origin instead.
        val arrowSquare = when (destination.isOnPitch(state.rules)) {
            true -> destination
            false -> origin
        }
        acc.updateSquare(arrowSquare) {
            it.copy(directionSelected = direction)
        }
    }
}
