package com.jervisffb.ui.game.animations

import com.jervisffb.engine.GameEngineController
import com.jervisffb.engine.actions.D3Result
import com.jervisffb.engine.actions.D6Result
import com.jervisffb.engine.actions.DiceRollResults
import com.jervisffb.engine.actions.GameAction
import com.jervisffb.engine.actions.Undo
import com.jervisffb.engine.actions.safeDiceRollCast
import com.jervisffb.engine.bb2020.procedures.Bounce
import com.jervisffb.engine.bb2020.tables.KickOffEventResult2020
import com.jervisffb.engine.bb2025.context.BallAndChainContext
import com.jervisffb.engine.bb2025.procedures.BounceBall
import com.jervisffb.engine.bb2025.procedures.TheKickOffEvent2025
import com.jervisffb.engine.bb2025.procedures.actions.ballandchain.BallAndChainDirectionRoll
import com.jervisffb.engine.bb2025.tables.KickOffEventResult2025
import com.jervisffb.engine.common.procedures.Catch
import com.jervisffb.engine.common.procedures.CatchRoll
import com.jervisffb.engine.common.procedures.FanFactorRolls
import com.jervisffb.engine.common.procedures.PreGame
import com.jervisffb.engine.common.procedures.ResolveBouncingBallLanding
import com.jervisffb.engine.common.procedures.ScatterRoll
import com.jervisffb.engine.common.procedures.TheKickOffEvent
import com.jervisffb.engine.common.procedures.WeatherRoll
import com.jervisffb.engine.common.procedures.actions.move.ScoringATouchdown
import com.jervisffb.engine.common.procedures.tables.kickoff.ChangingWeather
import com.jervisffb.engine.common.tables.KickOffEventResultCommon
import com.jervisffb.engine.model.Game
import com.jervisffb.engine.model.context.ScoringATouchDownContext
import com.jervisffb.engine.model.context.getContextOrNull
import com.jervisffb.engine.model.isOnHomeTeam
import com.jervisffb.engine.model.locations.OnPitchLocation
import com.jervisffb.engine.model.locations.PitchCoordinate
import com.jervisffb.engine.rules.Rules
import com.jervisffb.engine.rules.bb2020.procedures.TheKickOffEvent2020
import com.jervisffb.engine.rules.common.tables.Weather
import com.jervisffb.shared.generated.resources.Res
import com.jervisffb.shared.generated.resources.icons_animation_kickoff_kick_off_blitz
import com.jervisffb.shared.generated.resources.icons_animation_kickoff_kick_off_blizzard
import com.jervisffb.shared.generated.resources.icons_animation_kickoff_kick_off_brilliant_coaching
import com.jervisffb.shared.generated.resources.icons_animation_kickoff_kick_off_cheering_fans
import com.jervisffb.shared.generated.resources.icons_animation_kickoff_kick_off_dodgy_snack
import com.jervisffb.shared.generated.resources.icons_animation_kickoff_kick_off_get_the_ref
import com.jervisffb.shared.generated.resources.icons_animation_kickoff_kick_off_high_kick
import com.jervisffb.shared.generated.resources.icons_animation_kickoff_kick_off_nice
import com.jervisffb.shared.generated.resources.icons_animation_kickoff_kick_off_officious_ref
import com.jervisffb.shared.generated.resources.icons_animation_kickoff_kick_off_pitch_invasion
import com.jervisffb.shared.generated.resources.icons_animation_kickoff_kick_off_pouring_rain
import com.jervisffb.shared.generated.resources.icons_animation_kickoff_kick_off_quick_snap
import com.jervisffb.shared.generated.resources.icons_animation_kickoff_kick_off_solid_defence
import com.jervisffb.shared.generated.resources.icons_animation_kickoff_kick_off_sweltering_heat
import com.jervisffb.shared.generated.resources.icons_animation_kickoff_kick_off_timeout
import com.jervisffb.shared.generated.resources.icons_animation_kickoff_kick_off_very_sunny
import com.jervisffb.ui.game.UiGameController

/**
 * Class responsible for detecting if an animation should be run, and which one.
 * There are 3 places an animation can run:
 *
 * 1. At the beginning of the loop, but before the UI is updated.
 * 2. After the UI is updated, but before action decorators are used.
 * 3. After an action has been selected, but before it is applied to the model.
 */
object AnimationFactory {

    // Gravity constant used for animations
    const val GRAVITY = 9.81f

    /**
     * Return animation being run at the beginning of a frame, before the
     * UI has updated to the latest state.
     */
    fun getPreUpdateAnimation(state: Game): JervisAnimation? {
        return null
    }

