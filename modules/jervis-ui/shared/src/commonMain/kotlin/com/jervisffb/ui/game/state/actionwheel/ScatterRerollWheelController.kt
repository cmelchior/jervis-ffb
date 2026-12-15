@file:OptIn(ExperimentalTime::class)

package com.jervisffb.ui.game.state.actionwheel

import com.jervisffb.engine.ActionRequest
import com.jervisffb.engine.actions.Cancel
import com.jervisffb.engine.actions.Confirm
import com.jervisffb.engine.common.context.ScatterRollContext
import com.jervisffb.engine.common.procedures.ScatterRoll
import com.jervisffb.engine.fsm.Node
import com.jervisffb.engine.model.Game
import com.jervisffb.engine.model.context.getContext
import com.jervisffb.engine.model.locations.PitchCoordinate
import com.jervisffb.ui.game.UiSnapshotAccumulator
import com.jervisffb.ui.game.dialogs.wheel.ActionButtonData
import com.jervisffb.ui.game.dialogs.wheel.ButtonId
import com.jervisffb.ui.game.dialogs.wheel.ButtonLayoutMode
import com.jervisffb.ui.game.dialogs.wheel.DieButtonData
import com.jervisffb.ui.game.dialogs.wheel.MenuExpandMode
import com.jervisffb.ui.game.icons.ActionIcon
import com.jervisffb.ui.game.model.GuardedAction
import com.jervisffb.ui.game.model.NoOpGuardedAction
import com.jervisffb.ui.game.state.UiActionProvider
import com.jervisffb.ui.game.view.ActionWheelUiStateData
import com.jervisffb.ui.menu.LocalPitchDataWrapper
import kotlin.time.ExperimentalTime

object ScatterRerollWheelController : ActionWheelDialogController() {
    override val nodes: Set<Node> = setOf(ScatterRoll.ChooseReroll)

    override fun getActionWheelCenter(state: Game): PitchCoordinate {
        return state.getContext<ScatterRollContext>().position
    }

    override fun onDecorateActions(
        acc: UiSnapshotAccumulator,
        provider: UiActionProvider,
        actions: ActionRequest,
        sharedData: LocalPitchDataWrapper,
    ) {
        val context = acc.game.getContext<ScatterRollContext>()
        val roll = context.pendingRoll!!
        val die = roll.result
        val skill = context.reroll!!
        val diceButton = DieButtonData(
            id = ButtonId(roll.id.id),
            label = { context.rollType.description },
            diceRollType = context.rollType,
            diceValue = die,
            action = NoOpGuardedAction,
            options = listOf(die),
            expandable = false,
        )
        val buttons = listOf(
            ActionButtonData(
                id = ButtonId("reroll-scatter"),
                label = { "Re-roll with ${skill.name}" },
                icon = ActionIcon.CONFIRM,
                action = GuardedAction(acc) { id -> provider.userActionSelected(id, Confirm) },
            ),
            ActionButtonData(
                id = ButtonId("keep-scatter"),
                label = { "Keep this direction" },
                icon = ActionIcon.CANCEL,
                action = GuardedAction(acc) { id -> provider.userActionSelected(id, Cancel) },
            ),
        )
        acc.addActionWheelEvent(ActionWheelUiStateData(
            center = context.position,
            topItems = listOf(diceButton),
            topExpandMode = MenuExpandMode.Compact(),
            topAnimationType = ButtonLayoutMode.EXPEND_NEW_SUBMENU,
            bottomItems = buttons,
            bottomExpandMode = MenuExpandMode.TwoWay(),
            bottomAnimationType = ButtonLayoutMode.EXPEND_NEW_SUBMENU,
        ))
    }
}
