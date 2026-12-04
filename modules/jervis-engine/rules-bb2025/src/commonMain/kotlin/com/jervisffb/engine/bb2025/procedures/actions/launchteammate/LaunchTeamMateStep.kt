package com.jervisffb.engine.bb2025.procedures.actions.launchteammate

import com.jervisffb.engine.actions.Cancel
import com.jervisffb.engine.actions.CancelWhenReady
import com.jervisffb.engine.actions.Confirm
import com.jervisffb.engine.actions.ConfirmWhenReady
import com.jervisffb.engine.actions.ContinueWhenReady
import com.jervisffb.engine.actions.D8Result
import com.jervisffb.engine.actions.Dice
import com.jervisffb.engine.actions.GameAction
import com.jervisffb.engine.actions.GameActionDescriptor
import com.jervisffb.engine.actions.PitchSquareSelected
import com.jervisffb.engine.actions.RollDice
import com.jervisffb.engine.actions.SelectPitchLocation
import com.jervisffb.engine.actions.TargetSquare
import com.jervisffb.engine.bb2025.context.AlwaysHungryContext
import com.jervisffb.engine.bb2025.context.SwoopContext
import com.jervisffb.engine.bb2025.procedures.injury.FallingOver2025
import com.jervisffb.engine.bb2025.procedures.injury.KnockedDown2025
import com.jervisffb.engine.commands.Command
import com.jervisffb.engine.commands.SetBallLocation
import com.jervisffb.engine.commands.SetBallState
import com.jervisffb.engine.commands.SetPlayerLocation
import com.jervisffb.engine.commands.buildCompositeCommand
import com.jervisffb.engine.commands.compositeCommandOf
import com.jervisffb.engine.commands.context.AddContext
import com.jervisffb.engine.commands.context.RemoveContext
import com.jervisffb.engine.commands.context.UpdateContext
import com.jervisffb.engine.commands.fsm.ExitProcedure
import com.jervisffb.engine.commands.fsm.GotoNode
import com.jervisffb.engine.commands.probabiliy.AddChanceObservation
import com.jervisffb.engine.common.commands.SetCurrentBall
import com.jervisffb.engine.common.commands.SetTurnOver
import com.jervisffb.engine.common.context.LaunchTeamMateContext
import com.jervisffb.engine.common.context.RiskingInjuryContext
import com.jervisffb.engine.common.context.ScatterRollContext
import com.jervisffb.engine.common.context.ThrowInContext
import com.jervisffb.engine.common.modifiers.LandingModifier
import com.jervisffb.engine.common.procedures.Bounce
import com.jervisffb.engine.common.procedures.ScatterRoll
import com.jervisffb.engine.common.procedures.ThrowIn
import com.jervisffb.engine.common.procedures.actions.launchteammate.LandingRoll
import com.jervisffb.engine.common.procedures.actions.launchteammate.LaunchMode
import com.jervisffb.engine.common.procedures.actions.launchteammate.LaunchTeamMateResult
import com.jervisffb.engine.common.procedures.actions.move.ScoringATouchdown
import com.jervisffb.engine.common.procedures.dicerolls.createFinalTableLookupObservation
import com.jervisffb.engine.common.procedures.tables.injury.RiskingInjuryMode
import com.jervisffb.engine.common.reports.ReportDiceRoll
import com.jervisffb.engine.common.reports.ReportLaunchTeamMateQuality
import com.jervisffb.engine.common.reports.ReportLaunchedPlayerGoingOutOfBounds
import com.jervisffb.engine.common.reports.ReportPlayerBounce
import com.jervisffb.engine.common.reports.ReportPlayerLandingInSquare
import com.jervisffb.engine.common.reports.ReportPlayerLandingOnAnotherPlayer
import com.jervisffb.engine.common.reports.ReportSkillUsed
import com.jervisffb.engine.common.reports.ReportStartingLaunchTeamMate
import com.jervisffb.engine.fsm.ActionNode
import com.jervisffb.engine.fsm.ComputationNode
import com.jervisffb.engine.fsm.Node
import com.jervisffb.engine.fsm.ParentNode
import com.jervisffb.engine.fsm.Procedure
import com.jervisffb.engine.fsm.castAction
import com.jervisffb.engine.fsm.castDiceRoll
import com.jervisffb.engine.model.BallState
import com.jervisffb.engine.model.Game
import com.jervisffb.engine.model.Team
import com.jervisffb.engine.model.TurnOver
import com.jervisffb.engine.model.context.LandingRollContext
import com.jervisffb.engine.model.context.MovePlayerIntoSquareContext
import com.jervisffb.engine.model.context.ScoringATouchDownContext
import com.jervisffb.engine.model.context.getContext
import com.jervisffb.engine.model.isSkillAvailable
import com.jervisffb.engine.model.locations.PitchCoordinate
import com.jervisffb.engine.model.modifiers.DiceModifier
import com.jervisffb.engine.rules.DiceRollType
import com.jervisffb.engine.rules.Rules
import com.jervisffb.engine.rules.common.skills.SkillType
import com.jervisffb.engine.rules.common.tables.Range
import com.jervisffb.engine.statistics.probability.observation.ChanceObservationHandler
import com.jervisffb.engine.utils.INVALID_GAME_STATE

