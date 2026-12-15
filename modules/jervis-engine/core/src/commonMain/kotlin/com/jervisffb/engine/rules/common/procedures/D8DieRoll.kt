package com.jervisffb.engine.rules.common.procedures

import com.jervisffb.engine.actions.D8Result
import com.jervisffb.engine.model.DieId
import com.jervisffb.engine.model.RerollSourceId
import com.jervisffb.engine.rules.common.skills.RerollSource
import kotlinx.serialization.Serializable

/** Tracks a single D8 from its original roll through a re-roll. */
@Serializable
@ConsistentCopyVisibility
data class D8DieRoll private constructor(
    override val id: DieId,
    override val originalRoll: D8Result,
    override var rerollSource: RerollSourceId? = null,
    override var rerolledResult: D8Result? = null,
) : DieRoll<D8Result> {
    override val result: D8Result
        get() = rerolledResult ?: originalRoll

    fun copyReroll(
        rerollSource: RerollSource? = null,
        rerolledResult: D8Result? = this.rerolledResult,
    ): D8DieRoll {
        return copy(rerollSource = rerollSource?.id, rerolledResult = rerolledResult)
    }

    companion object {
        fun create(originalRoll: D8Result, indexInPool: Int = 0): D8DieRoll {
            return D8DieRoll(DieId("d8-$indexInPool"), originalRoll)
        }
    }
}
