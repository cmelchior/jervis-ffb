package com.jervisffb.ui.game.model

import com.jervisffb.engine.model.Direction
import com.jervisffb.engine.model.PlayerId
import com.jervisffb.engine.model.locations.PitchCoordinate
import com.jervisffb.ui.game.UiFocusStyle
import com.jervisffb.ui.game.view.ContextMenuOption
import com.jervisffb.ui.game.view.ContextWheelMenu
import com.jervisffb.ui.game.viewmodel.PitchViewModel
import com.jervisffb.ui.menu.LocalPitchDataWrapper
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf

/**
 * Represents all information needed to render a single square on the pitch.
 * Note, players are represented by [UiPitchPlayer].
 *
 * WARNING when modifying this class.
 * A fresh instance of every square is built for each game snapshot, so Compose
 * has to be able to compare two of them by value to skip the ~390 squares that
 * did not change. This means:
 *
 * - every property must stay a `val`, and every update must go through [copy].
 * - action handlers must be [UiAction]s, not raw lambdas.
 */
data class UiPitchSquare(
    val coordinates: PitchCoordinate,
    val player: PlayerId? = null, // The grounded player in this square.
    val thrownPlayer: PlayerId? = null, // A launched player passing through or about to land in this square.
    val focusStyle: UiFocusStyle? = null,
    val isBallOnGround: Boolean = false,
    val isBallExiting: Boolean = false,
    val isBallCarried: Boolean = false,
    val moveUsed: Int? = null, // Indicate how many move steps the user used to reach this square
    // State that are related to actions
    val selectableDirection: Direction? = null, // Show selectable direction arrow (i.e. with hover effect)
    val directionSelected: Direction? = null, // Show a direction arrow in its selected state
    // If negative, it means the defender has more strength. If positive, it means the attacker has more strength.
    val requiresRoll: Boolean = false, // onSelected is not-null but will result in dice being rolled
    val isSelectable: Boolean = false, // Determines if the UI should render the square as "selectable", regardless of the presence of a `selectedAction`
    val selectedAction: UiAction? = null, // Action if square is selected
    val onMenuHidden: UiAction? = null, // Action if the context menu is hidden
    val isActionWheelFocus: Boolean = false,
    val canHideContextMenu: Boolean = false,
    val showContextMenu: Boolean = false, // The context menu is automatically opened
    val contextMenuOptions: PersistentList<ContextMenuOption> = persistentListOf() // The options inside the context menu
) {
    val useActionWheel = true // Whether to use a Context Menu or Action Wheel for the context items
    fun isEmpty() = !isBallOnGround && player == null
    fun hasDirectionArrow() = directionSelected != null || selectableDirection != null

    fun createActionWheelContextMenu(viewModel: PitchViewModel, sharedData: LocalPitchDataWrapper): ContextWheelMenu {
        return ContextWheelMenu(
            coordinates,
            contextMenuOptions
        )
    }
}
