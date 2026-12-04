package com.jervisffb.ui.game.view.pitch

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.jervisffb.engine.model.Pitch
import com.jervisffb.engine.model.PlayerSize
import com.jervisffb.shared.generated.resources.Res
import com.jervisffb.shared.generated.resources.icons_game_humanref1
import com.jervisffb.ui.ICON_FACTORY
import com.jervisffb.ui.game.UiGameSnapshot
import com.jervisffb.ui.game.model.UiPitchPlayer
import com.jervisffb.ui.game.model.UiPitchSquare
import com.jervisffb.ui.game.view.Player
import com.jervisffb.ui.game.view.PlayerImage
import com.jervisffb.ui.game.viewmodel.PitchViewModel
import com.jervisffb.ui.game.viewmodel.UiPlayerTransientData
import com.jervisffb.ui.menu.GameScreenModel
import com.jervisffb.ui.utils.pixelSize
import org.jetbrains.compose.resources.imageResource
import org.jetbrains.compose.resources.painterResource
import kotlin.math.roundToInt

/**
 * Layer 8: Player Layer.
 *
 * This layer is responsible for placing players on the pitch (and not dogout) including any indicators that
 * are relevant to them, like "block dice count", "blocked" or "prone".
 *
 * Loose balls and bombs are NOT handled by this layer.
 *
 * See [Pitch] for more details about layer ordering.
 */
@Composable
fun PlayerLayer(
    vm: PitchViewModel,
) {
    val pitchSizeData = LocalPitchData.current.size
    val playersFlow = remember { vm.observeSnapshot() }
    val snapshot: UiGameSnapshot? by playersFlow.collectAsState(null)
    val gameSnapshot = snapshot ?: return
    // Needed to keep player zIndexes from creating problems on other layers
    Box(modifier = Modifier.fillMaxSize()) {
        gameSnapshot.squares.forEach { (coordinates, square) ->
            if (square.player == null && square.thrownPlayer == null) return@forEach
            for (id in listOfNotNull(square.player, square.thrownPlayer)) {
                val player = gameSnapshot.players[id] ?: continue

                // Keep remembered icons and indicators tied to each player as the pitch changes.
                key(id) {
                    val playerSize = pitchSizeData.getPlayerSquareSize(player.size)
                    val pitchPlayer = if (player.location == coordinates) player else player.copy(location = coordinates)
                    val xDiff = playerSize.width - pitchSizeData.squareSize.width
                    val yDiff = playerSize.height - pitchSizeData.squareSize.height

                    // Draw airborne players in front of grounded sprites. Lift the sprite during
                    // a collision so both players are visible while resolving the knockdown.
                    val isAirborne = (id == square.thrownPlayer)
                    val airborneZOffset = if (isAirborne) pitchSizeData.squaresPrRow * pitchSizeData.squaresPrColumn else 0
                    val collisionLift = if (isAirborne && square.player != null) pitchSizeData.squareSize.height / 3f else 0f
                    val zIndex = (coordinates.x + 1) * coordinates.y + airborneZOffset
                    Box(
                        modifier = Modifier
                            .zIndex(zIndex.toFloat())
                            .pixelSize(playerSize)
                            .offset {
                                IntOffset(
                                    x = (coordinates.x * pitchSizeData.squareSize.width - xDiff / 2f).roundToInt(),
                                    y = (coordinates.y * pitchSizeData.squareSize.height - yDiff / 2f - collisionLift).roundToInt()
                                )
                            }
                    ) {
                        PlayerWithIndicators(
                            vm.screenModel,
                            Modifier,
                            square,
                            pitchPlayer,
                            null,  // TODO We need to also pass that in here. Not really. This is handled by the general hover channel...This design needs to be revisited
                        )
                    }
                }
            }
        }

        if (gameSnapshot.showReferee) {
            val refereeCoordinates = gameSnapshot.refereeCoordinates
            val refereeSize = pitchSizeData.getPlayerSquareSize(PlayerSize.STANDARD)
            val xDiff = refereeSize.width - pitchSizeData.squareSize.width
            val yDiff = refereeSize.height - pitchSizeData.squareSize.height
            val rules = vm.game.rules
            val (xOffset, yOffset) = when (refereeCoordinates != null) {
                true -> {
                    // Referee is placed inside a field coordinate
                    val x = (refereeCoordinates.x * pitchSizeData.squareSize.width - xDiff / 2f).roundToInt()
                    val y = (refereeCoordinates.y * pitchSizeData.squareSize.height - yDiff / 2f).roundToInt()
                    Pair(x, y)
                }
                false -> {
                    // Referee is place in the midle of the field, which doesn't match square coordinates
                    val x = (rules.pitchWidth / 2 * pitchSizeData.squareSize.width - pitchSizeData.squareSize.width/2f).roundToInt()
                    val y = (rules.pitchHeight / 2 * pitchSizeData.squareSize.height - yDiff / 2f).roundToInt()
                    Pair(x, y)
                }
            }
            Box(
                modifier = Modifier
                    .pixelSize(refereeSize)
                    .offset {
                        IntOffset(
                            x = xOffset,
                            y = yOffset,
                        )
                    }
            ) {
                PlayerImage(
                    bitmap = imageResource(Res.drawable.icons_game_humanref1),
                    isSelectable = false,
                    isTempSelected = false,
                    isActionWheelFocus = false,
                    isGoingDown = false,
                    isHighlighted = false,
                    alpha = 1f,
                    filterQuality = FilterQuality.None,
                )
            }
        }
    }
}

@Composable
private fun PlayerWithIndicators(
    screenModel: GameScreenModel,
    boxModifier: Modifier,
    square: UiPitchSquare,
    player: UiPitchPlayer? = null,
    playerTransientData: UiPlayerTransientData? = null,
) {
    Box {
        player?.let {
            Player(
                boxModifier,
                screenModel,
                player,
                playerTransientData,
                true,
                square.showContextMenu
            )
            if (it.dice != 0) {
                BlockDiceIndicatorImage(it.dice)
            }
            if (it.isBlocked) {
                PlayerBlockedIndicator()
            }
        }
    }
}

@Composable
private fun PlayerBlockedIndicator() {
    val imageRes = ICON_FACTORY.getBlockedDecoration()
    Image(
        modifier = Modifier.fillMaxSize(),
        painter = painterResource(imageRes),
        contentDescription = null,
    )
}

/**
 * @param dice If negative, it means the defender has more strength. If positive,
 * it means the attacker has more strength.
 */
@Composable
private fun BlockDiceIndicatorImage(dice: Int) {
//    val interactionSource = remember { MutableInteractionSource() }
//    val isHovered by interactionSource.collectIsHoveredAsState()
    val imageRes = remember(dice) { ICON_FACTORY.getBlockDiceRolledIndicator(dice) }
    Image(
        modifier = Modifier.fillMaxSize() /* .hoverable(interactionSource = interactionSource) */,
        painter = painterResource(imageRes),
        // painter = if (isHovered) painterResource(imageRes) else ColorPainter(Color.Transparent),
        contentDescription = null,
    )
}
