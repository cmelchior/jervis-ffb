package com.jervisffb.engine.bb2025.skills

import com.jervisffb.engine.common.context.ScatterRollContext
import com.jervisffb.engine.common.skills.StandardSkillReroll
import com.jervisffb.engine.model.Game
import com.jervisffb.engine.model.Player
import com.jervisffb.engine.model.RerollSourceId
import com.jervisffb.engine.model.SkillId
import com.jervisffb.engine.model.SkillKeyword
import com.jervisffb.engine.model.context.getContextOrNull
import com.jervisffb.engine.rules.DiceRollType
import com.jervisffb.engine.rules.common.procedures.DieRoll
import com.jervisffb.engine.rules.common.skills.Duration
import com.jervisffb.engine.rules.common.skills.SkillCategory
import com.jervisffb.engine.rules.common.skills.SkillType

/**
 * Representation of the "Bullseye (Active)" skill.
 *
 * Bullseye allows the thrower to re-roll one Scatter die once per Scatter of
 * the thrown player. The re-roll is only offered while resolving that Scatter.
 *
 * See page 126 in the BB2025 rulebook.
 */
class Bullseye(
    override val player: Player,
    override val category: SkillCategory = SkillCategory.STRENGTH,
    override val expiresAt: Duration = Duration.PERMANENT,
) : Skill2025, StandardSkillReroll {
    override val type: SkillType = SkillType.BULLSEYE
    override val value: Unit? = null
    override val skillId: SkillId = type.id()
    override val name: String = type.description
    override val compulsory: Boolean = false
    override val resetAt: Duration = Duration.PERMANENT
    override var used: Boolean = false
    override val workWithoutTackleZones: Boolean = false
    override val workWhenProne: Boolean = false
    override val keywords: List<SkillKeyword> = listOf(SkillKeyword.ACTIVE)

    override val id = RerollSourceId("${player.id.value}-${skillId.serialize()}-reroll")
    override val rerollResetAt: Duration = Duration.END_OF_ACTION
    override val rerollDescription: String = "Bullseye Reroll"
    override var rerollUsed: Boolean = false

    override fun canReroll(state: Game, type: DiceRollType, dicePool: List<DieRoll<*>>, wasSuccess: Boolean?): Boolean {
        return !rerollUsed && isApplicableTo(state, type, dicePool, wasSuccess)
    }

    override fun isApplicableTo(state: Game, type: DiceRollType, dicePool: List<DieRoll<*>>, wasSuccess: Boolean?): Boolean {
        return type == DiceRollType.SCATTER && state.getContextOrNull<ScatterRollContext>()?.reroll === this
    }
}
