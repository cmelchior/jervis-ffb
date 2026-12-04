package com.jervisffb.ui.game.state.decorators

import com.jervisffb.engine.ActionRequest
import com.jervisffb.engine.actions.Cancel
import com.jervisffb.engine.actions.CancelWhenReady
import com.jervisffb.engine.bb2025.procedures.actions.block.HitAndRunStep
import com.jervisffb.engine.bb2025.procedures.actions.move.JumpStep
import com.jervisffb.engine.bb2025.procedures.actions.move.LeapRoll
import com.jervisffb.engine.bb2025.procedures.actions.move.LeapStep
import com.jervisffb.engine.bb2025.procedures.actions.move.PogoRoll
import com.jervisffb.engine.bb2025.procedures.actions.move.PogoStep
import com.jervisffb.engine.bb2025.procedures.actions.pass.HailMaryPassStep
import com.jervisffb.engine.bb2025.procedures.actions.pass.InterceptionStep
import com.jervisffb.engine.bb2025.procedures.actions.pass.PassStep
import com.jervisffb.engine.bb2025.procedures.table.kickoff.Charge
import com.jervisffb.engine.bb2025.skills.PuntStep
import com.jervisffb.engine.bb2025.skills.ShadowingStep
import com.jervisffb.engine.bb2025.skills.TentaclesStep
import com.jervisffb.engine.common.procedures.ResolveBallLandingOnPitch
import com.jervisffb.engine.common.procedures.actions.foul.FoulStep
import com.jervisffb.engine.common.procedures.actions.move.JumpRoll
import com.jervisffb.engine.common.procedures.tables.injury.ArmourRoll
import com.jervisffb.engine.common.procedures.tables.injury.InjuryRoll
import com.jervisffb.engine.model.Game
import com.jervisffb.engine.model.Team
import com.jervisffb.ui.game.UiSnapshotAccumulator
import com.jervisffb.ui.game.icons.ActionIcon
import com.jervisffb.ui.game.model.GuardedAction
import com.jervisffb.ui.game.model.GuardedBadgeAction
import com.jervisffb.ui.game.model.UiAction
import com.jervisffb.ui.game.state.UiActionProvider
import com.jervisffb.ui.game.view.SimpleContextMenuOption
import com.jervisffb.engine.bb2020.procedures.actions.move.DodgeRoll as DodgeRollBB2020
import com.jervisffb.engine.bb2025.procedures.actions.move.DodgeRoll as DodgeRollBB2025

/**
 * Some "cancel" actions we want to display in inside the timer button
 */
object CancelDecorator : PitchActionDecorator<CancelWhenReady> {

    private val nodesForGameStatusButton = setOf(
        ShadowingStep.CheckIfShadowingIsAvailable,
        InterceptionStep.SelectPlayerForInterception,
        DodgeRollBB2020.ChooseToUseTackle,
        DodgeRollBB2020.ChooseToUsePrehensileTail,
        DodgeRollBB2020.ChooseToUseDivingTackleAfterReRoll,
        DodgeRollBB2025.ChooseToUseTackle,
        DodgeRollBB2025.ChooseToUsePrehensileTail,
        DodgeRollBB2025.ChooseToUseDivingTackleAfterReRoll,
        JumpRoll.ChooseToUseDivingTackleAfterReRoll,
        LeapRoll.ChooseToUseDivingTackleAfterReRoll,
        PogoRoll.ChooseToUseDivingTackleAfterReRoll,
        HitAndRunStep.SelectTargetSquareOrCancel,
        ArmourRoll.ChooseToUseArmBar,
        InjuryRoll.ChooseToUseArmBar,
        TentaclesStep.ChooseToUseTentacles,
    )

    private val nodesForContextMenu = setOf(
        JumpStep.SelectTargetSquareOrCancel,
        LeapStep.SelectTargetSquareOrCancel,
        PogoStep.SelectTargetSquareOrCancel,
        PuntStep.SelectTemplateOrientation,
        PassStep.DeclareTargetSquare,
        HailMaryPassStep.DeclareTargetSquare,
    )

