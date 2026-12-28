@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.pooltracker

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZoneId

/**
 * Two players' rivalry, opened from an opponent's row on a player card: the
 * score between them, who's on a run, the last 10 games, each one's best run,
 * one-on-one against team games, how each does on their own break, and where
 * they've met. The first player is in brass, the second in chalk blue, and the
 * recent strip has letters too so it never relies on colour alone.
 */
@Composable
fun RivalryDialog(
    rivalry: PairRivalry,
    zone: ZoneId,
    odds: String? = null,
    tournamentMeetings: List<TournamentMeeting> = emptyList(),
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val (badgeA, badgeB) = rivalry.badges()
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.wideDialog().closeOnEscape(onClose = onDismiss),
        properties = wideDialogProperties(),
        containerColor = SurfaceVariant,
        tonalElevation = DialogTint,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        title = {
            DialogTitleColumn {
                Text(
                    stringResource(R.string.rivalry_title, rivalry.a, rivalry.b),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() }
                )
                Text(rivalry.subtitle(zone), color = OnSurfaceMuted, fontSize = 13.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Scoreboard(rivalry)

                rivalry.runLabel()?.let { run ->
                    Spacer(modifier = Modifier.height(8.dp))
                    val leader = rivalry.currentRun?.first
                    Text(
                        run,
                        color = if (leader == Meeting.A) Brass else RivalBlue,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }

                // The next game one on one, by their ratings.
                odds?.let { line ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(stringResource(R.string.rivalry_odds, line), color = ChalkBlue, fontSize = 13.sp)
                }

                RivalrySectionHeading(rivalry.recent().size.coerceAtLeast(1).let { pluralText(R.plurals.rivalry_last_games, it, it) })
                val recentText = rivalry.recentSpoken()
                // The lettered circles grow with a large font size so the letters aren't cut off.
                val circleSize = badgeSize(28)
                FlowRow(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clearAndSetSemantics { contentDescription = recentText },
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rivalry.recent().forEach { m ->
                        val (fill, label) = when (m) {
                            Meeting.A -> Brass to badgeA
                            Meeting.B -> RivalBlue to badgeB
                            Meeting.OTHER -> Color.Transparent to "·"
                        }
                        val onFill = when (m) {
                            Meeting.A -> OnBrass
                            Meeting.B -> OnRival
                            Meeting.OTHER -> OnSurfaceMuted
                        }
                        Box(
                            modifier = Modifier
                                .size(circleSize)
                                .clip(CircleShape)
                                .background(fill)
                                .border(1.5.dp, if (m == Meeting.OTHER) OnSurfaceMuted else fill, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                label,
                                color = onFill,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Clip
                            )
                        }
                    }
                }

                RivalrySectionHeading(stringResource(R.string.best_run))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clearAndSetSemantics { contentDescription = rivalry.bestRunsSpoken() },
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RunTile(rivalry.a, rivalry.bestRun(Meeting.A), Brass, Modifier.weight(1f))
                    RunTile(rivalry.b, rivalry.bestRun(Meeting.B), RivalBlue, Modifier.weight(1f))
                }

                val formats = rivalry.formatLines()
                if (formats.isNotEmpty()) {
                    RivalrySectionHeading(stringResource(R.string.how_they_meet))
                    formats.forEach { (label, record) -> RivalryRecordRow(label, record, rivalry) }
                }

                val breaks = rivalry.breakLines()
                if (breaks.isNotEmpty()) {
                    RivalrySectionHeading(stringResource(R.string.on_the_break))
                    breaks.forEach { line ->
                        Text(line, color = CueCream, fontSize = 14.sp, modifier = Modifier.padding(vertical = 3.dp))
                    }
                }

                if (tournamentMeetings.isNotEmpty()) {
                    RivalrySectionHeading(stringResource(R.string.rivalry_in_tournaments))
                    TournamentMeetings(rivalry, tournamentMeetings)
                }

                if (rivalry.matchups.size > 1) {
                    RivalrySectionHeading(stringResource(R.string.matchups))
                    rivalry.matchups.forEach { m -> RivalryRecordRow(m.title, m.record, rivalry) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_back), color = Brass, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            val share = remember(rivalry) { rivalry.shareText(zone) }
            val shareTitle = stringResource(R.string.share_rivalry_title)
            val shareDescription = stringResource(R.string.share_rivalry_description)
            TextButton(
                onClick = { context.openShareSheet(share, shareTitle) },
                modifier = Modifier.semantics { contentDescription = shareDescription }
            ) {
                Icon(Icons.Default.Share, contentDescription = null, tint = RivalBlue, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_share), color = RivalBlue)
            }
        }
    )
}

