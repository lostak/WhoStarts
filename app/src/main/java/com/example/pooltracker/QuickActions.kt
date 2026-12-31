package com.example.pooltracker

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZoneId

/** Material's "archive" box icon (not in the core icon set). */
val ArchiveIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Archive",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = addPathNodes(
            "M20.54,5.23l-1.39,-1.68C18.88,3.21 18.47,3 18,3H6c-0.47,0 -0.88,0.21 -1.16,0.55L3.46,5.23" +
                "C3.17,5.57 3,6.02 3,6.5V19c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2V6.5c0,-0.48 -0.17,-0.93 -0.46,-1.27z" +
                "M12,17.5L6.5,12H10v-2h4v2h3.5L12,17.5zM5.12,5l0.81,-1h12l0.94,1H5.12z"
        ),
        fill = SolidColor(Color.Black)
    ).build()
}

/**
 * The "Ann won" bar after a result: Undo (the snackbar's own action) plus
 * Rematch, which starts the next rack with the house rule's breaker.
 * [rematchDescription] is what TalkBack reads for Rematch ("Rematch: start
 * game 9, Bo breaks"); null hides the button. Underneath, how it was won:
 * [howChoices] are the ways this game could have been, [how] the one picked so
 * far. Nobody has to answer; the bar goes away as ever.
 */
class ResultSnackbarVisuals(
    override val message: String,
    override val actionLabel: String,
    val rematchDescription: String?,
    val howChoices: List<HowWon> = emptyList(),
    val how: HowWon? = null,
    val onHow: (HowWon) -> Unit = {},
    val onRematch: () -> Unit = {}
) : SnackbarVisuals {
    override val withDismissAction: Boolean = false
    // The caller times the bar itself (RESULT_BAR_MS, Material's Long, or longer with
    // TalkBack), so after turning the phone it comes back for only the time it had left.
    override val duration: SnackbarDuration = SnackbarDuration.Indefinite
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ResultSnackbar(data: SnackbarData, visuals: ResultSnackbarVisuals) {
    val buttonColors = ButtonDefaults.textButtonColors(contentColor = SnackbarDefaults.actionColor)
    val rematch = visuals.rematchDescription
    Snackbar(
        modifier = Modifier.padding(12.dp),
        actionOnNewLine = rematch != null || visuals.howChoices.isNotEmpty(),
        action = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (rematch != null) {
                    TextButton(
                        onClick = {
                            data.dismiss()
                            visuals.onRematch()
                        },
                        colors = buttonColors,
                        modifier = Modifier.semantics { contentDescription = rematch }
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                        Text(stringResource(R.string.rematch), fontWeight = FontWeight.Bold)
                    }
                }
                TextButton(onClick = { data.performAction() }, colors = buttonColors) {
                    Text(visuals.actionLabel)
                }
            }
        }
    ) {
        Column {
            Text(visuals.message)
            if (visuals.howChoices.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    visuals.howChoices.forEach { how ->
                        FilterChip(
                            selected = visuals.how == how,
                            onClick = { visuals.onHow(how) },
                            label = { Text(how.chip) },
                            colors = FilterChipDefaults.filterChipColors(
                                labelColor = SnackbarDefaults.contentColor,
                                selectedContainerColor = SnackbarDefaults.actionColor,
                                selectedLabelColor = SnackbarDefaults.color
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = visuals.how == how,
                                borderColor = SnackbarDefaults.contentColor.copy(alpha = 0.5f)
                            )
                        )
                    }
                }
            }
        }
    }
}

/**
 * The long-press menu on a home card: Rematch with the breaker named ("Rematch ·
 * Bo breaks"), or the coin flip when nobody can break yet, then the full-screen
 * scoreboard, start or stop a race, History, settings and Archive.
 */
