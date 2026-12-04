package com.jervisffb.engine.common.reports

import com.jervisffb.engine.common.context.LaunchTeamMateContext
import com.jervisffb.engine.reports.LogCategory
import com.jervisffb.engine.reports.LogEntry

class ReportLaunchedPlayerGoingOutOfBounds(val context: LaunchTeamMateContext, val scatter: Boolean) : LogEntry() {
    override val category: LogCategory = LogCategory.GAME_PROGRESS
    override val message: String = buildString {
        append("${context.thrownPlayer?.name ?: "<Unknown>"} ")
        when (scatter) {
            true -> append("scatters ")
            false -> append("bounces ")
        }
        append("out of bounds")
    }
}
