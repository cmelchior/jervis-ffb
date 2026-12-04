package com.jervisffb.engine.bb2025.procedures.actions.launchteammate

import com.jervisffb.engine.actions.Continue
import com.jervisffb.engine.actions.ContinueWhenReady
import com.jervisffb.engine.actions.EndAction
import com.jervisffb.engine.actions.EndActionWhenReady
import com.jervisffb.engine.actions.GameAction
import com.jervisffb.engine.actions.GameActionDescriptor
import com.jervisffb.engine.actions.MoveTypeSelected
import com.jervisffb.engine.actions.PlayerSelected
import com.jervisffb.engine.actions.SelectPlayer
import com.jervisffb.engine.bb2025.modifiers.isChomped
import com.jervisffb.engine.commands.Command
import com.jervisffb.engine.commands.buildCompositeCommand
import com.jervisffb.engine.commands.compositeCommandOf
import com.jervisffb.engine.commands.context.AddContext
import com.jervisffb.engine.commands.context.RemoveContext
import com.jervisffb.engine.commands.context.UpdateContext
import com.jervisffb.engine.commands.fsm.ExitProcedure
import com.jervisffb.engine.commands.fsm.GotoNode
import com.jervisffb.engine.common.commands.SetTurnOver
import com.jervisffb.engine.common.context.ActivatePlayerContext
import com.jervisffb.engine.common.context.LaunchTeamMateContext
import com.jervisffb.engine.common.modifiers.isRooted
import com.jervisffb.engine.common.procedures.actions.launchteammate.LaunchMode
import com.jervisffb.engine.common.procedures.actions.move.ResolveMoveTypeStep
import com.jervisffb.engine.common.procedures.getResetPlayerTemporaryModifiersCommands
import com.jervisffb.engine.common.procedures.getSetPlayerRushesCommand
import com.jervisffb.engine.common.reports.ReportSelectingTeamMateToLaunch
import com.jervisffb.engine.common.utils.endActionImmediately
import com.jervisffb.engine.fsm.ActionNode
import com.jervisffb.engine.fsm.Node
import com.jervisffb.engine.fsm.ParentNode
import com.jervisffb.engine.fsm.Procedure
import com.jervisffb.engine.model.Game
import com.jervisffb.engine.model.PlayerPitchState
import com.jervisffb.engine.model.Team
import com.jervisffb.engine.model.TurnOver
import com.jervisffb.engine.model.context.MoveContext
import com.jervisffb.engine.model.context.getContext
import com.jervisffb.engine.model.hasSkill
import com.jervisffb.engine.model.isSkillAvailable
import com.jervisffb.engine.model.locations.OnPitchLocation
import com.jervisffb.engine.rules.Rules
import com.jervisffb.engine.rules.common.skills.Duration
import com.jervisffb.engine.rules.common.skills.SkillType
import com.jervisffb.engine.utils.INVALID_ACTION
import com.jervisffb.engine.utils.INVALID_GAME_STATE
import com.jervisffb.engine.utils.addIfNotNull

/**
 * Shared activation flow for Throw Team-mate and Kick Team-mate in BB2025.
 * See pages 76 and 130 in the BB2025 rulebook.
 */
sealed class BaseLaunchTeamMateAction(private val mode: LaunchMode) : Procedure() {
    override val initialNode: Node = MoveOrSelectTeamMateOrEndAction
    override fun onEnterProcedure(state: Game, rules: Rules): Command {
        val player = state.activePlayer!!
        return compositeCommandOf(
            getSetPlayerRushesCommand(rules, player),
            AddContext(
                LaunchTeamMateContext(
                    thrower = player,
                    mode = mode,
                )
            )
        )
    }
    override fun onExitProcedure(state: Game, rules: Rules): Command {
        val context = state.getContext<LaunchTeamMateContext>()
        val activePlayerContext = state.getContext<ActivatePlayerContext>()
        return compositeCommandOf(
            RemoveContext(context),
            UpdateContext(
                activePlayerContext.copyWithMarkedAction(context.hasMoved || context.target != null)
            ),
            *getResetPlayerTemporaryModifiersCommands(state, rules, activePlayerContext.player, Duration.END_OF_ACTION),
        )
    }
    override fun isValid(state: Game, rules: Rules) {
        val player = state.activePlayer ?: INVALID_GAME_STATE("No active player")
        val requiredSkill = when (mode) {
            LaunchMode.KICK -> SkillType.KICK_TEAMMATE
            LaunchMode.THROW -> SkillType.THROW_TEAMMATE
        }
        if (!player.hasSkill(requiredSkill)) {
            INVALID_GAME_STATE("Player does not have ${requiredSkill.description}: $player")
        }
    }