/**
 * Resolves targeting, flight and landing for [ThrowTeamMateAction] and
 * [KickTeamMateAction] after a team-mate has been selected.
 *
 * See page 76 in the BB2025 rulebook.
 *
 * Developer's Commentary:
 * BB2025 changed pickup rules, so now only the active player can pick up the
 * ball. This means that if a thrown player lands on the ball, in BB2025
 * it will bounce, where in BB2020 they could attempt to pick it up.
 *
 * In BB2020, there was the concept of Crash Landing, which caused an extra
 * bounce when landing. This concept was reduced in BB2025 to only apply when
 * landing on another player.
 */
object LaunchTeamMateStep: Procedure(), ChanceObservationHandler {
    override val initialNode: Node = DeclareTargetSquare
    override fun onEnterProcedure(state: Game, rules: Rules): Command? = null
    override fun onExitProcedure(state: Game, rules: Rules): Command? = null
    override fun isValid(state: Game, rules: Rules) {
        state.getContext<LaunchTeamMateContext>().let {
            if (it.thrownPlayer == null) INVALID_GAME_STATE("Thrown player is not set: $it")
        }
    }

    object DeclareTargetSquare: ActionNode() {
        override fun actionOwner(state: Game, rules: Rules): Team = state.getContext<LaunchTeamMateContext>().thrower.team
        override fun getAvailableActions(state: Game, rules: Rules): List<GameActionDescriptor> {
            val context = state.getContext<LaunchTeamMateContext>()
            val targetSquares = context.thrower.coordinates.getSurroundingCoordinates(rules, rules.rangeRuler.MAX_DISTANCE)
                .filter {
                    val range = rules.rangeRuler.measure(context.thrower, it)
                    when (range) {
                        Range.PASSING_PLAYER -> false
                        Range.QUICK_PASS -> true
                        Range.SHORT_PASS -> true
                        Range.LONG_PASS,
                        Range.LONG_BOMB,
                        Range.OUT_OF_RANGE -> false
                    }
                }
                .map { TargetSquare.throwTarget(it) }
                .let { SelectPitchLocation(it) }
            return listOf(targetSquares, CancelWhenReady)
        }

        override fun applyAction(action: GameAction, state: Game, rules: Rules): Command {
            return when (action) {
                is Cancel -> ExitProcedure() // Abort the throw
                else -> {
                    castAction<PitchSquareSelected>(action) {
                        val context = state.getContext<LaunchTeamMateContext>()
                        val target = it.coordinate
                        val range = rules.rangeRuler.measure(context.thrower, target)
                        // A missing PA automatically fumbles after resolving Always Hungry.
                        val automaticFumble = (context.thrower.passing == null)
                        compositeCommandOf(
                            ReportStartingLaunchTeamMate(context, target),
                            UpdateContext(context.copy(
                                target = target,
                                range = range,
                                qualityRollResult = if (automaticFumble) LaunchTeamMateResult.FUMBLED else null,
                            )),
                            GotoNode(CheckForAlwaysHungry),
                        )
                    }
                }
            }
        }
    }

