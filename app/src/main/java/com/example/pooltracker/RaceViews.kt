package com.example.pooltracker

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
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
            val raceAgainDescription = stringResource(R.string.race_again_description, state.target)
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
                        stringResource(R.string.race_to, state.target),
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
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StartRaceDialog(
    matchup: Matchup,
    onStart: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    // Kept when the phone is turned while the dialog is open.
    var target by rememberSaveable { mutableIntStateOf(matchup.suggestedRaceTarget.coerceIn(RACE_TARGET_RANGE)) }
    val replacing = matchup.currentRace()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceVariant,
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
                        stringResource(R.string.race_replaces, replacing.target, replacing.scoreLabel()),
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
                            colors = FilterChipDefaults.filterChipColors(
                                labelColor = CueCream,
                                selectedContainerColor = Brass,
                                selectedLabelColor = OnBrass
                            )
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
            }
        },
        confirmButton = {
            Button(
                onClick = { onStart(target) },
                colors = ButtonDefaults.buttonColors(containerColor = Brass, contentColor = OnBrass)
            ) { Text(stringResource(R.string.start_race_to, target), fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = OnSurfaceMuted) }
        }
    )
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
        Spacer(modifier = Modifier.height(6.dp))
        states.asReversed().take(5).forEach { state ->
            val date = Instant.ofEpochMilli(state.endedAt ?: state.race.startedAt).atZone(zone).toLocalDate().format(dateFormat)
            val line = when {
                state.isOver -> matchup.raceResultLabel(state)
                state === states.last() -> stringResource(R.string.race_under_way, state.target, state.scoreLabel())
                else -> stringResource(R.string.race_not_finished, state.target, state.scoreLabel())
            }
            Text("$line · $date", color = OnSurfaceMuted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 1.dp))
        }
    }
}
