package com.jervisffb.engine.common.reports

import com.jervisffb.engine.common.context.LaunchTeamMateContext
import com.jervisffb.engine.model.locations.PitchCoordinate
import com.jervisffb.engine.reports.LogCategory
import com.jervisffb.engine.reports.LogEntry

class ReportPlayerBounce(context: LaunchTeamMateContext, target: PitchCoordinate) : LogEntry() {
    override val category: LogCategory = LogCategory.GAME_PROGRESS
    override val message: String = buildString {
        append("${context.thrownPlayer?.name ?: "<Unknown>"} bounces to ${target.toLogString()}")
    }
}
