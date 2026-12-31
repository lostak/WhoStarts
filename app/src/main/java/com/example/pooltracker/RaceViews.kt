package com.example.pooltracker

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Material's "flag" icon (not in the core icon set), for races. */
val FlagIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Flag",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = addPathNodes("M14.4,6L14,4H5v17h2v-7h5.6l0.4,2h7V6z"),
        fill = SolidColor(Color.Black)
    ).build()
}

/**
 * The race strip on a matchup card. While a race is on: "Race to 5", whose
 * side it's on ("Ann on the hill") and the score in each team's colour, with a
 * button to stop the race. Just after it's won: "Ann won the race to 5 · 5–3"
 * and Race again. TalkBack reads the strip as one sentence.
 */
@Composable
fun RaceRow(
    matchup: Matchup,
    state: RaceState,
    colors: List<Color>,
    onRaceAgain: () -> Unit,
    onStop: () -> Unit
) {
    val winnerColor = state.winner?.let { colors.getOrElse(it - 1) { BrassGold } }
    val accent = winnerColor ?: Brass
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(FlagIcon, contentDescription = null, tint = readableText(accent), modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(10.dp))
        if (state.isOver) {
            Text(
                matchup.raceResultLabel(state),
                color = CueCream,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp)
                    .semantics { contentDescription = matchup.raceResultDescription(state) }
            )
            val context = LocalContext.current
            val raceAgainDescription = if (state.isHandicapped) {
                val each = (1..matchup.teamCount).joinToString(", ") {
                    context.getString(R.string.handicap_team_to, matchup.teamName(it), state.targetFor(it))
                }
                stringResource(R.string.race_again_handicap_description, each)
            } else stringResource(R.string.race_again_description, state.target)
            // With no room for it here it's in the long-press menu.
            if (!isTight()) {
                IconButton(onClick = { context.shareRacePicture(matchup, state) }) {
                    Icon(Icons.Default.Share, contentDescription = stringResource(R.string.race_share), tint = Brass, modifier = Modifier.size(20.dp))
                }
            }
            TextButton(
                onClick = onRaceAgain,
                modifier = Modifier.semantics { contentDescription = raceAgainDescription }
            ) {
                Text(stringResource(R.string.race_again), color = Brass, fontWeight = FontWeight.Bold)
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 4.dp)
                    .clearAndSetSemantics {
                        contentDescription = matchup.raceDescription(state)
                        liveRegion = LiveRegionMode.Polite
                    }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.race_to_length, state.lengthLabel()),
                        color = Brass,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        matchup.raceStatusLabel(state),
                        color = OnSurfaceMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                RaceScoreLine(matchup = matchup, state = state, colors = colors)
            }
            IconButton(onClick = onStop) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = stringResource(R.string.stop_race),
                    tint = OnSurfaceMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * "Ann  3 – 2  Bo" head-to-head (names trimmed to fit, scores in team colours),
 * or "A 2 · B 2 · C 1" with the form badges for three teams or more.
 */