    object MoveOrSelectTeamMateOrEndAction : ActionNode() {
        override fun actionOwner(state: Game, rules: Rules): Team = state.activePlayer!!.team
        override fun getAvailableActions(state: Game, rules: Rules): List<GameActionDescriptor> {
            if (state.endActionImmediately()) {
                return listOf(ContinueWhenReady)
            }

            val context = state.getContext<LaunchTeamMateContext>()
            val options = mutableListOf<GameActionDescriptor>()
            val thrower = context.thrower
            val throwerLocation = thrower.location

            // Find possible move types
            options.addIfNotNull(rules.calculateMoveTypesAvailable(state, state.activePlayer!!))

            // If the thrower is next to a player with "Right Stuff", they can be selected for the throw
            if (rules.isStanding(thrower)) {
                (throwerLocation as OnPitchLocation).getSurroundingCoordinates(rules, 1)
                    .mapNotNull {
                        state.pitch[it].player
                    }
                    .mapNotNull { player ->
                        val maxStrength = when (player.getSkillOrNull(SkillType.RIGHT_STUFF)) {
                            null -> Int.MIN_VALUE
                            else -> rules.rightStuffMaxStrength
                        }

                        // Rooted or Chomped players cannot leave their square, so they cannot be thrown.
                        val isRooted = player.isRooted()
                        val isChomped = player.isChomped()
                        val canBeThrown = player.team == thrower.team
                            && player.isSkillAvailable(SkillType.RIGHT_STUFF)
                            && player.strength <= maxStrength
                            && !isRooted
                            && !isChomped
                        if (canBeThrown) {
                            player
                        } else {
                            null
                        }
                    }.let { eligiblePlayers ->
                        if (eligiblePlayers.isNotEmpty()) {
                            options.add(SelectPlayer.fromPlayers(eligiblePlayers))
                        }
                    }
            }

            options.add(EndActionWhenReady)

            return options
        }

        override fun applyAction(action: GameAction, state: Game, rules: Rules): Command {
            val context = state.getContext<LaunchTeamMateContext>()
            return when (action) {
                Continue, EndAction -> ExitProcedure()
                is PlayerSelected -> {
                    val thrownPlayer = action.getPlayer(state)
                    val willCrashLand = !thrownPlayer.hasTackleZones
                        || thrownPlayer.state == PlayerPitchState.PRONE
                        || thrownPlayer.state == PlayerPitchState.STUNNED
                        || thrownPlayer.state == PlayerPitchState.STUNNED_OWN_TURN
                    compositeCommandOf(
                        ReportSelectingTeamMateToLaunch(context, thrownPlayer),
                        UpdateContext(
                            context.copy(
                                thrownPlayer = thrownPlayer,
                                willCrashLand = willCrashLand
                            )
                        ),
                        GotoNode(ResolveLaunchTeamMate)
                    )
                }

                is MoveTypeSelected -> {
                    val moveContext = MoveContext(context.thrower, action.moveType)
                    compositeCommandOf(
                        AddContext(moveContext),
                        GotoNode(ResolveMove)
                    )
                }

                else -> INVALID_ACTION(action)
            }
        }
    }

    object ResolveMove : ParentNode() {
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = ResolveMoveTypeStep
        override fun onExitNode(state: Game, rules: Rules): Command {
            // If a player is not standing on the pitch after the move, it is a turnover,
            // otherwise they are free to continue their action.
            val moveContext = state.getContext<MoveContext>()
            val context = state.getContext<LaunchTeamMateContext>()
            return buildCompositeCommand {
                if (moveContext.hasMoved) {
                    add(UpdateContext(context.copy(hasMoved = true)))
                }
                add(RemoveContext(moveContext))
                if (state.endActionImmediately()) {
                    add(ExitProcedure())
                } else if (!rules.isStanding(context.thrower)) {
                    add(SetTurnOver(TurnOver.STANDARD))
                    add(ExitProcedure())
                } else {
                    add(GotoNode(MoveOrSelectTeamMateOrEndAction))
                }
            }
        }
    }

    object ResolveLaunchTeamMate : ParentNode() {
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = rules.launchTeamMateStep
        override fun onExitNode(state: Game, rules: Rules): Command {
            val context = state.getContext<LaunchTeamMateContext>()
            return compositeCommandOf(
                if (context.target == null && !state.isTurnOver()) {
                    // Without a target, the player can continue the action.
                    GotoNode(MoveOrSelectTeamMateOrEndAction)
                } else {
                    // The action ends after a throw or kick attempt.
                    ExitProcedure()
                }
            )
        }
    }
}
