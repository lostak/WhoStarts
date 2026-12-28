@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.example.pooltracker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Offered on a game night with somebody to wait: what winner stays on is, and a button to start the line. */
@Composable
fun WinnerStaysOffer(onStart: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceVariant)
            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.winner_stays), color = CueCream, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.winner_stays_hint), color = OnSurfaceMuted, fontSize = 12.sp)
        }
        TextButton(onClick = onStart) {
            Text(stringResource(R.string.winner_stays_start), color = ChalkBlue, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * The table while they play winner stays on: a big button for each side (tap who
 * won and the next one up takes the loser's place), then the line. Tap a name in
 * the line for "let the next one go first" and "leaves the line".
 */
@Composable
fun WinnerStaysCard(
    line: TableLine,
    onWon: (String) -> Unit,
    onMove: (String, LineMoveKind) -> Unit,
    onStop: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceVariant)
            .border(BorderStroke(1.dp, Brass.copy(alpha = 0.55f)), RoundedCornerShape(16.dp))
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.winner_stays_table),
                color = BrassLight,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.winner_stays_options), tint = CueCream)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, tonalElevation = MenuTint) {
                    if (line.waiting.isNotEmpty()) {
                        line.seats.filterNotNull().forEach { p ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.winner_stays_sits_out, p)) },
                                onClick = { menuOpen = false; onMove(p, LineMoveKind.SKIP) }
                            )
                        }
                    }
                    line.seats.filterNotNull().forEach { p ->
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.winner_stays_leaves, p)) },
                            onClick = { menuOpen = false; onMove(p, LineMoveKind.LEAVE) }
                        )
                    }
                    HorizontalDivider(color = OnSurfaceMuted.copy(alpha = 0.2f))
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.winner_stays_stop)) },
                        onClick = { menuOpen = false; onStop() }
                    )
                }
            }
        }
        val both = line.pair != null
        // Both sides are as tall as the taller one, so large text never leaves them uneven.
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
            line.seats.forEachIndexed { i, player -> SeatButton(line, i, player, both, onWon, Modifier.weight(1f).fillMaxHeight()) }
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (line.waiting.isEmpty()) {
            Text(stringResource(if (both) R.string.winner_stays_nobody_waiting else R.string.winner_stays_short), color = OnSurfaceMuted, fontSize = 13.sp)
        } else {
            Text(stringResource(R.string.winner_stays_next), color = OnSurfaceMuted, fontSize = 12.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                line.waiting.forEachIndexed { i, player -> WaitingChip(i, player, last = i == line.waiting.lastIndex, onMove = onMove) }
            }
        }
        line.longestLine()?.let {
            Spacer(modifier = Modifier.height(6.dp))
            Text(stringResource(R.string.winner_stays_longest, it), color = BrassLight, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** One side of the table: who's there and how long they've held it. Tapping it says they won. */
@Composable
private fun SeatButton(line: TableLine, seat: Int, player: String?, enabled: Boolean, onWon: (String) -> Unit, modifier: Modifier) {
    val label = line.seatLabel(seat)
    val holds = player != null && line.holder == player
    val record = if (player == null) stringResource(R.string.winner_stays_empty_seat)
    else stringResource(R.string.game_night_record_win, player) + if (label.isEmpty()) "" else ". " + label.replace(" · ", ", ")
    Button(
        onClick = { player?.let(onWon) },
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        // Whoever holds the table is in brass, the challenger in felt.
        colors = ButtonDefaults.buttonColors(
            containerColor = if (holds) Brass else FeltGreenDark,
            contentColor = if (holds) OnBrass else CueCream
        ),
        border = if (holds) null else BorderStroke(1.dp, Brass.copy(alpha = 0.55f)),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        modifier = modifier.heightIn(min = 88.dp).semantics { contentDescription = record }
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                player ?: stringResource(R.string.winner_stays_empty_seat),
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            // Always there, so the two buttons are one height before and after the first game.
            Text(label.ifEmpty { stringResource(R.string.winner_stays_tap) }, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}

/** "1 Cy": a place in the line, with what they can do about it. */
@Composable
private fun WaitingChip(index: Int, player: String, last: Boolean, onMove: (String, LineMoveKind) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val spoken = stringResource(R.string.winner_stays_place, player, ordinal(index + 1))
    Box {
        FilterChip(
            selected = index == 0,
            onClick = { open = true },
            label = { Text("${index + 1}  $player", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = Brass.copy(alpha = 0.28f),
                selectedLabelColor = CueCream,
                labelColor = CueCream
            ),
            modifier = Modifier.semantics { contentDescription = spoken }
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, tonalElevation = MenuTint) {
            if (!last) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.winner_stays_let_next)) },
                    onClick = { open = false; onMove(player, LineMoveKind.SKIP) }
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.winner_stays_leaves, player)) },
                onClick = { open = false; onMove(player, LineMoveKind.LEAVE) }
            )
        }
    }
}

