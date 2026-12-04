package com.jervisffb.engine.bb2025

import com.jervisffb.engine.bb2025.procedures.actions.blitz.BlitzAction
import com.jervisffb.engine.bb2025.procedures.actions.block.BlockAction
import com.jervisffb.engine.bb2025.procedures.actions.block.BreatheFireAction
import com.jervisffb.engine.bb2025.procedures.actions.block.ChainsawAction
import com.jervisffb.engine.bb2025.procedures.actions.block.ChompAction
import com.jervisffb.engine.bb2025.procedures.actions.block.MultipleBlockAction
import com.jervisffb.engine.bb2025.procedures.actions.foul.FoulAction
import com.jervisffb.engine.bb2025.procedures.actions.launchteammate.KickTeamMateAction
import com.jervisffb.engine.bb2025.procedures.actions.launchteammate.ThrowTeamMateAction
import com.jervisffb.engine.bb2025.procedures.actions.securetheball.SecureTheBallAction
import com.jervisffb.engine.bb2025.skills.HypnoticGazeAction
import com.jervisffb.engine.common.procedures.actions.block.ProjectileVomitAction
import com.jervisffb.engine.common.procedures.actions.block.StabAction
import com.jervisffb.engine.common.procedures.actions.handoff.HandOffAction
import com.jervisffb.engine.common.procedures.actions.move.MoveAction
import com.jervisffb.engine.common.procedures.actions.pass.PassAction
import com.jervisffb.engine.rules.common.actions.PlayerAction
import com.jervisffb.engine.rules.common.actions.PlayerSpecialActionType
import com.jervisffb.engine.rules.common.actions.PlayerStandardActionType
import com.jervisffb.engine.rules.common.actions.TeamActions
import com.jervisffb.engine.rules.common.procedures.actions.punt.PuntAction
import com.jervisffb.engine.utils.INVALID_GAME_STATE
import kotlinx.serialization.Serializable

/**
 * Define the standard set of actions that are available in the rules.
 * TODO What if these are modified by skills, events, cards or otherwise?
 */
@Serializable
class TeamActions2025 : TeamActions() {

    private val actions: Map<PlayerStandardActionType, PlayerAction> = mapOf(
        PlayerStandardActionType.MOVE to PlayerAction(
            name = "Move",
            type = PlayerStandardActionType.MOVE,
            countsAs = null,
            availablePrTurn = Int.MAX_VALUE,
            worksDuringBlitz = false,
            procedure = MoveAction,
            compulsory = false,
        ),

        PlayerStandardActionType.PASS to PlayerAction(
            name = "Pass",
            type = PlayerStandardActionType.PASS,
            countsAs = null,
            availablePrTurn = 1,
            worksDuringBlitz = false,
            procedure = PassAction,
            compulsory = false,
        ),

        PlayerStandardActionType.HAND_OFF to PlayerAction(
            name = "Hand-off",
            type = PlayerStandardActionType.HAND_OFF,
            countsAs = null,
            availablePrTurn = 1,
            worksDuringBlitz = false,
            procedure = HandOffAction,
            compulsory = false,
        ),

        PlayerStandardActionType.THROW_TEAM_MATE to PlayerAction(
            name = "Throw Team-mate",
            type = PlayerStandardActionType.THROW_TEAM_MATE,
            countsAs = null,
            availablePrTurn = 1,
            worksDuringBlitz = false,
            procedure = ThrowTeamMateAction,
            compulsory = false,
        ),

        PlayerStandardActionType.BLOCK to PlayerAction(
            name = "Block",
            type = PlayerStandardActionType.BLOCK,
            countsAs = null,
            availablePrTurn = Int.MAX_VALUE,
            worksDuringBlitz = true,
            procedure = BlockAction,
            compulsory = false,
        ),

        PlayerStandardActionType.BLITZ to PlayerAction(
            name = "Blitz",
            type = PlayerStandardActionType.BLITZ,
            countsAs = null,
            availablePrTurn = 1,
            worksDuringBlitz = true,
            procedure = BlitzAction,
            compulsory = false,
        ),

        PlayerStandardActionType.FOUL to PlayerAction(
            name = "Foul",
            type = PlayerStandardActionType.FOUL,
            countsAs = null,
            availablePrTurn = 1,
            worksDuringBlitz = false,
            procedure = FoulAction,
            compulsory = false,
        ),

        PlayerStandardActionType.SECURE_THE_BALL to PlayerAction(
            name = "Secure the Ball",
            type = PlayerStandardActionType.SECURE_THE_BALL,
            countsAs = null,
            availablePrTurn = 1,
            worksDuringBlitz = false,
            procedure = SecureTheBallAction,
            compulsory = false,
        ),
    )

