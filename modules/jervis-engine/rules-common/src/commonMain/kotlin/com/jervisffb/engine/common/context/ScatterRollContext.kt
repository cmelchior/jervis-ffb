package com.jervisffb.engine.common.context

import com.jervisffb.engine.common.skills.StandardSkillReroll
import com.jervisffb.engine.model.Team
import com.jervisffb.engine.model.context.ProcedureContext
import com.jervisffb.engine.model.locations.PitchCoordinate
import com.jervisffb.engine.rules.DiceRollType
import com.jervisffb.engine.rules.common.procedures.D8DieRoll
import kotlin.jvm.JvmInline

// Which object is currently being scattered
sealed interface ScatterTarget {
    @JvmInline
    value class Ball(val ball: com.jervisffb.engine.model.Ball) : ScatterTarget
    @JvmInline
    value class Player(val player: com.jervisffb.engine.model.Player) : ScatterTarget
}

data class ScatterRollContext(
    val from: PitchCoordinate,
    val diceCount: Int = 3,
    val target: ScatterTarget? = null,
    val rollType: DiceRollType = DiceRollType.SCATTER, // Either SCATTER or BOUNCE
    val rollOwner: Team? = null,
    val reroll: StandardSkillReroll? = null,
    val scatterRoll: List<D8DieRoll> = emptyList(),
    val landsAt: PitchCoordinate? = null,
    val outOfBoundsAt: PitchCoordinate? = null, // Will contain the last square before the ball went out of bounds.
    val pendingRoll: D8DieRoll? = null,
): ProcedureContext {
    val position: PitchCoordinate get() = landsAt ?: from
}