    /**
     * Return animation being run after the UI has been updated to the latest state,
     * but before action decorators are used.
     */
    fun getFrameAnimation(controller: UiGameController, state: Game, rules: Rules): JervisAnimation? {
        val state = state
        val stack = state.stack

        // Animate kick-off
        // We want to animate the kick-off (ball flying) after the kick-off event has been resolved.
        // This event is a bit complicated to track as we don't fully know what happens during the KickOff Event
        val firstCatch = (
            stack.singleCurrentNode(CatchRoll.RollDie)
                && !stack.containsNode(ResolveBouncingBallLanding.ResolveCatch)
                && !stack.containsNode(Catch.CatchFailed)
        )
        val firstBounce = when (stack.currentNode()) {
            Bounce.RollDirection -> true
            ScatterRoll.RollDice -> stack.containsNode(BounceBall.ScatterBall)
            else -> false
        } && !stack.containsNode(ResolveBouncingBallLanding.ResolveBounce) && !stack.containsNode(Catch.CatchFailed)
        val isResolvingLanding = stack.containsNode(TheKickOffEvent.ResolveBallLanding)
        val touchBack = (stack.currentNode() == TheKickOffEvent2020.TouchBack) || (stack.currentNode() == TheKickOffEvent2025.TouchBack)
        if (
            (firstCatch && !firstBounce && isResolvingLanding)
            || (!firstCatch && firstBounce && isResolvingLanding)
            || touchBack
        ) {
            // Find a location to kick from. Normally that is the kicking player, but there are two edge cases:
            // 1) In the case of a Pitch Invasion or a Blitz.
            // 2) If the team started with 0 players on the pitch.
            //
            // For these (for now), we just decide to animate the ball from the center of the end-zone, but maybe
            // some other solution would be funnier/better?
            val from = when (val kickerLocation = state.kickingPlayer?.location) {
                is OnPitchLocation -> kickerLocation
                else -> {
                    if (state.kickingPlayer!!.isOnHomeTeam()) {
                        val x = 0
                        val y = state.rules.pitchHeight / 2
                        PitchCoordinate(x, y)
                    } else {
                        val x = state.rules.pitchWidth - 1
                        val y = state.rules.pitchHeight / 2
                        PitchCoordinate(x, y)
                    }
                }
            }
            var to = state.singleBall().coordinates
            val outOfBounds = false
            if (to.isOutOfBounds(rules)) {
                to = state.singleBall().outOfBoundsAt!!
            }
            return PassAnimation(controller, from, to, outOfBounds)
        }

        // Animate confetti cannon on touchdown
        if (stack.singleCurrentNode(ScoringATouchdown.InformOfTouchdown)) {
            val context = state.getContextOrNull<ScoringATouchDownContext>()
            if (context?.isTouchdownScored == true) {
                return ConfettiAnimation(uiController = controller, rules = rules, homeTeamScored = context.player.isOnHomeTeam())
            }
        }

        return null
    }

