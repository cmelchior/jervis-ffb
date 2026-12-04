package com.jervisffb.engine.common.reports

import com.jervisffb.engine.common.context.LaunchTeamMateContext
import com.jervisffb.engine.common.procedures.actions.launchteammate.LaunchMode
import com.jervisffb.engine.common.procedures.actions.launchteammate.LaunchTeamMateResult
import com.jervisffb.engine.reports.LogCategory
import com.jervisffb.engine.reports.LogEntry

class ReportLaunchTeamMateQuality(
    context: LaunchTeamMateContext
) : LogEntry() {
    override val category: LogCategory = LogCategory.GAME_PROGRESS
    override val message: String = buildString {
        val playerName = context.thrower.name
        val action = when (context.mode) {
            LaunchMode.KICK -> "kick"
            LaunchMode.THROW -> "throw"
        }
        val message = when (context.qualityRollResult) {
            LaunchTeamMateResult.SUPERB -> "$playerName made a superb $action"
            LaunchTeamMateResult.SUBPAR -> "$playerName made a subpar $action"
            LaunchTeamMateResult.SUCCESSFUL -> "$playerName made a successful $action"
            LaunchTeamMateResult.TERRIBLE -> "$playerName made a terrible $action"
            LaunchTeamMateResult.FUMBLED -> "$playerName fumbled the $action"
            null -> error("Missing quality roll value: $context")
        }
        append(message)
    }
}