    override val specialActions: Set<PlayerAction> = buildSet {
        PlayerSpecialActionType.entries.forEach {
            val action = when (it) {
                PlayerSpecialActionType.BALL_AND_CHAIN -> PlayerAction(
                    name = "Ball & Chain",
                    type = PlayerSpecialActionType.BALL_AND_CHAIN,
                    countsAs = null,
                    availablePrTurn = Int.MAX_VALUE,
                    worksDuringBlitz = false,
                    procedure = com.jervisffb.engine.bb2025.procedures.actions.ballandchain.BallAndChainAction,
                    compulsory = true,
                )
//                PlayerSpecialActionType.BOMBARDIER -> TODO()
                PlayerSpecialActionType.CHAINSAW -> {
                    PlayerAction(
                        name = "Chainsaw",
                        type = PlayerSpecialActionType.CHAINSAW,
                        countsAs = null,
                        availablePrTurn = Int.MAX_VALUE,
                        procedure = ChainsawAction,
                        worksDuringBlitz = true,
                        compulsory = false,
                    )
                }
                PlayerSpecialActionType.HYPNOTIC_GAZE -> {
                    PlayerAction(
                        name = "Hypnotic Gaze",
                        type = PlayerSpecialActionType.HYPNOTIC_GAZE,
                        countsAs = null,
                        availablePrTurn = Int.MAX_VALUE,
                        procedure = HypnoticGazeAction,
                        worksDuringBlitz = false,
                        compulsory = false,
                    )
                }
                PlayerSpecialActionType.KICK_TEAM_MATE -> PlayerAction(
                    name = "Kick Team-mate",
                    type = PlayerSpecialActionType.KICK_TEAM_MATE,
                    countsAs = null,
                    availablePrTurn = 1,
                    worksDuringBlitz = false,
                    procedure = KickTeamMateAction,
                    compulsory = false,
                )
                PlayerSpecialActionType.MULTIPLE_BLOCK -> {
                    PlayerAction(
                        name = "Multiple Block",
                        type = PlayerSpecialActionType.MULTIPLE_BLOCK,
                        countsAs = PlayerStandardActionType.BLOCK,
                        availablePrTurn = Int.MAX_VALUE,
                        procedure = MultipleBlockAction,
                        worksDuringBlitz = false,
                        compulsory = false,
                    )
                }
                PlayerSpecialActionType.BREATHE_FIRE -> {
                    PlayerAction(
                        name = "Breathe Fire",
                        type = PlayerSpecialActionType.BREATHE_FIRE,
                        countsAs = null,
                        availablePrTurn = Int.MAX_VALUE,
                        procedure = BreatheFireAction,
                        worksDuringBlitz = true,
                        compulsory = false,
                    )
                }
                PlayerSpecialActionType.CHOMP -> {
                    PlayerAction(
                        name = "Chomp",
                        type = PlayerSpecialActionType.CHOMP,
                        countsAs = null,
                        availablePrTurn = Int.MAX_VALUE,
                        procedure = ChompAction,
                        worksDuringBlitz = true,
                        compulsory = false,
                    )
                }
                PlayerSpecialActionType.PROJECTILE_VOMIT -> {
                    PlayerAction(
                        name = "Projectile Vomit",
                        type = PlayerSpecialActionType.PROJECTILE_VOMIT,
                        countsAs = null,
                        availablePrTurn = Int.MAX_VALUE,
                        procedure = ProjectileVomitAction,
                        worksDuringBlitz = true,
                        compulsory = false,
                    )
                }
                PlayerSpecialActionType.STAB -> {
                    PlayerAction(
                        name = "Stab",
                        type = PlayerSpecialActionType.STAB,
                        countsAs = null,
                        availablePrTurn = Int.MAX_VALUE,
                        procedure = StabAction,
                        worksDuringBlitz = true,
                        compulsory = false,
                    )
                }
                PlayerSpecialActionType.PUNT -> {
                    PlayerAction(
                        name = "Punt",
                        type = PlayerSpecialActionType.PUNT,
                        countsAs = null,
                        availablePrTurn = 1,
                        procedure = PuntAction,
                        worksDuringBlitz = false,
                        compulsory = false,
                    )
                }
                else -> null
            }
            if (action != null) add(action)
        }
    }

    override fun get(type: PlayerStandardActionType): PlayerAction {
        return actions[type] ?: INVALID_GAME_STATE("Actions this type are not configured here: $type")
    }
    override fun get(type: PlayerSpecialActionType): PlayerAction {
        return specialActions.firstOrNull { it.type == type } ?: INVALID_GAME_STATE("Actions this type are not configured here: $type")
    }
    override val move: PlayerAction = get(PlayerStandardActionType.MOVE)
    override val pass: PlayerAction = get(PlayerStandardActionType.PASS)
    override val handOff: PlayerAction = get(PlayerStandardActionType.HAND_OFF)
    override val block: PlayerAction = get(PlayerStandardActionType.BLOCK)
    override val blitz: PlayerAction = get(PlayerStandardActionType.BLITZ)
    override val foul: PlayerAction = get(PlayerStandardActionType.FOUL)
    override val throwTeamMate: PlayerAction = get(PlayerStandardActionType.THROW_TEAM_MATE)
    override val secureTheBall: PlayerAction = get(PlayerStandardActionType.SECURE_THE_BALL)
}
