package com.jervisffb.engine.bb2025.procedures.injury

import com.jervisffb.engine.bb2025.procedures.getResetChompedStateCommands
import com.jervisffb.engine.commands.Command
import com.jervisffb.engine.commands.CompositeCommand
import com.jervisffb.engine.commands.SetPlayerLocation
import com.jervisffb.engine.commands.SetPlayerState
import com.jervisffb.engine.commands.SetSkillUsed
import com.jervisffb.engine.commands.compositeCommandOf
import com.jervisffb.engine.commands.context.UpdateContext
import com.jervisffb.engine.commands.fsm.ExitProcedure
import com.jervisffb.engine.commands.fsm.GotoNode
import com.jervisffb.engine.common.commands.SetPlayerIntermediateState
import com.jervisffb.engine.common.context.FoulContext
import com.jervisffb.engine.common.context.RiskingInjuryContext
import com.jervisffb.engine.common.procedures.RegenerationRoll
import com.jervisffb.engine.common.procedures.tables.injury.ArmourRoll
import com.jervisffb.engine.common.procedures.tables.injury.CasualtyRoll
import com.jervisffb.engine.common.procedures.tables.injury.InjuryRoll
import com.jervisffb.engine.common.procedures.tables.injury.LastingInjuryRoll
import com.jervisffb.engine.common.procedures.tables.injury.RiskingInjuryMode
import com.jervisffb.engine.fsm.ComputationNode
import com.jervisffb.engine.fsm.Node
import com.jervisffb.engine.fsm.ParentNode
import com.jervisffb.engine.fsm.Procedure
import com.jervisffb.engine.model.Game
import com.jervisffb.engine.model.PlayerDogoutState
import com.jervisffb.engine.model.PlayerKeyword
import com.jervisffb.engine.model.PlayerPitchState
import com.jervisffb.engine.model.context.assertContext
import com.jervisffb.engine.model.context.getContext
import com.jervisffb.engine.model.context.getContextOrNull
import com.jervisffb.engine.model.hasSkill
import com.jervisffb.engine.model.locations.Dogout
import com.jervisffb.engine.rules.Rules
import com.jervisffb.engine.rules.common.skills.SkillType
import com.jervisffb.engine.rules.common.tables.CasualtyResult
import com.jervisffb.engine.rules.common.tables.InjuryResult
import com.jervisffb.engine.utils.INVALID_GAME_STATE
import com.jervisffb.engine.utils.sum


/**
 * Implement Armor and Injury Rolls as described on page 60-62 in the rulebook.
 * Note, the final injury result is not applied until [PatchUpPlayer.ApplyInjury]
 * is called. Up until then all context is stored in [com.jervisffb.engine.common.context.RiskingInjuryContext].
 *
 * [com.jervisffb.engine.common.context.RiskingInjuryContext] is not cleared when exiting this procedure.
 * The caller must do this.
 *
 * Also, specifically, this procedure does not control turnovers. It is up to the
 * caller of this procedure to determine if an injury is a turnover.
 */
object RiskingInjuryRoll: Procedure() {
    override val initialNode: Node = DetermineStartingRoll
    override fun onEnterProcedure(state: Game, rules: Rules): Command {
        val context = state.getContext<RiskingInjuryContext>()
        return UpdateContext(context.copy(
            stunnedCountsAsKnockout = when (context.mode) {
                RiskingInjuryMode.KICK_TEAM_MATE_FUMBLE -> true
                RiskingInjuryMode.PUSHED_INTO_CROWD -> false
                else -> context.player.hasSkill(SkillType.BALL_AND_CHAIN)
            },
        ))
    }
    override fun onExitProcedure(state: Game, rules: Rules): Command {
        val context = state.getContext<RiskingInjuryContext>()
        val commands = mutableListOf<Command?>()

        // A player with Leader has left the pitch after an injury roll. If they
        // had Leader, we need to check if another leader is on the pitch. If
        // not, the Leader reroll should be removed
        val player = context.player
        val removeLeaderCommand = rules.calculateLeaderRerollStatusChange(player.team)
        if (removeLeaderCommand != null) {
            commands.add(removeLeaderCommand)
        }

        // If Lethal Flight was used during this Injury, it will reset now
        context.causedBy?.getSkillOrNull(SkillType.LETHAL_FLIGHT)?.let { skill ->
            commands.add(SetSkillUsed(player, skill, false))
        }

        return CompositeCommand(commands.filterNotNull())
    }
    override fun isValid(state: Game, rules: Rules) = state.assertContext<RiskingInjuryContext>()

