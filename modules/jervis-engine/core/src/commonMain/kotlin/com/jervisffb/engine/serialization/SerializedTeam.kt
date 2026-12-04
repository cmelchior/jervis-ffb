package com.jervisffb.engine.serialization

import com.jervisffb.engine.model.Coach
import com.jervisffb.engine.model.Team
import com.jervisffb.engine.model.TeamId
import com.jervisffb.engine.rules.Rules
import com.jervisffb.engine.rules.builder.GameType
import com.jervisffb.engine.rules.builder.GameVersion
import com.jervisffb.engine.rules.common.roster.RegionalSpecialRule
import com.jervisffb.engine.rules.common.roster.Roster
import com.jervisffb.engine.rules.common.roster.SpecialRules
import com.jervisffb.engine.rules.common.skills.Duration
import com.jervisffb.engine.sprites.RosterLogo
import com.jervisffb.engine.teamBuilder
import com.jervisffb.utils.jervisLogger
import kotlinx.serialization.Serializable

/**
 * Variant of [com.jervisffb.engine.model.Team] that is optimized for being
 * saved to disk. We use a separate class to make the conversion more explicit.
 * It also allows more flexibility with regard to how we load teams from
 * a saved state.
 *
 * This class represents the team state before starting a game.
 */
@Serializable
data class SerializedTeam(
    val id: TeamId,
    val name: String,
    val version: GameVersion,
    val type: GameType,
    val players: List<SerializedPlayer>,
    val roster: Roster,
    val rerolls: Int,
    val apothecaries: Int,
    val cheerleaders: Int,
    val assistantCoaches: Int,
    val treasury: Int,
    val fanFactor: Int,
    val teamValue: Int,
    val currentTeamValue: Int,
    val specialRules: List<SpecialRules>,
    /**
     * Which league the team plays in. Only set for BB2025 teams, where it is kept
     * separate from [specialRules] because the team selects it from the leagues its
     * roster plays in.
     */
    val league: RegionalSpecialRule? = null,
    val teamLogo: RosterLogo?
) {
    companion object {
        val LOG = jervisLogger()

        fun serialize(team: Team): SerializedTeam {
            return SerializedTeam(
                id = team.id,
                name = team.name,
                version = team.version,
                type = team.type,
                players = team.map { SerializedPlayer.serialize(it) },
                roster = team.roster,
                rerolls = team.rerolls.count { it.duration == Duration.PERMANENT },
                apothecaries = team.teamApothecaries.size,
                cheerleaders = team.teamCheerleaders,
                assistantCoaches = team.teamAssistantCoaches,
                treasury = team.treasury,
                fanFactor = team.fanFactor,
                teamValue = team.teamValue,
                currentTeamValue = team.currentTeamValue,
                specialRules = team.specialRules.toList(),
                league = team.league,
                teamLogo = team.teamLogo
            )
        }

        fun deserialize(rules: Rules, teamData: SerializedTeam, coach: Coach): Team {
            // Skills might change subtly between rules.
            // For that reason, we need to pass in the the rules, so we can use them to look up
            return teamBuilder(rules, teamData.roster) {
                id = teamData.id
                name = teamData.name
                version = teamData.version
                type = teamData.type
                this.coach = coach

                teamData.players.forEach { playerData ->
                    // While Star Players are strictly only hired during the Buy Inducements phase, Jervis do
                    // allow teams to have them up front as we might be loading team state "mid-game". Star Players
                    // are not part of the roster and thus needs to be looked up in the inducements.
                    val position = teamData.roster.getOrNull(playerData.position)
                        ?: rules.inducements.findStarPlayer(playerData.position)
                        ?: error("Position not found: ${playerData.position}")
                    addPlayer(
                        playerData.id,
                        playerData.name,
                        playerData.number,
                        position,
                        playerData.extraSkills.mapNotNull { skillDescription ->
                            // TODO For now, we just ignore skills we do not support
                            rules.skillSettings.getSkillId(skillDescription).also { skillId ->
                                if (skillId == null) {
                                    LOG.d { "Could not find skill for: '$skillDescription'"}
                                }
                            }
                        },
                        playerData.statModifiers,
                    )
                }
                rerolls = teamData.rerolls
                apothecaries = teamData.apothecaries
                cheerleaders = teamData.cheerleaders
                assistentCoaches = teamData.assistantCoaches
                treasury = teamData.treasury
                fanFactor = teamData.fanFactor
                teamValue = teamData.teamValue
                currentTeamValue = teamData.currentTeamValue
                specialRules.addAll(teamData.specialRules)
                teamData.league.let { savedLeague ->
                    // Leagues are only required in BB2025. They are not used in BB2020, but we will accept them being set here.
                    // Also, BB7 teams from FUMBBL does not always seem to have an league associated with them. It is unclear
                    // if this is on purpose or not, but for now we allow it.
                    val rosterLeagues = teamData.roster.leagues
                    val isSupported = when (savedLeague) {
                        null -> rosterLeagues.isEmpty()
                        else -> savedLeague in rosterLeagues
                    }
                    if (version == GameVersion.BB2025 && !isSupported) {
                        error("Team (${teamData.name}) is using a league not supported: $savedLeague is not in ${rosterLeagues.joinToString { it.description }}")
                    }
                    league = savedLeague
                }
                teamLogo = teamData.teamLogo
            }
        }
    }
}
