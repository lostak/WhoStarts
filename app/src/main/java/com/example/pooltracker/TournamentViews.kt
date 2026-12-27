package com.example.pooltracker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random

/** A trophy, for tournaments (Material's "emoji events"). */
val TrophyIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Trophy",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = addPathNodes(
            "M19,5h-2V3H7v2H5C3.9,5,3,5.9,3,7v1c0,2.55,1.92,4.63,4.39,4.94c0.63,1.5,1.98,2.63,3.61,2.96V19H7v2h10v-2h-4v-3.1" +
                "c1.63-0.33,2.98-1.46,3.61-2.96C19.08,12.63,21,10.55,21,8V7C21,5.9,20.1,5,19,5z M5,8V7h2v3.82C5.84,10.4,5,9.3,5,8z" +
                " M19,8c0,1.3-0.84,2.4-2,2.82V7h2V8z"
        ),
        fill = SolidColor(Color.Black)
    ).build()
}

private fun day(ms: Long, zone: ZoneId): String =
    Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))

// ---- Names for rounds, matches and slots -------------------------------------------------

/** "Final", "Semi-finals", "Quarter-finals", "Round of 16" or "Round 2". */
@Composable
fun roundTitle(state: TournamentState, round: Int): String {
    if (state.tournament.format == TournamentFormat.ROUND_ROBIN) return stringResource(R.string.tournament_round_n, round)
    return when (knockoutRoundName(round, state.rounds.size)) {
        RoundName.FINAL -> stringResource(R.string.tournament_round_final)
        RoundName.SEMI_FINALS -> stringResource(R.string.tournament_round_semis)
        RoundName.QUARTER_FINALS -> stringResource(R.string.tournament_round_quarters)
        RoundName.LAST_16 -> stringResource(R.string.tournament_round_last_16)
        null -> stringResource(R.string.tournament_round_n, round)
    }
}

/** "Final", "Semi-final 2", "Quarter-final 3", "Round of 16 · match 5", "Round 2 · match 1". */
@Composable
fun matchTitle(state: TournamentState, match: BracketMatch): String {
    val n = match.index + 1
    if (state.tournament.format == TournamentFormat.ROUND_ROBIN) return stringResource(R.string.tournament_match_in_round, match.round, n)
    return when (knockoutRoundName(match.round, state.rounds.size)) {
        RoundName.FINAL -> stringResource(R.string.tournament_round_final)
        RoundName.SEMI_FINALS -> stringResource(R.string.tournament_match_semi, n)
        RoundName.QUARTER_FINALS -> stringResource(R.string.tournament_match_quarter, n)
        RoundName.LAST_16 -> stringResource(R.string.tournament_match_last_16, n)
        null -> stringResource(R.string.tournament_match_in_round, match.round, n)
    }
}

/** A player's name, "Bye", or "Winner of Semi-final 1". */
@Composable
private fun slotName(state: TournamentState, slot: Slot): String = when (slot) {
    is Slot.Player -> state.playerName(slot.seed)
    is Slot.Bye -> stringResource(R.string.tournament_bye)
    is Slot.WinnerOf -> state.match(slot.matchId)
        ?.let { stringResource(R.string.tournament_winner_of, matchTitle(state, it)) }
        ?: stringResource(R.string.tournament_to_be_decided)
}

/** "Knockout · 6 players · race to 3 · handicap by rating". */
@Composable
fun tournamentSubtitle(t: Tournament): String {
    val format = stringResource(if (t.format == TournamentFormat.KNOCKOUT) R.string.tournament_knockout else R.string.tournament_round_robin)
    val players = pluralText(R.plurals.tournament_players, t.players.size, t.players.size)
    val race = if (t.raceTo == 1) stringResource(R.string.tournament_single_game) else stringResource(R.string.race_to, t.raceTo)
    val parts = mutableListOf(format, players, race)
    if (t.handicap) parts += stringResource(R.string.tournament_handicap_short)
    return parts.joinToString(" · ")
}

/** Where a tournament stands in one line: "Semi-finals · up next: Bo vs Cy", or "Champion: Ann". */
@Composable
fun tournamentStatusLine(state: TournamentState, zone: ZoneId): String {
    state.champion?.let { seed ->
        val name = state.playerName(seed)
        return state.finishedAt?.let { stringResource(R.string.tournament_champion_on, name, day(it, zone)) }
            ?: stringResource(R.string.tournament_champion_line, name)
    }
    val round = roundTitle(state, state.currentRound)
    val playing = state.playing.firstOrNull()
    val next = state.upNext.firstOrNull()
    return when {
        playing != null -> {
            val seeds = playing.seeds!!
            val score = playing.scores ?: listOf(0, 0)
            stringResource(R.string.tournament_status_playing, round, state.playerName(seeds[0]), "${score[0]}–${score[1]}", state.playerName(seeds[1]))
        }
        next != null -> {
            val seeds = next.seeds!!
            stringResource(R.string.tournament_status_next, round, state.playerName(seeds[0]), state.playerName(seeds[1]))
        }
        else -> round
    }
}

