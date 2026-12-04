package com.jervisffb.engine.common.reports

import com.jervisffb.engine.common.context.LaunchTeamMateContext
import com.jervisffb.engine.common.procedures.actions.launchteammate.LaunchMode
import com.jervisffb.engine.model.Player
import com.jervisffb.engine.reports.LogCategory
import com.jervisffb.engine.reports.LogEntry

class ReportSelectingTeamMateToLaunch(val context: LaunchTeamMateContext, thrownPlayer: Player) : LogEntry() {
    override val category: LogCategory = LogCategory.GAME_PROGRESS
    override val message: String = buildString {
        when (context.mode) {
            LaunchMode.KICK -> append("${context.thrower.name} selected ${thrownPlayer.name} to kick")
            LaunchMode.THROW -> append("${context.thrower.name} picked up ${thrownPlayer.name}")
        }
    }
}
