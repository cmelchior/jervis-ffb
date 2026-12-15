package com.jervisffb.engine.common.procedures

import com.jervisffb.engine.commands.Command
import com.jervisffb.engine.commands.SetBallLocation
import com.jervisffb.engine.commands.SetBallState
import com.jervisffb.engine.commands.compositeCommandOf
import com.jervisffb.engine.commands.context.AddContext
import com.jervisffb.engine.commands.context.RemoveContext
import com.jervisffb.engine.commands.fsm.ExitProcedure
import com.jervisffb.engine.commands.fsm.GotoNode
import com.jervisffb.engine.common.context.CatchContext
import com.jervisffb.engine.common.context.ThrowInContext
import com.jervisffb.engine.common.reports.ReportBounce
import com.jervisffb.engine.fsm.ComputationNode
import com.jervisffb.engine.fsm.Node
import com.jervisffb.engine.fsm.ParentNode
import com.jervisffb.engine.fsm.Procedure
import com.jervisffb.engine.model.BallState
import com.jervisffb.engine.model.Game
import com.jervisffb.engine.model.locations.PitchCoordinate
import com.jervisffb.engine.rules.Rules
import com.jervisffb.engine.utils.INVALID_GAME_STATE


/**
 * Resolves a bouncing ball after the ruleset has determined its destination.
 */
object ResolveBouncingBallLanding : Procedure() {
    override val initialNode: Node = CheckLandingSquare
    override fun onEnterProcedure(state: Game, rules: Rules): Command? = null
    override fun onExitProcedure(state: Game, rules: Rules): Command? = null
    override fun isValid(state: Game, rules: Rules) = Unit

    fun moveBall(state: Game, rules: Rules, destination: PitchCoordinate): Command {
        val ball = state.currentBall()
        val from = ball.coordinates
        val onKickingTeamSide = when (state.kickingTeam.isHomeTeam()) {
            true -> destination.isOnHomeSide(rules)
            false -> destination.isOnAwaySide(rules)
        }
        // A ball that bounces back across the line of scrimmage during kick-off is out of bounds.
        val crossedLineOfScrimmage = (state.stack.containsNode(StartOfDriveSequence.KickOffEvent) && onKickingTeamSide)
        val outOfBounds = (destination.isOutOfBounds(rules) || crossedLineOfScrimmage)
        return compositeCommandOf(
            SetBallLocation(ball, destination),
            if (outOfBounds) SetBallState.outOfBounds(ball, from) else null,
            ReportBounce(destination, from.takeIf { outOfBounds }, crossedLineOfScrimmage),
        )
    }

    object CheckLandingSquare : ComputationNode() {
        override fun apply(state: Game, rules: Rules): Command {
            val ball = state.currentBall()
            if (ball.state == BallState.OUT_OF_BOUNDS) {
                return when (state.abortIfBallOutOfBounds) {
                    true -> ExitProcedure()
                    false -> GotoNode(ResolveThrowIn)
                }
            }

            val square = state.pitch[ball.coordinates]
            val player = square.player
            return when {
                player != null && rules.canCatch(player) -> GotoNode(ResolveCatch)
                player != null || square.balls.any { it != ball } -> GotoNode(ResolveBounce)
                else -> compositeCommandOf(SetBallState.onGround(ball), ExitProcedure())
            }
        }
    }

    object ResolveThrowIn : ParentNode() {
        override fun onEnterNode(state: Game, rules: Rules): Command {
            val ball = state.currentBall()
            return AddContext(
                ThrowInContext(
                    ball = ball,
                    outOfBoundsAt = ball.outOfBoundsAt!!,
                )
            )
        }
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = ThrowIn
        override fun onExitNode(state: Game, rules: Rules): Command {
            return compositeCommandOf(
                RemoveContext<ThrowInContext>(),
                ExitProcedure()
            )
        }
    }

    object ResolveBounce : ParentNode() {
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = rules.bounceBall
        override fun onExitNode(state: Game, rules: Rules): Command = ExitProcedure()
    }

    object ResolveCatch : ParentNode() {
        override fun onEnterNode(state: Game, rules: Rules): Command {
            val ball = state.currentBall()
            val player = state.pitch[ball.coordinates].player ?: INVALID_GAME_STATE("Missing player on: ${ball.coordinates}")
            return AddContext(CatchContext(player, ball))
        }
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = Catch
        override fun onExitNode(state: Game, rules: Rules): Command {
            return compositeCommandOf(
                RemoveContext<CatchContext>(),
                ExitProcedure()
            )
        }
    }
}
