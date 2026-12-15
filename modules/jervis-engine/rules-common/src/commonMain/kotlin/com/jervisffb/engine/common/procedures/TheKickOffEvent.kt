package com.jervisffb.engine.common.procedures

import com.jervisffb.engine.actions.D6Result
import com.jervisffb.engine.actions.Dice
import com.jervisffb.engine.actions.DiceRollResults
import com.jervisffb.engine.actions.GameAction
import com.jervisffb.engine.actions.GameActionDescriptor
import com.jervisffb.engine.actions.RollDice
import com.jervisffb.engine.commands.Command
import com.jervisffb.engine.commands.SetBallState
import com.jervisffb.engine.commands.compositeCommandOf
import com.jervisffb.engine.commands.context.AddContext
import com.jervisffb.engine.commands.context.RemoveContext
import com.jervisffb.engine.commands.fsm.ExitProcedure
import com.jervisffb.engine.commands.fsm.GotoNode
import com.jervisffb.engine.commands.probabiliy.AddChanceObservation
import com.jervisffb.engine.common.commands.SetAbortIfBallOutOfBounds
import com.jervisffb.engine.common.context.ScatterRollContext
import com.jervisffb.engine.common.context.ScatterTarget
import com.jervisffb.engine.common.procedures.dicerolls.createFinalTableLookupObservation
import com.jervisffb.engine.common.reports.ReportDiceRoll
import com.jervisffb.engine.fsm.ActionNode
import com.jervisffb.engine.fsm.ComputationNode
import com.jervisffb.engine.fsm.Node
import com.jervisffb.engine.fsm.ParentNode
import com.jervisffb.engine.fsm.Procedure
import com.jervisffb.engine.fsm.castDiceRoll
import com.jervisffb.engine.model.Ball
import com.jervisffb.engine.model.BallState
import com.jervisffb.engine.model.Game
import com.jervisffb.engine.model.Team
import com.jervisffb.engine.model.context.KickOffEventContext
import com.jervisffb.engine.model.context.getContext
import com.jervisffb.engine.model.locations.PitchCoordinate
import com.jervisffb.engine.rules.DiceRollType
import com.jervisffb.engine.rules.Rules
import com.jervisffb.engine.rules.common.tables.KickOffEvent
import com.jervisffb.engine.statistics.probability.observation.ChanceObservation
import com.jervisffb.engine.statistics.probability.observation.ChanceObservationHandler

/**
 * Run the Kick-Off Event as well as the results of the ball coming back down
 * onto the pitch.
 *
 * See page 41 in the BB2020 rulebook.
 * See page 47 in the BB2025 rulebook.
 */
object TheKickOffEvent : Procedure(), ChanceObservationHandler {
    override val initialNode: Node = RollForKickOffEvent
    override fun onEnterProcedure(state: Game, rules: Rules): Command? = null
    override fun onExitProcedure(state: Game, rules: Rules): Command? {
        return SetAbortIfBallOutOfBounds(false)
    }

    object RollForKickOffEvent : ActionNode() {
        override fun actionOwner(state: Game, rules: Rules): Team = state.kickingTeam

        override fun getAvailableActions(state: Game, rules: Rules): List<GameActionDescriptor> {
            return listOf(RollDice(Dice.D6, Dice.D6, type = DiceRollType.KICK_OFF_TABLE))
        }

        override fun applyAction(action: GameAction, state: Game, rules: Rules): Command {
            return castDiceRoll<D6Result, D6Result>(action) { firstD6, secondD6 ->
                val result = rules.kickOffEventTable.roll(firstD6, secondD6)
                val chanceObservation = createKickoffChanceObservation(state, result, listOf(firstD6, secondD6))
                compositeCommandOf(
                    ReportDiceRoll(DiceRollType.KICK_OFF_TABLE, listOf(firstD6, secondD6)),
                    chanceObservation?.let(::AddChanceObservation),
                    AddContext(KickOffEventContext(roll = DiceRollResults(firstD6, secondD6), result = result)),
                    GotoNode(ResolveKickOffTableEvent),
                )
            }
        }
    }

    object ResolveKickOffTableEvent : ParentNode() {
        override fun getChildProcedure(state: Game, rules: Rules): Procedure {
            return state.getContext<KickOffEventContext>().result.resolveProcedure(rules)
        }
        override fun onExitNode(state: Game, rules: Rules): Command {
            val context = state.getContext<KickOffEventContext>()
            return if (context.scatterBallBeforeLanding) {
                compositeCommandOf(
                    SetBallState.scattered(state.singleBall()),
                    RemoveContext<KickOffEventContext>(),
                    GotoNode(ScatterBallBeforeLanding)
                )
            } else {
                compositeCommandOf(
                    RemoveContext<KickOffEventContext>(),
                    GotoNode(WhatGoesUp)
                )
            }
        }
    }

