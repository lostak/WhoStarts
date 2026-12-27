@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.pooltracker

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZoneId

/** How many places "Top of the table" lists. */
private const val YEAR_TOP_PLACES = 5

/**
 * The year in review (see [yearReview]): the champion in brass, then the MVP of
 * the year, the best run, the biggest night, the rivalry of the year, the races
 * and the busiest month, and the top of the year's table. Chips switch between
 * the years that have games; Share sends the whole review to the group chat.
 */
@Composable
fun YearReviewDialog(
    matchups: List<Matchup>,
    now: Long,
    zone: ZoneId,
    tournaments: List<TournamentState> = emptyList(),
    gameNights: List<GameNight> = emptyList(),
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val years = remember(matchups) { reviewYears(matchups, zone) }
    var picked by rememberSaveable { mutableStateOf<Int?>(null) }
    val year = picked?.takeIf { it in years } ?: defaultReviewYear(years, now, zone)
    val review = remember(matchups, year, tournaments, gameNights) { year?.let { yearReview(matchups, it, now, zone, tournaments, gameNights) } }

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
                    review?.title() ?: stringResource(R.string.year_in_review),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
                review?.let { Text(it.subtitle(), color = OnSurfaceMuted, fontSize = 13.sp) }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (years.size > 1 && year != null) {
                    YearChips(years = years, selected = year, onSelect = { picked = it })
                    Spacer(modifier = Modifier.height(10.dp))
                }
                if (review == null) {
                    Text(stringResource(R.string.year_in_review_empty), color = OnSurfaceMuted)
                } else {
                    YearReviewBody(review, zone)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close), color = Brass, fontWeight = FontWeight.Bold) }
        },
        dismissButton = review?.let { r ->
            {
                val share = remember(r) { r.shareText(zone) }
                val shareTitle = stringResource(R.string.share_year_title)
                val shareDescription = stringResource(R.string.share_year_description)
                TextButton(
                    onClick = { context.openShareSheet(share, shareTitle) },
                    modifier = Modifier.semantics { contentDescription = shareDescription }
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = ChalkBlue, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_share), color = ChalkBlue)
                }
            }
        }
    )
}

@Composable
private fun YearReviewBody(review: YearReview, zone: ZoneId) {
    val name = review.championName()
    if (name != null) {
        val spoken = review.championSpoken() ?: name
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(FeltGreenDark)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .clearAndSetSemantics { contentDescription = spoken },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(44.dp).clip(CircleShape).background(Brass),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Star, contentDescription = null, tint = OnBrass, modifier = Modifier.size(26.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.year_champion).uppercase(),
                    color = BrassLight,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(name, color = CueCream, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                review.championStat()?.let { Text(it, color = BrassLight, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }

    val facts = remember(review) { review.facts(zone) }
    if (facts.isNotEmpty()) {
        Spacer(modifier = Modifier.height(8.dp))
        // Label beside value, or above it at a large font size, where a narrow label column broke every line.
        val stacked = LocalDensity.current.fontScale >= STACK_FONT_SCALE
        facts.forEach { fact ->
            val label = factLabel(fact.kind)
            val spoken = stringResource(R.string.year_fact_spoken, label, fact.spoken)
            val rowModifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 5.dp)
                .clearAndSetSemantics { contentDescription = spoken }
            if (stacked) {
                Column(modifier = rowModifier) {
                    Text(label, color = OnSurfaceMuted, fontSize = 12.sp)
                    Text(fact.value, color = CueCream, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Row(modifier = rowModifier, verticalAlignment = Alignment.Top) {
                    Text(
                        label,
                        color = OnSurfaceMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.widthIn(min = 96.dp, max = 112.dp).padding(end = 8.dp, top = 1.dp)
                    )
                    Text(fact.value, color = CueCream, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                }
            }
        }
    }

    // With two or more tournaments, each one's champion (the Tournaments line above sums them up).
    if (review.tournaments.size > 1) {
        Text(
            stringResource(R.string.year_tournaments_heading),
            style = MaterialTheme.typography.labelMedium,
            color = OnSurfaceMuted,
            modifier = Modifier
                .padding(top = 14.dp, bottom = 6.dp)
                .semantics { heading() }
        )
        review.tournaments.forEach { f ->
            val line = f.runnerUp?.let { stringResource(R.string.year_tournament_champion_runner_up, f.champion, it) }
                ?: stringResource(R.string.year_tournament_champion, f.champion)
            val spoken = stringResource(R.string.year_tournament_spoken, f.name, line)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clearAndSetSemantics { contentDescription = spoken }
            ) {
                Text(f.name, color = CueCream, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(line, color = BrassLight, fontSize = 13.sp)
            }
        }
    }

    if (review.standings.size > 1) {
        Text(
            stringResource(R.string.year_top_of_table),
            style = MaterialTheme.typography.labelMedium,
            color = OnSurfaceMuted,
            modifier = Modifier
                .padding(top = 14.dp, bottom = 6.dp)
                .semantics { heading() }
        )
        val ranks = leaderboardRanks(review.standings)
        review.standings.take(YEAR_TOP_PLACES).forEachIndexed { i, s ->
            val rank = ranks[i]
            val spoken = s.spokenSummary(rank)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clearAndSetSemantics { contentDescription = spoken },
                verticalAlignment = Alignment.CenterVertically
            ) {
                val medal = medalColor(rank)
                Box(
                    modifier = Modifier
                        .size(badgeSize(26))
                        .clip(CircleShape)
                        .background(medal ?: FeltGreen),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        rank?.toString() ?: "–",
                        color = medal?.let { contrastingTextColor(it) } ?: CueCream,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(s.name, color = CueCream, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("${s.wins}–${s.losses} · ${s.winPercent}%", color = OnSurfaceMuted, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun factLabel(kind: YearFactKind): String = when (kind) {
    YearFactKind.MVP -> stringResource(R.string.year_fact_mvp)
    YearFactKind.BEST_RUN -> stringResource(R.string.best_run)
    YearFactKind.BIGGEST_NIGHT -> stringResource(R.string.year_fact_biggest_night)
    YearFactKind.RIVALRY -> stringResource(R.string.year_fact_rivalry)
    YearFactKind.TOURNAMENTS -> stringResource(R.string.year_fact_tournaments)
    YearFactKind.RACES -> stringResource(R.string.races)
    YearFactKind.BUSIEST_MONTH -> stringResource(R.string.year_fact_busiest_month)
}

/** One chip per year with games, newest first, styled like the leaderboard's period chips. */
@Composable
private fun YearChips(years: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        years.forEach { y ->
            val isSelected = y == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(y) },
                label = { Text(y.toString(), fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = Color.Transparent,
                    labelColor = OnSurfaceMuted,
                    selectedContainerColor = Brass,
                    selectedLabelColor = OnBrass
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = OnSurfaceMuted.copy(alpha = 0.4f),
                    selectedBorderColor = Brass
                )
            )
        }
    }
}