// ---- Home-screen card ---------------------------------------------------------------------

/**
 * The home-screen card for a tournament under way: its name, the round and
 * who's on the table or up next. Tapping it opens the bracket.
 */
@Composable
fun TournamentCard(state: TournamentState, zone: ZoneId, onOpen: () -> Unit) {
    val title = state.tournament.name
    val line = tournamentStatusLine(state, zone)
    val progress = stringResource(R.string.tournament_progress, state.played, state.totalMatches)
    val spoken = stringResource(R.string.tournament_card_spoken, title, line, progress)
    val openLabel = stringResource(R.string.tournament_open_bracket_spoken)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(FeltGreenDark)
            .border(1.dp, Brass.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onOpen)
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(CircleShape).background(Brass),
            contentAlignment = Alignment.Center
        ) {
            Icon(TrophyIcon, contentDescription = null, tint = OnBrass, modifier = Modifier.size(22.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = CueCream, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(line, color = CueCream, fontSize = 13.sp)
            Text(progress, color = OnSurfaceMuted, fontSize = 12.sp)
        }
        Spacer(modifier = Modifier.width(4.dp))
        // The whole card opens the bracket; a chevron says so without taking the text's room.
        Icon(Icons.Default.KeyboardArrowRight, contentDescription = null, tint = BrassLight, modifier = Modifier.size(24.dp))
    }
}

/** On a matchup card whose race is a tournament match: "Spring Cup · Semi-final 1", opening the bracket. */
@Composable
fun TournamentMatchTag(state: TournamentState, match: BracketMatch, onOpen: () -> Unit) {
    val label = stringResource(R.string.tournament_match_tag, state.tournament.name, matchTitle(state, match))
    val openLabel = stringResource(R.string.tournament_open_bracket_spoken)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onOpen)
            .heightIn(min = 48.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(TrophyIcon, contentDescription = null, tint = Brass, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(label, color = BrassLight, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
    }
}

// ---- The list of tournaments ---------------------------------------------------------------

/** Every tournament: those under way first, then the finished ones with their champions. */
@Composable
fun TournamentListDialog(
    states: List<TournamentState>,
    zone: ZoneId,
    onOpen: (String) -> Unit,
    onNew: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.closeOnEscape(onClose = onDismiss),
        containerColor = SurfaceVariant,
        tonalElevation = DialogTint,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        icon = { Icon(TrophyIcon, contentDescription = null, tint = Brass) },
        title = { Text(stringResource(R.string.tournaments), modifier = Modifier.semantics { heading() }) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (states.isEmpty()) {
                    Text(stringResource(R.string.tournaments_empty), color = OnSurfaceMuted)
                }
                val (done, going) = states.partition { it.isFinished }
                if (going.isNotEmpty()) {
                    SectionHeading(stringResource(R.string.tournaments_under_way))
                    going.forEach { TournamentListRow(it, zone) { onOpen(it.tournament.id) } }
                }
                if (done.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    SectionHeading(stringResource(R.string.tournaments_past))
                    done.forEach { TournamentListRow(it, zone) { onOpen(it.tournament.id) } }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onNew,
                colors = ButtonDefaults.buttonColors(containerColor = Brass, contentColor = OnBrass)
            ) { Text(stringResource(R.string.tournament_new), fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close), color = OnSurfaceMuted) }
        }
    )
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text,
        color = BrassLight,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        modifier = Modifier
            .padding(vertical = 6.dp)
            .semantics { heading() }
    )
}

@Composable
private fun TournamentListRow(state: TournamentState, zone: ZoneId, onOpen: () -> Unit) {
    val line = tournamentStatusLine(state, zone)
    val subtitle = tournamentSubtitle(state.tournament)
    val spoken = stringResource(R.string.tournament_row_spoken, state.tournament.name, subtitle, line)
    // Every tournament the same height: a long name ends in "…" (TalkBack reads it all).
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(RowSpecs.TOURNAMENT_LIST.height())
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = 6.dp, vertical = 8.dp)
            .clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            TrophyIcon,
            contentDescription = null,
            tint = if (state.isFinished) Brass else OnSurfaceMuted,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                state.tournament.name,
                color = CueCream,
                fontWeight = FontWeight.SemiBold,
                lineHeight = LineSp.NAME.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            RowLine(line, CueCream, fontSize = 13f, lineHeight = LineSp.BODY)
            RowLine(subtitle, OnSurfaceMuted)
        }
    }
}

// ---- New tournament ------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun tournamentChipColors() = FilterChipDefaults.filterChipColors(
    labelColor = CueCream,
    selectedContainerColor = Brass,
    selectedLabelColor = OnBrass
)

