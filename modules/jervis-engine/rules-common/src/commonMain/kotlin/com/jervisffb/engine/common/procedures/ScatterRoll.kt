package com.jervisffb.engine.common.procedures

import com.jervisffb.engine.actions.Cancel
import com.jervisffb.engine.actions.CancelWhenReady
import com.jervisffb.engine.actions.Confirm
import com.jervisffb.engine.actions.ConfirmWhenReady
import com.jervisffb.engine.actions.D8Result
import com.jervisffb.engine.actions.Dice
import com.jervisffb.engine.actions.GameAction
import com.jervisffb.engine.actions.GameActionDescriptor
import com.jervisffb.engine.actions.RollDice
import com.jervisffb.engine.commands.Command
import com.jervisffb.engine.commands.SetBallLocation
import com.jervisffb.engine.commands.SetPlayerLocation
import com.jervisffb.engine.commands.SetSkillRerollUsed
import com.jervisffb.engine.commands.compositeCommandOf
import com.jervisffb.engine.commands.context.UpdateContext
import com.jervisffb.engine.commands.fsm.ExitProcedure
import com.jervisffb.engine.commands.fsm.GotoNode
import com.jervisffb.engine.commands.probabiliy.AddChanceObservation
import com.jervisffb.engine.common.context.ScatterRollContext
import com.jervisffb.engine.common.context.ScatterTarget
import com.jervisffb.engine.common.procedures.dicerolls.createFinalTableLookupObservation
import com.jervisffb.engine.common.reports.ReportDiceRoll
import com.jervisffb.engine.common.reports.ReportSkillUsed
import com.jervisffb.engine.fsm.ActionNode
import com.jervisffb.engine.fsm.Node
import com.jervisffb.engine.fsm.Procedure
import com.jervisffb.engine.fsm.castDiceRoll
import com.jervisffb.engine.model.Direction
import com.jervisffb.engine.model.Game
import com.jervisffb.engine.model.Team
import com.jervisffb.engine.model.context.assertContext
import com.jervisffb.engine.model.context.getContext
import com.jervisffb.engine.model.locations.PitchCoordinate
import com.jervisffb.engine.rules.DiceRollType
import com.jervisffb.engine.rules.Rules
import com.jervisffb.engine.rules.common.procedures.D8DieRoll
import com.jervisffb.engine.statistics.probability.observation.ChanceObservationHandler
import com.jervisffb.engine.utils.INVALID_ACTION
import kotlin.math.pow

// To avoid having to re-calulate scatter options every time we want
// to create a ChanceObservation for it, we instead cache the result here.
// While this will be retained for the lifetime of the app, it seems worth
// it to reduce the computational overhead during games.
object ScatterCache {

    data class ScatterOffset(val x: Int, val y: Int)

    private val cache = mutableMapOf<Pair<List<Direction>, Int>, List<List<ScatterOffset>>>()

    /**
     * Return how many different scatter combinations produce the selected
     * scatter result. When the Scatter leaves the pitch, only the square it leaves
     * from is used to identify the result; the out-of-bounds landing coordinate
     * itself is not relevant.
     */
    fun getCombinations(
        start: PitchCoordinate,
        landingAt: PitchCoordinate,
        outOfBoundsAt: PitchCoordinate?,
        rules: Rules,
        diceCount: Int = 3,
    ): Int {
        val targetOffset = if (outOfBoundsAt == null) {
            ScatterOffset(landingAt.x - start.x, landingAt.y - start.y)
        } else {
            ScatterOffset(outOfBoundsAt.x - start.x, outOfBoundsAt.y - start.y)
        }
        return getPaths(rules, diceCount).count { path ->
            var previousOffset = ScatterOffset(0, 0)
            var outOfBoundsAtOffset: ScatterOffset? = null
            for (step in path) {
                val location = PitchCoordinate(start.x + step.x, start.y + step.y)
                if (location.isOutOfBounds(rules)) {
                    outOfBoundsAtOffset = previousOffset
                    break
                }
                previousOffset = step
            }
            when (outOfBoundsAt) {
                null -> outOfBoundsAtOffset == null && path.last() == targetOffset
                else -> outOfBoundsAtOffset == targetOffset
            }
        }
    }

    private fun getPaths(rules: Rules, diceCount: Int): List<List<ScatterOffset>> {
        val directions = D8Result.allOptions().map(rules::direction)
        return cache.getOrPut(directions to diceCount) {
            var paths = listOf(emptyList<ScatterOffset>())
            repeat(diceCount) {
                paths = paths.flatMap { path ->
                    val offset = path.lastOrNull() ?: ScatterOffset(0, 0)
                    directions.map { direction ->
                        path + ScatterOffset(offset.x + direction.xModifier, offset.y + direction.yModifier)
                    }
                }
            }
            paths
        }
    }
}

/**
 * Resolve Scatter(1/2/3), including the Scatter(1) used for a Bounce.
 * Each direction is accepted or re-rolled before moving and rolling the next D8.
 * The caller resolves the landing.
 *
 * See page 34 in the BB2025 rule book.
 * Re-rolls for Scatter was added in the December 2026 Errata update (for Bulls-eye only).
 */
