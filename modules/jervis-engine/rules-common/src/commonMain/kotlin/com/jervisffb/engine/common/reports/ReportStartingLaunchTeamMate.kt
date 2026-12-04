package com.jervisffb.engine.common.reports

import com.jervisffb.engine.common.context.LaunchTeamMateContext
import com.jervisffb.engine.common.procedures.actions.launchteammate.LaunchMode
import com.jervisffb.engine.model.locations.PitchCoordinate
import com.jervisffb.engine.reports.LogCategory
import com.jervisffb.engine.reports.LogEntry

class ReportStartingLaunchTeamMate(val context: LaunchTeamMateContext, target: PitchCoordinate) : LogEntry() {
    override val category: LogCategory = LogCategory.GAME_PROGRESS
    override val message: String = buildString {
        val verb = when (context.mode) {
            LaunchMode.KICK -> "kicked"
            LaunchMode.THROW -> "threw"
        }
        append("${context.thrower.name} $verb ${context.thrownPlayer?.name ?: "<Unknown>"} to ${target.toLogString()}")
    }
}
