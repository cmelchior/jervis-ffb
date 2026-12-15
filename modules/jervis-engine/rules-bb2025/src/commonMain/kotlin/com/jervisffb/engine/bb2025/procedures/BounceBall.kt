package com.jervisffb.engine.bb2025.procedures

import com.jervisffb.engine.commands.Command
import com.jervisffb.engine.commands.compositeCommandOf
import com.jervisffb.engine.commands.context.AddContext
import com.jervisffb.engine.commands.context.RemoveContext
import com.jervisffb.engine.commands.fsm.ExitProcedure
import com.jervisffb.engine.commands.fsm.GotoNode
import com.jervisffb.engine.common.context.ScatterRollContext
import com.jervisffb.engine.common.context.ScatterTarget
import com.jervisffb.engine.common.procedures.ResolveBouncingBallLanding
import com.jervisffb.engine.common.procedures.ScatterRoll
import com.jervisffb.engine.fsm.Node
import com.jervisffb.engine.fsm.ParentNode
import com.jervisffb.engine.fsm.Procedure
import com.jervisffb.engine.model.BallState
import com.jervisffb.engine.model.Game
import com.jervisffb.engine.model.context.getContext
import com.jervisffb.engine.rules.DiceRollType
import com.jervisffb.engine.rules.Rules

/**
 * A Bounce is a Scatter(1) in BB2025.
 *
 * See page 34 in the BB2025 rulebook.
 */
object BounceBall : Procedure() {
    override val initialNode: Node = ScatterBall
    override fun onEnterProcedure(state: Game, rules: Rules): Command? = null
    override fun onExitProcedure(state: Game, rules: Rules): Command? = null
    override fun isValid(state: Game, rules: Rules) {
        val ball = state.currentBall()
        check(ball.state == BallState.BOUNCING) { "Ball is not bouncing: ${ball.state}" }
    }

    object ScatterBall : ParentNode() {
        override fun onEnterNode(state: Game, rules: Rules): Command {
            val ball = state.currentBall()
            return AddContext(ScatterRollContext(
                from = ball.coordinates,
                diceCount = 1,
                target = ScatterTarget.Ball(ball),
                rollType = DiceRollType.BOUNCE,
            ))
        }

        override fun getChildProcedure(state: Game, rules: Rules): Procedure = ScatterRoll

        override fun onExitNode(state: Game, rules: Rules): Command {
            val scatter = state.getContext<ScatterRollContext>()
            return compositeCommandOf(
                RemoveContext(scatter),
                ResolveBouncingBallLanding.moveBall(state, rules, scatter.position),
                GotoNode(ResolveLanding),
            )
        }
    }

    object ResolveLanding : ParentNode() {
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = ResolveBouncingBallLanding
        override fun onExitNode(state: Game, rules: Rules): Command = ExitProcedure()
    }
}