    object CheckForAlwaysHungry: ParentNode() {
        override fun skipNodeFor(state: Game, rules: Rules): Node? {
            val context = state.getContext<LaunchTeamMateContext>()
            val hasAlwaysHungry = context.thrower.isSkillAvailable(SkillType.ALWAYS_HUNGRY)
            return when (hasAlwaysHungry) {
                true -> null
                false -> TestForAccuracy
            }
        }
        override fun onEnterNode(state: Game, rules: Rules): Command? {
            val context = state.getContext<LaunchTeamMateContext>()
            val alwaysHungryContext = AlwaysHungryContext(
                thrower = context.thrower,
                thrownPlayer = context.thrownPlayer!!
            )
            return AddContext(alwaysHungryContext)
        }
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = AlwaysHungryStep
        override fun onExitNode(state: Game, rules: Rules): Command {
            val context = state.getContext<AlwaysHungryContext>()
            val throwContext = state.getContext<LaunchTeamMateContext>()
            val isTurnover = state.isTurnOver()
            val isFumbledThrow = (context.isHungry && context.squirmedFree)
            val wasEaten = (context.isHungry && !context.squirmedFree)
            return compositeCommandOf(
                RemoveContext(context),
                when {
                    isFumbledThrow -> compositeCommandOf(
                        UpdateContext(throwContext.copy(
                            qualityRollResult = LaunchTeamMateResult.FUMBLED
                        )),
                        GotoNode(ResolveFumbledLaunch),
                    )
                    wasEaten -> ExitProcedure()
                    isTurnover -> ExitProcedure()
                    else -> GotoNode(TestForAccuracy)
                }
            )
        }
    }


    object TestForAccuracy: ParentNode() {
        override fun skipNodeFor(state: Game, rules: Rules): Node? {
            val context = state.getContext<LaunchTeamMateContext>()
            return when (context.thrower.passing) {
                null -> ResolveFumbledLaunch
                else -> null
            }
        }

        override fun getChildProcedure(state: Game, rules: Rules): Procedure = LaunchTeamMateAccuracyRoll
        override fun onExitNode(state: Game, rules: Rules): Command {
            val context = state.getContext<LaunchTeamMateContext>()
            return compositeCommandOf(
                when (context.mode == LaunchMode.KICK && context.qualityRollResult == LaunchTeamMateResult.FUMBLED) {
                    true -> null
                    false -> ReportLaunchTeamMateQuality(context)
                },
                when (context.qualityRollResult) {
                    LaunchTeamMateResult.SUPERB -> GotoNode(ResolveLaunchOnTarget)
                    LaunchTeamMateResult.SUBPAR -> GotoNode(ResolveLaunchOnTarget)
                    LaunchTeamMateResult.FUMBLED -> GotoNode(ResolveFumbledLaunch)
                    LaunchTeamMateResult.SUCCESSFUL,
                    LaunchTeamMateResult.TERRIBLE,
                    null -> error("Unsupported quality roll result: ${context.qualityRollResult}")
                }
            )
        }
    }

    /**
     * On a successful throw, the player makes it to its target square from where it will scatter.
     */
    object ResolveLaunchOnTarget: ComputationNode() {
        override fun apply(state: Game, rules: Rules): Command {
            val context = state.getContext<LaunchTeamMateContext>()
            return compositeCommandOf(
                SetPlayerLocation(context.thrownPlayer!!, context.target!!, isThrown = true),
                when (context.qualityRollResult == LaunchTeamMateResult.SUPERB) {
                    true -> GotoNode(ChooseToUseBullseye)
                    false -> GotoNode(CheckForSwoop)
                }
            )
        }
    }

    object ChooseToUseBullseye: ActionNode() {
        override fun actionOwner(state: Game, rules: Rules): Team {
            return state.getContext<LaunchTeamMateContext>().thrower.team
        }
        override fun getAvailableActions(state: Game, rules: Rules): List<GameActionDescriptor> {
            val context = state.getContext<LaunchTeamMateContext>()
            val thrower = context.thrower
            val hasSkill = thrower.isSkillAvailable(SkillType.BULLSEYE)
            val isSuperbThrow = (context.qualityRollResult == LaunchTeamMateResult.SUPERB)
            return when (hasSkill && isSuperbThrow) {
                true -> listOf(ConfirmWhenReady, CancelWhenReady)
                else -> listOf(ContinueWhenReady)
            }
        }
        override fun applyAction(action: GameAction, state: Game, rules: Rules): Command {
            val context = state.getContext<LaunchTeamMateContext>()
            val useSkill = (action is Confirm)
            return when (useSkill) {
                true -> {
                    val landsAt = context.target ?: INVALID_GAME_STATE("No target at: $context")
                    val nextNode = getNextNodeWhenLanding(state, landsAt)
                    compositeCommandOf(
                        ReportSkillUsed(context.thrower, SkillType.BULLSEYE),
                        UpdateContext(context.copy(target = landsAt)),
                        GotoNode(nextNode)
                    )
                }
                false -> GotoNode(CheckForSwoop)
            }
        }
    }

