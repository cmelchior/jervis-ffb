package com.jervisffb.engine.common.reports

import com.jervisffb.engine.model.context.LeapRollContext
import com.jervisffb.engine.model.locations.PitchCoordinate
import com.jervisffb.engine.reports.LogCategory
import com.jervisffb.engine.reports.LogEntry
import com.jervisffb.engine.utils.sum

class ReportLeapResult(context: LeapRollContext, landIn: PitchCoordinate) : LogEntry() {
    override val category: LogCategory = LogCategory.GAME_PROGRESS
    override val message: String = buildString {
        val name = context.player.name
        val agilityTarget = context.player.agility
        val modifiers = context.modifiers.sum()
        val modifiedResult: Int = context.roll?.result?.let { context.player.team.game.rules.modifyD6(it, modifiers) } ?: modifiers
        if (context.isSuccess) {
            append("$name leaps high into the air and lands successfully in ${landIn.toLogString()}: [$agilityTarget <= ${modifiedResult}] (${context.toLogString()})")
        } else {
            append("$name leaps, but fails to land and crashes into the ground in ${landIn.toLogString()}: [$agilityTarget <= ${modifiedResult}] (${context.toLogString()})")
        }
    }
}