/**
 * Set up a tournament: its name, knockout or round robin, who's playing (from
 * everyone on the leaderboard, or new names), seeding by rating or at random,
 * the race length and whether matches are handicapped by rating. The seeds are
 * shown as they'll be, and Shuffle draws again for a random seeding.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NewTournamentDialog(
    knownPlayers: List<String>,
    ratings: () -> Map<String, RatingTrack>,
    zone: ZoneId,
    onCreate: (Tournament) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val tracks = remember { ratings() }
    // Everything here is kept when the phone is turned.
    var name by rememberSaveable {
        mutableStateOf(context.getString(R.string.tournament_default_name, day(System.currentTimeMillis(), zone)))
    }
    var formatKey by rememberSaveable { mutableStateOf(TournamentFormat.KNOCKOUT.key) }
    var seedingKey by rememberSaveable { mutableStateOf(Seeding.RATING.key) }
    var raceTo by rememberSaveable { mutableIntStateOf(DEFAULT_TOURNAMENT_RACE) }
    var handicap by rememberSaveable { mutableStateOf(false) }
    var picked by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    var added by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    var typed by rememberSaveable { mutableStateOf("") }
    var shuffle by rememberSaveable { mutableStateOf(System.currentTimeMillis()) }

    val format = TournamentFormat.fromKey(formatKey) ?: TournamentFormat.KNOCKOUT
    val seeding = Seeding.fromKey(seedingKey)
    val everyone = (knownPlayers + added).distinctBy { playerKey(it) }
    val seeds = seedPlayers(picked, seeding, tracks, Random(shuffle))
    val problem = tournamentProblem(name, picked)

    fun toggle(player: String) {
        val key = playerKey(player)
        picked = ArrayList(if (picked.any { playerKey(it) == key }) picked.filterNot { playerKey(it) == key } else picked + player)
    }
    fun addTyped() {
        val clean = cleanPlayerName(typed)
        if (clean.isEmpty()) return
        val existing = everyone.firstOrNull { playerKey(it) == playerKey(clean) }
        if (existing == null) added = ArrayList(added + clean)
        val who = existing ?: clean
        if (picked.none { playerKey(it) == playerKey(who) }) picked = ArrayList(picked + who)
        typed = ""
    }
    fun start() {
        newTournament(name, format, picked, seeding, raceTo, handicap, tracks, System.currentTimeMillis(), Random(shuffle))
            ?.let(onCreate)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.formDialog().closeOnEscape(onClose = onDismiss),
        properties = formDialogProperties(),
        containerColor = SurfaceVariant,
        tonalElevation = DialogTint,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        icon = { Icon(TrophyIcon, contentDescription = null, tint = Brass) },
        title = { Text(stringResource(R.string.tournament_new), modifier = Modifier.semantics { heading() }) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text(stringResource(R.string.tournament_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    // A hardware keyboard's Enter starts the tournament once it's ready to go.
                    modifier = Modifier
                        .fillMaxWidth()
                        .submitOnEnter(canSubmit = problem == null) { start() }
                )
                Spacer(modifier = Modifier.height(12.dp))
                SectionHeading(stringResource(R.string.tournament_format))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = format == TournamentFormat.KNOCKOUT,
                        onClick = { formatKey = TournamentFormat.KNOCKOUT.key },
                        label = { Text(stringResource(R.string.tournament_knockout)) },
                        colors = tournamentChipColors()
                    )
                    FilterChip(
                        selected = format == TournamentFormat.ROUND_ROBIN,
                        onClick = { formatKey = TournamentFormat.ROUND_ROBIN.key },
                        label = { Text(stringResource(R.string.tournament_round_robin)) },
                        colors = tournamentChipColors()
                    )
                }
                Text(
                    stringResource(if (format == TournamentFormat.KNOCKOUT) R.string.tournament_knockout_hint else R.string.tournament_round_robin_hint),
                    color = OnSurfaceMuted,
                    fontSize = 12.sp
                )

                Spacer(modifier = Modifier.height(12.dp))
                SectionHeading(
                    stringResource(R.string.tournament_players_picked, picked.size, TOURNAMENT_MIN_PLAYERS, TOURNAMENT_MAX_PLAYERS)
                )
                everyone.forEach { player ->
                    val checked = picked.any { playerKey(it) == playerKey(player) }
                    val track = tracks.trackFor(player)
                    // One height for every player: a long name ends in "…".
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { toggle(player) })
                            .height(RowSpecs.TOURNAMENT_PICK.height()),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            player,
                            color = CueCream,
                            lineHeight = LineSp.NAME.sp,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (track.games > 0) {
                            Text(
                                stringResource(R.string.tournament_player_rating, track.rating),
                                color = OnSurfaceMuted,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it.take(30) },
                        label = { Text(stringResource(R.string.tournament_add_player)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { addTyped() }),
                        // Enter on a hardware keyboard adds the name too.
                        modifier = Modifier
                            .weight(1f)
                            .submitOnEnter(canSubmit = typed.isNotBlank()) { addTyped() }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(onClick = { addTyped() }, enabled = typed.isNotBlank()) {
                        Text(stringResource(R.string.action_add), color = ChalkBlue)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                SectionHeading(stringResource(R.string.tournament_seeding))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = seeding == Seeding.RATING,
                        onClick = { seedingKey = Seeding.RATING.key },
                        label = { Text(stringResource(R.string.tournament_seed_by_rating)) },
                        colors = tournamentChipColors()
                    )
                    FilterChip(
                        selected = seeding == Seeding.RANDOM,
                        onClick = { seedingKey = Seeding.RANDOM.key },
                        label = { Text(stringResource(R.string.tournament_seed_random)) },
                        colors = tournamentChipColors()
                    )
                    if (seeding == Seeding.RANDOM) {
                        TextButton(onClick = { shuffle += 1 }) { Text(stringResource(R.string.tournament_shuffle), color = ChalkBlue) }
                    }
                }
                if (seeds.isNotEmpty()) {
                    val list = seeds.mapIndexed { i, p -> "${i + 1}. $p" }.joinToString("   ")
                    Text(
                        list,
                        color = CueCream,
                        fontSize = 13.sp,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                SectionHeading(stringResource(R.string.tournament_each_match))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TOURNAMENT_RACE_PICKS.forEach { n ->
                        val label = if (n == 1) stringResource(R.string.tournament_single_game) else stringResource(R.string.race_to, n)
                        FilterChip(
                            selected = raceTo == n,
                            onClick = { raceTo = n },
                            label = { Text(label) },
                            colors = tournamentChipColors()
                        )
                    }
                }
                val shorter = stringResource(R.string.one_game_shorter)
                val longer = stringResource(R.string.one_game_longer)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { raceTo = (raceTo - 1).coerceAtLeast(TOURNAMENT_RACE_RANGE.first) },
                        enabled = raceTo > TOURNAMENT_RACE_RANGE.first,
                        modifier = Modifier.semantics { contentDescription = shorter }
                    ) { Text("−", fontSize = 18.sp, color = CueCream) }
                    Text(
                        if (raceTo == 1) stringResource(R.string.tournament_single_game) else stringResource(R.string.race_to, raceTo),
                        color = CueCream,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    OutlinedButton(
                        onClick = { raceTo = (raceTo + 1).coerceAtMost(TOURNAMENT_RACE_RANGE.last) },
                        enabled = raceTo < TOURNAMENT_RACE_RANGE.last,
                        modifier = Modifier.semantics { contentDescription = longer }
                    ) { Text("+", fontSize = 18.sp, color = CueCream) }
                }
                val canHandicap = raceTo in RACE_TARGET_RANGE
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = handicap && canHandicap,
                            enabled = canHandicap,
                            role = Role.Switch,
                            onValueChange = { handicap = it }
                        )
                        .heightIn(min = 48.dp)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.tournament_handicap), color = if (canHandicap) CueCream else OnSurfaceMuted)
                        Text(
                            stringResource(if (canHandicap) R.string.tournament_handicap_hint else R.string.tournament_handicap_single),
                            color = OnSurfaceMuted,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(checked = handicap && canHandicap, onCheckedChange = null, enabled = canHandicap)
                }

                Spacer(modifier = Modifier.height(8.dp))
                val count = seeds.size
                val summary = when {
                    problem == TournamentProblem.TOO_FEW -> stringResource(R.string.tournament_too_few, TOURNAMENT_MIN_PLAYERS)
                    problem == TournamentProblem.TOO_MANY -> stringResource(R.string.tournament_too_many, TOURNAMENT_MAX_PLAYERS)
                    problem == TournamentProblem.NO_NAME -> stringResource(R.string.tournament_needs_name)
                    format == TournamentFormat.KNOCKOUT && knockoutByes(count) > 0 -> stringResource(
                        R.string.tournament_summary_knockout_byes,
                        pluralText(R.plurals.tournament_matches, tournamentMatchCount(format, count), tournamentMatchCount(format, count)),
                        pluralText(R.plurals.tournament_byes, knockoutByes(count), knockoutByes(count))
                    )
                    else -> pluralText(R.plurals.tournament_matches, tournamentMatchCount(format, count), tournamentMatchCount(format, count))
                }
                Text(
                    summary,
                    color = if (problem != null) BrassLight else OnSurfaceMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { start() },
                enabled = problem == null,
                colors = ButtonDefaults.buttonColors(containerColor = Brass, contentColor = OnBrass)
            ) { Text(stringResource(R.string.tournament_start), fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = OnSurfaceMuted) }
        }
    )
}

// ---- The bracket ---------------------------------------------------------------------------

/**
 * A tournament's own screen: the champion once there is one, the matches on the
 * table with buttons to record each game (they're saved to the players' matchup
 * like any other), who plays next with Start, then the whole bracket by round
 * (side by side on a tablet) or, for a round robin, the table and every round.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TournamentDialog(
    state: TournamentState,
    matchups: List<Matchup>,
    zone: ZoneId,
    onStart: (String) -> Unit,
    onGameWon: (matchupId: String, team: Int) -> Unit,
    onUndoGame: (matchupId: String, result: GameResult) -> Unit,
    onWalkover: (matchId: String, seed: Int) -> Unit,
    onReopen: (String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val shareTitle = stringResource(R.string.share_tournament_title)
    // The match whose options (walkover, reopen) are open, by id.
    var optionsFor by rememberSaveable { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // Clear of the status bar, nav bar and any cutout; a readable width on a tablet.
        Box(
            modifier = Modifier
                .closeOnEscape(onClose = onDismiss)
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 960.dp)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialThemeBackground())
            ) {
                // Header: close, the name and format, and More options.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(FeltGreenDark)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close), tint = CueCream)
                    }
                    Column(modifier = Modifier.weight(1f).padding(vertical = 6.dp)) {
                        Text(
                            state.tournament.name,
                            color = CueCream,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            lineHeight = 1.25.em,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(tournamentSubtitle(state.tournament), color = OnSurfaceMuted, fontSize = 12.sp, lineHeight = 1.3.em)
                    }
                    // A finished tournament's results, as text for the group chat.
                    if (state.isFinished) {
                        IconButton(onClick = { context.openShareSheet(state.shareText(zone), shareTitle) }) {
                            Icon(Icons.Default.Share, contentDescription = stringResource(R.string.share_tournament_description), tint = CueCream)
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more_options), tint = CueCream)
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, tonalElevation = MenuTint) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.tournament_delete)) },
                                onClick = {
                                    menuOpen = false
                                    confirmDelete = true
                                }
                            )
                        }
                    }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val wide = maxWidth >= 700.dp
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        if (state.isFinished) ChampionBanner(state, zone)

                        if (state.playing.isNotEmpty()) {
                            SectionHeading(stringResource(R.string.tournament_on_the_table))
                            state.playing.forEach { match ->
                                val matchup = match.record?.matchupId?.let { id -> matchups.firstOrNull { it.id == id } }
                                LiveMatchCard(
                                    state = state,
                                    match = match,
                                    matchup = matchup,
                                    onGameWon = onGameWon,
                                    onUndoGame = onUndoGame,
                                    onOptions = { optionsFor = match.id }
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }

                        if (state.upNext.isNotEmpty()) {
                            SectionHeading(stringResource(R.string.tournament_up_next))
                            state.upNext.forEach { match ->
                                UpNextRow(state, match, onStart = { onStart(match.id) }, onOptions = { optionsFor = match.id })
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        if (state.tournament.format == TournamentFormat.ROUND_ROBIN) {
                            SectionHeading(stringResource(R.string.tournament_table))
                            RoundRobinTable(state)
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        SectionHeading(
                            stringResource(
                                if (state.tournament.format == TournamentFormat.KNOCKOUT) R.string.tournament_bracket else R.string.tournament_rounds
                            )
                        )
                        if (wide && state.tournament.format == TournamentFormat.KNOCKOUT) {
                            // A real bracket on a tablet: rounds side by side, each match centred
                            // between the two that feed it.
                            Row(
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .height(IntrinsicSize.Min)
                            ) {
                                state.rounds.forEachIndexed { r, round ->
                                    Column(
                                        modifier = Modifier
                                            .width(230.dp)
                                            .fillMaxHeight()
                                            .padding(end = 12.dp)
                                    ) {
                                        RoundHeading(roundTitle(state, r + 1))
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.SpaceAround
                                        ) {
                                            round.forEach { m -> BracketMatchRow(state, m) { optionsFor = m.id } }
                                        }
                                    }
                                }
                            }
                        } else {
                            state.rounds.forEachIndexed { r, round ->
                                RoundHeading(roundTitle(state, r + 1))
                                state.sittingOut.getOrNull(r)?.let { seed ->
                                    Text(
                                        stringResource(R.string.tournament_sits_out, state.playerName(seed)),
                                        color = OnSurfaceMuted,
                                        fontSize = 12.sp
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    maxItemsInEachRow = if (wide) 3 else 1
                                ) {
                                    round.forEach { m ->
                                        Box(modifier = Modifier.weight(1f)) { BracketMatchRow(state, m) { optionsFor = m.id } }
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(stringResource(R.string.tournament_footer), color = OnSurfaceMuted, fontSize = 12.sp)
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            modifier = Modifier.closeOnEscape(onClose = { confirmDelete = false }),
            containerColor = SurfaceVariant,
            tonalElevation = DialogTint,
            titleContentColor = CueCream,
            textContentColor = CueCream,
            title = { Text(stringResource(R.string.tournament_delete_title, state.tournament.name)) },
            text = { Text(stringResource(R.string.tournament_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text(stringResource(R.string.action_delete), color = LossRed, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel), color = OnSurfaceMuted) }
            }
        )
    }

    optionsFor?.let { id -> state.match(id) }?.let { match ->
        MatchOptionsDialog(
            state = state,
            match = match,
            onStart = { optionsFor = null; onStart(match.id) },
            onWalkover = { seed -> optionsFor = null; onWalkover(match.id, seed) },
            onReopen = { optionsFor = null; onReopen(match.id) },
            onDismiss = { optionsFor = null }
        )
    }
}

/** The screen's background colour, from the theme. */
@Composable
private fun MaterialThemeBackground(): Color = androidx.compose.material3.MaterialTheme.colorScheme.background