    object CheckForSwoop: ParentNode() {
        override fun skipNodeFor(state: Game, rules: Rules): Node? {
            val context = state.getContext<LaunchTeamMateContext>()
            val player = context.thrownPlayer ?: INVALID_GAME_STATE("No thrown player in: $context")
            return when (player.isSkillAvailable(SkillType.SWOOP)) {
                true -> null
                false -> ScatterPlayer
            }
        }
        override fun onEnterNode(state: Game, rules: Rules): Command {
            val throwContext = state.getContext<LaunchTeamMateContext>()
            val player = throwContext.thrownPlayer ?: INVALID_GAME_STATE("Missing thrown player: $throwContext")
            val context = SwoopContext(player)
            return AddContext(context)
        }
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = SwoopStep
        override fun onExitNode(state: Game, rules: Rules): Command {
            val swoopContext = state.getContext<SwoopContext>()
            val swoopUsed = (swoopContext.selectedDirection != null)
            if (!swoopUsed) return compositeCommandOf(
                RemoveContext(swoopContext),
                GotoNode(ScatterPlayer)
            )
            val throwContext = state.getContext<LaunchTeamMateContext>()
            val landsAt = swoopContext.landsAt ?: INVALID_GAME_STATE("No landsAt in: $throwContext")
            val nextNode = getNextNodeWhenLanding(state, landsAt)
            return compositeCommandOf(
                RemoveContext(swoopContext),
                UpdateContext(throwContext.copy(
                    target = landsAt,
                    outOfBoundsAt = swoopContext.outOfBoundsAt
                )),
                SetPlayerLocation(throwContext.thrownPlayer!!, landsAt, isThrown = true),
                GotoNode(nextNode),
            )
        }
    }

    // For Superb and Subpar throws, the player will Scatter(3) before
    // attempting to land.
    object ScatterPlayer: ParentNode() {
        override fun onEnterNode(state: Game, rules: Rules): Command {
            val context = state.getContext<LaunchTeamMateContext>()
            val scatterContext = ScatterRollContext(
                from = context.thrownPlayer!!.coordinates
            )
            return AddContext(scatterContext)
        }
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = ScatterRoll
        override fun onExitNode(state: Game, rules: Rules): Command {
            val scatterContext = state.getContext<ScatterRollContext>()
            val throwContext = state.getContext<LaunchTeamMateContext>()
            val thrownPlayer = throwContext.thrownPlayer!!
            return if (scatterContext.outOfBoundsAt != null) {
                compositeCommandOf(
                    SetPlayerLocation(
                        player = thrownPlayer,
                        location = scatterContext.landsAt!!,
                        isThrown = false,
                    ),
                    UpdateContext(
                        throwContext.copy(
                            target = scatterContext.landsAt,
                            outOfBoundsAt = scatterContext.outOfBoundsAt
                        )
                    ),
                    RemoveContext<ScatterRollContext>(),
                    ReportLaunchedPlayerGoingOutOfBounds(throwContext, scatter = true),
                    GotoNode(ResolveLandingInTheCrowd)
                )
            } else {
                val landsAt = scatterContext.landsAt!!
                compositeCommandOf(
                    SetPlayerLocation(
                        player = thrownPlayer,
                        location = landsAt,
                        isThrown = true,
                    ),
                    UpdateContext(throwContext.copy(target = landsAt)),
                    RemoveContext<ScatterRollContext>(),
                    when {
                        state.pitch[landsAt].isOccupied() -> GotoNode(ResolveLandingInOccupiedSquare)
                        else -> GotoNode(ResolveLandingInEmptySquare)
                    }
                )
            }
        }
    }

