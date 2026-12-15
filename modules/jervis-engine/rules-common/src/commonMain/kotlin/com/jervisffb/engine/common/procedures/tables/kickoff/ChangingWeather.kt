package com.jervisffb.engine.common.procedures.tables.kickoff

import com.jervisffb.engine.commands.Command
import com.jervisffb.engine.commands.SetBallLocation
import com.jervisffb.engine.commands.SetBallState
import com.jervisffb.engine.commands.compositeCommandOf
import com.jervisffb.engine.commands.context.AddContext
import com.jervisffb.engine.commands.context.RemoveContext
import com.jervisffb.engine.commands.fsm.ExitProcedure
import com.jervisffb.engine.commands.fsm.GotoNode
import com.jervisffb.engine.common.context.ScatterRollContext
import com.jervisffb.engine.common.context.ScatterTarget
import com.jervisffb.engine.common.procedures.ScatterRoll
import com.jervisffb.engine.common.procedures.WeatherRoll
import com.jervisffb.engine.common.reports.ReportGameProgress
import com.jervisffb.engine.fsm.Node
import com.jervisffb.engine.fsm.ParentNode
import com.jervisffb.engine.fsm.Procedure
import com.jervisffb.engine.model.Game
import com.jervisffb.engine.model.context.getContext
import com.jervisffb.engine.rules.Rules
import com.jervisffb.engine.rules.common.tables.Weather

/**
 * Procedure for handling the Kick-Off Event: "Changing Weather".
 *
e * See page 41 in the BB2020 rulebook.
 * See page 48 in the BB2025 rulebook.
 */
object ChangingWeather : Procedure() {
    override val initialNode: Node = ChangeWeather
    override fun onEnterProcedure(state: Game, rules: Rules): Command {
        return ReportGameProgress("Rolled Changing Weather")
    }
    override fun onExitProcedure(state: Game, rules: Rules): Command? = null

    object ChangeWeather : ParentNode() {
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = WeatherRoll
        override fun onExitNode(state: Game, rules: Rules): Command {
            // If the ball is not out-of-bounds already, it scatters further.
            return if (
                state.weather == Weather.PERFECT_CONDITIONS &&
                state.singleBall().coordinates.isOnPitch(rules)
            ) {
                compositeCommandOf(
                    SetBallState.scattered(state.singleBall()),
                    GotoNode(ScatterBall)
                )
            } else {
                ExitProcedure()
            }
        }
    }

    object ScatterBall : ParentNode() {
        override fun onEnterNode(state: Game, rules: Rules): Command {
            val ball = state.singleBall()
            return AddContext(
                ScatterRollContext(
                    from = ball.coordinates,
                    target = ScatterTarget.Ball(ball),
                )
            )
        }
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = ScatterRoll
        override fun onExitNode(state: Game, rules: Rules): Command {
            val context = state.getContext<ScatterRollContext>()
            val ball = state.singleBall()
            val outOfBoundsAt = context.outOfBoundsAt
            return if (outOfBoundsAt != null) {
                compositeCommandOf(
                    SetBallState.outOfBounds(ball, outOfBoundsAt),
                    SetBallLocation(ball, context.landsAt!!),
                    RemoveContext<ScatterRollContext>(),
                    ExitProcedure()
                )
            } else {
                compositeCommandOf(
                    SetBallLocation(ball, context.landsAt!!),
                    RemoveContext<ScatterRollContext>(),
                    ExitProcedure()
                )
            }
        }
    }
}
