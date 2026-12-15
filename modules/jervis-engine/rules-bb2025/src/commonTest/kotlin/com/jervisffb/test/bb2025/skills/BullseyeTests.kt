package com.jervisffb.test.bb2025.skills

import com.jervisffb.engine.actions.Cancel
import com.jervisffb.engine.actions.Confirm
import com.jervisffb.engine.actions.DiceRollResults
import com.jervisffb.engine.actions.PitchSquareSelected
import com.jervisffb.engine.actions.PlayerSelected
import com.jervisffb.engine.actions.SelectRerollOption
import com.jervisffb.engine.bb2025.procedures.actions.launchteammate.LaunchTeamMateStep
import com.jervisffb.engine.bb2025.skills.Bullseye
import com.jervisffb.engine.bb2025.skills.Pro
import com.jervisffb.engine.common.context.LaunchTeamMateContext
import com.jervisffb.engine.common.context.ScatterRollContext
import com.jervisffb.engine.common.procedures.ScatterRoll
import com.jervisffb.engine.common.procedures.actions.launchteammate.LaunchTeamMateResult
import com.jervisffb.engine.ext.d6
import com.jervisffb.engine.ext.d8
import com.jervisffb.engine.ext.playerId
import com.jervisffb.engine.model.BallState
import com.jervisffb.engine.model.context.getContext
import com.jervisffb.engine.model.getSkill
import com.jervisffb.engine.rules.DiceRollType
import com.jervisffb.engine.rules.common.actions.PlayerStandardActionType
import com.jervisffb.engine.rules.common.skills.SkillType
import com.jervisffb.engine.statistics.probability.event.OutcomeRatio
import com.jervisffb.engine.statistics.probability.observation.ChanceObservation
import com.jervisffb.test.JervisGameBB2025Test
import com.jervisffb.test.activatePlayer
import com.jervisffb.test.dodge
import com.jervisffb.test.ext.rollForward
import com.jervisffb.test.landingRoll
import com.jervisffb.test.moveTo
import com.jervisffb.test.qualityRoll
import com.jervisffb.test.scatter
import com.jervisffb.test.useBullseye
import com.jervisffb.test.utils.assertCoordinates
import com.jervisffb.test.utils.assertProne
import com.jervisffb.test.utils.assertStanding
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Class testing usage of the [Bullseye] skill.
 */
class BullseyeTests: JervisGameBB2025Test() {

    @BeforeTest
    override fun setUp() {
        setupAndStartThrowTeamMateGame(collectMetadata = true)
    }

    @Test
    fun superbThrowCanUseBullseye() {
        val thrower = awayTeam["A1".playerId].apply {
            addSkill(SkillType.BULLSEYE)
        }
        val thrownPlayer = awayTeam["A13".playerId]
        controller.rollForward(
            *activatePlayer(thrower, PlayerStandardActionType.THROW_TEAM_MATE),
            *moveTo(14, 4),
            *dodge(),
            PlayerSelected(thrownPlayer),
            PitchSquareSelected(11, 4), // Quick Pass - No modifiers
            *qualityRoll(5.d6),
        )
        assertEquals(LaunchTeamMateStep.ChooseToUseBullseye, controller.currentNode())
        controller.rollForward(
            useBullseye(true),
            *scatter(4.d8),
            rerollDirection(false),
            *scatter(4.d8),
            rerollDirection(false),
            *landingRoll(6.d6)
        )
        thrownPlayer.assertStanding()
        thrownPlayer.assertCoordinates(9, 4)
    }

    @Test
    fun superbThrowCanChooseNotToUseBullseye() {
        val thrower = awayTeam["A1".playerId].apply {
            addSkill(SkillType.BULLSEYE)
        }
        val thrownPlayer = awayTeam["A13".playerId]
        controller.rollForward(
            *activatePlayer(thrower, PlayerStandardActionType.THROW_TEAM_MATE),
            *moveTo(14, 4),
            *dodge(),
            PlayerSelected(thrownPlayer),
            PitchSquareSelected(11, 4), // Quick Pass - No modifiers
            *qualityRoll(5.d6),
            useBullseye(false), // Scatter (3)
            *scatter(4.d8),
            rerollDirection(false),
            *scatter(4.d8),
            rerollDirection(false),
            *scatter(4.d8),
            rerollDirection(false),
            *landingRoll(6.d6)
        )
        thrownPlayer.assertStanding()
        thrownPlayer.assertCoordinates(8, 4)
    }

