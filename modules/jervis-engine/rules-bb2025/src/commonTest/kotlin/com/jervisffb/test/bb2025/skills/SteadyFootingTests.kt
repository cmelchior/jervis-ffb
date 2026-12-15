package com.jervisffb.test.bb2025.skills

import com.jervisffb.engine.actions.DiceRollResults
import com.jervisffb.engine.actions.DirectionSelected
import com.jervisffb.engine.actions.EndAction
import com.jervisffb.engine.actions.MoveType
import com.jervisffb.engine.actions.MoveTypeSelected
import com.jervisffb.engine.actions.PitchSquareSelected
import com.jervisffb.engine.actions.PlayerActionSelected
import com.jervisffb.engine.actions.PlayerSelected
import com.jervisffb.engine.bb2025.procedures.rerolls.StandardTeamReroll
import com.jervisffb.engine.ext.d6
import com.jervisffb.engine.ext.d8
import com.jervisffb.engine.ext.dblock
import com.jervisffb.engine.ext.playerId
import com.jervisffb.engine.model.Direction
import com.jervisffb.engine.model.PlayerPitchState
import com.jervisffb.engine.rules.common.actions.PlayerStandardActionType
import com.jervisffb.engine.rules.common.skills.SkillType
import com.jervisffb.test.JervisGameBB2025Test
import com.jervisffb.test.SmartMoveTo
import com.jervisffb.test.activatePlayer
import com.jervisffb.test.blitzBlock
import com.jervisffb.test.dodge
import com.jervisffb.test.ext.rollForward
import com.jervisffb.test.followUp
import com.jervisffb.test.giveBallToPlayer
import com.jervisffb.test.jump
import com.jervisffb.test.landingRoll
import com.jervisffb.test.moveTo
import com.jervisffb.test.pickup
import com.jervisffb.test.qualityRoll
import com.jervisffb.test.rushRoll
import com.jervisffb.test.scatter
import com.jervisffb.test.standardBlock
import com.jervisffb.test.steadyFootingRoll
import com.jervisffb.test.useSteadyFooting
import com.jervisffb.test.utils.TeamRerollSelected
import com.jervisffb.test.utils.assertActive
import com.jervisffb.test.utils.assertCoordinates
import com.jervisffb.test.utils.assertFallenOver
import com.jervisffb.test.utils.assertKnockedDown
import com.jervisffb.test.utils.assertNoActivePlayer
import com.jervisffb.test.utils.assertProne
import com.jervisffb.test.utils.assertStanding
import com.jervisffb.test.utils.assertStunned
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Class testing usage of the [SteadyFootingTests] skill.
 */
class SteadyFootingTests: JervisGameBB2025Test() {

    @BeforeTest
    override fun setUp() {
        super.setUp()
        startDefaultGame()
    }

    @Test
    fun preventPlayerDown() {
        val attacker = state.getPlayerById("A1".playerId)
        attacker.addSkill(SkillType.STEADY_FOOTING)
        controller.rollForward(
            *activatePlayer("A1", PlayerStandardActionType.BLOCK),
            *standardBlock("H1", 1.dblock),
            useSteadyFooting(true),
            *steadyFootingRoll(6.d6),
        )
        assertNull(state.activePlayer)
        assertEquals(awayTeam, state.activeTeam)
        attacker.assertCoordinates(13, 5)
        attacker.assertStanding()
    }

    @Test
    fun preventBothDown() {
        val attacker = state.getPlayerById("A1".playerId)
        attacker.addSkill(SkillType.STEADY_FOOTING)
        val defender = state.getPlayerById("H1".playerId)
        controller.rollForward(
            *activatePlayer("A1", PlayerStandardActionType.BLOCK),
            *standardBlock("H1", 2.dblock),
        )
        defender.assertCoordinates(12, 5)
        defender.assertKnockedDown()
        attacker.assertCoordinates(13, 5)
        attacker.assertStanding()
        controller.rollForward(
            DiceRollResults(1.d6, 1.d6),
        )
        defender.assertProne()
        attacker.assertStanding()
        controller.rollForward(
            useSteadyFooting(true),
            *steadyFootingRoll(6.d6),
        )
        defender.assertProne()
        attacker.assertStanding()
        assertNull(state.activePlayer)
        assertEquals(awayTeam, state.activeTeam)
    }