    /**
     * The ball scatters further while high in the air, before coming down.
     * Should only happen if Changing Weather (on the Kick-off Event Table) rolled Perfect
     * Conditions.
     */
    object ScatterBallBeforeLanding : ParentNode() {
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
            return compositeCommandOf(
                RemoveContext<ScatterRollContext>(),
                GotoNode(WhatGoesUp)
            )
        }
    }

    /**
     * Resolve the "What goes up, must come down" (BB2020) or "What goes up..."
     * (BB2025) step.
     */
    object WhatGoesUp : ComputationNode() {
        override fun apply(state: Game, rules: Rules): Command {
            // If out-of-bounds, award touch back
            // If on an empty square, bounce
            // if landing on a player, they must/can(?) attempt to catch it
            val ball = state.singleBall()
            val ballLocation: PitchCoordinate = ball.coordinates

            // According to Designer's Errata May 2024, it is only a touchback if a ball
            // goes beyond the kicking teams Line of Scrimmage. This rule also generalizes
            // to Standard board setups. In particular, the ball is allowed to land in any
            // configured No Man's Land.
            val outOfBounds =
                !ball.coordinates.isOnPitch(rules)
                    || (state.kickingTeam.isHomeTeam() && ballLocation.x <= rules.lineOfScrimmageHome)
                    || (state.kickingTeam.isAwayTeam() && ballLocation.x >= rules.lineOfScrimmageAway)

            return compositeCommandOf(
                SetAbortIfBallOutOfBounds(true),
                when (outOfBounds) {
                    true -> GotoNode(SelectTouchBack)
                    false -> GotoNode(ResolveBallLanding)
                }
            )
        }
    }

    object ResolveBallLanding : ParentNode() {
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = ResolveBallLandingOnPitch
        override fun onExitNode(state: Game, rules: Rules): Command {
            // Some effect, like the ball bouncing or Diving Catch might cause the ball to end
            // up back on the kicking teams side. Instead of trying to fix that, at every
            // possible scenario we check here if the ball is in a legal position.
            // Also, in BB7, landing in No Man's Land is allowed, so we only check for the
            // kicking team's side, which should cover both BB7 and BB11.
            val inOnKickingSide = isOnTeamSide(state.singleBall(), state.kickingTeam)
            return compositeCommandOf(
                if (state.singleBall().state == BallState.OUT_OF_BOUNDS || inOnKickingSide) {
                    GotoNode(SelectTouchBack)
                } else {
                    ExitProcedure()
                }
            )
        }
    }

    // BB2020 and BB2025 version differs slightly for the touchback, so delegate to
    // the appropriate ruleset via [Rules.kickOffTouchBackNode].
    object SelectTouchBack: ComputationNode() {
        override fun apply(state: Game, rules: Rules): Command {
            return GotoNode(rules.kickOffTouchBackNode)
        }
    }

    object BounceFromPronePlayer: ParentNode() {
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = rules.bounceBall
        override fun onExitNode(state: Game, rules: Rules): Command {
            // If ball went out of bounds, another touchback is awarded.
            // "out-of-bounds" also covers crossing back over the LoS
            return if (state.singleBall().state == BallState.OUT_OF_BOUNDS) {
                GotoNode(SelectTouchBack)
            } else {
                compositeCommandOf(
                    ExitProcedure(),
                )
            }
        }
    }

    // -- HELPER FUNCTIONS --
    private fun isOnTeamSide(ball: Ball, team: Team): Boolean {
        if (ball.state == BallState.OUT_OF_BOUNDS) return false
        val rules = team.game.rules
        val isHomeTeam = team.isHomeTeam()
        val ballCoordinates = when (ball.carriedBy != null) {
            true -> ball.carriedBy!!.coordinates
            false -> ball.coordinates
        }
        return when (isHomeTeam) {
            true -> ballCoordinates.isOnHomeSide(rules)
            false -> ballCoordinates.isOnAwaySide(rules)
        }
    }

    private fun createKickoffChanceObservation(state: Game, kickoffResult: KickOffEvent, roll: List<D6Result>): ChanceObservation? {
        if (!state.collectChanceData) return null
        val possibleOutcomes = state.rules.kickOffEventTable.entries.size
        val favorableOutcomes = state.rules.kickOffEventTable.entries.values.count { it == kickoffResult }
        return createFinalTableLookupObservation(
            state = state,
            team = state.kickingTeam,
            rollType = DiceRollType.KICK_OFF_TABLE,
            dice = roll,
            favorableOutcomes = favorableOutcomes,
            possibleOutcomes = possibleOutcomes,
        )
    }

}
