package com.example.pooltracker

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Simple local persistence using SharedPreferences + JSON.
 * Good enough for a lightweight tracker with no backend.
 */
object Storage {
    private const val PREFS = "pool_tracker_prefs"
    private const val KEY_MATCHUPS = "matchups_json"

    fun save(context: Context, matchups: List<Matchup>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MATCHUPS, encode(matchups))
            .apply()
    }

    private const val KEY_HAPTICS = "haptics_on"
    private const val KEY_SHOT_CLOCK = "shot_clock_seconds"
    private const val KEY_SHOT_CLOCK_BEEPS = "shot_clock_beeps"

    /** The scoreboard's shot clock in seconds, 0 for off (the default). */
    fun loadShotClock(context: Context): Int =
        shotClockLength(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_SHOT_CLOCK, 0))

    fun saveShotClock(context: Context, seconds: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_SHOT_CLOCK, seconds).apply()
    }

    /** Whether the shot clock beeps as well as buzzing; on unless turned off. */
    fun loadShotClockBeeps(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SHOT_CLOCK_BEEPS, true)

    fun saveShotClockBeeps(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_SHOT_CLOCK_BEEPS, on).apply()
    }

    /** Whether recording a result vibrates; on unless the player turned it off. */
    fun loadHaptics(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_HAPTICS, true)

    fun saveHaptics(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HAPTICS, on)
            .apply()
    }

    private const val KEY_THEME = "theme_mode"

    /**
     * The player's theme (More options > Theme). The first time it's asked for, the
     * default is saved so it can't change under them later: dark for anyone who already
     * has games saved (the only look they've known), System default for a new install.
     */
    fun loadThemeMode(context: Context): ThemeMode {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString(KEY_THEME, null)?.let { return ThemeMode.fromKey(it) }
        val mode = defaultThemeMode(hasSavedGames = prefs.getString(KEY_MATCHUPS, null) != null)
        saveThemeMode(context, mode)
        return mode
    }

    fun saveThemeMode(context: Context, mode: ThemeMode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME, mode.key)
            .apply()
    }

    private const val KEY_UPDATE_ASK = "update_last_ask"

    /** When the app last showed Google Play's update sheet, and for which version (see [shouldOfferUpdate]). */
    fun loadUpdateAsk(context: Context): UpdateAsk? =
        UpdateAsk.decode(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_UPDATE_ASK, null))

    fun saveUpdateAsk(context: Context, ask: UpdateAsk) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_UPDATE_ASK, ask.encode())
            .apply()
    }

    private const val KEY_RECAP_DISMISSED = "recap_dismissed_start"

    /** The start of the session whose recap card was closed with its ×, or null (see [nightRecap]). */
    fun loadDismissedRecap(context: Context): Long? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_RECAP_DISMISSED, -1L).takeIf { it >= 0 }

    fun saveDismissedRecap(context: Context, sessionStart: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_RECAP_DISMISSED, sessionStart)
            .apply()
    }

    private const val KEY_DISMISSED_TIPS = "dismissed_tips"

    /** Getting-started tips put away with "Got it" or "Hide tips" (see [nextTip]). */
    fun loadDismissedTips(context: Context): Set<String> =
        decodeDismissedTips(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DISMISSED_TIPS, null))

    fun saveDismissedTips(context: Context, keys: Set<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DISMISSED_TIPS, encodeDismissedTips(keys))
            .apply()
    }

    private const val KEY_WIDGET_RECORD = "widget_last_record"
    private const val KEY_WIDGET_PIN = "widget_pin_"

    /** The matchup id home-screen widget [widgetId] is pinned to, or null to follow the latest. */
    fun loadWidgetPin(context: Context, widgetId: Int): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_WIDGET_PIN + widgetId, null)

    /** Pin widget [widgetId] to [matchupId]; null makes it follow the latest again (and forgets it). */
    fun saveWidgetPin(context: Context, widgetId: Int, matchupId: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .apply { if (matchupId == null) remove(KEY_WIDGET_PIN + widgetId) else putString(KEY_WIDGET_PIN + widgetId, matchupId) }
            .apply()
    }

    private const val KEY_WIDGET_SETUP = "widget_setup_pending"

    /** Note a widget the launcher just added at the app's request (see [PendingWidgetSetup]). */
    fun savePendingWidgetSetup(context: Context, setup: PendingWidgetSetup) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_WIDGET_SETUP, setup.encode())
            .apply()
    }

    /** The widget waiting for its picker, if any, clearing it so it's only handled once. */
    fun takePendingWidgetSetup(context: Context): PendingWidgetSetup? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_WIDGET_SETUP, null) ?: return null
        prefs.edit().remove(KEY_WIDGET_SETUP).apply()
        return PendingWidgetSetup.decode(raw)
    }

    /**
     * Call [onChange] whenever a widget is noted for setup, until the returned
     * function is called. The caller keeps the listener alive by holding that function.
     */
    fun watchPendingWidgetSetup(context: Context, onChange: () -> Unit): () -> Unit {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_WIDGET_SETUP) onChange()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    /** The result last saved from the home-screen widget, for its Undo. */
    fun loadWidgetRecord(context: Context): WidgetRecord? =
        WidgetRecord.decode(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_WIDGET_RECORD, null))

    fun saveWidgetRecord(context: Context, record: WidgetRecord?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_WIDGET_RECORD, record?.encode())
            .apply()
    }

    private const val KEY_GAME_NIGHTS = "game_nights_json"

    /** Every game night, oldest first; the last may still be on (see GameNight.kt). */
    fun loadGameNights(context: Context): List<GameNight> =
        decodeGameNights(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_GAME_NIGHTS, null))

    fun saveGameNights(context: Context, nights: List<GameNight>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_GAME_NIGHTS, encodeGameNights(nights))
            .apply()
    }

    private const val KEY_KILLER = "killer_json"

    /** The game of Killer under way (or the last one finished), or null (see Killer.kt). */
    fun loadKiller(context: Context): KillerGame? =
        decodeKiller(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_KILLER, null))

    fun saveKiller(context: Context, game: KillerGame?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .apply { if (game == null) remove(KEY_KILLER) else putString(KEY_KILLER, game.encode()) }
            .apply()
    }

    private const val KEY_POINTS = "points_json"

    /** The games being counted in points, one a matchup (see Points.kt). */
    fun loadPoints(context: Context): List<PointsGame> =
        decodePoints(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_POINTS, null))

    fun savePoints(context: Context, games: List<PointsGame>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_POINTS, encodePoints(games))
            .apply()
    }

    private const val KEY_TOURNAMENTS = "tournaments_json"

    /** Every tournament, under way and finished (see Tournament.kt). */
    fun loadTournaments(context: Context): MutableList<Tournament> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TOURNAMENTS, null)
            ?.let { runCatching { decodeTournaments(it) }.getOrNull() } ?: mutableListOf()

    fun saveTournaments(context: Context, tournaments: List<Tournament>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TOURNAMENTS, encodeTournaments(tournaments))
            .apply()
    }

    /** The saved JSON for [tournaments]; also what a backup file carries. */
    fun encodeTournaments(tournaments: List<Tournament>): String {
        val arr = JSONArray()
        for (t in tournaments) {
            val obj = JSONObject()
                .put("id", t.id)
                .put("name", t.name)
                .put("format", t.format.key)
                .put("players", JSONArray(t.players))
                .put("raceTo", t.raceTo)
                .put("handicap", t.handicap)
                .put("seeding", t.seeding.key)
                .put("createdAt", t.createdAt)
            val recs = JSONArray()
            for (r in t.records) {
                val ro = JSONObject()
                    .put("match", r.matchId)
                    .put("players", JSONArray(r.players))
                    .put("scores", JSONArray(r.scores))
                if (r.matchupId != null) ro.put("matchupId", r.matchupId)
                if (r.raceStartedAt != null) ro.put("raceStartedAt", r.raceStartedAt)
                if (r.targets.isNotEmpty()) ro.put("targets", JSONArray(r.targets))
                if (r.winner != null) ro.put("winner", r.winner)
                if (r.endedAt != null) ro.put("endedAt", r.endedAt)
                if (r.walkover) ro.put("walkover", true)
                recs.put(ro)
            }
            obj.put("matches", recs)
            arr.put(obj)
        }
        return arr.toString()
    }

    /**
     * Tournaments from saved JSON. One that doesn't make sense (an unknown format,
     * too few or repeated players) is skipped rather than failing the rest, and so
     * is a match record that doesn't fit.
     */
    fun decodeTournaments(json: String): MutableList<Tournament> {
        val out = mutableListOf<Tournament>()
        val arr = JSONArray(json)
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val format = TournamentFormat.fromKey(obj.optString("format", "")) ?: continue
            val id = obj.optString("id", "")
            if (id.isBlank()) continue
            val players = obj.optJSONArray("players")?.let { a -> (0 until a.length()).map { a.optString(it, "").trim() } } ?: continue
            if (players.any { it.isEmpty() } || players.map { playerKey(it) }.distinct().size != players.size) continue
            if (players.size !in TOURNAMENT_MIN_PLAYERS..TOURNAMENT_MAX_PLAYERS) continue
            val raceTo = obj.optInt("raceTo", DEFAULT_TOURNAMENT_RACE).takeIf { it in TOURNAMENT_RACE_RANGE } ?: DEFAULT_TOURNAMENT_RACE
            val records = mutableListOf<MatchRecord>()
            val recs = obj.optJSONArray("matches") ?: JSONArray()
            for (j in 0 until recs.length()) {
                val ro = recs.optJSONObject(j) ?: continue
                val matchId = ro.optString("match", "")
                if (matchId.isBlank()) continue
                fun ints(key: String) = ro.optJSONArray(key)?.let { a -> (0 until a.length()).map { a.optInt(it, -1) } }
                val recPlayers = ro.optJSONArray("players")?.let { a -> (0 until a.length()).map { a.optString(it, "") } } ?: continue
                if (recPlayers.size != 2 || recPlayers.any { it.isBlank() }) continue
                val scores = ints("scores")?.takeIf { s -> s.size == 2 && s.all { it >= 0 } } ?: listOf(0, 0)
                val targets = ints("targets")?.takeIf { t -> t.size == 2 && t.all { it in TOURNAMENT_RACE_RANGE } } ?: emptyList()
                val winner = if (ro.has("winner") && !ro.isNull("winner")) ro.optInt("winner", -1).takeIf { it == 0 || it == 1 } else null
                val walkover = ro.optBoolean("walkover", false)
                if (walkover && winner == null) continue
                if (records.any { it.matchId == matchId }) continue
                records += MatchRecord(
                    matchId = matchId,
                    players = recPlayers,
                    matchupId = if (ro.has("matchupId") && !ro.isNull("matchupId")) ro.getString("matchupId") else null,
                    raceStartedAt = if (ro.has("raceStartedAt") && !ro.isNull("raceStartedAt")) ro.getLong("raceStartedAt") else null,
                    targets = targets,
                    scores = scores,
                    winner = winner,
                    endedAt = if (ro.has("endedAt") && !ro.isNull("endedAt")) ro.getLong("endedAt") else null,
                    walkover = walkover
                )
            }
            if (out.any { it.id == id }) continue
            out += Tournament(
                id = id,
                name = obj.optString("name", "").trim().ifEmpty { "Tournament" },
                format = format,
                players = players,
                raceTo = raceTo,
                handicap = obj.optBoolean("handicap", false) && raceTo in RACE_TARGET_RANGE,
                seeding = Seeding.fromKey(obj.optString("seeding", "")),
                createdAt = obj.optLong("createdAt", 0L),
                records = records
            )
        }
        return out
    }

    private const val KEY_MATCHUPS_COPY = "matchups_json_copy"
    private const val KEY_MATCHUPS_COPY_DAY = "matchups_copy_day"
    private const val KEY_MATCHUPS_DAMAGED = "matchups_json_damaged"

    /**
     * The saved matchups. A damaged save never stops the app from opening: what can be
     * read is kept, with the day's copy filling in what can't, and the damaged text is put
     * aside before anything is written over it. A save that reads cleanly becomes the copy, once a day.
     */
    fun load(context: Context): MutableList<Matchup> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY_MATCHUPS, null) ?: return mutableListOf()
        val clean = runCatching { decode(json) }.getOrNull()
        if (clean != null) {
            val today = System.currentTimeMillis() / DAY_MS
            if (clean.isNotEmpty() && prefs.getLong(KEY_MATCHUPS_COPY_DAY, -1L) != today) {
                prefs.edit().putString(KEY_MATCHUPS_COPY, json).putLong(KEY_MATCHUPS_COPY_DAY, today).apply()
            }
            return clean
        }
        prefs.edit().putString(KEY_MATCHUPS_DAMAGED, json).apply()
        return rescue(json, prefs.getString(KEY_MATCHUPS_COPY, null))
    }

    private const val DAY_MS = 24L * 60 * 60 * 1000

    /**
     * What's left of a damaged save: every matchup in [json] that reads on its own, and from
     * the [copy] the ones that don't (all of them when [json] isn't a list at all).
     */
    fun rescue(json: String, copy: String?): MutableList<Matchup> {
        val kept = salvage(json)
        val have = kept.map { it.id }.toSet()
        copy?.let { salvage(it) }?.filterTo(kept) { it.id !in have }
        return kept
    }

    /** The matchups in [json] that can be read, one by one; none when it isn't a list. */
    private fun salvage(json: String): MutableList<Matchup> {
        val arr = runCatching { JSONArray(json) }.getOrNull() ?: return mutableListOf()
        val out = mutableListOf<Matchup>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            runCatching { decode(JSONArray().put(item).toString()) }.getOrNull()?.let { out.addAll(it) }
        }
        return out
    }

    /** The saved JSON for [matchups]. Split out from [save] so it can be unit-tested. */
    fun encode(matchups: List<Matchup>): String {
        val arr = JSONArray()
        for (m in matchups) {
            val obj = JSONObject()
            obj.put("id", m.id)
            val teamsArr = JSONArray()
            for (t in m.teams) teamsArr.put(teamToJson(t))
            obj.put("teams", teamsArr)
            val historyArr = JSONArray()
            for (h in m.history) {
                val hObj = JSONObject()
                hObj.put("timestamp", h.timestamp)
                hObj.put("winnerTeam", h.winnerTeam)
                if (h.breakerTeam != null) hObj.put("breakerTeam", h.breakerTeam)
                if (h.how != null) hObj.put("how", h.how.storageKey)
                if (h.points != null) hObj.put("points", JSONArray(h.points))
                historyArr.put(hObj)
            }
            obj.put("history", historyArr)
            if (m.solidsTeam != null) obj.put("solidsTeam", m.solidsTeam)
            obj.put("breakRule", m.breakRule.storageKey)
            // Only while that team is still in the matchup.
            if (m.firstBreaker != null) obj.put("firstBreakerTeamId", m.firstBreakerId)
            if (m.rackStartedAt != null) obj.put("rackStartedAt", m.rackStartedAt)
            if (m.archived) obj.put("archived", true)
            if (m.races.isNotEmpty()) {
                val racesArr = JSONArray()
                for (r in m.races) {
                    val raceObj = JSONObject().put("target", r.target).put("startedAt", r.startedAt)
                    // A handicapped race keeps each team's number; older versions just see the longest.
                    if (r.isHandicapped) raceObj.put("targets", JSONArray(r.targets))
                    racesArr.put(raceObj)
                }
                obj.put("races", racesArr)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    /**
     * Matchups from saved JSON, including older saves: teams saved before they had
     * ids get [legacyTeamId]s, and a coin toss saved by position ("firstBreaker": 2)
     * is moved onto that team's id.
     */
    fun decode(json: String): MutableList<Matchup> {
        val result = mutableListOf<Matchup>()
        val arr = JSONArray(json)
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val id = obj.getString("id")

            // Current format stores an ordered "teams" array. Older saves stored
            // exactly two teams under "teamA"/"teamB"; fall back to those so
            // existing data keeps working.
            val teams = mutableListOf<Team>()
            val teamsArr = obj.optJSONArray("teams")
            if (teamsArr != null) {
                for (j in 0 until teamsArr.length()) teams.add(parseTeam(teamsArr.get(j), legacyTeamId(id, j + 1)))
            } else {
                if (obj.has("teamA")) teams.add(parseTeam(obj.get("teamA"), legacyTeamId(id, 1)))
                if (obj.has("teamB")) teams.add(parseTeam(obj.get("teamB"), legacyTeamId(id, teams.size + 1)))
            }
            if (teams.size < 2) continue

            val history = mutableListOf<GameResult>()
            val historyArr = obj.optJSONArray("history") ?: JSONArray()
            for (j in 0 until historyArr.length()) {
                val hObj = historyArr.getJSONObject(j)
                val winner = hObj.getInt("winnerTeam")
                // Drop results pointing at a team that no longer exists.
                if (winner in 1..teams.size) {
                    // Who broke: missing in older saves, and dropped if it names a team that's gone.
                    val breaker = if (hObj.has("breakerTeam") && !hObj.isNull("breakerTeam")) {
                        hObj.optInt("breakerTeam", 0).takeIf { it in 1..teams.size }
                    } else null
                    // How it was won: only kept while it fits who broke.
                    val how = HowWon.fromStorage(hObj.optString("how", ""))?.takeIf { it in HowWon.choices(winner, breaker) }
                    // The points of a game played for points: one number a team, or none at all.
                    val points = hObj.optJSONArray("points")
                        ?.let { a -> (0 until a.length()).mapNotNull { a.opt(it) as? Int } }
                        ?.takeIf { it.size == teams.size }
                    history.add(GameResult(hObj.getLong("timestamp"), winner, breaker, how, points))
                }
            }

            val solidsTeam = if (obj.has("solidsTeam") && !obj.isNull("solidsTeam")) {
                obj.getInt("solidsTeam").takeIf { it in 1..teams.size }
            } else null

            val breakRule = BreakRule.fromStorage(obj.optString("breakRule", ""))
            val firstBreakerId = firstBreakerTeamId(
                teams = teams,
                savedId = if (obj.has("firstBreakerTeamId") && !obj.isNull("firstBreakerTeamId")) obj.getString("firstBreakerTeamId") else null,
                legacyPosition = if (obj.has("firstBreaker") && !obj.isNull("firstBreaker")) obj.optInt("firstBreaker", 0) else null
            )

            result.add(
                Matchup(
                    id = id,
                    teams = teams,
                    history = history,
                    solidsTeam = solidsTeam,
                    breakRule = breakRule,
                    firstBreakerId = firstBreakerId,
                    rackStartedAt = if (obj.has("rackStartedAt") && !obj.isNull("rackStartedAt")) obj.getLong("rackStartedAt") else null,
                    archived = obj.optBoolean("archived", false),
                    races = parseRaces(obj.optJSONArray("races"))
                )
            )
        }
        return result
    }

    /**
     * The id given to a team saved before teams had ids: fixed by matchup and
     * position, so loading the same old save twice gives the same ids. It is
     * written back with the team on the next save and never changes after that.
     */
    fun legacyTeamId(matchupId: String, position: Int): String = "$matchupId/team$position"

    /**
     * Who won the toss, as a team id: the saved id if that team is still there,
     * otherwise an older save's 1-based [legacyPosition] turned into that team's id.
     */
    fun firstBreakerTeamId(teams: List<Team>, savedId: String?, legacyPosition: Int?): String? {
        if (savedId != null) return savedId.takeIf { id -> teams.any { it.id == id } }
        return legacyPosition?.let { teams.getOrNull(it - 1)?.id }
    }

    /** Saved races; missing in older saves, and any with a nonsense length are skipped. */
    private fun parseRaces(arr: JSONArray?): List<Race> {
        if (arr == null) return emptyList()
        val out = mutableListOf<Race>()
        for (i in 0 until arr.length()) {
            val r = arr.optJSONObject(i) ?: continue
            val target = r.optInt("target", 0)
            // A race to 1 is a tournament's single-game match; anything else starts at 2.
            if (target !in TOURNAMENT_RACE_RANGE || !r.has("startedAt")) continue
            val startedAt = r.getLong("startedAt")
            // Each team's games in a handicapped race; a list that doesn't fit is read as an even race.
            val targets = r.optJSONArray("targets")?.let { arr -> (0 until arr.length()).map { arr.optInt(it, 0) } }
            val race = targets?.takeIf { t -> t.size >= 2 && t.all { it in RACE_SPOT_RANGE } && t.maxOrNull() == target }
                ?.let { raceOf(it, startedAt) }
            out.add(race ?: Race(target, startedAt))
        }
        return out
    }

    private fun teamToJson(team: Team): JSONObject {
        val obj = JSONObject()
        obj.put("id", team.id)
        if (team.name != null) obj.put("name", team.name)
        obj.put("players", JSONArray(team.players))
        if (team.colorArgb != null) obj.put("colorArgb", team.colorArgb)
        return obj
    }

    private fun parseTeam(raw: Any, fallbackId: String): Team {
        return when (raw) {
            is JSONObject -> {
                val name = if (raw.has("name") && !raw.isNull("name")) raw.getString("name") else null
                val players = raw.optJSONArray("players")?.toStringList() ?: emptyList()
                val colorArgb = if (raw.has("colorArgb") && !raw.isNull("colorArgb")) raw.getInt("colorArgb") else null
                val id = if (raw.has("id") && !raw.isNull("id")) raw.getString("id").ifBlank { fallbackId } else fallbackId
                Team(name = name, players = players, colorArgb = colorArgb, id = id)
            }
            is JSONArray -> Team(name = null, players = raw.toStringList(), id = fallbackId)
            else -> Team(id = fallbackId)
        }
    }

    private fun JSONArray.toStringList(): List<String> {
        val list = mutableListOf<String>()
        for (i in 0 until length()) list.add(getString(i))
        return list
    }
}
