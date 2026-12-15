package com.jervisffb.engine.bb2020.procedures.actions.throwteammate

import com.jervisffb.engine.actions.D8Result
import com.jervisffb.engine.actions.Dice
import com.jervisffb.engine.actions.GameAction
import com.jervisffb.engine.actions.GameActionDescriptor
import com.jervisffb.engine.actions.RollDice
import com.jervisffb.engine.commands.Command
import com.jervisffb.engine.commands.SetPlayerLocation
import com.jervisffb.engine.commands.compositeCommandOf
import com.jervisffb.engine.commands.fsm.ExitProcedure
import com.jervisffb.engine.commands.probabiliy.AddChanceObservation
import com.jervisffb.engine.common.procedures.dicerolls.createFinalTableLookupObservation
import com.jervisffb.engine.common.reports.ReportDiceRoll
import com.jervisffb.engine.fsm.ActionNode
import com.jervisffb.engine.fsm.Node
import com.jervisffb.engine.fsm.Procedure
import com.jervisffb.engine.fsm.castDiceRoll
import com.jervisffb.engine.model.Game
import com.jervisffb.engine.model.Player
import com.jervisffb.engine.model.Team
import com.jervisffb.engine.model.context.ProcedureContext
import com.jervisffb.engine.model.context.assertContext
import com.jervisffb.engine.model.context.getContext
import com.jervisffb.engine.model.locations.PitchCoordinate
import com.jervisffb.engine.rules.DiceRollType
import com.jervisffb.engine.rules.Rules
import com.jervisffb.engine.statistics.probability.observation.ChanceObservationHandler

/** Bounces an airborne player one square. The caller resolves the landing. */
object BouncePlayer: Procedure(), ChanceObservationHandler {
    data class Context(
        val player: Player,
        val team: Team,
        val from: PitchCoordinate = player.coordinates,
    ): ProcedureContext

    override val initialNode: Node = RollDirection
    override fun onEnterProcedure(state: Game, rules: Rules): Command? = null
    override fun onExitProcedure(state: Game, rules: Rules): Command? = null
    override fun isValid(state: Game, rules: Rules) = state.assertContext<Context>()

    object RollDirection: ActionNode() {
        override fun actionOwner(state: Game, rules: Rules): Team = state.getContext<Context>().team

        override fun getAvailableActions(state: Game, rules: Rules): List<GameActionDescriptor> {
            return listOf(RollDice(Dice.D8, type = DiceRollType.BOUNCE))
        }

        override fun applyAction(action: GameAction, state: Game, rules: Rules): Command {
            return castDiceRoll<D8Result>(action) { die ->
                val context = state.getContext<Context>()
                val target = context.from.move(rules.direction(die), 1)
                val observation = createFinalTableLookupObservation(
                    state = state,
                    team = context.team,
                    rollType = DiceRollType.BOUNCE,
                    dice = listOf(die),
                    favorableOutcomes = 1,
                    possibleOutcomes = D8Result.SIDES,
                )
                compositeCommandOf(
                    ReportDiceRoll(DiceRollType.BOUNCE, die),
                    observation?.let(::AddChanceObservation),
                    SetPlayerLocation(context.player, target, isThrown = true),
                    ExitProcedure(),
                )
            }
        }
    }
}
