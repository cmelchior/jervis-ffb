package com.jervisffb.engine.bb2025.skills

import com.jervisffb.engine.model.Game
import com.jervisffb.engine.model.Player
import com.jervisffb.engine.model.SkillId
import com.jervisffb.engine.model.SkillKeyword
import com.jervisffb.engine.model.isSkillAvailable
import com.jervisffb.engine.rules.Rules
import com.jervisffb.engine.rules.common.actions.PlayerSpecialActionType
import com.jervisffb.engine.rules.common.skills.Duration
import com.jervisffb.engine.rules.common.skills.SkillCategory
import com.jervisffb.engine.rules.common.skills.SkillType
import com.jervisffb.engine.rules.common.skills.SpecialActionProvider

/**
 * Represents the "Kick Team-mate" skill.
 *
 * See page 130 in the BB2025 rulebook.
 */
class KickTeamMate(
    override val player: Player,
    override val category: SkillCategory = SkillCategory.TRAITS,
    override val expiresAt: Duration = Duration.PERMANENT,
) : Skill2025, SpecialActionProvider {
    override val type: SkillType = SkillType.KICK_TEAMMATE
    override val value: Unit? = null
    override val skillId: SkillId = type.id()
    override val name: String = type.description
    override val compulsory: Boolean = false
    override val resetAt: Duration = Duration.PERMANENT
    override var used: Boolean = false
    override val workWithoutTackleZones: Boolean = true
    override val workWhenProne: Boolean = true
    override val specialAction: PlayerSpecialActionType = PlayerSpecialActionType.KICK_TEAM_MATE
    override var isSpecialActionUsed: Boolean = false
    override val keywords: List<SkillKeyword> = listOf(SkillKeyword.PASSIVE)

    override fun isActionAvailable(state: Game, rules: Rules): Boolean {
        if (!player.location.isOnPitch(rules)) return false
        val actionsAvailable = state.activeTeamOrThrow().turnData.availableSpecialActions.getOrElse(specialAction) { 0 }
        return player.isSkillAvailable(type) && !isSpecialActionUsed && actionsAvailable > 0
    }
}