@Composable
private fun RoundHeading(text: String) {
    Text(
        text,
        color = CueCream,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .padding(top = 6.dp, bottom = 4.dp)
            .semantics { heading() }
    )
}

/** The champion in brass, with how they won it. */
@Composable
private fun ChampionBanner(state: TournamentState, zone: ZoneId) {
    val seed = state.champion ?: return
    val name = state.playerName(seed)
    val final = state.finalMatch
    val how = when {
        final != null && final.isWalkover -> stringResource(R.string.tournament_won_final_walkover)
        final != null -> {
            val seeds = final.seeds!!
            val side = seeds.indexOf(seed)
            val other = state.playerName(seeds[1 - side])
            val s = final.scores
            if (s != null) stringResource(R.string.tournament_beat_in_final, other, "${s[side]}–${s[1 - side]}")
            else stringResource(R.string.tournament_beat_in_final_plain, other)
        }
        else -> state.table.firstOrNull()?.let { row ->
            stringResource(R.string.tournament_rr_champion_line, row.won, row.played)
        } ?: ""
    }
    val date = state.finishedAt?.let { day(it, zone) }
    val spoken = listOfNotNull(stringResource(R.string.tournament_champion_spoken, name), how, date).joinToString(". ")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(FeltGreenDark)
            .border(2.dp, Brass, RoundedCornerShape(16.dp))
            .padding(14.dp)
            .clearAndSetSemantics {
                contentDescription = spoken
                liveRegion = LiveRegionMode.Polite
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(52.dp).clip(CircleShape).background(Brass),
            contentAlignment = Alignment.Center
        ) {
            Icon(TrophyIcon, contentDescription = null, tint = OnBrass, modifier = Modifier.size(30.dp))
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            ProvideTextStyle(LocalTextStyle.current.copy(lineHeight = 1.3.em)) {
            Text(stringResource(R.string.tournament_champion), color = BrassLight, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(name, color = CueCream, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (how.isNotEmpty()) Text(how, color = CueCream, fontSize = 13.sp)
            date?.let { Text(it, color = OnSurfaceMuted, fontSize = 12.sp) }
            }
        }
    }
    Spacer(modifier = Modifier.height(12.dp))
}

/**
 * A match on the table: the score in each player's colour, the race (and any
 * handicap), who breaks, a button per player to record a game, and Undo.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveMatchCard(
    state: TournamentState,
    match: BracketMatch,
    matchup: Matchup?,
    onGameWon: (String, Int) -> Unit,
    onUndoGame: (String, GameResult) -> Unit,
    onOptions: () -> Unit
) {
    val seeds = match.seeds ?: return
    val names = seeds.map { state.playerName(it) }
    val scores = match.scores ?: listOf(0, 0)
    val targets = match.targets ?: listOf(state.tournament.raceTo, state.tournament.raceTo)
    val teams = names.map { matchup?.teamOfPlayer(it) }
    val colors = teams.mapIndexed { i, t -> t?.let { matchup?.teamColors()?.getOrNull(it - 1) } ?: defaultTeamColor(i) }
    val title = matchTitle(state, match)
    val race = when {
        targets[0] != targets[1] -> stringResource(R.string.tournament_handicap_race, names[0], targets[0], names[1], targets[1])
        targets[0] == 1 -> stringResource(R.string.tournament_single_game)
        else -> stringResource(R.string.race_to, targets[0])
    }
    val breaker = matchup?.nextBreaker()?.let { matchup.teamName(it) }
    val spoken = stringResource(
        R.string.tournament_live_spoken,
        title, race, names[0], scores[0], names[1], scores[1],
        (targets[0] - scores[0]).coerceAtLeast(0), (targets[1] - scores[1]).coerceAtLeast(0)
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceVariant)
            .border(1.dp, Brass.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = BrassLight, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(race, color = OnSurfaceMuted, fontSize = 12.sp)
            }
            TextButton(onClick = onOptions) { Text(stringResource(R.string.tournament_match_options), color = ChalkBlue, fontSize = 13.sp) }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .clearAndSetSemantics {
                    contentDescription = spoken
                    liveRegion = LiveRegionMode.Polite
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                names[0],
                color = readableText(colors[0]),
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                "${scores[0]} – ${scores[1]}",
                color = CueCream,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            Text(
                names[1],
                color = readableText(colors[1]),
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        breaker?.let {
            Text(
                stringResource(R.string.tournament_breaks, it),
                color = OnSurfaceMuted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (matchup == null || teams.any { it == null }) {
            Text(stringResource(R.string.tournament_matchup_missing), color = OnSurfaceMuted, fontSize = 12.sp)
            return@Column
        }
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            names.forEachIndexed { i, n ->
                Button(
                    onClick = { onGameWon(matchup.id, teams[i]!!) },
                    colors = ButtonDefaults.buttonColors(containerColor = colors[i], contentColor = contrastingTextColor(colors[i])),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.tournament_won_a_game, n), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
            }
        }
        val started = match.record?.raceStartedAt
        val last = matchup.history.lastOrNull()?.takeIf { started != null && it.timestamp >= started }
        if (last != null) {
            TextButton(
                onClick = { onUndoGame(matchup.id, last) },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(stringResource(R.string.tournament_undo_game, matchup.teamName(last.winnerTeam)), color = ChalkBlue)
            }
        }
    }
}

/** A match ready to play: who's in it and a Start button. */
@Composable
private fun UpNextRow(state: TournamentState, match: BracketMatch, onStart: () -> Unit, onOptions: () -> Unit) {
    val seeds = match.seeds ?: return
    val title = matchTitle(state, match)
    val a = state.playerName(seeds[0])
    val b = state.playerName(seeds[1])
    val versus = stringResource(R.string.tournament_versus, a, b)
    val startLabel = stringResource(R.string.tournament_start_match_spoken, title, a, b)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onOptions)
                .heightIn(min = 48.dp)
                .padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            Text(title, color = OnSurfaceMuted, fontSize = 12.sp)
            Text(versus, color = CueCream, fontWeight = FontWeight.SemiBold)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Button(
            onClick = onStart,
            colors = ButtonDefaults.buttonColors(containerColor = Brass, contentColor = OnBrass),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .semantics { contentDescription = startLabel }
        ) { Text(stringResource(R.string.tournament_start_match), fontWeight = FontWeight.Bold) }
    }
}

