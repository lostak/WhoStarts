package com.example.pooltracker

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Dark in both themes, like the scoreboard: it's read from the other end of the table. */
private val PointsInk = Color(0xFF0B1511)
private val PointsPanel = Color(0xFF16241E)

/** The words around the scores grow with the phone's text size only so far: past that they'd push the scores themselves off a small screen. */
@Composable
private fun Int.capped(): TextUnit = (this * minOf(LocalDensity.current.fontScale, 1.3f)).dp.asText()

/**
 * Counting a game for points, the whole screen: tap a side for every ball they pot, −1 for a
 * foul, and End turn when they miss, so runs are counted too. The screen stays on while it's
 * open. Closing it doesn't end the game; Count points in the matchup's menu comes back to it.
 */
@Composable
fun PointsScreen(
    matchup: Matchup,
    game: PointsGame,
    onTap: (PointsTap) -> Unit,
    onUndo: () -> Unit,
    onAgain: () -> Unit,
    onNewGame: () -> Unit,
    onClose: () -> Unit
) {
    val view = LocalView.current
    DisposableEffect(view) {
        val before = view.keepScreenOn
        view.keepScreenOn = true
        darkScreenOpen = true
        onDispose {
            view.keepScreenOn = before
            darkScreenOpen = false
        }
    }
    BackHandler(onBack = onClose)
    val board = remember(game) { game.board() }
    val colors = matchup.teamColors()

    BoxWithConstraints(
        modifier = Modifier
            .closeOnEscape(onClose = onClose)
            .fillMaxSize()
            .background(PointsInk)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        val sideways = maxWidth > maxHeight
        Column(modifier = Modifier.fillMaxSize()) {
            PointsBar(matchup, game, board, onUndo, sideways, onClose)
            val side: @Composable (Int, Modifier) -> Unit = { i, m ->
                PointsSide(matchup, board, i, colors[i], onTap, m)
            }
            if (sideways) {
                Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    side(0, Modifier.weight(1f).fillMaxHeight())
                    side(1, Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                side(0, Modifier.fillMaxWidth().weight(1f))
                Spacer(modifier = Modifier.height(10.dp))
                side(1, Modifier.fillMaxWidth().weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (board.isOver) {
                    PointsButton(stringResource(R.string.points_new_game), PointsPanel, Cream, Modifier.weight(1f), onClick = onNewGame)
                    PointsButton(stringResource(R.string.points_again), BrassGold, Ink, Modifier.weight(1f), onClick = onAgain)
                } else {
                    PointsButton(stringResource(R.string.points_end_turn), BrassGold, Ink, Modifier.weight(1f), enabled = board.runSide != null) { onTap(PointsTap.MISS) }
                }
            }
        }
    }
}

@Composable
private fun PointsBar(matchup: Matchup, game: PointsGame, board: PointsBoard, onUndo: () -> Unit, sideways: Boolean, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        IconButton(onClick = onClose) {
            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.points_close), tint = Cream)
        }
        Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(
                stringResource(R.string.points_first_to, game.lengthLabel()),
                color = BrassGoldLight,
                fontSize = 13.capped(),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                matchup.pointsStatus(game, board),
                color = Cream,
                fontSize = 14.capped(),
                lineHeight = 18.capped(),
                maxLines = if (sideways) 1 else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
        if (game.taps.isNotEmpty()) {
            val undoDescription = stringResource(R.string.points_undo_description)
            TextButton(onClick = onUndo, modifier = Modifier.semantics { contentDescription = undoDescription }) {
                Text(stringResource(R.string.action_undo), color = BrassGoldLight, fontSize = 14.capped(), fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

/**
 * One side in its colour: the whole of it is a point, the button in the corner is a foul. The
 * number fills the room there is, so it's sized by the space, not the phone's text size.
 */
@Composable
private fun PointsSide(matchup: Matchup, board: PointsBoard, side: Int, color: Color, onTap: (PointsTap) -> Unit, modifier: Modifier) {
    val ink = contrastingTextColor(color)
    val add = stringResource(R.string.points_add)
    val spoken = matchup.pointsDescription(side, board)
    val lost = board.isOver && board.winner != side
    val score = board.points[side].let { if (it < 0) "−${-it}" else "$it" }
    Box(modifier = modifier.alpha(if (lost) 0.45f else 1f).clip(RoundedCornerShape(22.dp)).background(color)) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clickable(enabled = !board.isOver) { onTap(PointsTap.ball(side)) }
                .clearAndSetSemantics {
                    contentDescription = spoken
                    role = Role.Button
                    if (board.isOver) disabled() else onClick(label = add) { onTap(PointsTap.ball(side)); true }
                }
                .padding(horizontal = 14.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            // On a small screen everything moves over for the foul button; on a big one it only has the corner.
            val clear = if (maxHeight < 200.dp && !board.isOver) 96.dp else 0.dp
            // Room for the name above and the runs below.
            val size = scoreSizeDp(maxWidth.value - clear.value - 64f, maxHeight.value - 46f, score.length).coerceAtMost(maxHeight.value * 0.6f).dp
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(end = clear)) {
                Text(
                    matchup.teamName(side + 1),
                    color = ink,
                    fontSize = 20.dp.asText(),
                    lineHeight = 24.dp.asText(),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(score, color = ink, fontSize = size.asText(), lineHeight = (size * 1.1f).asText(), fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                if (this@BoxWithConstraints.maxHeight >= 90.dp) Text(
                    pointsUnder(board, side),
                    color = ink,
                    fontSize = 15.dp.asText(),
                    lineHeight = 19.dp.asText(),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!board.isOver) {
            val foul = stringResource(R.string.points_foul_description, matchup.teamName(side + 1))
            Button(
                onClick = { onTap(PointsTap.foul(side)) },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ink.copy(alpha = 0.16f), contentColor = ink),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = foul }
            ) { Text(stringResource(R.string.points_foul), fontSize = 15.dp.asText(), lineHeight = 18.dp.asText(), fontWeight = FontWeight.Bold, maxLines = 1) }
        }
    }
}

/** "needs 36 · run 7", or once it's over the best run. */
@Composable
private fun pointsUnder(board: PointsBoard, side: Int): String = when {
    board.isOver -> stringResource(R.string.points_best_run, board.bestRuns[side])
    board.runSide == side && board.run >= 2 -> stringResource(R.string.points_needs_run, board.needs(side), board.run)
    else -> stringResource(R.string.points_needs, board.needs(side))
}

@Composable
private fun PointsButton(text: String, color: Color, ink: Color, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = ink, disabledContainerColor = PointsPanel, disabledContentColor = Cream.copy(alpha = 0.6f)),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        modifier = modifier.heightIn(min = 52.dp)
    ) { Text(text, fontSize = 18.capped(), lineHeight = 22.capped(), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
}

/** How many points to play to: one tap for the usual lengths, or a number of its own for each side. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun StartPointsDialog(matchup: Matchup, last: List<Int>?, onStart: (List<Int>) -> Unit, onDismiss: () -> Unit) {
    fun number(n: Int) = TextFieldValue("$n", TextRange("$n".length))
    var first by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(number(last?.get(0) ?: POINTS_TARGET_DEFAULT)) }
    var second by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(number(last?.get(1) ?: POINTS_TARGET_DEFAULT)) }
    val targets = listOf(first, second).map { it.text.toIntOrNull() ?: 0 }
    // A box that's tapped has its number selected, so typing replaces it.
    var focused by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(focused) {
        if (focused == null) return@LaunchedEffect
        delay(80) // after the tap has put the cursor where it landed
        if (focused == 0) first = first.copy(selection = TextRange(0, first.text.length)) else second = second.copy(selection = TextRange(0, second.text.length))
    }
    val ready = targets.all { it in POINTS_TARGET_RANGE }
    val start = { if (ready) onStart(targets) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.formDialog().closeOnEscape(onClose = onDismiss),
        properties = formDialogProperties(),
        containerColor = SurfaceVariant,
        tonalElevation = DialogTint,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        title = { Text(stringResource(R.string.points_count), modifier = Modifier.semantics { heading() }) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.points_rules), color = OnSurfaceMuted, fontSize = 13.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    POINTS_PICKS.forEach { n ->
                        FilterChip(
                            selected = targets.all { it == n },
                            onClick = { first = number(n); second = number(n) },
                            label = { Text(if (n == 8) stringResource(R.string.points_one_pocket, n) else "$n", fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Brass, selectedLabelColor = OnBrass, labelColor = CueCream)
                        )
                    }
                }
                listOf(first, second).forEachIndexed { i, value ->
                    OutlinedTextField(
                        value = value,
                        onValueChange = { typed ->
                            val digits = typed.text.filter { it in '0'..'9' }.take(3)
                            val kept = if (digits == typed.text) typed else TextFieldValue(digits, TextRange(digits.length))
                            if (i == 0) first = kept else second = kept
                        },
                        label = { Text(stringResource(R.string.points_plays_to, matchup.teamName(i + 1)), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        isError = targets[i] !in POINTS_TARGET_RANGE,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { start() }),
                        modifier = Modifier
                            .widthIn(max = 320.dp)
                            .fillMaxWidth()
                            .onFocusChanged { if (it.isFocused) focused = i else if (focused == i) focused = null }
                            .submitOnEnter(canSubmit = ready) { start() }
                    )
                }
                if (!ready) Text(stringResource(R.string.points_range, POINTS_TARGET_RANGE.last), color = OnSurfaceMuted, fontSize = 13.sp)
            }
        },
        confirmButton = {
            Button(onClick = { start() }, enabled = ready, colors = ButtonDefaults.buttonColors(containerColor = Brass, contentColor = OnBrass)) {
                Text(stringResource(R.string.points_start), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = OnSurfaceMuted) } }
    )
}
