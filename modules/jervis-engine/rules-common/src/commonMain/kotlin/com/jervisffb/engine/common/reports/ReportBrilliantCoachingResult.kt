package com.jervisffb.engine.common.reports

import com.jervisffb.engine.common.context.BrilliantCoachingContext
import com.jervisffb.engine.model.Team
import com.jervisffb.engine.reports.LogCategory
import com.jervisffb.engine.reports.LogEntry
import com.jervisffb.engine.utils.sum

class ReportBrilliantCoachingResult(
    kickingTeam: Team,
    receivingTeam: Team,
    context: BrilliantCoachingContext,
    kickingResult: Int,
    receivingResult: Int,
) : LogEntry() {
    override val category: LogCategory = LogCategory.GAME_PROGRESS
    override val message: String = buildString {
        // Hide modifiers if none are available to reduce clutter
        append("Brilliant Coaching: ${kickingTeam.name} [${context.kickingTeamRoll.value} + ${kickingTeam.assistantCoaches} ")
        if (context.kickingTeamModifiers.isNotEmpty()) append("+ ${context.kickingTeamModifiers.sum()} ")
        append("= $kickingResult] vs. ${receivingTeam.name} [${context.receivingTeamRoll!!.value} + ${receivingTeam.assistantCoaches} ")
        if (context.receivingTeamModifiers.isNotEmpty()) append("+ ${context.receivingTeamModifiers.sum()} ")
        appendLine("= $receivingResult]")

        when {
            kickingResult > receivingResult -> append("${kickingTeam.name} wins and gets a reroll")
            receivingResult > kickingResult -> append("${receivingTeam.name} wins and gets a reroll")
            else -> append("Stand-off: Neither team gets a reroll")
        }
    }
}