object ScatterRoll : Procedure(), ChanceObservationHandler {
    override val initialNode: Node = RollDice
    override fun onEnterProcedure(state: Game, rules: Rules): Command? = null
    override fun onExitProcedure(state: Game, rules: Rules): Command? = null
    override fun isValid(state: Game, rules: Rules) = state.assertContext<ScatterRollContext>()

    object RollDice : ActionNode() {
        override fun actionOwner(state: Game, rules: Rules): Team? = state.getContext<ScatterRollContext>().rollOwner

        override fun getAvailableActions(state: Game, rules: Rules): List<GameActionDescriptor> {
            return listOf(RollDice(Dice.D8, type = state.getContext<ScatterRollContext>().rollType))
        }

        override fun applyAction(action: GameAction, state: Game, rules: Rules): Command {
            return castDiceRoll<D8Result>(action) { die ->
                val context = state.getContext<ScatterRollContext>()
                val roll = when (val pending = context.pendingRoll) {
                    null -> D8DieRoll.create(die, indexInPool = context.scatterRoll.size)
                    else -> pending.copyReroll(context.reroll!!, die)
                }
                val canReroll = (roll.rerollSource == null && context.reroll?.canReroll(state, context.rollType, listOf(roll), null) == true)
                val next = when (canReroll) {
                    true -> compositeCommandOf(
                        UpdateContext(context.copy(pendingRoll = roll)),
                        GotoNode(ChooseReroll),
                    )
                    false -> acceptDirection(context, roll, state, rules)
                }
                compositeCommandOf(
                    ReportDiceRoll(context.rollType, die),
                    context.reroll?.let { recordRoll(state, context, listOf(die), 1, D8Result.SIDES) },
                    next,
                )
            }
        }
    }

    object ChooseReroll : ActionNode() {
        override fun actionOwner(state: Game, rules: Rules): Team {
            return state.getContext<ScatterRollContext>().reroll!!.player.team
        }

        override fun getAvailableActions(state: Game, rules: Rules): List<GameActionDescriptor> {
            return listOf(ConfirmWhenReady, CancelWhenReady)
        }

        override fun applyAction(action: GameAction, state: Game, rules: Rules): Command {
            val context = state.getContext<ScatterRollContext>()
            return when (action) {
                Cancel -> acceptDirection(context, context.pendingRoll!!, state, rules)
                Confirm -> {
                    val reroll = context.reroll!!
                    compositeCommandOf(
                        ReportSkillUsed(reroll.player, reroll),
                        SetSkillRerollUsed(reroll, true),
                        GotoNode(RerollDie),
                    )
                }
                else -> INVALID_ACTION(action)
            }
        }
    }

    object RerollDie : ActionNode() {
        override fun actionOwner(state: Game, rules: Rules): Team? = state.getContext<ScatterRollContext>().rollOwner

        override fun getAvailableActions(state: Game, rules: Rules): List<GameActionDescriptor> {
            return RollDice.getAvailableActions(state, rules)
        }

        override fun applyAction(action: GameAction, state: Game, rules: Rules): Command {
            return RollDice.applyAction(action, state, rules)
        }
    }

    private fun acceptDirection(context: ScatterRollContext, roll: D8DieRoll, state: Game, rules: Rules): Command {
        val from = context.position
        val target = from.move(rules.direction(roll.result), 1)
        val outOfBoundsAt = from.takeIf { target.isOutOfBounds(rules) }
        val rolls = context.scatterRoll + roll
        val finished = (outOfBoundsAt != null || rolls.size == context.diceCount)
        val updated = context.copy(
            scatterRoll = rolls,
            landsAt = target,
            outOfBoundsAt = outOfBoundsAt,
            pendingRoll = null,
        )
        return when (finished) {
            true -> compositeCommandOf(
                UpdateContext(updated),
                recordFinalScatter(state, updated, rules),
                ExitProcedure(),
            )
            false -> compositeCommandOf(
                UpdateContext(updated),
                when (val scatterable = context.target) {
                    is ScatterTarget.Ball -> SetBallLocation(scatterable.ball, target)
                    is ScatterTarget.Player -> SetPlayerLocation(scatterable.player, target, isThrown = true)
                    null -> null
                },
                GotoNode(RollDice),
            )
        }
    }

    private fun recordFinalScatter(state: Game, context: ScatterRollContext, rules: Rules): Command? {
        if (!state.collectChanceData || context.reroll != null) return null
        val dice = context.scatterRoll.map { it.result }
        if (context.rollType == DiceRollType.BOUNCE) {
            return recordRoll(state, context, dice, 1, D8Result.SIDES)
        }
        // Keep scoring ordinary Scatter by its final square or the point where it left the pitch.
        val favorable = ScatterCache.getCombinations(context.from, context.position, context.outOfBoundsAt, rules, context.diceCount)
        val possible = D8Result.SIDES.toDouble().pow(context.diceCount).toInt()
        return recordRoll(state, context, dice, favorable, possible)
    }

    private fun recordRoll(state: Game, context: ScatterRollContext, dice: List<D8Result>, favorable: Int, possible: Int): Command? {
        return createFinalTableLookupObservation(
            state = state,
            team = context.reroll?.player?.team ?: context.rollOwner ?: state.activeTeam ?: state.kickingTeam,
            rollType = context.rollType,
            dice = dice,
            favorableOutcomes = favorable,
            possibleOutcomes = possible,
        )?.let(::AddChanceObservation)
    }
}
