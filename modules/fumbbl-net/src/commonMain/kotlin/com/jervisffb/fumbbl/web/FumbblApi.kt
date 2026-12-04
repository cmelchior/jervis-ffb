package com.jervisffb.fumbbl.web

import com.jervisffb.engine.ext.playerNo
import com.jervisffb.engine.ext.positionId
import com.jervisffb.engine.model.PlayerId
import com.jervisffb.engine.model.PlayerLevel
import com.jervisffb.engine.model.PlayerSize
import com.jervisffb.engine.model.PlayerType
import com.jervisffb.engine.model.PositionId
import com.jervisffb.engine.model.RosterId
import com.jervisffb.engine.model.SkillId
import com.jervisffb.engine.model.TeamId
import com.jervisffb.engine.rules.Rules
import com.jervisffb.engine.rules.builder.GameVersion
import com.jervisffb.engine.rules.common.roster.Position
import com.jervisffb.engine.rules.common.roster.RegionalSpecialRule
import com.jervisffb.engine.rules.common.roster.Roster
import com.jervisffb.engine.rules.common.roster.RosterPosition
import com.jervisffb.engine.rules.common.roster.SpecialRules
import com.jervisffb.engine.rules.common.roster.StarPlayerPosition
import com.jervisffb.engine.rules.common.roster.TeamSpecialRule
import com.jervisffb.engine.rules.common.skills.SkillCategory
import com.jervisffb.engine.serialization.FILE_FORMAT_VERSION
import com.jervisffb.engine.serialization.JervisMetaData
import com.jervisffb.engine.serialization.JervisTeamFile
import com.jervisffb.engine.serialization.PlayerUiData
import com.jervisffb.engine.serialization.SerializedPlayer
import com.jervisffb.engine.serialization.SerializedTeam
import com.jervisffb.engine.sprites.RosterLogo
import com.jervisffb.engine.sprites.SingleSprite
import com.jervisffb.engine.sprites.SpriteSheet
import com.jervisffb.fumbbl.net.utils.convertFumbblSkillToSkillId
import com.jervisffb.fumbbl.net.utils.mapFumbblPositionName
import com.jervisffb.fumbbl.web.api.AuthResult
import com.jervisffb.fumbbl.web.api.CoachSearchResult
import com.jervisffb.fumbbl.web.api.FumbblePlayerDetails
import com.jervisffb.fumbbl.web.api.FumbbleRosterDetails
import com.jervisffb.fumbbl.web.api.FumbbleTeamDetails
import com.jervisffb.utils.getHttpClient
import com.jervisffb.utils.jervisLogger
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlin.collections.emptyList
import kotlin.io.encoding.Base64

/**
 * Wrapper around https://fumbbl.com/apidoc/
 *
 *
 * The class is intended to be coach-specific. So while the class can be created
 * without providing a coach name, it isn't possible to authenticate or use
 * authenticated methods in that case.
 *
 * This class also tracks the access token internally and will automatically
 * refresh it if needed (not currently implemented).
 */
class FumbblApi(private val coachName: String? = null, private var oauthToken: String? = null) {

    companion object {
        val LOG = jervisLogger()
        val BASE_URL = "https://fumbbl.com/api"
    }

    private val client = getHttpClient()
    private val json = Json { ignoreUnknownKeys = true }
    private var authToken: AuthResult? = null
    private var coachId: Long? = null

    /**
     * Returns `true` if the client thinks it is authenticated. Note, the
     * server might think otherwise and reject the credentials.
     */
    fun isAuthenticated(): Boolean = (authToken != null && coachId != null)

    /**
     * Authenticate the client and store the access token in memory. It will be used by other endpoints if required.
     *
     * If authentication fails and [IllegalStateException] is thrown.
     */
    suspend fun authenticate(clientId: String, clientSecret: String): Result<AuthResult> = runCatching {
        checkNotNull(coachName) { "Coach name required to log in." }
        val response = client.post("$BASE_URL/oauth/token") {
            header("Authorization", "Basic ${Base64.encode("$clientId:$clientSecret".encodeToByteArray())}")
            contentType(ContentType.Application.FormUrlEncoded)
            setBody("grant_type=client_credentials")
        }
        if (response.status.isSuccess()) {
            // Looks like FUMBBL returns 200 when login fails, so some extra checks is needed here :/
            val body = response.bodyAsText()

            // Check if coach name is valid
            coachId = getCoachId(coachName)
            if (coachId == null) {
                return Result.failure(IllegalStateException("Unable to find coach id for $coachName"))
            }

            // Check if auth failed
            if (body == """{"error":"Authorization failed"}""") {
                return Result.failure(IllegalStateException("Authorization failed"))
            }

            // Otherwise we should be safe to parse the return value
            authToken = json.decodeFromString(response.bodyAsText())
            oauthToken = authToken?.accessToken
            authToken!!
        } else {
            return Result.failure(IllegalStateException("Authorization failed with status: ${response.status}"))
        }
    }