@Composable
private fun RaceScoreLine(matchup: Matchup, state: RaceState, colors: List<Color>) {
    fun color(i: Int) = colors.getOrElse(i) { BrassGold }
    if (matchup.isHeadToHead) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                matchup.teamName(1),
                color = CueCream,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("${state.scores[0]}", color = readableText(color(0)), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("  –  ", color = OnSurfaceMuted, fontSize = 16.sp)
            Text("${state.scores[1]}", color = readableText(color(1)), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                matchup.teamName(2),
                color = CueCream,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    } else {
        val badges = matchup.formBadges()
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            state.scores.forEachIndexed { i, score ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(color(i))
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(badges.getOrElse(i) { "?" }, color = CueCream, fontSize = 13.sp)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("$score", color = readableText(color(i)), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Pick a race length and start it: quick picks (3, 5, 7, 9) and a − / + stepper
 * for anything from 2 to 25. Starts on the last length played here.
 *
 * Head-to-head, a Handicap section can give one side a head start: **Even**,
 * **Fair by rating** (the stronger side races to the length picked and the
 * other to whatever makes it closest to 50–50, from everyone's skill rating),
 * or **Custom** (pick who races to fewer games, and how many). [ratings] is only
 * worked out when the dialog opens.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StartRaceDialog(
    matchup: Matchup,
    onStart: (Int, List<Int>) -> Unit,
    onDismiss: () -> Unit,
    ratings: () -> Map<String, RatingTrack> = { emptyMap() }
) {
    // Kept when the phone is turned while the dialog is open.
    var target by rememberSaveable { mutableIntStateOf(matchup.suggestedRaceTarget.coerceIn(RACE_TARGET_RANGE)) }
    val lastSpot = remember { matchup.lastRaceSpot }
    var mode by rememberSaveable { mutableIntStateOf(if (lastSpot != null) HANDICAP_CUSTOM else HANDICAP_EVEN) }
    var spotTeam by rememberSaveable { mutableIntStateOf(lastSpot?.first ?: 2) }
    var spotTarget by rememberSaveable { mutableIntStateOf(lastSpot?.second ?: (target - 2).coerceAtLeast(1)) }
    val tracks = remember { if (matchup.isHeadToHead) ratings() else emptyMap() }
    val unsettled = remember(tracks) { matchup.unsettledPlayers(tracks) }
    val fair = remember(tracks, target) { matchup.fairRace(tracks, target) }
    val spot = spotTarget.coerceIn(RACE_SPOT_RANGE.first, (target - 1).coerceAtLeast(RACE_SPOT_RANGE.first))
    val targets: List<Int> = when {
        !matchup.isHeadToHead -> emptyList()
        mode == HANDICAP_RATING && fair != null && !fair.isEven -> fair.targets
        mode == HANDICAP_CUSTOM && spot < target -> if (spotTeam == 1) listOf(spot, target) else listOf(target, spot)
        else -> emptyList()
    }
    val length = if (targets.isEmpty()) "$target" else targets.joinToString("/")
    val replacing = matchup.currentRace()
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.closeOnEscape(onClose = onDismiss),
        containerColor = SurfaceVariant,
        tonalElevation = DialogTint,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        icon = { Icon(FlagIcon, contentDescription = null, tint = Brass) },
        title = { Text(stringResource(R.string.start_a_race), modifier = Modifier.semantics { heading() }) },
        text = {
            // Scrolls on a phone on its side; the quick picks wrap at a large font size.
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    stringResource(R.string.start_race_hint),
                    color = OnSurfaceMuted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                if (replacing != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.race_replaces, replacing.lengthLabel(), replacing.scoreLabel()),
                        color = Brass,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    RACE_QUICK_PICKS.forEach { n ->
                        val chipDescription = stringResource(R.string.race_to, n)
                        FilterChip(
                            selected = target == n,
                            onClick = { target = n },
                            label = { Text("$n", fontWeight = FontWeight.Bold) },
                            modifier = Modifier.semantics { contentDescription = chipDescription },
                            colors = raceChipColors()
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                val shorterDescription = stringResource(R.string.one_game_shorter)
                val longerDescription = stringResource(R.string.one_game_longer)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { target = (target - 1).coerceAtLeast(RACE_TARGET_RANGE.first) },
                        enabled = target > RACE_TARGET_RANGE.first,
                        modifier = Modifier.semantics { contentDescription = shorterDescription }
                    ) { Text("−", fontSize = 18.sp, color = CueCream) }
                    Text(
                        stringResource(R.string.race_to, target),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = CueCream,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .width(120.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    OutlinedButton(
                        onClick = { target = (target + 1).coerceAtMost(RACE_TARGET_RANGE.last) },
                        enabled = target < RACE_TARGET_RANGE.last,
                        modifier = Modifier.semantics { contentDescription = longerDescription }
                    ) { Text("+", fontSize = 18.sp, color = CueCream) }
                }
                if (matchup.isHeadToHead) {
                    HandicapSection(
                        matchup = matchup,
                        target = target,
                        mode = mode,
                        onMode = { picked ->
                            mode = picked
                            // Custom starts from the fair spot when there is one.
                            if (picked == HANDICAP_CUSTOM && fair != null && !fair.isEven && lastSpot == null) {
                                spotTeam = fair.underdog
                                spotTarget = fair.targets[fair.underdog - 1]
                            }
                        },
                        fair = fair,
                        unsettled = unsettled,
                        spotTeam = spotTeam,
                        spot = spot,
                        onSpotTeam = { spotTeam = it },
                        onSpot = { spotTarget = it },
                        targets = targets
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onStart(target, targets) },
                colors = ButtonDefaults.buttonColors(containerColor = Brass, contentColor = OnBrass)
            ) { Text(stringResource(R.string.start_race_to_length, length), fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = OnSurfaceMuted) }
        }
    )
}

/** The Handicap choices in the race dialog. */
private const val HANDICAP_EVEN = 0
private const val HANDICAP_RATING = 1
private const val HANDICAP_CUSTOM = 2

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun raceChipColors() = FilterChipDefaults.filterChipColors(
    labelColor = CueCream,
    selectedContainerColor = Brass,
    selectedLabelColor = OnBrass
)

/**
 * Even / Fair by rating / Custom, what the fair race works out to, and for
 * Custom who races to fewer games and how many. Ends with each side's number
 * ("Ann to 5 · Bo to 3"), read out by TalkBack as it changes.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun HandicapSection(
    matchup: Matchup,
    target: Int,
    mode: Int,
    onMode: (Int) -> Unit,
    fair: FairRace?,
    unsettled: List<Pair<String, Int>>,
    spotTeam: Int,
    spot: Int,
    onSpotTeam: (Int) -> Unit,
    onSpot: (Int) -> Unit,
    targets: List<Int>
) {
    Spacer(modifier = Modifier.height(16.dp))
    Text(
        stringResource(R.string.handicap),
        style = MaterialTheme.typography.labelMedium,
        color = OnSurfaceMuted,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { heading() }
    )
    Spacer(modifier = Modifier.height(6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        FilterChip(
            selected = mode == HANDICAP_EVEN,
            onClick = { onMode(HANDICAP_EVEN) },
            label = { Text(stringResource(R.string.handicap_even)) },
            colors = raceChipColors()
        )
        if (fair != null) {
            FilterChip(
                selected = mode == HANDICAP_RATING,
                onClick = { onMode(HANDICAP_RATING) },
                label = { Text(stringResource(R.string.handicap_by_rating)) },
                colors = raceChipColors()
            )
        }
        FilterChip(
            selected = mode == HANDICAP_CUSTOM,
            onClick = { onMode(HANDICAP_CUSTOM) },
            label = { Text(stringResource(R.string.handicap_custom)) },
            colors = raceChipColors()
        )
    }
    Spacer(modifier = Modifier.height(6.dp))
    when {
        mode == HANDICAP_RATING && fair != null -> {
            val fav = matchup.teamName(fair.favourite)
            val odds = stringResource(
                R.string.handicap_rating_odds,
                matchup.teamName(1), fair.ratings[0], matchup.teamName(2), fair.ratings[1],
                fav, fair.gamePercent, fair.evenRacePercent, target
            )
            val verdict = if (fair.isEven) {
                stringResource(R.string.handicap_rating_close, fair.evenRacePercent, 100 - fair.evenRacePercent)
            } else {
                stringResource(
                    R.string.handicap_rating_fair,
                    matchup.teamName(fair.underdog), fair.targets[fair.underdog - 1],
                    fair.fairPercent, 100 - fair.fairPercent
                )
            }
            Text("$odds $verdict", color = OnSurfaceMuted, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
        mode == HANDICAP_CUSTOM -> {
            Text(stringResource(R.string.handicap_shorter_for), color = OnSurfaceMuted, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                (1..2).forEach { team ->
                    FilterChip(
                        selected = spotTeam == team,
                        onClick = { onSpotTeam(team) },
                        label = {
                            Text(matchup.teamName(team), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        modifier = Modifier.widthIn(max = 160.dp),
                        colors = raceChipColors()
                    )
                }
            }
            val name = matchup.teamName(spotTeam)
            val fewer = stringResource(R.string.handicap_fewer, name)
            val more = stringResource(R.string.handicap_more, name)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = { onSpot((spot - 1).coerceAtLeast(RACE_SPOT_RANGE.first)) },
                    enabled = spot > RACE_SPOT_RANGE.first,
                    modifier = Modifier.semantics { contentDescription = fewer }
                ) { Text("−", fontSize = 18.sp, color = CueCream) }
                Text(
                    stringResource(R.string.handicap_team_to, name, spot),
                    fontWeight = FontWeight.Bold,
                    color = CueCream,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(120.dp)
                )
                OutlinedButton(
                    onClick = { onSpot((spot + 1).coerceAtMost(target - 1)) },
                    enabled = spot < target - 1,
                    modifier = Modifier.semantics { contentDescription = more }
                ) { Text("+", fontSize = 18.sp, color = CueCream) }
            }
        }
        else -> {
            val waiting = unsettled.maxByOrNull { it.second }
            val hint = when {
                fair != null || waiting == null -> stringResource(R.string.handicap_hint)
                waiting.second == 1 -> stringResource(R.string.handicap_rating_waits_one, waiting.first)
                else -> stringResource(R.string.handicap_rating_waits, waiting.first, waiting.second)
            }
            Text(hint, color = OnSurfaceMuted, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
    }
    if (targets.isNotEmpty()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            (1..2).joinToString(" · ") { "${matchup.teamName(it)} ${targets[it - 1]}" },
            color = Brass,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
}

/**
 * History's Races section: races won by each team in the period, then the
 * latest races, newest first ("Ann won the race to 5 · 5–3 · 3 Dec"). TalkBack
 * reads it as one summary.
 */
@Composable
fun RacesSection(
    matchup: Matchup,
    states: List<RaceState>,
    colors: List<Color>,
    scope: String?,
    zone: ZoneId
) {
    val won = matchup.racesWon(states)
    val dateFormat = remember { DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()) }
    Spacer(modifier = Modifier.height(16.dp))
    Text(
        stringResource(R.string.races),
        style = MaterialTheme.typography.labelMedium,
        color = OnSurfaceMuted,
        modifier = Modifier.semantics { heading() }
    )
    Spacer(modifier = Modifier.height(6.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = matchup.racesSummaryDescription(states, scope) }
    ) {
        matchup.teams.indices.forEach { i ->
            Row(
                modifier = Modifier.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(colors.getOrElse(i) { BrassGold })
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(matchup.teamName(i + 1), color = CueCream, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(
                    pluralText(R.plurals.races_count, won[i], won[i]),
                    color = readableText(colors.getOrElse(i) { BrassGold }),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(6.dp))
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxWidth()) {
        states.asReversed().take(5).forEach { state ->
            val date = Instant.ofEpochMilli(state.endedAt ?: state.race.startedAt).atZone(zone).toLocalDate().format(dateFormat)
            val line = when {
                state.isOver -> matchup.raceResultLabel(state)
                state === states.last() -> stringResource(R.string.race_under_way, state.lengthLabel(), state.scoreLabel())
                else -> stringResource(R.string.race_not_finished, state.lengthLabel(), state.scoreLabel())
            }
            if (state.isOver) {
                // A finished race can be shared as a picture, however long ago it was.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClickLabel = stringResource(R.string.race_share)) { context.shareRacePicture(matchup, state, zone) }
                        .padding(vertical = 4.dp)
                ) {
                    Text("$line · $date", color = OnSurfaceMuted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(Icons.Default.Share, contentDescription = null, tint = OnSurfaceMuted.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                }
            } else {
                Text("$line · $date", color = OnSurfaceMuted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 4.dp))
            }
        }
    }
}