@Composable
fun MatchupQuickMenu(
    expanded: Boolean,
    matchup: Matchup,
    now: Long,
    onDismiss: () -> Unit,
    onRematch: () -> Unit,
    onScoreboard: () -> Unit,
    onPoints: () -> Unit,
    onStartRace: () -> Unit,
    onStopRace: () -> Unit,
    onFlipCoin: () -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit,
    onArchive: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, tonalElevation = MenuTint) {
        if (matchup.canRematch) {
            DropdownMenuItem(
                text = { Text(matchup.rematchLabel(now), fontWeight = FontWeight.Bold) },
                leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null, tint = Brass) },
                modifier = Modifier.semantics { contentDescription = matchup.rematchDescription(now) },
                onClick = { onDismiss(); onRematch() }
            )
        } else {
            DropdownMenuItem(
                text = { Text(stringResource(if (matchup.isHeadToHead) R.string.coin_flip_menu else R.string.wheel_spin_menu)) },
                leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null, tint = Brass) },
                onClick = { onDismiss(); onFlipCoin() }
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.scoreboard)) },
            leadingIcon = { Icon(ScoreboardIcon, contentDescription = null, tint = Brass) },
            onClick = { onDismiss(); onScoreboard() }
        )
        // Straight pool and one-pocket are played for points, by two sides.
        if (matchup.isHeadToHead) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.points_count)) },
                leadingIcon = { Icon(PointsIcon, contentDescription = null, tint = Brass) },
                onClick = { onDismiss(); onPoints() }
            )
        }
        val context = LocalContext.current
        matchup.justFinishedRace(now)?.let { finished ->
            DropdownMenuItem(
                text = { Text(stringResource(R.string.race_share_menu)) },
                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, tint = Brass) },
                onClick = { onDismiss(); context.shareRacePicture(matchup, finished) }
            )
        }
        // Race to N: start one, or stop the one being played.
        val race = matchup.currentRace()
        if (race == null) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.start_a_race_menu)) },
                leadingIcon = { Icon(FlagIcon, contentDescription = null, tint = Brass) },
                onClick = { onDismiss(); onStartRace() }
            )
        } else {
            val stopDescription = stringResource(R.string.stop_race_description, matchup.raceDescription(race))
            DropdownMenuItem(
                text = { Text(stringResource(R.string.stop_race_to, race.lengthLabel(), race.scoreLabel())) },
                leadingIcon = { Icon(FlagIcon, contentDescription = null, tint = OnSurfaceMuted) },
                modifier = Modifier.semantics { contentDescription = stopDescription },
                onClick = { onDismiss(); onStopRace() }
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.history_count, matchup.history.size)) },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
            onClick = { onDismiss(); onHistory() }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.matchup_settings)) },
            leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
            onClick = { onDismiss(); onSettings() }
        )
        HorizontalDivider(color = OnSurfaceMuted.copy(alpha = 0.2f))
        DropdownMenuItem(
            text = { Text(stringResource(R.string.archive_matchup)) },
            leadingIcon = { Icon(ArchiveIcon, contentDescription = null) },
            onClick = { onDismiss(); onArchive() }
        )
    }
}

/**
 * The archive: matchups put away from the home screen, most recently played
 * first, each with its record ("40 games · last played 3 Mar 2026"), History,
 * and Restore to bring it back.
 */
@Composable
fun ArchiveDialog(
    matchups: List<Matchup>,
    zone: ZoneId,
    onRestore: (Matchup) -> Unit,
    onHistory: (Matchup) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.closeOnEscape(onClose = onDismiss),
        containerColor = SurfaceVariant,
        tonalElevation = DialogTint,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        title = { Text(stringResource(R.string.archived_matchups), modifier = Modifier.semantics { heading() }) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    stringResource(R.string.archive_hint),
                    color = OnSurfaceMuted,
                    fontSize = 12.sp
                )
                matchups.forEach { m ->
                    // Every archived matchup the same height: a long title ends in "…".
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .rowHeight(RowSpecs.ARCHIVE),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = FeltGreenDark)
                    ) {
                        Column(modifier = Modifier.fillMaxHeight().padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 2.dp)) {
                            Column(modifier = Modifier.semantics(mergeDescendants = true) { }) {
                                Text(
                                    m.title(),
                                    color = CueCream,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = LineSp.NAME.sp,
                                    maxLines = lines(1),
                                    overflow = TextOverflow.Ellipsis
                                )
                                RowLine(m.archiveSummary(zone), OnSurfaceMuted)
                            }
                            // History and Restore along the bottom edge.
                            Spacer(modifier = Modifier.weight(1f))
                            val historyDescription = stringResource(R.string.history_of, m.title())
                            val restoreDescription = stringResource(R.string.restore_to_home, m.title())
                            Row {
                                Spacer(modifier = Modifier.weight(1f))
                                TextButton(
                                    onClick = { onHistory(m) },
                                    modifier = Modifier.semantics { contentDescription = historyDescription }
                                ) { Text(stringResource(R.string.history), color = ChalkBlue, maxLines = 1) }
                                TextButton(
                                    onClick = { onRestore(m) },
                                    modifier = Modifier.semantics { contentDescription = restoreDescription }
                                ) { Text(stringResource(R.string.action_restore), color = Brass, fontWeight = FontWeight.Bold, maxLines = 1) }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close), color = Brass, fontWeight = FontWeight.Bold) }
        }
    )
}