/**
 * One match in the bracket: each side with its seed and score, the winner in
 * bold with a tick, a bye or "Winner of Semi-final 1" while it's waiting.
 * Tapping a match that can be played (or was a walkover) opens its options.
 */
@Composable
private fun BracketMatchRow(state: TournamentState, match: BracketMatch, onOptions: () -> Unit) {
    val title = matchTitle(state, match)
    val names = match.slots.map { slotName(state, it) }
    val scores = match.scores
    val status = when (match.status) {
        MatchStatus.WAITING -> stringResource(R.string.tournament_status_waiting)
        MatchStatus.READY -> stringResource(R.string.tournament_status_ready)
        MatchStatus.PLAYING -> stringResource(R.string.tournament_status_on_table)
        MatchStatus.DONE -> if (match.isWalkover) stringResource(R.string.tournament_status_walkover) else null
        MatchStatus.BYE -> null
    }
    val spoken = when (match.status) {
        MatchStatus.BYE -> stringResource(R.string.tournament_bye_spoken, title, match.winnerSeed?.let { state.playerName(it) } ?: "")
        MatchStatus.DONE -> {
            val seeds = match.seeds!!
            val w = seeds.indexOf(match.winnerSeed ?: seeds[0])
            val winner = state.playerName(seeds[w])
            val loser = state.playerName(seeds[1 - w])
            if (scores != null) stringResource(R.string.tournament_result_spoken, title, winner, loser, scores[w], scores[1 - w])
            else stringResource(R.string.tournament_walkover_spoken, title, winner, loser)
        }
        else -> listOfNotNull(stringResource(R.string.tournament_versus_spoken, title, names[0], names[1]), status).joinToString(". ")
    }
    val actionable = match.status == MatchStatus.READY || match.status == MatchStatus.PLAYING || match.isWalkover
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(shape)
            .background(SurfaceVariant)
            .border(1.dp, if (match.status == MatchStatus.PLAYING) Brass else OnSurfaceMuted.copy(alpha = 0.25f), shape)
            .then(if (actionable) Modifier.clickable(role = Role.Button, onClick = onOptions).heightIn(min = 48.dp) else Modifier)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .clearAndSetSemantics { contentDescription = spoken }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = OnSurfaceMuted, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            status?.let { Text(it, color = if (match.status == MatchStatus.PLAYING) BrassLight else OnSurfaceMuted, fontSize = 11.sp) }
        }
        match.slots.forEachIndexed { i, slot ->
            val seed = (slot as? Slot.Player)?.seed
            val won = seed != null && seed == match.winnerSeed && match.status == MatchStatus.DONE
            val lost = match.status == MatchStatus.DONE && seed != null && !won
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 1.dp)) {
                Text(
                    seed?.let { "${it + 1}" } ?: "",
                    color = OnSurfaceMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.width(22.dp)
                )
                Text(
                    names[i],
                    color = when {
                        slot !is Slot.Player -> OnSurfaceMuted
                        lost -> OnSurfaceMuted
                        else -> CueCream
                    },
                    fontWeight = if (won) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (won) Icon(Icons.Default.Check, contentDescription = null, tint = Brass, modifier = Modifier.size(16.dp))
                scores?.let {
                    Text(
                        "${it[i]}",
                        color = if (won) CueCream else OnSurfaceMuted,
                        fontWeight = if (won) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        }
    }
}

/** The round-robin table: matches played, won and lost, and the game difference. */
@Composable
private fun RoundRobinTable(state: TournamentState) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth().clearAndSetSemantics { }) {
            Text("", modifier = Modifier.weight(1f))
            listOf(R.string.tournament_col_played, R.string.tournament_col_won, R.string.tournament_col_lost, R.string.tournament_col_games).forEach {
                Text(stringResource(it), color = OnSurfaceMuted, fontSize = 11.sp, textAlign = TextAlign.End, modifier = Modifier.width(40.dp))
            }
        }
        HorizontalDivider(color = OnSurfaceMuted.copy(alpha = 0.25f))
        state.table.forEachIndexed { i, row ->
            val name = state.playerName(row.seed)
            val diff = signedPoints(row.gameDifference)
            val spoken = stringResource(
                R.string.tournament_table_spoken, i + 1, name, row.played, row.won, row.lost, row.gamesFor, row.gamesAgainst
            )
            val leader = i == 0 && row.played > 0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clearAndSetSemantics { contentDescription = spoken },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${i + 1}", color = OnSurfaceMuted, fontSize = 12.sp, modifier = Modifier.width(22.dp))
                Text(
                    name,
                    color = CueCream,
                    fontWeight = if (leader) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                listOf("${row.played}", "${row.won}", "${row.lost}", diff).forEach {
                    Text(it, color = CueCream, textAlign = TextAlign.End, modifier = Modifier.width(40.dp))
                }
            }
        }
    }
}