    /**
     * If the pass is fumbled, the player will bounce from the thrower's location after
     * which they must attempt to land.
     */
    object ResolveFumbledLaunch: ComputationNode() {
        override fun apply(state: Game, rules: Rules): Command {
            val context = state.getContext<LaunchTeamMateContext>()
            return when (context.mode) {
                LaunchMode.KICK -> GotoNode(ResolveFumbledKick)
                LaunchMode.THROW -> compositeCommandOf(
                    SetPlayerLocation(
                        player = context.thrownPlayer!!,
                        location = context.thrower.coordinates,
                        isThrown = true,
                    ),
                    GotoNode(BouncePlayer)
                )
            }
        }
    }

    // Kick Team-mate skips Armour and injures the player in their original square.
    object ResolveFumbledKick : ParentNode() {
        override fun onEnterNode(state: Game, rules: Rules): Command {
            val context = state.getContext<LaunchTeamMateContext>()
            val player = context.thrownPlayer!!
            return buildCompositeCommand {
                add(ReportLaunchTeamMateQuality(context))
                player.ball?.let { ball ->
                    addAll(
                        SetBallState.bouncing(ball),
                        SetBallLocation(ball, player.coordinates),
                        SetCurrentBall(ball),
                        SetTurnOver(TurnOver.STANDARD),
                    )
                }
                add(AddContext(RiskingInjuryContext(player, mode = RiskingInjuryMode.KICK_TEAM_MATE_FUMBLE)))
            }
        }

        override fun getChildProcedure(state: Game, rules: Rules): Procedure = rules.riskingInjuryRoll

        override fun onExitNode(state: Game, rules: Rules): Command {
            return compositeCommandOf(
                RemoveContext<RiskingInjuryContext>(),
                when (state.currentBallOrNull() != null) {
                    true -> GotoNode(BounceBallAfterFumbledKick)
                    false -> ExitProcedure()
                }
            )
        }
    }

    object BounceBallAfterFumbledKick : ParentNode() {
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = Bounce
        override fun onExitNode(state: Game, rules: Rules): Command {
            return compositeCommandOf(SetCurrentBall(null), ExitProcedure())
        }
    }

    // Resolve a thrown player bouncing from their current location.
    object BouncePlayer: ActionNode() {
        override fun actionOwner(state: Game, rules: Rules): Team = state.getContext<LaunchTeamMateContext>().thrower.team
        override fun getAvailableActions(state: Game, rules: Rules): List<GameActionDescriptor> {
            return listOf(RollDice(Dice.D8, type = DiceRollType.BOUNCE))
        }
        override fun applyAction(action: GameAction, state: Game, rules: Rules): Command {
            return castDiceRoll<D8Result>(action) { bounceRoll ->
                val throwContext = state.getContext<LaunchTeamMateContext>()
                val direction = rules.direction(bounceRoll)
                val chanceObservation = createFinalTableLookupObservation(
                    state = state,
                    team = throwContext.thrower.team,
                    rollType = DiceRollType.BOUNCE,
                    dice = listOf(bounceRoll),
                    favorableOutcomes = 1,
                    possibleOutcomes = D8Result.SIDES,
                )
                val thrownPlayer = throwContext.thrownPlayer!!
                val target = thrownPlayer.coordinates.move(direction, steps = 1)
                val landingNode = getNextNodeWhenLanding(state, target)
                compositeCommandOf(
                    ReportDiceRoll(DiceRollType.BOUNCE, bounceRoll),
                    chanceObservation?.let(::AddChanceObservation),
                    SetPlayerLocation(
                        player = thrownPlayer,
                        location = target,
                        isThrown = true,
                    ),
                    UpdateContext(
                        throwContext.copy(
                            target = target,
                            outOfBoundsAt = if (landingNode == ResolveLandingInTheCrowd) thrownPlayer.coordinates else null
                        )
                    ),
                    if (landingNode == ResolveLandingInTheCrowd) {
                        ReportLaunchedPlayerGoingOutOfBounds(throwContext, scatter = false)
                    } else {
                        ReportPlayerBounce(throwContext, target)

                    },
                    GotoNode(landingNode)
                )
            }
        }
    }