    // We track these here until we get a better API. These are actually handled elsewhere,
    // but need to be swallowed here to avoid showing up as an unhandled action.
    private val swallowNodes = setOf(
        Charge.SelectPlayersToActivate,
        ResolveBallLandingOnPitch.InactiveTeamChoosesDivingCatchPlayers,
        ResolveBallLandingOnPitch.ActiveTeamChoosesDivingCatchPlayers,
        FoulStep.SelectOffensiveAssists,
    )

    override fun isApplicable(state: Game, request: ActionRequest): Boolean {
        val currentNode = state.stack.currentNode()
        return nodesForGameStatusButton.contains(currentNode)
            || nodesForContextMenu.contains(currentNode)
            || swallowNodes.contains(currentNode)
    }

    override fun decorate(
        actionProvider: UiActionProvider,
        state: Game,
        descriptor: CancelWhenReady,
        owner: Team?,
        isEnabled: Boolean,
        acc: UiSnapshotAccumulator
    ) {
        // Some Cancel events are actually handled elsewhere, so just swallow them here
        if (state.stack.currentNode() in swallowNodes) {
            return
        }

        // We don't want to show potential "Badge Actions" to the inactive coach.
        if (!isEnabled) {
            return
        }

        val currentNode = state.stack.currentNode()
        if (currentNode in nodesForGameStatusButton) {
            // For these actions we want to have them in as the Game Status Button
            val title = when (state.stack.currentNode()) {
                ShadowingStep.CheckIfShadowingIsAvailable -> "Do not use Shadowing"
                InterceptionStep.SelectPlayerForInterception -> "Do not intercept"
                DodgeRollBB2020.ChooseToUseTackle,
                DodgeRollBB2025.ChooseToUseTackle -> "Do not use Tackle"
                DodgeRollBB2020.ChooseToUsePrehensileTail,
                DodgeRollBB2025.ChooseToUsePrehensileTail -> "Do not use Prehensile Tail"
                DodgeRollBB2020.ChooseToUseDivingTackleAfterReRoll,
                DodgeRollBB2025.ChooseToUseDivingTackleAfterReRoll,
                JumpRoll.ChooseToUseDivingTackleAfterReRoll,
                LeapRoll.ChooseToUseDivingTackleAfterReRoll,
                PogoRoll.ChooseToUseDivingTackleAfterReRoll -> "Do not use Diving Tackle"
                HitAndRunStep.SelectTargetSquareOrCancel -> "Do not use Hit and Run"
                ArmourRoll.ChooseToUseArmBar -> "Do not use Arm Bar"
                InjuryRoll.ChooseToUseArmBar -> "Do not use Arm Bar"
                TentaclesStep.ChooseToUseTentacles -> "Do not use Tentacles"
                else -> error("Unsupported node: ${state.stack.currentNode()}")
            }
            acc.updateGameStatus {
                it.copy(
                    centerBadgeText = title,
                    centerBadgeAction = GuardedBadgeAction(acc) { id, _ -> actionProvider.userActionSelected(id, Cancel) },
                    centerBadgeEnabled = true
                )
            }
        } else {
            // For these nodes, we want to expose it as a "cancel" context menu option
            val title = when (state.stack.currentNode()) {
                JumpStep.SelectTargetSquareOrCancel -> "Cancel Jump"
                LeapStep.SelectTargetSquareOrCancel -> "Cancel Leap"
                PogoStep.SelectTargetSquareOrCancel -> "Cancel Pogo"
                PuntStep.SelectTemplateOrientation -> "Cancel Punt"
                PassStep.DeclareTargetSquare -> "Cancel Throw"
                HailMaryPassStep.DeclareTargetSquare -> "Cancel Hail Mary"
                else -> error("Unsupported node: ${state.stack.currentNode()}")
            }
            val coordinates = state.activePlayer?.coordinates ?: error("Missing active player")
            acc.updateSquare(coordinates) {
                it.copy(
                    contextMenuOptions = it.contextMenuOptions.adding(
                        SimpleContextMenuOption(
                            title,
                            UiAction(Cancel, GuardedAction(acc) { id -> actionProvider.userActionSelected(id, Cancel) }),
                            ActionIcon.CANCEL
                        )
                    )
                )
            }
        }
    }
}