    @Test
    fun subparThrowCanRerollScatterDice() {
        val thrower = awayTeam["A1".playerId].apply {
            addSkill(SkillType.BULLSEYE)
        }
        val bullseyeSkill = thrower.getSkill<Bullseye>()
        val thrownPlayer = awayTeam["A13".playerId]
        controller.rollForward(
            *activatePlayer(thrower, PlayerStandardActionType.THROW_TEAM_MATE),
            *moveTo(14, 4),
            *dodge(),
            PlayerSelected(thrownPlayer),
            PitchSquareSelected(8, 4), // Short Pass
            *qualityRoll(4.d6)
        )
        assertEquals(LaunchTeamMateResult.SUBPAR, state.getContext<LaunchTeamMateContext>().qualityRollResult)
        // Bullseye can only reduce the Scatter on a Superb Throw, so the Coach is not asked
        assertEquals(ScatterRoll.RollDice, controller.currentNode())
        controller.rollForward(
            *scatter(4.d8),
            rerollDirection(false),
            *scatter(4.d8),
        )
        val pending = state.getContext<ScatterRollContext>().pendingRoll!!
        controller.rollForward(
            rerollDirection(true),
            7.d8
        )
        val (kept, rerolled) = state.getContext<ScatterRollContext>().scatterRoll
        assertNull(kept.rerollSource)
        assertNotEquals(kept.id, rerolled.id)
        assertEquals(pending.id, rerolled.id)
        assertEquals(4.d8, rerolled.originalRoll)
        assertNull(pending.rerolledResult)
        assertEquals(7.d8, rerolled.rerolledResult)
        assertEquals(7.d8, rerolled.result)
        assertSame(bullseyeSkill, state.getRerollSourceById(rerolled.rerollSource!!))
        assertTrue(bullseyeSkill.rerollUsed)
        controller.rollForward(
            *scatter(4.d8),
            *landingRoll(6.d6)
        )
        thrownPlayer.assertStanding()
        thrownPlayer.assertCoordinates(6, 5)
        assertFalse(bullseyeSkill.rerollUsed)
    }

    @Test
    fun superbThrowCanRerollBeforeMovingOutOfBounds() {
        val thrower = awayTeam["A1".playerId]
        thrower.addSkill(SkillType.BULLSEYE)
        val thrownPlayer = awayTeam["A13".playerId]
        controller.rollForward(
            *activatePlayer(thrower, PlayerStandardActionType.THROW_TEAM_MATE),
            *moveTo(14, 4),
            *dodge(),
            PlayerSelected(thrownPlayer),
            PitchSquareSelected(11, 0),
            *qualityRoll(6.d6),
            useBullseye(true),
            *scatter(2.d8), // The first direction would send the player into the crowd.
        )
        assertEquals(ScatterRoll.ChooseReroll, controller.currentNode())
        thrownPlayer.assertCoordinates(11, 0)
        controller.rollForward(
            rerollDirection(true),
            7.d8
        )
        assertEquals(ScatterRoll.RollDice, controller.currentNode())
        thrownPlayer.assertCoordinates(11, 1)
        controller.rollForward(*scatter(2.d8), *landingRoll(6.d6))

        thrownPlayer.assertStanding()
        thrownPlayer.assertCoordinates(11, 0)
        val scatterObservations = controller.statistics!!.diceProbabilities.observations
            .filterIsInstance<ChanceObservation.DiceRoll>()
            .filter { it.rollType == DiceRollType.SCATTER }
        assertEquals(
            List(3) { OutcomeRatio(1, 8) },
            scatterObservations.map { it.outcome?.successProbability },
        )
    }

    @Test
    fun teamRerollAndProCannotRerollScatter() {
        val thrower = awayTeam["A1".playerId]
        thrower.addSkill(SkillType.BULLSEYE)
        thrower.addSkill(SkillType.PRO)
        controller.rollForward(
            *activatePlayer(thrower, PlayerStandardActionType.THROW_TEAM_MATE),
            *moveTo(14, 4),
            *dodge(),
            PlayerSelected(awayTeam["A13".playerId]),
            PitchSquareSelected(8, 4), // Short Pass
            *qualityRoll(4.d6),
            *scatter(4.d8),
        )
        // Only the Bullseye re-roll is offered for the Scatter.
        assertEquals(ScatterRoll.ChooseReroll, controller.currentNode())
        assertNull(controller.getAvailableActions().getOrNull<SelectRerollOption>())
        controller.rollForward(
            rerollDirection(true),
            7.d8,
            *scatter(4.d8),
        )
        // Bullseye is used once per Scatter. Team Re-rolls and Pro cannot
        // re-roll the remaining Scatter dice.
        assertEquals(ScatterRoll.RollDice, controller.currentNode())
        assertEquals(4, awayTeam.availableRerollCount)
        assertFalse(thrower.getSkill<Pro>().rerollUsed)
    }