    /**
     * Returns the coach id for a given coach name.
     * Returns `null` if the coach could not be found.
     */
    suspend fun getCoachId(coachName: String): Long? {
        val result: List<CoachSearchResult> = client.get("$BASE_URL/coach/search/$coachName").body()
        return result.firstOrNull { it.name.equals(coachName, ignoreCase = true) }?.id
    }

    /**
     * Load a FUMBBL Team and convert it to a Jervis, so it can be used
     * inside Jervis games.
     */
    suspend fun loadTeam(
        teamId: Long,
        rules: Rules,
    ): Result<JervisTeamFile> {
        try {
            val team = loadTeamFromFumbbl(teamId)
            val roster = loadRosterFromFumbbl(team.roster.id)
            // Unclear if we need exact player details. I assume it could be possible to override
            // the portrait, but seems fine to just use the one from the position for now
            // val players: Set<PlayerDetails> = loadTeamPlayers(team)
            val jervisRoster = convertToJervisRoster(rules, roster)
            val jervisTeam = convertToJervisTeam(rules, jervisRoster, team)
            return Result.success(JervisTeamFile(
                metadata = JervisMetaData(fileFormat = FILE_FORMAT_VERSION),
                team = jervisTeam,
                history = null,
            ))
        } catch (ex: Exception) {
            return Result.failure(ex)
        }
    }

    private suspend fun loadRosterFromFumbbl(rosterId: Int): FumbbleRosterDetails {
        val result = client.get("$BASE_URL/roster/get/$rosterId")
        if (result.status.isSuccess()) {
            return json.decodeFromString<FumbbleRosterDetails>(result.bodyAsText())
        } else {
            throw IllegalStateException("Loading roster $rosterId failed with status ${result.status}")
        }
    }

    private suspend fun loadTeamFromFumbbl(teamId: Long): FumbbleTeamDetails {
        val result = client.get("$BASE_URL/team/get/$teamId")
        if (result.status.isSuccess()) {
            return result.body<FumbbleTeamDetails>()
        } else {
            throw IllegalStateException("Loading team $teamId failed with status ${result.status}")
        }
    }

    private suspend fun loadTeamPlayers(team: FumbbleTeamDetails): Set<FumbblePlayerDetails> {
        return team.players.map { player -> loadPlayer(player.id) }.toSet()
    }

    private suspend fun loadPlayer(playerId: Int): FumbblePlayerDetails {
        val result = client.get("$BASE_URL/player/get/$playerId")
        val details = json.decodeFromString<FumbblePlayerDetails>(result.bodyAsText())
        return details
    }

    private fun mapToSkillCategory(categories: List<String>): List<SkillCategory> {
        return categories.map {
            when (it) {
                "P" -> SkillCategory.PASSING
                "A" -> SkillCategory.AGILITY
                "G" -> SkillCategory.GENERAL
                "S" -> SkillCategory.STRENGTH
                "M" -> SkillCategory.MUTATIONS
                "T" -> SkillCategory.TRAITS
                "D" -> SkillCategory.DEVIOUS
                else -> throw IllegalStateException("Unsupported skill category: $it")
            }
        }
    }