/**
 * Setting up the line: tap the names in the order they put them down (anyone not
 * tapped follows, in the order shown), or shuffle; then the two house rules.
 */
@Composable
fun StartWinnerStaysDialog(players: List<String>, onStart: (WinnerStays) -> Unit, onDismiss: () -> Unit) {
    var tapped by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    var limit by rememberSaveable { mutableStateOf(0) }
    var challengerBreaks by rememberSaveable { mutableStateOf(false) }
    val order = tapped.filter { it in players } + players.filter { it !in tapped }
    val chipColors = FilterChipDefaults.filterChipColors(selectedContainerColor = Brass, selectedLabelColor = OnBrass, labelColor = CueCream)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.wideDialog().closeOnEscape(onClose = onDismiss),
        properties = wideDialogProperties(),
        containerColor = SurfaceVariant,
        tonalElevation = DialogTint,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        title = { Text(stringResource(R.string.winner_stays), modifier = Modifier.semantics { heading() }) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.winner_stays_order_hint), color = OnSurfaceMuted, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    players.forEach { p ->
                        val place = tapped.indexOf(p)
                        FilterChip(
                            selected = place != -1,
                            onClick = { tapped = ArrayList(if (place != -1) tapped - p else tapped + p) },
                            label = { Text(if (place == -1) p else "${place + 1}  $p") },
                            colors = chipColors
                        )
                    }
                }
                OutlinedButton(onClick = { tapped = ArrayList(players.shuffled()) }) {
                    Text(stringResource(R.string.winner_stays_shuffle), color = ChalkBlue)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    stringResource(R.string.winner_stays_first_game, order[0], order[1]),
                    color = CueCream,
                    fontWeight = FontWeight.SemiBold
                )
                RuleHeading(stringResource(R.string.winner_stays_limit))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    STAY_LIMITS.forEach { n ->
                        FilterChip(
                            selected = limit == (n ?: 0),
                            onClick = { limit = n ?: 0 },
                            label = { Text(if (n == null) stringResource(R.string.winner_stays_no_limit) else stringResource(R.string.winner_stays_limit_n, n)) },
                            colors = chipColors
                        )
                    }
                }
                RuleHeading(stringResource(R.string.winner_stays_who_breaks))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(false to R.string.winner_stays_winner_breaks, true to R.string.winner_stays_challenger_breaks).forEach { (value, label) ->
                        FilterChip(
                            selected = challengerBreaks == value,
                            onClick = { challengerBreaks = value },
                            label = { Text(stringResource(label)) },
                            colors = chipColors
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onStart(WinnerStays(System.currentTimeMillis(), order, limit.takeIf { it > 0 }, challengerBreaks))
            }) { Text(stringResource(R.string.winner_stays_start_line), color = BrassLight, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = ChalkBlue) }
        }
    )
}

@Composable
private fun RuleHeading(text: String) {
    Text(
        text,
        color = BrassLight,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        modifier = Modifier.padding(top = 14.dp).semantics { heading() }
    )
}
