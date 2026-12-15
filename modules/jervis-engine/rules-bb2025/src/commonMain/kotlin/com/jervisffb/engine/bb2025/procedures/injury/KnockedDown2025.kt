package com.jervisffb.engine.bb2025.procedures.injury

import com.jervisffb.engine.actions.CancelWhenReady
import com.jervisffb.engine.actions.Confirm
import com.jervisffb.engine.actions.ConfirmWhenReady
import com.jervisffb.engine.actions.ContinueWhenReady
import com.jervisffb.engine.actions.GameAction
import com.jervisffb.engine.actions.GameActionDescriptor
import com.jervisffb.engine.bb2025.reports.ReportSteadyFootingResult
import com.jervisffb.engine.bb2025.skills.SafePairOfHandsStep
import com.jervisffb.engine.commands.Command
import com.jervisffb.engine.commands.SetBallLocation
import com.jervisffb.engine.commands.SetBallState
import com.jervisffb.engine.commands.buildCompositeCommand
import com.jervisffb.engine.commands.compositeCommandOf
import com.jervisffb.engine.commands.context.AddContext
import com.jervisffb.engine.commands.context.RemoveContext
import com.jervisffb.engine.commands.context.UpdateContext
import com.jervisffb.engine.commands.fsm.ExitProcedure
import com.jervisffb.engine.commands.fsm.GotoNode
import com.jervisffb.engine.common.commands.RemovePlayerStatusEffect
import com.jervisffb.engine.common.commands.SetCurrentBall
import com.jervisffb.engine.common.commands.SetPlayerIntermediateState
import com.jervisffb.engine.common.commands.SetTurnOver
import com.jervisffb.engine.common.context.AnimalSavageryContext
import com.jervisffb.engine.common.context.RiskingInjuryContext
import com.jervisffb.engine.common.modifiers.PlayerStatusEffectTypeCommon
import com.jervisffb.engine.common.procedures.tables.injury.RiskingInjuryMode
import com.jervisffb.engine.common.reports.ReportSkillUsed
import com.jervisffb.engine.fsm.ActionNode
import com.jervisffb.engine.fsm.ComputationNode
import com.jervisffb.engine.fsm.Node
import com.jervisffb.engine.fsm.ParentNode
import com.jervisffb.engine.fsm.Procedure
import com.jervisffb.engine.model.BallState
import com.jervisffb.engine.model.Game
import com.jervisffb.engine.model.PlayerIntermediateState
import com.jervisffb.engine.model.Team
import com.jervisffb.engine.model.TurnOver
import com.jervisffb.engine.model.context.SteadyFootingRollContext
import com.jervisffb.engine.model.context.getContext
import com.jervisffb.engine.model.context.getContextOrNull
import com.jervisffb.engine.model.isSkillAvailable
import com.jervisffb.engine.rules.Rules
import com.jervisffb.engine.rules.common.skills.SkillType
import com.jervisffb.engine.utils.INVALID_GAME_STATE

/**
 * Resolve a player being Knocked Down. This includes skills triggering just
 * before being Knocked Down, like Steady Footing, as well as skills triggering
 * after, like Pile Driver.
 *
 * See page 40 in the BB2025 rulebook.
 */
object KnockedDown2025: Procedure() {
    val validModes = listOf(
        RiskingInjuryMode.KNOCKED_DOWN,
        RiskingInjuryMode.BAD_LANDING,
        RiskingInjuryMode.FIREBALL,
    )
    override val initialNode: Node = ChooseToUseSteadyFooting
    override fun onEnterProcedure(state: Game, rules: Rules): Command? = null
    override fun onExitProcedure(state: Game, rules: Rules): Command? = null
    override fun isValid(state: Game, rules: Rules) {
        val context = state.getContext<RiskingInjuryContext>()
        if (context.player.intermediateState == PlayerIntermediateState.KNOCKED_DOWN) {
            INVALID_GAME_STATE("Player is already knocked down: ${context.player.intermediateState}")
        }
        if (context.mode !in validModes) {
            INVALID_GAME_STATE("Injury is not using a valid mode for this procedure: ${context.mode}")
        }
    }