    // Steady Footing only works during the player's own activation (November 2026 errata).
    @Test
    fun notAvailableForDefender() {
        val defender = state.getPlayerById("H1".playerId).apply {
            addSkill(SkillType.STEADY_FOOTING)
        }
        controller.rollForward(
            *activatePlayer("A1", PlayerStandardActionType.BLOCK),
            *standardBlock(defender, 6.dblock),
            DirectionSelected(Direction.DOWN_LEFT),
            followUp(false),
            DiceRollResults(1.d6, 1.d6),
        )
        state.assertNoActivePlayer()
        defender.assertCoordinates(11, 6)
        defender.assertProne()
    }

    @Test
    fun canContinueBlitz() {
        val attacker = state.getPlayerById("A1".playerId)
        attacker.addSkill(SkillType.STEADY_FOOTING)
        val defender = state.getPlayerById("H1".playerId)
        controller.rollForward(
            *activatePlayer("A1", PlayerStandardActionType.BLITZ),
            PlayerSelected(defender.id), // Select target of blitz
            *blitzBlock("H1", 1.dblock),
            useSteadyFooting(true),
            *steadyFootingRoll(6.d6),
            *moveTo(13, 4),
            *dodge(6.d6),
            EndAction
        )
        assertNull(state.activePlayer)
        assertEquals(awayTeam, state.activeTeam)
        assertEquals(0, attacker.team.turnData.blitzActions)
        attacker.assertCoordinates(13, 4)
        attacker.assertStanding()
    }

    @Test
    fun keepBallOnPlayerDown() {
        val attacker = state.getPlayerById("A1".playerId).apply {
            addSkill(SkillType.STEADY_FOOTING)
            giveBallToPlayer(this)
        }
        controller.rollForward(
            *activatePlayer("A1", PlayerStandardActionType.BLOCK),
            *standardBlock("H1", 1.dblock),
            useSteadyFooting(true),
            *steadyFootingRoll(6.d6),
        )
        assertNull(state.activePlayer)
        assertEquals(awayTeam, state.activeTeam)
        attacker.assertCoordinates(13, 5)
        attacker.assertStanding()
        assertTrue(attacker.hasBall())
    }

    @Test
    fun keepBallOnRush() {
        val player = awayTeam["A8".playerId]
        player.addSkill(SkillType.STEADY_FOOTING)
        controller.rollForward(
            PlayerSelected("A8".playerId),
            PlayerActionSelected(PlayerStandardActionType.MOVE),
            SmartMoveTo(17, 7),
            *pickup(6.d6),
            *moveTo(18, 7),
            *moveTo(19, 7),
            *rushRoll(1.d6), // Fail Rush
            useSteadyFooting(true),
            *steadyFootingRoll(6.d6),
            *moveTo(20, 7),
            *rushRoll(6.d6),
            EndAction
        )
        assertNull(state.activePlayer)
        assertEquals(awayTeam, state.activeTeam)
        player.assertStanding()
        assertTrue(player.hasBall())
    }

    @Test
    fun preventJump_targetSquare() {
        state.getPlayerById("H1".playerId).state = PlayerPitchState.PRONE
        val jumpingPlayer = state.getPlayerById("A1".playerId)
        jumpingPlayer.addSkill(SkillType.STEADY_FOOTING)
        controller.rollForward(
            *activatePlayer(jumpingPlayer, PlayerStandardActionType.MOVE),
            MoveTypeSelected(MoveType.JUMP),
            PitchSquareSelected(11, 5),
            *jump(3.d6), // 1 Marked Modifiers from leaving/entering
            useSteadyFooting(true),
            *steadyFootingRoll(6.d6),
        )
        assertEquals(jumpingPlayer, state.activePlayer)
        jumpingPlayer.assertStanding()
        jumpingPlayer.assertCoordinates(11, 5)
    }

    @Test
    fun preventJump_startingSquare() {
        state.getPlayerById("H1".playerId).state = PlayerPitchState.PRONE
        val jumpingPlayer = state.getPlayerById("A1".playerId)
        jumpingPlayer.addSkill(SkillType.STEADY_FOOTING)
        controller.rollForward(
            *activatePlayer(jumpingPlayer, PlayerStandardActionType.MOVE),
            MoveTypeSelected(MoveType.JUMP),
            PitchSquareSelected(11, 5),
            *jump(1.d6),
            useSteadyFooting(true),
            *steadyFootingRoll(6.d6),
        )
        assertEquals(jumpingPlayer, state.activePlayer)
        jumpingPlayer.assertStanding()
        jumpingPlayer.assertCoordinates(13, 5)
    }