    object DetermineStartingRoll: ComputationNode() {
        override fun apply(state: Game, rules: Rules): Command {
            return state.getContext<RiskingInjuryContext>().let { context ->
                val bypassArmour = context.player.hasSkill(SkillType.BALL_AND_CHAIN) && context.mode in listOf(
                    RiskingInjuryMode.PLACED_PRONE, RiskingInjuryMode.FALLING_OVER,
                    RiskingInjuryMode.KNOCKED_DOWN, RiskingInjuryMode.BAD_LANDING, RiskingInjuryMode.FIREBALL,
                )
                if (context.mode in setOf(RiskingInjuryMode.PUSHED_INTO_CROWD, RiskingInjuryMode.KICK_TEAM_MATE_FUMBLE) || bypassArmour) {
                    GotoNode(RollForInjury)
                } else {
                    GotoNode(RollForAmour)
                }
            }
        }
    }

    object RollForAmour: ParentNode() {
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = ArmourRoll
        override fun onExitNode(state: Game, rules: Rules): Command {
            val context = state.getContext<RiskingInjuryContext>()
            val clawsWorked = (context.useClawsOnArmourRoll && context.armourRoll.sum() >= 8)
            return if (context.armourBroken || clawsWorked) {
                GotoNode(RollForInjury)
            } else {
                // If Amour isn't broken, we have to consider a few special cases:
                // - If Stab, Projectile Vomit or Chainsaw caused the Amour Roll, nothing happens if it fails.
                // - If an Armour Roll was made against an already Stunned player (e.g. during Throw Team-mate), not
                //   breaking armour will keep them Stunned.
                val player = context.player
                val standOnFailure = (context.mode in listOf(RiskingInjuryMode.STAB, RiskingInjuryMode.PROJECTILE_VOMIT, RiskingInjuryMode.CHAINSAW))
                val isStunned = (player.state == PlayerPitchState.STUNNED || player.state == PlayerPitchState.STUNNED_OWN_TURN)
                val isFoul = (state.getContextOrNull<FoulContext>()?.victim == context.player)
                compositeCommandOf(
                    when {
                        context.armourRollAborted -> null // Player remains unaffected
                        isStunned || context.mode == RiskingInjuryMode.HIT_WHILE_PRONE -> SetPlayerIntermediateState(player, state = null) // Player remains Stunned
                        standOnFailure || isFoul -> null // Armour wasn't broken, so just keep the current player state (whatever it was)
                        else -> compositeCommandOf(
                            SetPlayerState(context.player, PlayerPitchState.PRONE, hasTackleZones = false),
                            getResetChompedStateCommands(context.player, context.player.location, forceRemoveChompedByChomper = true)
                        )
                    },
                    ExitProcedure()
                )
            }
        }
    }

    object RollForInjury: ParentNode() {
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = InjuryRoll
        override fun onExitNode(state: Game, rules: Rules): Command {
            val context = state.getContext<RiskingInjuryContext>()
            val convertStunned = context.stunnedCountsAsKnockout
                && context.injuryResult == InjuryResult.STUNNED
            val injuryResult = when (convertStunned) {
                true -> InjuryResult.KO
                false -> context.injuryResult
            }
            val updateResult = when (convertStunned) {
                true -> UpdateContext(context.copy(injuryResult = InjuryResult.KO))
                false -> null
            }
            return when (injuryResult) {
                InjuryResult.STUNNED -> {
                    // If pushed into the crowed, stunned will move you to Reserves
                    // See page 61 in the rulebook.
                    if (context.mode == RiskingInjuryMode.PUSHED_INTO_CROWD) {
                        compositeCommandOf(
                            SetPlayerLocation(context.player, Dogout),
                            getResetChompedStateCommands(context.player),
                            SetPlayerState(context.player, PlayerDogoutState.RESERVE),
                            ExitProcedure(),
                        )
                    } else {
                        val player = context.player
                        compositeCommandOf(
                            if (state.activeTeamOrThrow() == player.team) {
                                SetPlayerState(player, PlayerPitchState.STUNNED_OWN_TURN, hasTackleZones = false)
                            } else {
                                SetPlayerState(player, PlayerPitchState.STUNNED, hasTackleZones = false)
                            },
                            ExitProcedure(),
                        )
                    }
                }
                InjuryResult.KO -> {
                    compositeCommandOf(
                        updateResult,
                        SetPlayerState(context.player, PlayerDogoutState.KNOCKED_OUT),
                        GotoNode(CheckApothecary),
                    )
                }
                InjuryResult.BADLY_HURT -> {
                    compositeCommandOf(
                        SetPlayerState(context.player, PlayerDogoutState.BADLY_HURT),
                        GotoNode(CheckApothecary),
                    )
                }
                InjuryResult.SERIOUSLY_HURT -> {
                    compositeCommandOf(
                        SetPlayerState(context.player, PlayerDogoutState.SERIOUSLY_HURT),
                        GotoNode(CheckApothecary),
                    )
                }
                InjuryResult.DEAD -> {
                    compositeCommandOf(
                        SetPlayerState(context.player, PlayerDogoutState.DEAD),
                        GotoNode(CheckApothecary),
                    )
                }
                InjuryResult.CASUALTY -> {
                    when {
                        // A Frog created by the "Zap!" spell, does not roll on the Casualty Table.
                        // They are always just Badly Hurt. See page 149 in the BB2025 rulebook.
                        context.player.keywords.contains(PlayerKeyword.FROG) -> {
                            compositeCommandOf(
                                UpdateContext(context.copy(casualtyResult = CasualtyResult.BADLY_HURT)),
                                SetPlayerState(context.player, PlayerDogoutState.BADLY_HURT),
                                GotoNode(CheckApothecary),
                            )
                        }
                        context.player.hasSkill(SkillType.REGENERATION) -> GotoNode(RollForRegeneration)
                        else -> GotoNode(RollForCasualty)
                    }
                }
                null -> INVALID_GAME_STATE("Missing injury result")
            }
        }
    }