    // Player is attempting to land in a square already containing a player. That player is knocked
    // down. Roll for injury and then bounce the landing player. Note, if the player being knocked down
    // had the ball, it will bounce before the thrown player.
    object ResolveLandingInOccupiedSquare: ParentNode() {
        override fun onEnterNode(state: Game, rules: Rules): Command {
            val throwContext = state.getContext<LaunchTeamMateContext>()
            val playerInSquare = state.pitch[throwContext.target!!].player ?: INVALID_GAME_STATE("No player found in square: ${throwContext.target}")
            val injuryContext = RiskingInjuryContext(
                player = playerInSquare,
                causedBy = throwContext.thrownPlayer,
                mode = RiskingInjuryMode.KNOCKED_DOWN
            )
            return compositeCommandOf(
                ReportPlayerLandingOnAnotherPlayer(throwContext, playerInSquare),
                AddContext(injuryContext),
                UpdateContext(throwContext.copy(fallOverWhenLanding = true))
            )
        }
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = KnockedDown2025
        override fun onExitNode(state: Game, rules: Rules): Command {
            val throwContext = state.getContext<LaunchTeamMateContext>()
            val injuryContext = state.getContext<RiskingInjuryContext>()
            // If the player lands on one of their own team members and knocks them down, it's a turnover per the list
            // of turnovers on page 35 in the BB2025 rulebook. This is a bit tricky to check since a thrown player
            // can knock an already prone player down again.
            val isKnockedDown = injuryContext.isKnockedDown
            val isSameTeam = (injuryContext.player.team == throwContext.thrownPlayer!!.team)
            return compositeCommandOf(
                if (isKnockedDown && isSameTeam) SetTurnOver(TurnOver.STANDARD) else null,
                RemoveContext(injuryContext),
                GotoNode(BouncePlayer)
            )
        }
    }

    // The player went out of bounds during the throw. First roll for their injury,
    // then throw the ball back in (if they had one). This is only a turnover if the
    // player had the ball.
    object ResolveLandingInTheCrowd: ParentNode() {
        override fun onEnterNode(state: Game, rules: Rules): Command {
            val context = state.getContext<LaunchTeamMateContext>()
            val thrownPlayer = context.thrownPlayer!!
            val injuryContext = RiskingInjuryContext(thrownPlayer, mode = RiskingInjuryMode.PUSHED_INTO_CROWD)
            return buildCompositeCommand {
                // According to the list of Turnovers on page 35 in the BB2025 rulebook, it is a turnover
                // if a player on the active team is forced to move off the pitch for any reason.
                addAll(
                    SetTurnOver(TurnOver.STANDARD),
                    SetPlayerLocation(thrownPlayer, thrownPlayer.coordinates, isThrown = false)
                )
                if (thrownPlayer.hasBall()) {
                    // Lose the ball before rolling for injury, so the ball doesn't end up in the Dogout.
                    addAll(
                        SetBallLocation(thrownPlayer.ball!!, context.target!!),
                        SetBallState.outOfBounds(thrownPlayer.ball!!, context.outOfBoundsAt!!),
                        SetTurnOver(TurnOver.STANDARD)
                    )
                }
                add(AddContext(injuryContext))
            }
        }
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = rules.riskingInjuryRoll
        override fun onExitNode(state: Game, rules: Rules): Command {
            val throwContext = state.getContext<LaunchTeamMateContext>()
            return compositeCommandOf(
                RemoveContext<RiskingInjuryContext>(),
                if (throwContext.outOfBoundsAt != null && state.balls.any { it.outOfBoundsAt != null }) {
                    GotoNode(ThrowBallBackIn)
                } else {
                    ExitProcedure()
                }
            )
        }
    }

    // If the thrown player landed in the crowd holding the ball, the ball is thrown back in,
    // and the action ends with a turnover (this was already set when the player rolled for
    // injury).
    object ThrowBallBackIn: ParentNode() {
        override fun onEnterNode(state: Game, rules: Rules): Command {
            val ball = state.balls.single { it.outOfBoundsAt != null }
            val context = ThrowInContext(ball, ball.outOfBoundsAt!!)
            return compositeCommandOf(
                SetCurrentBall(ball),
                AddContext(context)
            )
        }
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = ThrowIn
        override fun onExitNode(state: Game, rules: Rules): Command {
            return compositeCommandOf(
                RemoveContext<ThrowInContext>(),
                SetCurrentBall(null),
                ExitProcedure()
            )
        }
    }

