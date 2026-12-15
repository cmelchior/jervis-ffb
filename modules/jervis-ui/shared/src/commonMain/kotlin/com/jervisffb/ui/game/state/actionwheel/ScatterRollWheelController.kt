@file:OptIn(ExperimentalTime::class)

package com.jervisffb.ui.game.state.actionwheel

import com.jervisffb.engine.ActionRequest
import com.jervisffb.engine.actions.D8Result
import com.jervisffb.engine.actions.DiceRollResults
import com.jervisffb.engine.actions.GameAction
import com.jervisffb.engine.bb2020.procedures.Bounce
import com.jervisffb.engine.bb2020.procedures.actions.throwteammate.BouncePlayer
import com.jervisffb.engine.common.context.ScatterRollContext
import com.jervisffb.engine.common.procedures.ScatterRoll
import com.jervisffb.engine.ext.d8
import com.jervisffb.engine.fsm.Node
import com.jervisffb.engine.model.Game
import com.jervisffb.engine.model.context.getContext
import com.jervisffb.engine.model.locations.PitchCoordinate
import com.jervisffb.engine.rules.DiceRollType
import com.jervisffb.ui.game.UiSnapshotAccumulator
import com.jervisffb.ui.game.dialogs.wheel.ButtonId
import com.jervisffb.ui.game.dialogs.wheel.ButtonLayoutMode
import com.jervisffb.ui.game.dialogs.wheel.DieButtonData
import com.jervisffb.ui.game.dialogs.wheel.MenuExpandMode
import com.jervisffb.ui.game.dialogs.wheel.RollAnimationData
import com.jervisffb.ui.game.model.GuardedAction
import com.jervisffb.ui.game.model.NoOpGuardedAction
import com.jervisffb.ui.game.state.UiActionProvider
import com.jervisffb.ui.game.view.ActionWheelUiStateData
import com.jervisffb.ui.menu.LocalPitchDataWrapper
import kotlin.time.ExperimentalTime

object ScatterRollWheelController : ActionWheelDialogController() {
    override val nodes: Set<Node> = setOf(
        ScatterRoll.RollDice,
        ScatterRoll.RerollDie,
        Bounce.RollDirection,
        BouncePlayer.RollDirection,
    )

    // Returns all D8 options in the order that reflect the outcome on the field
    // This method excepts that the first value is listed Top and goes
    // Clockwise.
    private val allUiOptions = listOf(2, 3, 5, 8, 7, 6, 4, 1).map { it.d8 }

    override fun getActionWheelCenter(state: Game): PitchCoordinate {
        return when (state.stack.currentNode()) {
            Bounce.RollDirection -> state.currentBall().coordinates
            BouncePlayer.RollDirection -> state.getContext<BouncePlayer.Context>().from
            else -> state.getContext<ScatterRollContext>().position
        }
    }

    private fun getRollType(state: Game): DiceRollType {
        return when (state.stack.currentNode()) {
            Bounce.RollDirection, BouncePlayer.RollDirection -> DiceRollType.BOUNCE
            else -> state.getContext<ScatterRollContext>().rollType
        }
    }
    override fun onDecorateActions(
        acc: UiSnapshotAccumulator,
        provider: UiActionProvider,
        actions: ActionRequest,
        sharedData: LocalPitchDataWrapper,
    ) {
        if (nodes.contains(acc.stack.currentNode())) {
            val buttons = allUiOptions.map { d8Option ->
                DieButtonData(
                    id = ButtonId("scatter-${d8Option.value}"),
                    label = { null },
                    diceValue = d8Option,
                    action = GuardedAction(acc) { id -> provider.userActionSelected(id, d8Option) },
                    options = D8Result.allOptions(),
                    expandable = false,
                    diceRollType = getRollType(acc.game),
                )
            }
            val wheelState = ActionWheelUiStateData(
                center = getActionWheelCenter(acc.game),
                topItems = buttons,
                topExpandMode = MenuExpandMode.FanOut(spread = 360f),
                topAnimationType = ButtonLayoutMode.EXPEND_NEW_SUBMENU,
                bottomAnimationType = ButtonLayoutMode.HIDE,
                onDismiss = null,
                animationOnly = false
            )
            acc.addActionWheelEvent(wheelState)
        }
    }

    // Animate the result when it was not selected in the UI.
    override fun onPostActionAnimation(
        acc: UiSnapshotAccumulator,
        selectedAction: GameAction,
    ): Boolean {
        val currentNode = acc.stack.currentNode()
        if (!((nodes.contains(currentNode)) && shouldAnimateAction(acc))) return false

        val roll = when (selectedAction) {
            is DiceRollResults -> selectedAction.rolls.singleOrNull() as? D8Result
            is D8Result -> selectedAction
            else -> null
        } ?: return false
        val button = roll.let { d8Roll ->
            val buttonId = ButtonId("scatter-${d8Roll.value}")
            DieButtonData(
                id = buttonId,
                label = { "" },
                diceRollType = getRollType(acc.game),
                diceValue = d8Roll,
                action = NoOpGuardedAction,
                options = emptyList(),
                expandable = false,
                enabled = false,
                animateRoll = RollAnimationData(
                    endValue = d8Roll,
                ),
            )
        }
        val wheelState = ActionWheelUiStateData(
            center = getActionWheelCenter(acc.game),
            topItems = listOf(button),
            topExpandMode = MenuExpandMode.Compact(),
            topAnimationType = ButtonLayoutMode.ANIMATING_ROLL,
            bottomItems = emptyList(),
            bottomAnimationType = ButtonLayoutMode.CONTRACT_NEW_SUBMENU,
            onDismiss = null,
            animationOnly = true,
            bottomMessage = getRollType(acc.game).description
        )
        acc.addActionWheelEvent(wheelState)
        return true
    }
}
