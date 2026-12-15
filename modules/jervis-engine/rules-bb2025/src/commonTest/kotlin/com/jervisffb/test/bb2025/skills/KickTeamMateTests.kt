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
import com.jervisffb.engine.bb2025.procedures.actions.launchteammate.LaunchTeamMateStep
import com.jervisffb.engine.common.context.LaunchTeamMateContext
import com.jervisffb.engine.common.context.RiskingInjuryContext
import com.jervisffb.engine.common.procedures.ScatterRoll
import com.jervisffb.engine.common.procedures.tables.injury.ArmourRoll
import com.jervisffb.engine.common.procedures.tables.injury.InjuryRoll
import com.jervisffb.engine.common.procedures.tables.injury.RiskingInjuryMode
import com.jervisffb.engine.common.reports.ReportPlayerBounce
import com.jervisffb.engine.ext.d6
import com.jervisffb.engine.ext.d8
import com.jervisffb.engine.ext.playerId
import com.jervisffb.engine.model.Availability
import com.jervisffb.engine.model.context.getContext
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
import com.jervisffb.test.scatter
import com.jervisffb.test.squirmFree
import com.jervisffb.test.useApothecary
import com.jervisffb.test.utils.assertActive
import com.jervisffb.test.utils.assertCoordinates
import com.jervisffb.test.utils.assertFallenOver
import com.jervisffb.test.utils.assertKnockedDown
import com.jervisffb.test.utils.assertKnockedOut
import com.jervisffb.test.utils.assertNoActivePlayer
import com.jervisffb.test.utils.assertStanding
import com.jervisffb.test.utils.assertStunned
import com.jervisffb.test.utils.putProne
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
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
        kicker.addSkill(SkillType.BULLSEYE)
        controller.rollForward(
            *activatePlayer(kicker, kick),
            PlayerSelected(teamMate),
            PitchSquareSelected(11, 5),
            *qualityRoll(6.d6),
            *scatter(4.d8, 4.d8, 4.d8), // Bullseye applies only to Throw Team-mate.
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

    // Sanity check for order of events
    @Test
    fun scatterOntoOpponentThenBounceToEmptySquare() {
        val opponent = homeTeam["H13".playerId]
        val collisionSquare = state.pitch[11, 5]
        val landingSquare = state.pitch[10, 5]
        controller.rollForward(
            *activatePlayer(kicker, kick),
            PlayerSelected(teamMate),
            PitchSquareSelected(14, 5),
            *qualityRoll(6.d6),
            *scatter(4.d8, 4.d8, 4.d8),
        )

        // Scatter on top of opponent
        assertEquals(ArmourRoll.RollDice, controller.currentNode())
        assertEquals(opponent, state.getContext<RiskingInjuryContext>().player)
        opponent.assertKnockedDown()
        teamMate.assertCoordinates(11, 5)
        assertTrue(teamMate.isBeingThrown)
        assertTrue(state.getContext<LaunchTeamMateContext>().fallOverWhenLanding)
        assertNull(teamMate.intermediateState)
        assertEquals(opponent, collisionSquare.player)
        assertEquals(teamMate, collisionSquare.thrownPlayer)

        // Roll for opponent armour/injury
        controller.rollForward(DiceRollResults(6.d6, 6.d6))
        assertEquals(InjuryRoll.RollDice, controller.currentNode())
        assertEquals(opponent, state.getContext<RiskingInjuryContext>().player)
        controller.rollForward(DiceRollResults(1.d6, 1.d6))
        opponent.assertStunned()
        assertEquals(LaunchTeamMateStep.BouncePlayer, state.stack.get(-1).currentNode())
        assertEquals(ScatterRoll.RollDice, controller.currentNode())
        assertEquals(teamMate, collisionSquare.thrownPlayer)

        // Bounce kicked player
        controller.rollForward(4.d8)
        val bounce = state.logs.filterIsInstance<ReportPlayerBounce>().single()
        assertEquals("${teamMate.name} bounces to ${teamMate.coordinates.toLogString()}", bounce.message)
        assertEquals(ArmourRoll.RollDice, controller.currentNode())
        assertEquals(teamMate, state.getContext<RiskingInjuryContext>().player)
        teamMate.assertCoordinates(10, 5)
        teamMate.assertFallenOver()
        assertEquals(opponent, collisionSquare.player)
        assertNull(collisionSquare.thrownPlayer)
        assertEquals(teamMate, landingSquare.player)
        assertNull(landingSquare.thrownPlayer)
        assertFalse(teamMate.isBeingThrown)

        // Roll armour and injury after landing in empty square
        controller.rollForward(DiceRollResults(6.d6, 6.d6))
        assertEquals(InjuryRoll.RollDice, controller.currentNode())
        val injuryContext = state.getContext<RiskingInjuryContext>()
        assertEquals(teamMate, injuryContext.player)
        assertEquals(RiskingInjuryMode.BAD_LANDING, injuryContext.mode)
        controller.rollForward(DiceRollResults(1.d6, 1.d6))
        teamMate.assertStunned(ownTeamTurn = true)
        awayTeam.assertActive()
        state.assertNoActivePlayer()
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