    // Player is attempting to land in an empty square on the pitch.
    // A player that is crash landing has already bounced when reaching this node.
    object ResolveLandingInEmptySquare: ParentNode() {
        override fun skipNodeFor(state: Game, rules: Rules): Node? {
            val context = state.getContext<LaunchTeamMateContext>()
            return when {
                context.fallOverWhenLanding -> ResolveLandingPlayerFallingOver
                context.willCrashLand -> ResolveLandingPlayerFallingOver
                context.knockedDownWhenLanding -> INVALID_GAME_STATE("A thrown player landing should not be Knocked Down")
                else -> null
            }
        }
        override fun onEnterNode(state: Game, rules: Rules): Command {
            // Determine target and modifiers for the Landing roll
            val context = state.getContext<LaunchTeamMateContext>()
            val thrownPlayer = context.thrownPlayer ?: INVALID_GAME_STATE("Could not find the thrown player: $context")
            val diceRollTarget = thrownPlayer.agility
            val modifiers = mutableListOf<DiceModifier>()

            // Add modifier depending on the quality of the throw
            val qualityModifier = when (context.qualityRollResult) {
                LaunchTeamMateResult.SUPERB -> LandingModifier.SUPERB
                LaunchTeamMateResult.SUBPAR -> LandingModifier.SUBPAR
                LaunchTeamMateResult.FUMBLED -> LandingModifier.FUMBLED
                else -> INVALID_GAME_STATE("Unsupported quality roll value: $context")
            }
            modifiers.add(qualityModifier)

            // Add marked modifiers for the square
            rules.addMarkedModifiers(
                state,
                thrownPlayer.team,
                thrownPlayer.coordinates,
                modifiers,
                LandingModifier.MARKED
            )
            return compositeCommandOf(
                SetPlayerLocation(thrownPlayer, thrownPlayer.coordinates, isThrown = false),
                AddContext(LandingRollContext(thrownPlayer, diceRollTarget, modifiers))
            )
        }
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = LandingRoll
        override fun onExitNode(state: Game, rules: Rules): Command {
            val throwContext = state.getContext<LaunchTeamMateContext>()
            val rollContext = state.getContext<LandingRollContext>()
            val successfulLanding = rollContext.isSuccess
            // If the player successfully landed. One of 3 things will happen:
            // 1. They landed successfully on an empty square. The action is over.
            // 2. They landed successfully on a square with a ball. They must attempt to pick it up.
            // 3. They landed unsuccessfully on the square. They will Fall Over and the ball will bounce.
            //    If there are multiple balls in play, the ball held by the player is bounced first.
            return compositeCommandOf(
                RemoveContext(rollContext),
                ReportPlayerLandingInSquare(throwContext, rollContext),
                when (successfulLanding) {
                    true -> GotoNode(LandSuccessfullyInSquare)
                    false -> GotoNode(ResolveLandingPlayerFallingOver)
                }
            )
        }
    }

    object LandSuccessfullyInSquare: ParentNode() {
        override fun onEnterNode(state: Game, rules: Rules): Command {
            val context = state.getContext<LaunchTeamMateContext>()
            val player = context.thrownPlayer ?: INVALID_GAME_STATE("Could not find thrown player: $context")
            val target = context.target ?: INVALID_GAME_STATE("Could not find target location: $context")
            return AddContext(MovePlayerIntoSquareContext(player, target))
        }
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = rules.movePlayerIntoSquare
        override fun onExitNode(state: Game, rules: Rules): Command {
            val context = state.getContext<LaunchTeamMateContext>()
            val player = context.thrownPlayer ?: INVALID_GAME_STATE("Could not find thrown player: $context")
            val playerHasBall = player.hasBall()
            // Can only be true if the moving player isn't holding a ball
            val ballInSquare = state.pitch[player.coordinates].balls.isNotEmpty()
            val isTurnOver = state.isTurnOver()
            // At this stage, a ball might have bounced and been caught for a touchdown; in that
            // case, the landing player is not the one who gets the touchdown.
            return buildCompositeCommand {
                add(RemoveContext<MovePlayerIntoSquareContext>())
                val nextCommand = when {
                    playerHasBall && !isTurnOver -> GotoNode(CheckForScoring)
                    playerHasBall && isTurnOver -> ExitProcedure()
                    !playerHasBall && isTurnOver -> ExitProcedure()
                    !playerHasBall && ballInSquare -> {
                        // Ball in square always bounce when landing
                        val ball = state.balls.first { it.state == BallState.ON_GROUND && it.coordinates == context.target }
                        compositeCommandOf(
                            SetBallState.bouncing(ball),
                            GotoNode(BounceBallOnLandingSquare)
                        )
                    }
                    !playerHasBall && !ballInSquare -> ExitProcedure()
                    else -> INVALID_GAME_STATE("Invalid state for landing player: hasBall[$playerHasBall], ballInSquare[$ballInSquare], turnOver[$isTurnOver]")
                }
                add(nextCommand)
            }
        }
    }

