package com.jervisffb.engine.common.context

import com.jervisffb.engine.actions.D6Result
import com.jervisffb.engine.model.Team
import com.jervisffb.engine.model.context.ProcedureContext
import com.jervisffb.engine.model.modifiers.DiceModifier
import com.jervisffb.engine.utils.sum

data class CheeringFansContext(
    val kickingTeamRoll: D6Result? = null,
    val receivingTeamRoll: D6Result? = null,
    val kickingTeamModifiers: List<DiceModifier> = emptyList(),
    val receivingTeamModifiers: List<DiceModifier> = emptyList(),
    val winner: Team? = null, // If `null`, both teams rolled the same
): ProcedureContext {
    // The team bonuses count in full when comparing Cheering Fans totals, and
    // are not capped by the dice modifier rules on page 33 in the BB2025
    // rulebook.
    val kickingTotal: Int
        get() = kickingTeamRoll!!.value + kickingTeamModifiers.sum()
    val receivingTotal: Int
        get() = receivingTeamRoll!!.value + receivingTeamModifiers.sum()
}