/** The big score ("Ann 12 – 8 Bo"), the split bar and who leads, read by TalkBack as one sentence. */
@Composable
private fun Scoreboard(rivalry: PairRivalry) {
    val (shareA, shareB) = rivalry.shares()
    val spoken = rivalry.spokenSummary() + stringResource(R.string.rivalry_win_share_spoken, rivalry.a, shareA, rivalry.b, shareB)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(FeltGreenDark)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .clearAndSetSemantics { contentDescription = spoken }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(rivalry.a, color = Brass, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${rivalry.aWins}", color = CueCream, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            }
            Text("–", color = OnSurfaceMuted, fontSize = 24.sp)
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(
                    rivalry.b,
                    color = RivalBlue,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End
                )
                Text("${rivalry.bWins}", color = CueCream, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        SplitBar(rivalry.aWins, rivalry.bWins, rivalry.othersWon, height = 8)
        Spacer(modifier = Modifier.height(6.dp))
        Row {
            Text("$shareA%", color = OnSurfaceMuted, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(rivalry.headline(), color = CueCream, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("$shareB%", color = OnSurfaceMuted, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
    }
}

/** Brass for the first player's wins, blue for the second's, grey for a third team's. */
@Composable
private fun SplitBar(a: Int, b: Int, others: Int, height: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(OnSurfaceMuted.copy(alpha = 0.18f))
    ) {
        listOf(a to Brass, b to RivalBlue, others to OnSurfaceMuted.copy(alpha = 0.45f))
            .filter { it.first > 0 }
            .forEach { (n, c) -> Box(modifier = Modifier.weight(n.toFloat()).fillMaxHeight().background(c)) }
    }
}

@Composable
private fun RunTile(name: String, run: Int, accent: Color, modifier: Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(FeltGreenDark)
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(name, color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            if (run == 0) stringResource(R.string.no_wins_yet) else pluralText(R.plurals.rivalry_run, run, run),
            color = CueCream,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** One line: a label, the record between them ("9–5") and its split bar. */
@Composable
private fun RivalryRecordRow(label: String, record: RivalryRecord, rivalry: PairRivalry) {
    val others = if (record.othersWon > 0) stringResource(R.string.won_by_someone_else, record.othersWon) else ""
    val spoken = "$label: ${rivalry.a} ${record.aWins}, ${rivalry.b} ${record.bWins}$others"
    // Every record line the same height, however long its label.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .rowHeight(RowSpecs.RIVALRY_RECORD)
            .padding(vertical = 5.dp)
            .clearAndSetSemantics { contentDescription = spoken },
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                color = CueCream,
                fontSize = 14.sp,
                lineHeight = LineSp.NAME.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = lines(1),
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                record.label(),
                color = OnSurfaceMuted,
                fontSize = 13.sp,
                lineHeight = LineSp.NAME.sp,
                fontWeight = FontWeight.Medium,
                maxLines = lines(1),
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        SplitBar(record.aWins, record.bWins, record.othersWon, height = 5)
    }
}

/**
 * From this font size up (Settings > Display > Font size), a row with a label and a
 * value side by side puts the value underneath, so neither is squeezed or cut off.
 */
const val STACK_FONT_SCALE = 1.5f

/** How many tournament matches between the two the rivalry lists, newest first. */
private const val RIVALRY_TOURNAMENT_ROWS = 5

/**
 * Their tournament matches: how many each has won (walkovers left out) and
 * the latest few ("Friday Cup · Final", "Ann won 3–1"), each read as one sentence.
 */
@Composable
private fun TournamentMeetings(rivalry: PairRivalry, meetings: List<TournamentMeeting>) {
    val (aWon, bWon) = remember(meetings) { tournamentRecord(meetings) }
    if (aWon + bWon > 0) {
        val record = stringResource(R.string.rivalry_tournament_record, rivalry.a, aWon, rivalry.b, bWon)
        val recordSpoken = stringResource(R.string.rivalry_tournament_record_spoken, rivalry.a, aWon, rivalry.b, bWon)
        Text(
            record,
            color = CueCream,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .padding(bottom = 4.dp)
                .clearAndSetSemantics { contentDescription = recordSpoken }
        )
    }
    val stacked = LocalDensity.current.fontScale >= STACK_FONT_SCALE
    meetings.take(RIVALRY_TOURNAMENT_ROWS).forEach { m ->
        val label = stringResource(R.string.tournament_match_tag, m.state.tournament.name, matchTitle(m.state, m.match))
        val winner = rivalry.nameOf(m.winner)
        val scores = m.scores
        val result = when {
            m.walkover -> stringResource(R.string.rivalry_tournament_walkover, winner)
            scores != null -> {
                val (w, l) = if (m.winner == Meeting.A) scores[0] to scores[1] else scores[1] to scores[0]
                stringResource(R.string.rivalry_tournament_won_score, winner, "$w–$l")
            }
            else -> stringResource(R.string.rivalry_tournament_won, winner)
        }
        val spoken = when {
            m.walkover -> stringResource(R.string.rivalry_tournament_walkover_spoken, label, winner)
            scores != null -> {
                val (w, l) = if (m.winner == Meeting.A) scores[0] to scores[1] else scores[1] to scores[0]
                stringResource(R.string.rivalry_tournament_won_spoken, label, winner, w, l)
            }
            else -> stringResource(R.string.rivalry_tournament_won_plain_spoken, label, winner)
        } + if (m.isFinal) stringResource(R.string.rivalry_tournament_title_spoken, winner) else ""
        val resultColor = if (m.winner == Meeting.A) Brass else RivalBlue
        if (stacked) {
            // Large text: the result goes under the match rather than squeezing its name to a sliver.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .clearAndSetSemantics { contentDescription = spoken }
            ) {
                Text(label, color = CueCream, fontSize = 14.sp)
                Text(result, color = resultColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .clearAndSetSemantics { contentDescription = spoken },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    label,
                    color = CueCream,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Text(
                    result,
                    color = resultColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.End
                )
            }
        }
    }
    val more = meetings.size - RIVALRY_TOURNAMENT_ROWS
    if (more > 0) {
        Text(pluralText(R.plurals.rivalry_tournament_more, more, more), color = OnSurfaceMuted, fontSize = 12.sp)
    }
}

/** A section heading in the rivalry dialog, marked as a heading for TalkBack. */
@Composable
private fun RivalrySectionHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = OnSurfaceMuted,
        modifier = Modifier
            .padding(top = 14.dp, bottom = 6.dp)
            .semantics { heading() }
    )
}