    object BounceBallOnLandingSquare: ParentNode() {
        override fun onEnterNode(state: Game, rules: Rules): Command {
            val ball = state.balls.first { it.state == BallState.BOUNCING }
            return SetCurrentBall(ball)
        }
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = Bounce
        override fun onExitNode(state: Game, rules: Rules): Command {
            // All outcomes are determined inside Bounce, so just exit here.
            return compositeCommandOf(
                SetCurrentBall(null),
                ExitProcedure()
            )
        }
    }

    object ResolveLandingPlayerFallingOver: ParentNode() {
        override fun onEnterNode(state: Game, rules: Rules): Command {
            val throwContext = state.getContext<LaunchTeamMateContext>()
            val thrownPlayer = throwContext.thrownPlayer ?: INVALID_GAME_STATE("Could not find thrown player: $throwContext")
            return compositeCommandOf(
                // A crash landing can skip the Landing roll that normally
                // places the player on the pitch, so always place them here.
                when (thrownPlayer.isBeingThrown) {
                    true -> SetPlayerLocation(thrownPlayer, thrownPlayer.coordinates)
                    false -> null
                },
                state.balls.firstOrNull { it.state == BallState.ON_GROUND && it.coordinates == throwContext.target }?.let {
                    SetBallState.bouncing(it)
                },
                AddContext(RiskingInjuryContext(thrownPlayer, mode = RiskingInjuryMode.BAD_LANDING))
            )
        }
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = FallingOver2025
        override fun onExitNode(state: Game, rules: Rules): Command {
            return exitPlayingGoingDownNode(state)
        }
    }

    object CheckForScoring : ParentNode() {
        override fun onEnterNode(state: Game, rules: Rules): Command {
            val context = state.getContext<LaunchTeamMateContext>()
            return AddContext(ScoringATouchDownContext(context.thrownPlayer!!))
        }
        override fun getChildProcedure(state: Game, rules: Rules): Procedure = ScoringATouchdown
        override fun onExitNode(state: Game, rules: Rules): Command {
            return compositeCommandOf(
                RemoveContext<ScoringATouchDownContext>(),
                ExitProcedure()
            )
        }
    }

    private fun exitPlayingGoingDownNode(state: Game): Command {
        // If there was a ball in the square the player fell over in, it will now bounce;
        // otherwise there is nothing to do. Note, if the player was holding a ball, it
        // will already have bounced. so this only happens for a ball laying on the ground.
        val ball = state.balls.firstOrNull { it.state == BallState.BOUNCING }
        return buildCompositeCommand {
            add(RemoveContext<RiskingInjuryContext>())
            if (ball != null) {
                addAll(
                    SetBallState.bouncing(ball),
                    GotoNode(BounceBallOnLandingSquare)
                )
            } else {
                add(ExitProcedure())
            }
        }
    }

    // -- HELPER METHODS --
    fun getNextNodeWhenLanding(state: Game, landsAt: PitchCoordinate): Node {
        val rules = state.rules
        return when {
            landsAt.isOutOfBounds(rules) -> ResolveLandingInTheCrowd
            landsAt.isOnPitch(rules) && !state.pitch[landsAt].isOccupied() -> ResolveLandingInEmptySquare
            landsAt.isOnPitch(rules) && state.pitch[landsAt].isOccupied() -> ResolveLandingInOccupiedSquare
            else -> error("Could not determine landing type at: $landsAt")
        }
    }
}