    /**
     * Returns animation being run after an action has been selected, but
     * before it is being sent to the [GameEngineController].
     */
    fun getPostActionAnimation(uiController: UiGameController, state: Game, action: GameAction): JervisAnimation? {
        if (action == Undo) return null
        val currentNode = state.currentProcedureState()?.currentNode()

        if (currentNode == BallAndChainDirectionRoll.RollDie || currentNode == BallAndChainDirectionRoll.ReRollDie) {
            val context = state.getContextOrNull<BallAndChainContext>() ?: return null
            val direction = state.rules.throwIn(context.orientation, action.safeDiceRollCast<D3Result>())
            val destination = context.origin.move(direction, 1)
            return DirectionSelectedAnimation(
                uiController = uiController,
                coordinate = destination.takeIf { it.isOnPitch(state.rules) } ?: context.origin,
                direction = direction,
                previousCoordinate = context.destination?.let { it.takeIf { it.isOnPitch(state.rules) } ?: context.origin },
            )
        }

        // Animate KickOff Event Result
        // Right now we just "guess" that the rules do the same table lookup.
        // This is pretty annoying, but there is no stable place we can check after
        // executing the event (and some events are just pure computation nodes).
        // We could also introduce a "Confirm"-node in the Engine, but doing that solely
        // to support animations is also annoying.
        if (currentNode == TheKickOffEvent.RollForKickOffEvent) {
            val roll = (action as DiceRollResults).rolls.map { it as D6Result }
            val result = state.rules.kickOffEventTable.roll(roll.first(), roll.last())
            val image = when (result) {
                is KickOffEventResultCommon -> {
                    when (result) {
                        KickOffEventResultCommon.BRILLIANT_COACHING ->  Res.drawable.icons_animation_kickoff_kick_off_brilliant_coaching
                        KickOffEventResultCommon.CHANGING_WEATHER -> null
                        KickOffEventResultCommon.GET_THE_REF -> Res.drawable.icons_animation_kickoff_kick_off_get_the_ref
                        KickOffEventResultCommon.HIGH_KICK -> Res.drawable.icons_animation_kickoff_kick_off_high_kick
                        KickOffEventResultCommon.OFFICIOUS_REF -> Res.drawable.icons_animation_kickoff_kick_off_officious_ref
                        KickOffEventResultCommon.PITCH_INVASION -> Res.drawable.icons_animation_kickoff_kick_off_pitch_invasion
                        KickOffEventResultCommon.QUICK_SNAP -> Res.drawable.icons_animation_kickoff_kick_off_quick_snap
                        KickOffEventResultCommon.SOLID_DEFENSE -> Res.drawable.icons_animation_kickoff_kick_off_solid_defence
                        KickOffEventResultCommon.TIME_OUT -> Res.drawable.icons_animation_kickoff_kick_off_timeout
                    }
                }
                is KickOffEventResult2020 -> {
                    when (result) {
                        KickOffEventResult2020.BLITZ -> Res.drawable.icons_animation_kickoff_kick_off_blitz
                        KickOffEventResult2020.CHEERING_FANS -> Res.drawable.icons_animation_kickoff_kick_off_cheering_fans
                        KickOffEventResult2020.DODGY_SNACK -> Res.drawable.icons_animation_kickoff_kick_off_dodgy_snack
                    }
                }
                is KickOffEventResult2025 -> {
                    when (result) {
                        KickOffEventResult2025.ALERT_DEFENSE -> Res.drawable.icons_animation_kickoff_kick_off_solid_defence // TODO: Fix this
                        KickOffEventResult2025.CHARGE -> Res.drawable.icons_animation_kickoff_kick_off_blitz
                        KickOffEventResult2025.CHEERING_FANS -> Res.drawable.icons_animation_kickoff_kick_off_brilliant_coaching
                        KickOffEventResult2025.DODGY_SNACK -> Res.drawable.icons_animation_kickoff_kick_off_dodgy_snack
                    }
                }
                else -> error("Unsupport kick-off event: $result")
            }
            return if (image != null) {
                KickOffEventAnimation(uiController, image)
            } else {
                null
            }
        }

        // Weather changes due to Changing Weather kickoff event is reported as the final weather result
        val originalWeatherRoll = (currentNode == WeatherRoll.RollWeatherDice && state.stack.get(-1).currentNode() == PreGame.TheWeather)
        val kickoffEventWeatherChange = (currentNode == WeatherRoll.RollWeatherDice && state.stack.get(-1).currentNode() == ChangingWeather.ChangeWeather)
        if (originalWeatherRoll || kickoffEventWeatherChange) {
            val roll = (action as DiceRollResults).rolls.map { it as D6Result }
            val result: Weather = state.rules.weatherTable.roll(roll.first(), roll.last())
            val weatherImage = when (result) {
                Weather.SWELTERING_HEAT -> Res.drawable.icons_animation_kickoff_kick_off_sweltering_heat
                Weather.VERY_SUNNY -> Res.drawable.icons_animation_kickoff_kick_off_very_sunny
                Weather.PERFECT_CONDITIONS -> Res.drawable.icons_animation_kickoff_kick_off_nice
                Weather.POURING_RAIN -> Res.drawable.icons_animation_kickoff_kick_off_pouring_rain
                Weather.BLIZZARD -> Res.drawable.icons_animation_kickoff_kick_off_blizzard
            }
            return KickOffEventAnimation(uiController, weatherImage)
        }

        if (currentNode == FanFactorRolls.SetFanFactorForAwayTeam) {
            val awayFanFactor = when (action) {
                is D3Result -> action.value
                is DiceRollResults -> (action.rolls.first() as D3Result).value
                else -> error("Unsupported action: $action")
            }

            return FanFactorResultAnimation(
                uiController = uiController,
                homeFairWeatherRoll = state.homeTeam.fairWeatherFans,
                awayFairWeatherRoll = awayFanFactor,
                homeTeam = state.homeTeam,
                awayTeam = state.awayTeam
            )
        }

        return null
    }
}
