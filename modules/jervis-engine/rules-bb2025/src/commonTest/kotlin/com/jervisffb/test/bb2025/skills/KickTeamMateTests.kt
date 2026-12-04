package com.jervisffb.test.bb2025.skills

import com.jervisffb.engine.actions.Cancel
import com.jervisffb.engine.actions.DiceRollResults
import com.jervisffb.engine.actions.EndAction
import com.jervisffb.engine.actions.MoveType
import com.jervisffb.engine.actions.MoveTypeSelected
import com.jervisffb.engine.actions.PitchSquareSelected
import com.jervisffb.engine.actions.PlayerDeselected
import com.jervisffb.engine.actions.PlayerSelected
import com.jervisffb.engine.actions.SelectPlayer
import com.jervisffb.engine.actions.SelectPlayerAction
import com.jervisffb.engine.ext.d6
import com.jervisffb.engine.ext.d8
import com.jervisffb.engine.ext.playerId
import com.jervisffb.engine.model.Availability
import com.jervisffb.engine.rules.common.actions.PlayerSpecialActionType
import com.jervisffb.engine.rules.common.actions.PlayerStandardActionType
import com.jervisffb.engine.rules.common.skills.SkillType
import com.jervisffb.test.JervisGameBB2025Test
import com.jervisffb.test.activatePlayer
import com.jervisffb.test.alwaysHungry
import com.jervisffb.test.catch
import com.jervisffb.test.ext.rollForward
import com.jervisffb.test.giveBallToPlayer
import com.jervisffb.test.landingRoll
import com.jervisffb.test.qualityRoll
import com.jervisffb.test.squirmFree
import com.jervisffb.test.useApothecary
import com.jervisffb.test.utils.assertActive
import com.jervisffb.test.utils.assertCoordinates
import com.jervisffb.test.utils.assertKnockedOut
import com.jervisffb.test.utils.assertNoActivePlayer
import com.jervisffb.test.utils.assertStanding
import com.jervisffb.test.utils.putProne
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KickTeamMateTests : JervisGameBB2025Test() {
    private val kick = PlayerSpecialActionType.KICK_TEAM_MATE
    private val kicker get() = awayTeam["A1".playerId]
    private val teamMate get() = awayTeam["A13".playerId]
    private val kicksAvailable get() = awayTeam.turnData.availableSpecialActions.getValue(kick)

    @BeforeTest
    override fun setUp() {
        setupAndStartThrowTeamMateGame()
        kicker.addSkill(SkillType.KICK_TEAMMATE)
    }

    @Test
    fun canCancelAction() {
        val nonKicker = awayTeam["A2".playerId]
        controller.rollForward(PlayerSelected(nonKicker))
        assertTrue(controller.getAvailableActions().get<SelectPlayerAction>().actions.none { it.type == kick })
        controller.rollForward(
            PlayerDeselected(nonKicker),
            *activatePlayer(kicker, kick)
        )
        assertEquals(listOf(teamMate.id), controller.getAvailableActions().get<SelectPlayer>().players.toList())
        controller.rollForward(PlayerSelected(teamMate), Cancel, EndAction)
        assertEquals(1, kicksAvailable)
        assertEquals(Availability.AVAILABLE, kicker.available)
    }

    @Test
    fun successfulKickDoesNotUseThrow() {
        controller.rollForward(
            *activatePlayer(kicker, kick),
            PlayerSelected(teamMate),
            PitchSquareSelected(11, 5),
            *qualityRoll(6.d6),
            DiceRollResults(4.d8, 4.d8, 4.d8),
        )
        controller.rollForward(
            *landingRoll(6.d6)
        )
        teamMate.assertStanding()
        teamMate.assertCoordinates(8, 5)
        assertEquals(Availability.AVAILABLE, teamMate.available)
        state.assertNoActivePlayer()
        assertEquals(0, kicksAvailable)
        assertEquals(1, awayTeam.turnData.throwTeamMateActions)
        assertEquals(1, awayTeam.turnData.passActions)

        // A different player have both Throw Team-mate and Kick Team-mate, but only Throw is allowed.
        val nextPlayer = awayTeam["A2".playerId].apply {
            addSkill(SkillType.KICK_TEAMMATE)
            addSkill(SkillType.THROW_TEAMMATE)
        }
        controller.rollForward(PlayerSelected(nextPlayer))
        val available = controller.getAvailableActions().get<SelectPlayerAction>().actions.map { it.type }
        assertFalse(kick in available)
        assertTrue(PlayerStandardActionType.THROW_TEAM_MATE in available)
    }

    @Test
    fun fumbleRollsInjuryDirectlyAndConvertsStunnedToKnockedOut() {
        kicker.addSkill(SkillType.MIGHTY_BLOW)
        controller.rollForward(
            *activatePlayer(kicker, kick),
            PlayerSelected(teamMate),
            PitchSquareSelected(11, 5),
            *qualityRoll(1.d6)
        )
        val injury = DiceRollResults(1.d6, 1.d6)
        controller.rollForward(
            injury,
            useApothecary(false)
        )
        teamMate.assertKnockedOut()
        state.assertNoActivePlayer()
        awayTeam.assertActive()
        assertEquals(0, kicksAvailable)
    }

    @Test
    fun fumbledBallCarrierBouncesFromTheirSquareAndCausesTurnover() {
        giveBallToPlayer(teamMate)
        kicker.passing = null // - as PA results in all kicks being fumbled
        controller.rollForward(
            *activatePlayer(kicker, kick),
            PlayerSelected(teamMate),
            PitchSquareSelected(11, 5),
            DiceRollResults(1.d6, 1.d6),
            useApothecary(false)
        )
        state.singleBall().assertCoordinates(14, 5)
        controller.rollForward(
            4.d8,
            *catch(6.d6)
        )
        teamMate.assertKnockedOut()
        assertTrue(kicker.hasBall())
        homeTeam.assertActive()
    }

    @Test
    fun proneKickerCanStandUpWithJumpUpBeforeSelectingATeamMate() {
        kicker.apply {
            addSkill(SkillType.JUMP_UP)
            putProne()
        }
        controller.rollForward(
            *activatePlayer(kicker, kick)
        )
        assertFalse(controller.getAvailableActions().contains<SelectPlayer>())
        controller.rollForward(
            MoveTypeSelected(MoveType.STAND_UP)
        )
        assertEquals(listOf(teamMate.id), controller.getAvailableActions().get<SelectPlayer>().players.toList())
        controller.rollForward(EndAction)
        assertEquals(0, kicksAvailable)
    }

    @Test
    fun alwaysHungryEscapeUsesKickFumble() {
        kicker.addSkill(SkillType.ALWAYS_HUNGRY)
        kicker.passing = null
        controller.rollForward(
            *activatePlayer(kicker, kick),
            PlayerSelected(teamMate),
            PitchSquareSelected(11, 5),
            *alwaysHungry(1.d6),
            *squirmFree(2.d6),
            DiceRollResults(1.d6, 1.d6),
            useApothecary(false)
        )
        teamMate.assertKnockedOut()
        awayTeam.assertActive()
        assertEquals(0, kicksAvailable)
    }
}
