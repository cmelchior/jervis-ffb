package com.jervisffb.engine.bb2020.procedures

import com.jervisffb.engine.actions.D8Result
import com.jervisffb.engine.actions.Dice
import com.jervisffb.engine.actions.GameAction
import com.jervisffb.engine.actions.GameActionDescriptor
import com.jervisffb.engine.actions.RollDice
import com.jervisffb.engine.commands.Command
import com.jervisffb.engine.commands.compositeCommandOf
import com.jervisffb.engine.commands.fsm.ExitProcedure
import com.jervisffb.engine.commands.fsm.GotoNode
import com.jervisffb.engine.commands.probabiliy.AddChanceObservation
import com.jervisffb.engine.common.procedures.ResolveBouncingBallLanding
import com.jervisffb.engine.common.procedures.dicerolls.createFinalTableLookupObservation
import com.jervisffb.engine.common.reports.ReportDiceRoll
import com.jervisffb.engine.fsm.ActionNode
import com.jervisffb.engine.fsm.Node
import com.jervisffb.engine.fsm.ParentNode
import com.jervisffb.engine.fsm.Procedure
import com.jervisffb.engine.fsm.castDiceRoll
import com.jervisffb.engine.model.BallState
import com.jervisffb.engine.model.Game
import com.jervisffb.engine.rules.DiceRollType
import com.jervisffb.engine.rules.Rules
import com.jervisffb.engine.statistics.probability.observation.ChanceObservationHandler

/** Resolves a Bounce as described on page 25 of the BB2020 rulebook. */
object Bounce : Procedure(), ChanceObservationHandler {
    override val initialNode: Node = RollDirection
    override fun onEnterProcedure(state: Game, rules: Rules): Command? = null
    override fun onExitProcedure(state: Game, rules: Rules): Command? = null
    override fun isValid(state: Game, rules: Rules) {
        val ball = state.currentBall()
        check(ball.state == BallState.BOUNCING) { "Ball is not bouncing: ${ball.state}" }
    }

    object RollDirection : ActionNode() {
        override fun actionOwner(state: Game, rules: Rules) = null

        override fun getAvailableActions(state: Game, rules: Rules): List<GameActionDescriptor> {
            return listOf(RollDice(Dice.D8, type = DiceRollType.BOUNCE))
        }

        override fun applyAction(action: GameAction, state: Game, rules: Rules): Command {
            return castDiceRoll<D8Result>(action) { die ->
                val destination = state.currentBall().coordinates.move(rules.direction(die), 1)
                val observation = createFinalTableLookupObservation(
                    state = state,
                    team = state.activeTeam ?: state.kickingTeam,
                    rollType = DiceRollType.BOUNCE,
                    dice = listOf(die),
                    favorableOutcomes = 1,
                    possibleOutcomes = D8Result.SIDES,
                )
                compositeCommandOf(
                    ReportDiceRoll(DiceRollType.BOUNCE, die),
                    observation?.let(::AddChanceObservation),
                    ResolveBouncingBallLanding.moveBall(state, rules, destination),
                    GotoNode(ResolveLanding),
                )
            }
        }
    }

    object ResolveLanding : ParentNode() {
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = ResolveBouncingBallLanding
        override fun onExitNode(state: Game, rules: Rules): Command = ExitProcedure()
    }
}