    private fun convertToJervisRoster(rules: Rules, roster: FumbbleRosterDetails): Roster {
        val positions: List<RosterPosition> = roster.positions.map { position ->
            val iconRef = SpriteSheet.fumbbl(position.icon)
            val portraitRef = SingleSprite.fumbbl(position.portrait)
            RosterPosition(
                id = PositionId(position.id),
                quantity = position.quantity,
                title = position.title, // API doesn't return the "group" title, only the singular title
                titleSingular = position.title,
                shortHand = position.iconLetter,
                cost = position.cost,
                move = position.stats.MA,
                strength = position.stats.ST,
                agility = position.stats.AG,
                passing = position.stats.PA,
                armorValue = position.stats.AV,
                skills = position.skills.mapNotNull {
                    convertFumbblSkillToSkillId(rules,it)
                },
                primary = mapToSkillCategory(position.normalSkills),
                secondary = mapToSkillCategory(position.doubleSkills),
                specialRules = emptyList(),
                keywords = emptyList(),
                icon = iconRef,
                size = when {
                    // FUMBBL does not support Giants
                    position.type == "Big Guy" -> PlayerSize.BIG_GUY
                    else -> PlayerSize.STANDARD
                },
                portrait = portraitRef,
            )
        }

        val allSpecialRules = convertRosterSpecialRules(roster.specialRules)
        // A BB2025 team selects the league it plays in from `Roster.leagues`, while
        // BB2020 treats the regional rules as team special rules and grants all of them.
        // FUMBBL uses the BB2020 model, so they have to be moved across for BB2025.
        val leagues = when (rules.baseVersion) {
            GameVersion.BB2020 -> emptyList()
            GameVersion.BB2025 -> allSpecialRules.filterIsInstance<RegionalSpecialRule>()
        }
        val specialRules = when (rules.baseVersion) {
            GameVersion.BB2020 -> allSpecialRules
            GameVersion.BB2025 -> allSpecialRules.filter { it !is RegionalSpecialRule }
        }

        // All FUMBBL Team logos are rather small, so we use their largest logo
        // for all variants.
        val logo = RosterLogo(
            large = SingleSprite.fumbbl(roster.logos.size192),
            small = SingleSprite.fumbbl(roster.logos.size192),
        )

        return Roster(
            id = RosterId(roster.id),
            name = roster.name,
            tier = 0, // Unknown
            numberOfRerolls = 8, // Is there a limit?
            rerollCost = roster.rerollCost,
            allowApothecary = (roster.apothecary.equals("yes", ignoreCase = true)),
            leagues = leagues,
            specialRules = specialRules,
            positions = positions,
            logo = logo,
        )
    }

    private fun convertRosterSpecialRules(specialRules: List<com.jervisffb.fumbbl.web.api.SpecialRule>): List<SpecialRules> {
        return specialRules.mapNotNull { fumbblRule ->
            val regionalSpecialRule = RegionalSpecialRule.entries.firstOrNull {
                it.description == (fumbblRule.option ?: fumbblRule.name)
            }
            val teamSpecialRule = TeamSpecialRule.entries.firstOrNull {
                it.description == (fumbblRule.option ?: fumbblRule.name)
            }
            // For now, we just ignore mappings we do not recognize. The way FUMBBL represents Special Rules
            // seems to be pretty complex, so need to understand the nuances better.
            val rule = regionalSpecialRule ?: teamSpecialRule
            if (rule == null) {
                LOG.d { "Could not map special rule: $fumbblRule"  }
            }
            rule
        }
    }

    private fun convertTeamSpecialRules(specialRules: com.jervisffb.fumbbl.web.api.SpecialRules): List<SpecialRules> {
        // It is unclear why FUMBBL has a difference in Roster and Team special rules, maybe some customization
        // I am not aware of?
        // For now we just use the ones defined for the Roster (since it has an easier format)
        TODO("Parsing Team special rules is not yet implemented")
    }

    // In FUMBBL, all skills are listed in the same array, so we need to separate them into 3 buckets:
    //   1) Positional Skills
    //   2) Extra Skills
    //   3) Unknown Skills (or other things)
    // Until we know better, we ignore everything in the 3rd bucket.
    private fun extractExtraSkills(rules: Rules, skills: List<String?>, jervisPosition: Position): List<SkillId> {
        return skills
            .mapNotNull { skillName ->
                skillName?.let { convertFumbblSkillToSkillId(rules, it) }
            }
            .filter { !jervisPosition.skills.contains(it) }
    }