/**
 * What can be done with one match: start it, give one player a walkover (when
 * someone has to go home), or reopen a walkover so it can be played.
 */
@Composable
private fun MatchOptionsDialog(
    state: TournamentState,
    match: BracketMatch,
    onStart: () -> Unit,
    onWalkover: (Int) -> Unit,
    onReopen: () -> Unit,
    onDismiss: () -> Unit
) {
    val seeds = match.seeds
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.closeOnEscape(onClose = onDismiss),
        containerColor = SurfaceVariant,
        tonalElevation = DialogTint,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        title = { Text(matchTitle(state, match), modifier = Modifier.semantics { heading() }) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (seeds != null) {
                    Text(stringResource(R.string.tournament_versus, state.playerName(seeds[0]), state.playerName(seeds[1])), fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(8.dp))
                }
                when {
                    match.isWalkover -> Text(stringResource(R.string.tournament_reopen_hint), color = OnSurfaceMuted, fontSize = 13.sp)
                    seeds != null && match.status != MatchStatus.DONE -> {
                        if (match.status == MatchStatus.READY) {
                            Button(
                                onClick = onStart,
                                colors = ButtonDefaults.buttonColors(containerColor = Brass, contentColor = OnBrass),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) { Text(stringResource(R.string.tournament_start_match), fontWeight = FontWeight.Bold) }
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                        Text(stringResource(R.string.tournament_walkover_hint), color = OnSurfaceMuted, fontSize = 13.sp)
                        seeds.forEach { seed ->
                            OutlinedButton(
                                onClick = { onWalkover(seed) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 6.dp)
                            ) { Text(stringResource(R.string.tournament_give_walkover, state.playerName(seed)), color = CueCream) }
                        }
                    }
                    else -> Text(stringResource(R.string.tournament_nothing_to_do), color = OnSurfaceMuted, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            if (match.isWalkover) {
                TextButton(onClick = onReopen) { Text(stringResource(R.string.tournament_reopen), color = Brass, fontWeight = FontWeight.Bold) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close), color = Brass) }
            }
        },
        dismissButton = if (match.isWalkover) {
            { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = OnSurfaceMuted) } }
        } else null
    )
}