    /**
     * Roll for Regeneration before rolling for the actual casualty.
     * On a successful roll the player skips the Casualty Roll entirely and is
     * placed in their team's Reserves Box. On a failure we continue to
     * [RollForCasualty] as normal.
     *
     * See page 135 in the BB2025 rulebook.
     */
    object RollForRegeneration: ParentNode() {
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = RegenerationRoll
        override fun onExitNode(state: Game, rules: Rules): Command {
            val context = state.getContext<RiskingInjuryContext>()
            return if (context.regenerationSuccess) {
                compositeCommandOf(
                    SetPlayerLocation(context.player, Dogout),
                    getResetChompedStateCommands(context.player),
                    SetPlayerState(context.player, PlayerDogoutState.RESERVE, hasTackleZones = false),
                    ExitProcedure(),
                )
            } else {
                GotoNode(RollForCasualty)
            }
        }
    }

    object RollForCasualty: ParentNode() {
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = CasualtyRoll

        override fun onExitNode(state: Game, rules: Rules): Command {
            val context = state.getContext<RiskingInjuryContext>()

            val playerChangeCommands = when (context.casualtyResult) {
                CasualtyResult.BADLY_HURT -> {
                    SetPlayerState(context.player, PlayerDogoutState.BADLY_HURT)
                }
                CasualtyResult.SERIOUSLY_HURT -> {
                    SetPlayerState(context.player, PlayerDogoutState.SERIOUS_INJURY)
                }
                CasualtyResult.SERIOUS_INJURY -> {
                    compositeCommandOf(
                        SetPlayerState(context.player, PlayerDogoutState.SERIOUS_INJURY),
                    )
                }
                CasualtyResult.LASTING_INJURY -> {
                    compositeCommandOf(
                        SetPlayerState(context.player, PlayerDogoutState.LASTING_INJURY),
                        GotoNode(RollForLastingInjury)
                    )
                }
                CasualtyResult.DEAD -> {
                    SetPlayerState(context.player, PlayerDogoutState.DEAD)
                }
                null -> INVALID_GAME_STATE("Missing casualty roll result")
            }

            val exitCommand = if (context.casualtyResult == CasualtyResult.LASTING_INJURY) {
                GotoNode(RollForLastingInjury)
            } else {
                GotoNode(CheckApothecary)
            }

            return compositeCommandOf(
                playerChangeCommands,
                exitCommand
            )
        }
    }

    object RollForLastingInjury: ParentNode() {
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = LastingInjuryRoll
        override fun onExitNode(state: Game, rules: Rules): Command {
            return GotoNode(CheckApothecary)
        }
    }

    /**
     * Check if there are any options available for patching up the player now or later.
     *
     * "later" is only applicable when part of a Multiple Block, as in that
     * case we store the injury context inside the MultipleBlock context, so
     * it can be safely deleted from the global scope. Otherwise the injury
     * is always resolved right now.
     */
    object CheckApothecary: ComputationNode() {
        override fun apply(state: Game, rules: Rules): Command {
            return if (state.getContext<RiskingInjuryContext>().isPartOfMultipleBlock) {
                val injuryContext = state.getContext<RiskingInjuryContext>()
                compositeCommandOf(
                    // TODO Add support for Multiple Block
                    // rules.addMultipleBlockInjuryReference(state, injuryContext.player, injuryContext),
                    ExitProcedure(),
                )
            } else {
                GotoNode(PatchUpPlayerIfPossible)
            }
        }
    }

    object PatchUpPlayerIfPossible: ParentNode() {
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = rules.patchUpPlayer
        override fun onExitNode(state: Game, rules: Rules): Command {
            return ExitProcedure()
        }
    }
}