    private fun convertToJervisTeam(rules: Rules, jervisRoster: Roster, team: FumbbleTeamDetails): SerializedTeam {
        // Unclear if we want to check for rulesets. Many rulesets will probably have compatible rosters, so it would
        // be unclear how to do that. For now, we will just accept any, and then let it be up to the deserializser
        // to throw an exception if it finds something that isn't supported.
        // if (team.ruleset != 4) throw IllegalStateException("Unsupported ruleset: ${team.ruleset}") // 4 is BB2020

        // Some things are unclear for FUMBBL Teams:
        // - How are player types like MERCENARY and JOURNEYMEN defined?
        // - How are stat increases defined?
        // - Skills (Answer: Looks like the "Skills" array contains both starting + earned skills)
        // - How are injuries defined? Especially niggling and miss next game?

        val allSpecialRules: List<SpecialRules> = if (team.specialRules is JsonObject) {

            // FUMBBL does not specifically track which league a team plays in, they are just part of their special rules.
            // So we need to extract it here.
            //
            // In BB2025, the selected league is found in a JSON Object at index[2]
            // which contains a "selectedLeague" boolean. If `false` this special rule
            // is not used. We assume that all other rules are used.
            team.specialRules.mapNotNull { (key, value) ->
                // The semantics of all these values (7) are a bit obscure, so their meaning
                // is mostly guesswork at this point.
                val options = value as JsonArray

                // We only disallow special rules, if we are strictly sure that they are not
                // selected. This policy probably isn't 100% sound, but does make it easier
                // to figure out what is going on when debugging.
                val isUsed = when (val leagueObj = options.getOrNull(2)) {
                    is JsonObject -> {
                        @OptIn(ExperimentalStdlibApi::class)
                        leagueObj.getOrElseIfMissing("selectedLeague") {
                            JsonPrimitive(true)
                        }.jsonPrimitive.booleanOrNull ?: true
                    }
                    else -> true
                }
                when (isUsed) {
                    true -> {
                        // Lookup special rules based on their name
                        val regionalSpecialRule: SpecialRules? = RegionalSpecialRule.entries.firstOrNull { it.description == key }
                        val teamSpecialRule: SpecialRules? = TeamSpecialRule.entries.firstOrNull { it.description == key }
                        regionalSpecialRule ?: teamSpecialRule ?: error("Could not find matching special rule: $key")
                    }

                    false -> null
                }
            }
        } else {
            emptyList()
        }

        // Break apart the special rules based on the game version
        val (league, specialRules) = when (rules.baseVersion) {
            GameVersion.BB2020 -> {
                null to allSpecialRules
            }
            GameVersion.BB2025 -> {
                // In BB7, teams do not have a regional rule
                val regionalRules = allSpecialRules.filterIsInstance<RegionalSpecialRule>()
                val league = when {
                    regionalRules.isEmpty() && jervisRoster.leagues.isEmpty() -> null
                    else -> regionalRules.single()
                }
                val teamRules = allSpecialRules.filterIsInstance<TeamSpecialRule>()
                league to teamRules
            }
        }

        return SerializedTeam(
            id = TeamId(team.id.toString()),
            name = team.name,
            version = rules.baseVersion,
            // Right now we just assume that the FUMBBL team matches the given game type
            // We probably need to refine this later.
            type = rules.gameType,
            players = team.players.map { player ->
                val position = jervisRoster.getOrNull(player.positionId.positionId)
                    // A Star Player is not part of a roster, so they are looked up among
                    // the Star Players the ruleset offers as inducements.
                    ?: rules.inducements.findStarPlayer(mapFumbblPositionName(player.position))
                    ?: error("Could not find a position matching [${player.name} - ${player.position}]: ${player.positionId}")

                val type: PlayerType = when (position) {
                    is StarPlayerPosition -> PlayerType.STAR_PLAYER
                    else -> PlayerType.STANDARD // Unclear if this is always true?
                }

                val level: PlayerLevel = when (position) {
                    is StarPlayerPosition -> PlayerLevel.LEGEND
                    else -> PlayerLevel.ROOKIE // Unclear how this is defined
                }

                SerializedPlayer(
                    id = PlayerId(player.id.toString()),
                    name = player.name,
                    number = player.number.playerNo,
                    position = position.id,
                    type = type,
                    statModifiers = emptyList(), // How are these defined?
                    extraSkills = extractExtraSkills(rules, player.skills, position).map { it.serialize() },
                    nigglingInjuries = 0, // Unclear how these are defined
                    missNextGame = false, // Unclear how these are defined
                    starPlayerPoints = player.record.spp,
                    level = level,
                    cost = position.cost + player.skillCosts.sum(),
                    icon = PlayerUiData(
                        sprite = position.icon,
                        portrait = position.portrait,
                    )
                )
            },
            roster = jervisRoster,
            rerolls = team.rerolls,
            apothecaries = if (team.apothecary.equals("yes", ignoreCase = true)) 1 else 0,
            cheerleaders = team.cheerleaders,
            assistantCoaches = team.assistantCoaches,
            treasury = team.treasury,
            fanFactor = team.fanFactor,
            teamValue = team.teamValue,
            currentTeamValue = team.currentTeamValue,
            specialRules = specialRules,
            league = league,
            teamLogo = jervisRoster.logo,
        )
    }

    fun close() {
        client.close()
    }
}