    object ChooseToUseSteadyFooting: ActionNode() {
        override fun actionOwner(state: Game, rules: Rules): Team {
            val context = state.getContext<RiskingInjuryContext>()
            return context.player.team
        }
        override fun getAvailableActions(state: Game, rules: Rules): List<GameActionDescriptor> {
            val context = state.getContext<RiskingInjuryContext>()
            // November 2026 errata: Steady Footing only works during the player's own activation.
            val canUseSteadyFooting = context.player.isActive && context.player.isSkillAvailable(SkillType.STEADY_FOOTING)
            return when (canUseSteadyFooting) {
                true -> listOf(ConfirmWhenReady, CancelWhenReady)
                false -> listOf(ContinueWhenReady)
            }
        }
        override fun applyAction(action: GameAction, state: Game, rules: Rules): Command {
            val context = state.getContext<RiskingInjuryContext>()
            val useSteadyFooting = (action == Confirm)
            return when (useSteadyFooting) {
                true -> compositeCommandOf(
                    ReportSkillUsed(context.player, SkillType.STEADY_FOOTING),
                    GotoNode(RollForSteadyFooting)
                )
                false -> GotoNode(ResolveSafePairOfHands)
            }
        }
    }

    object RollForSteadyFooting: ParentNode() {
        override fun onEnterNode(state: Game, rules: Rules): Command? {
            val injuryContext = state.getContext<RiskingInjuryContext>()
            val context = SteadyFootingRollContext(injuryContext.player, RiskingInjuryMode.KNOCKED_DOWN)
            return AddContext(context)
        }
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = SteadyFootingRoll
        override fun onExitNode(state: Game, rules: Rules): Command {
            val context = state.getContext<SteadyFootingRollContext>()
            return if (context.isSuccess) {
                compositeCommandOf(
                    RemoveContext(context),
                    ReportSteadyFootingResult(context, RiskingInjuryMode.KNOCKED_DOWN),
                    ExitProcedure()
                )
            } else {
                compositeCommandOf(
                    RemoveContext(context),
                    GotoNode(ResolveSafePairOfHands)
                )
            }
        }
    }

    object ResolveSafePairOfHands: ParentNode() {
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = SafePairOfHandsStep
        override fun onExitNode(state: Game, rules: Rules): Command {
            return GotoNode(KnockdownPlayer)
        }
    }

    object KnockdownPlayer: ComputationNode() {
        override fun apply(state: Game, rules: Rules): Command {
            val context = state.getContext<RiskingInjuryContext>()
            val player = context.player
            val rootedStatus = player.statusEffects.firstOrNull { it.type == PlayerStatusEffectTypeCommon.ROOTED }
            return buildCompositeCommand {
                add(UpdateContext(context.copy(isKnockedDown = true)))
                add(SetPlayerIntermediateState(player, PlayerIntermediateState.KNOCKED_DOWN))
                if (rootedStatus != null) {
                    add(RemovePlayerStatusEffect(player, rootedStatus))
                }
                // Note, in BB2020, thrown players where knocked down after landing on other players,
                // but this was explicitly not a turnover (after errata). The wording in BB2025
                // is the original wording, so landing on your team players is always a turnover for now.
                //
                // If the player was Knocked Down by a player with Animal Savagery, it is never a turn-over
                // unless the player was holding the ball.
                val isOnActiveTeam = (context.player.team == state.activeTeam)
                val isAnimalSavageryBlock = (state.getContextOrNull<AnimalSavageryContext>()?.selectedAdjacentPlayer == context.player)
                val hasBall = context.player.hasBall()
                if (isOnActiveTeam && !isAnimalSavageryBlock) {
                    add(SetTurnOver(TurnOver.STANDARD))
                } else if (isAnimalSavageryBlock && hasBall) {
                    add(SetTurnOver(TurnOver.STANDARD))
                }
                if (player.hasBall()) {
                    val ball = player.ball!!
                    addAll(
                        SetCurrentBall(ball),
                        SetBallLocation(ball, player.coordinates),
                        SetBallState.bouncing(ball)
                    )
                }
                add(GotoNode(RollForInjury))
            }
        }
    }

    object RollForInjury: ParentNode() {
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = rules.riskingInjuryRoll
        override fun onExitNode(state: Game, rules: Rules): Command {
            val context = state.getContext<RiskingInjuryContext>()
            // If we are part of a Multiple Block, the bounce is delayed until later,
            // so in that case, we just knock the ball loose and handle it later, otherwise
            // we resolve it here.
            val isBouncing = state.currentBallOrNull()?.state == BallState.BOUNCING
            return when {
                isBouncing && context.isPartOfMultipleBlock -> {
                    compositeCommandOf(
                        SetCurrentBall(null),
                        ExitProcedure()
                    )
                }
                isBouncing && !context.isPartOfMultipleBlock-> {
                    GotoNode(BounceBall)
                }
                else -> {
                    compositeCommandOf(
                        SetCurrentBall(null),
                        ExitProcedure()
                    )
                }
            }
        }
    }

    object BounceBall: ParentNode() {
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = rules.bounceBall
        override fun onExitNode(state: Game, rules: Rules): Command {
            return compositeCommandOf(
                SetCurrentBall(null),
                ExitProcedure()
            )
        }
    }
}