    @Test
    fun fumbledThrowBouncesImmediately() {
        val thrower = awayTeam["A1".playerId]
        thrower.addSkill(SkillType.BULLSEYE)
        val thrownPlayer = awayTeam["A13".playerId]
        controller.rollForward(
            *activatePlayer(thrower, PlayerStandardActionType.THROW_TEAM_MATE),
            *moveTo(14, 4),
            *dodge(),
            PlayerSelected(thrownPlayer),
            PitchSquareSelected(11, 4),
            *qualityRoll(1.d6),
            7.d8, // Bounce from the thrower's square.
            *landingRoll(6.d6),
        )

        thrownPlayer.assertStanding()
        thrownPlayer.assertCoordinates(14, 5)
    }

    @Test
    fun landOnBall() {
        val thrower = awayTeam["A1".playerId]
        thrower.addSkill(SkillType.BULLSEYE)
        val thrownPlayer = awayTeam["A13".playerId]
        controller.rollForward(
            *activatePlayer(thrower, PlayerStandardActionType.THROW_TEAM_MATE),
            *moveTo(14, 4),
            *dodge(),
            PlayerSelected(thrownPlayer),
            PitchSquareSelected(15, 5),
            *qualityRoll(6.d6),
            useBullseye(true),
            *scatter(4.d8),
            rerollDirection(false),
            *scatter(5.d8),
            rerollDirection(false),
            *landingRoll(6.d6),
            7.d8
        )
        thrownPlayer.assertStanding()
        thrownPlayer.assertCoordinates(15, 5)
        val ball = state.singleBall()
        ball.assertCoordinates(15, 6)
        assertEquals(BallState.ON_GROUND, ball.state)
    }

    @Test
    fun landOnOpponentTeamMember() {
        val thrower = awayTeam["A1".playerId]
        thrower.addSkill(SkillType.BULLSEYE)
        val thrownPlayer = awayTeam["A13".playerId]
        controller.rollForward(
            *activatePlayer(thrower, PlayerStandardActionType.THROW_TEAM_MATE),
            *moveTo(14, 4),
            *dodge(),
            PlayerSelected(thrownPlayer),
            PitchSquareSelected(12, 5),
            *qualityRoll(6.d6),
            useBullseye(true),
            *scatter(4.d8),
            rerollDirection(false),
            *scatter(5.d8),
            rerollDirection(false),
            DiceRollResults(1.d6, 1.d6), // AV Roll for player
            1.d8, // Bounce player
            DiceRollResults(1.d6, 1.d6), // AV Roll for thrown player
        )
        assertNull(state.activePlayer)
        thrownPlayer.assertCoordinates(11, 4)
        thrownPlayer.assertProne()
        homeTeam["H1".playerId].assertCoordinates(12, 5)
        homeTeam["H1".playerId].assertProne()
        assertEquals(awayTeam, state.activeTeam)
    }

    @Test
    fun landOnOwnTeamMember() {
        val thrower = awayTeam["A1".playerId]
        thrower.addSkill(SkillType.BULLSEYE)
        val thrownPlayer = awayTeam["A13".playerId]
        controller.rollForward(
            *activatePlayer(thrower, PlayerStandardActionType.THROW_TEAM_MATE),
            *moveTo(14, 4),
            *dodge(),
            PlayerSelected(thrownPlayer),
            PitchSquareSelected(13, 6),
            *qualityRoll(6.d6),
            useBullseye(true),
            *scatter(4.d8),
            rerollDirection(false),
            *scatter(5.d8),
            rerollDirection(false),
            DiceRollResults(1.d6, 1.d6), // AV Roll for player
            5.d8, // Bounce player
            DiceRollResults(1.d6, 1.d6), // AV Roll for thrown player
        )
        assertNull(state.activePlayer)
        thrownPlayer.assertCoordinates(14, 6)
        thrownPlayer.assertProne()
        awayTeam["A2".playerId].assertCoordinates(13, 6)
        awayTeam["A2".playerId].assertProne()
        assertEquals(homeTeam, state.activeTeam)
    }

    private fun rerollDirection(value: Boolean) = when (value) {
        true -> Confirm
        false -> Cancel
    }
}