    // The thrown player is not the active player, so Steady Footing cannot be
    // used (November 2026 errata).
    @Test
    fun notAvailableForThrownPlayer_failedLanding() {
        setupAndStartThrowTeamMateGame()
        val thrownPlayer = awayTeam["A13".playerId].apply {
            addSkill(SkillType.STEADY_FOOTING)
        }
        controller.rollForward(
            *activatePlayer("A1", PlayerStandardActionType.THROW_TEAM_MATE),
            *moveTo(14, 4),
            *dodge(),
            PlayerSelected("A13".playerId),
            PitchSquareSelected(10, 5),
            *qualityRoll(6.d6),
            *scatter(2.d8, 6.d8, 5.d8), // Always scatter
            *landingRoll(1.d6),
        )
        thrownPlayer.assertFallenOver()
        controller.rollForward(
            DiceRollResults(1.d6, 1.d6), // Armour holds
        )
        thrownPlayer.assertProne()
        state.assertNoActivePlayer()
        awayTeam.assertActive()
    }

    @Test
    fun notAvailableForThrownPlayer_crashLanding() {
        setupAndStartThrowTeamMateGame()
        val thrownPlayer = awayTeam["A13".playerId].apply {
            addSkill(SkillType.STEADY_FOOTING)
        }
        controller.rollForward(
            *activatePlayer("A1", PlayerStandardActionType.THROW_TEAM_MATE),
            PlayerSelected("A13".playerId),
            PitchSquareSelected(12, 5),
            *qualityRoll(6.d6),
            *scatter(1.d8, 7.d8, 5.d8), // Hit target square
            DiceRollResults(6.d6, 6.d6), // Armour roll
            DiceRollResults(1.d6, 1.d6), // Stunned
            2.d8, // Bounce to empty square
        )
        thrownPlayer.assertFallenOver()
        controller.rollForward(
            DiceRollResults(1.d6, 1.d6),
        )
        awayTeam.assertActive()
        state.assertNoActivePlayer()
        homeTeam["H1".playerId].assertStunned()
        thrownPlayer.assertProne()
    }

    @Test
    fun preventFailedDodge() {
        val player = awayTeam["A1".playerId]
        player.addSkill(SkillType.STEADY_FOOTING)
        controller.rollForward(
            *activatePlayer(player, PlayerStandardActionType.MOVE),
            *moveTo(12, 4),
            *dodge(1.d6),
            useSteadyFooting(true),
            *steadyFootingRoll(6.d6),
        )
        assertEquals(player, state.activePlayer)
        player.assertStanding()
        player.assertCoordinates(12, 4)
    }

    // This behavior was clarified in Designer's Commentary May 2026.
    @Test
    fun teamRerollsWorkOnSteadyFooting() {
        val player = awayTeam["A1".playerId]
        player.addSkill(SkillType.STEADY_FOOTING)
        controller.rollForward(
            *activatePlayer(player, PlayerStandardActionType.MOVE),
            *moveTo(12, 4),
            *dodge(1.d6),
            useSteadyFooting(true),
            1.d6,
            TeamRerollSelected<StandardTeamReroll>(),
            6.d6,
        )
        assertEquals(player, state.activePlayer)
        player.assertStanding()
        player.assertCoordinates(12, 4)
    }

    // This behavior was clarified in Designer's Commentary May 2026.
    @Test
    fun workMultipleTimesPerActivation() {
        val player = awayTeam["A1".playerId]
        player.addSkill(SkillType.STEADY_FOOTING)
        controller.rollForward(
            *activatePlayer(player, PlayerStandardActionType.MOVE),
            *moveTo(14, 4),
            *dodge(1.d6),
            useSteadyFooting(true),
            *steadyFootingRoll(6.d6),
            *moveTo(13, 5),
            *moveTo(14, 5),
            *dodge(1.d6),
            useSteadyFooting(true),
            *steadyFootingRoll(6.d6),
        )
        assertEquals(player, state.activePlayer)
        player.assertStanding()
        player.assertCoordinates(14, 5)
    }
}
