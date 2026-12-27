package com.example.pooltracker

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Dark in both themes, like the scoreboard: it's read from the other end of the table. */
private val KillerInk = Color(0xFF0B1511)
private val KillerPanel = Color(0xFF16241E)
private val KillerRed = Color(0xFFB3261E)

/**
 * A game of Killer, the whole screen: whose shot it is as big as it fits, what they
 * did underneath, and everybody's lives. The screen stays on while it's open. Closing
 * it doesn't end the game; More options > Killer comes back to it.
 */
@Composable
fun KillerScreen(
    game: KillerGame,
    onShot: (KillerShot) -> Unit,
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
    // A bounce on the same button mustn't count for the next player.
    var tappedAt by remember { mutableStateOf<Long?>(null) }
    val shot: (KillerShot) -> Unit = { s ->
        val at = SystemClock.elapsedRealtime()
        if (killerTakesTap(tappedAt, at)) {
            tappedAt = at
            onShot(s)
        }
    }
    val undo = {
        tappedAt = null
        onUndo()
    }

    BoxWithConstraints(
        modifier = Modifier
            .closeOnEscape(onClose = onClose)
            .fillMaxSize()
            .background(KillerInk)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        val sideways = maxWidth > maxHeight
        val listRoom = maxHeight * 0.38f
        Column(modifier = Modifier.fillMaxSize()) {
            KillerBar(board, canUndo = game.shots.isNotEmpty(), onUndo = undo, onClose = onClose)
            if (sideways) {
                Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(modifier = Modifier.weight(1.2f).fillMaxHeight()) {
                        KillerTurn(board, modifier = Modifier.fillMaxWidth().weight(1f))
                        KillerButtons(game, board, oneRow = true, shot, onAgain, onNewGame)
                    }
                    KillerPlayers(board, columns = if (board.players.size > 4) 2 else 1, modifier = Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                KillerTurn(board, modifier = Modifier.fillMaxWidth().weight(1f))
                KillerPlayers(board, columns = 2, modifier = Modifier.fillMaxWidth().heightIn(max = listRoom))
                KillerButtons(game, board, oneRow = false, shot, onAgain, onNewGame)
            }
        }
    }
}

@Composable
private fun KillerBar(board: KillerBoard, canUndo: Boolean, onUndo: () -> Unit, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        IconButton(onClick = onClose) {
            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.killer_close), tint = Cream)
        }
        Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(
                if (board.isOver) stringResource(R.string.killer) else stringResource(R.string.killer_title_left, board.left),
                color = BrassGoldLight,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                board.lastLine() ?: stringResource(R.string.killer_first_shot),
                color = Cream,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
        if (canUndo) {
            val undoDescription = stringResource(R.string.killer_undo_description)
            TextButton(onClick = onUndo, modifier = Modifier.semantics { contentDescription = undoDescription }) {
                Text(stringResource(R.string.action_undo), color = BrassGoldLight, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

/**
 * Whose shot it is, on their colour, or who won. The name fills the room there is
 * (it's read from the table, so it's sized by the space, not the phone's text size),
 * and on a short screen the words around it make way for it.
 */
@Composable
private fun KillerTurn(board: KillerBoard, modifier: Modifier) {
    val color = if (board.isOver) BrassGold else defaultTeamColor(board.turn)
    val ink = contrastingTextColor(color)
    val name = board.players[board.turn]
    BoxWithConstraints(
        modifier = modifier.clip(RoundedCornerShape(22.dp)).background(color).padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        val room = maxHeight
        val roomy = room >= 190.dp
        val nameSize = scoreSizeDp(maxWidth.value, room.value * 0.5f, name.length).coerceAtMost(96f).dp
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (roomy || (board.isOver && room >= 120.dp)) {
                Text(
                    stringResource(if (board.isOver) R.string.killer_winner else R.string.killer_to_shoot),
                    color = ink,
                    fontSize = 16.dp.asText(),
                    lineHeight = 20.dp.asText(),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            Text(
                name,
                color = ink,
                fontSize = nameSize.asText(),
                lineHeight = (nameSize * 1.15f).asText(),
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
            Spacer(modifier = Modifier.height(if (roomy) 8.dp else 2.dp))
            KillerLives(board.lives[board.turn], ink, if (roomy) 18.dp else 12.dp)
            if (roomy) {
                val next = board.next
                Text(
                    if (next != null) stringResource(R.string.killer_next, board.players[next])
                    else stringResource(R.string.killer_finish, board.finishOrder().drop(1).joinToString(", ")),
                    color = ink,
                    fontSize = 16.dp.asText(),
                    lineHeight = 20.dp.asText(),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        }
    }
}

/** A filled ball for each life; past six, one ball and the number. */
@Composable
private fun KillerLives(lives: Int, ink: Color, size: Dp) {
    val spoken = pluralText(R.plurals.killer_lives, lives, lives)
    Row(
        horizontalArrangement = Arrangement.spacedBy(size / 3),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clearAndSetSemantics { contentDescription = spoken }
    ) {
        val balls = if (lives > 6) 1 else lives
        repeat(balls) { Box(modifier = Modifier.size(size).clip(CircleShape).background(ink)) }
        if (lives > 6) Text("× $lives", color = ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

/** Everyone in shooting order with their lives; whoever's out is struck through. */
@Composable
private fun KillerPlayers(board: KillerBoard, columns: Int, modifier: Modifier) {
    Column(
        modifier = modifier.padding(vertical = 10.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        board.players.indices.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                row.forEach { i -> KillerPlayer(board, i, Modifier.weight(1f).fillMaxHeight()) }
                repeat(columns - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun KillerPlayer(board: KillerBoard, i: Int, modifier: Modifier) {
    val lives = board.lives[i]
    val isOut = lives == 0
    val name = board.players[i]
    val spoken = if (isOut) stringResource(R.string.killer_player_out, name) else "$name, " + pluralText(R.plurals.killer_lives, lives, lives)
    Row(
        modifier = modifier
            .heightIn(min = 44.dp)
            .alpha(if (isOut) 0.55f else 1f)
            .clip(RoundedCornerShape(12.dp))
            .background(KillerPanel)
            .border(2.dp, if (i == board.turn) BrassGoldLight else Color.Transparent, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(defaultTeamColor(i)))
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            name,
            color = Cream,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textDecoration = if (isOut) TextDecoration.LineThrough else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(6.dp))
        if (isOut) Text(stringResource(R.string.killer_out), color = Cream, fontSize = 12.sp, maxLines = 1)
        else KillerLives(lives, Cream, 9.dp)
    }
}

/** What the shooter did; once it's won, the same players again or a new game. */
@Composable
private fun KillerButtons(game: KillerGame, board: KillerBoard, oneRow: Boolean, onShot: (KillerShot) -> Unit, onAgain: () -> Unit, onNewGame: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
            if (board.isOver) {
                KillerButton(stringResource(R.string.killer_new_game), KillerPanel, Cream, onClick = onNewGame)
                KillerButton(stringResource(R.string.killer_again), BrassGold, Ink, onClick = onAgain)
            } else {
                KillerButton(stringResource(R.string.killer_missed), KillerRed, Color.White) { onShot(KillerShot.MISSED) }
                KillerButton(stringResource(R.string.killer_potted), BrassGold, Ink) { onShot(KillerShot.POTTED) }
                if (oneRow && game.blackGives) KillerButton(stringResource(R.string.killer_black), KillerPanel, Cream, small = true) { onShot(KillerShot.BLACK) }
            }
        }
        if (!oneRow && !board.isOver && game.blackGives) {
            OutlinedButton(
                onClick = { onShot(KillerShot.BLACK) },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Cream),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) { Text(stringResource(R.string.killer_black), fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
private fun RowScope.KillerButton(text: String, color: Color, ink: Color, small: Boolean = false, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = ink),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 72.dp)
    ) { Text(text, fontSize = if (small) 15.sp else 20.sp, lineHeight = if (small) 19.sp else 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
}

/**
 * Setting up Killer: tap who's playing in the order they'll shoot ([initial] are in
 * already), add new names, and pick the lives and the black-ball rule.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun StartKillerDialog(candidates: List<String>, initial: List<String>, last: KillerGame?, onStart: (KillerGame) -> Unit, onDismiss: () -> Unit) {
    var picked by rememberSaveable { mutableStateOf(ArrayList(initial.take(MAX_TEAMS))) }
    var added by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    var typed by rememberSaveable { mutableStateOf("") }
    var lives by rememberSaveable { mutableStateOf(last?.lives ?: KILLER_LIVES_DEFAULT) }
    var blackGives by rememberSaveable { mutableStateOf(last?.blackGives ?: true) }
    val everyone = (initial + candidates + added).distinctBy { playerKey(it) }
    val ready = picked.size in KILLER_MIN_PLAYERS..MAX_TEAMS
    val full = picked.size >= MAX_TEAMS
    val chipColors = FilterChipDefaults.filterChipColors(selectedContainerColor = Brass, selectedLabelColor = OnBrass, labelColor = CueCream)
    fun toggle(player: String) {
        val key = playerKey(player)
        if (picked.any { playerKey(it) == key }) picked = ArrayList(picked.filterNot { playerKey(it) == key })
        else if (!full) picked = ArrayList(picked + player)
    }
    fun addTyped() {
        val clean = cleanPlayerName(typed)
        if (clean.isEmpty()) return
        val existing = everyone.firstOrNull { playerKey(it) == playerKey(clean) }
        if (existing == null) added = ArrayList(added + clean)
        if (picked.none { playerKey(it) == playerKey(clean) }) toggle(existing ?: clean)
        typed = ""
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.formDialog().closeOnEscape(onClose = onDismiss),
        properties = formDialogProperties(),
        containerColor = SurfaceVariant,
        tonalElevation = DialogTint,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        title = { Text(stringResource(R.string.killer), modifier = Modifier.semantics { heading() }) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.killer_rules), color = OnSurfaceMuted, fontSize = 13.sp)
                KillerHeading(stringResource(R.string.killer_who, picked.size))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    everyone.forEach { p ->
                        val place = picked.indexOfFirst { playerKey(it) == playerKey(p) }
                        FilterChip(
                            selected = place != -1,
                            enabled = place != -1 || !full,
                            onClick = { toggle(p) },
                            label = { Text(if (place == -1) p else "${place + 1}  $p", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = chipColors
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it.take(30) },
                        label = { Text(stringResource(R.string.game_night_add_player)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { addTyped() }),
                        modifier = Modifier.weight(1f).submitOnEnter(canSubmit = typed.isNotBlank()) { addTyped() }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(onClick = { addTyped() }, enabled = typed.isNotBlank()) {
                        Text(stringResource(R.string.action_add), color = ChalkBlue)
                    }
                }
                if (!ready || full) {
                    Text(
                        if (full) stringResource(R.string.killer_full, MAX_TEAMS) else stringResource(R.string.killer_need, KILLER_MIN_PLAYERS),
                        color = OnSurfaceMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                OutlinedButton(onClick = { picked = ArrayList(picked.shuffled()) }, enabled = picked.size > 1) {
                    Text(stringResource(R.string.winner_stays_shuffle), color = if (picked.size > 1) ChalkBlue else OnSurfaceMuted)
                }
                KillerHeading(stringResource(R.string.killer_lives_each))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KILLER_LIVES.forEach { n ->
                        FilterChip(selected = lives == n, onClick = { lives = n }, label = { Text(pluralText(R.plurals.killer_lives, n, n)) }, colors = chipColors)
                    }
                }
                KillerHeading(stringResource(R.string.killer_black_rule))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(true to R.string.killer_black_gives, false to R.string.killer_black_plain).forEach { (value, label) ->
                        FilterChip(selected = blackGives == value, onClick = { blackGives = value }, label = { Text(stringResource(label)) }, colors = chipColors)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onStart(KillerGame(picked.toList(), lives, blackGives)) }, enabled = ready) {
                Text(stringResource(R.string.killer_start), color = if (ready) BrassLight else OnSurfaceMuted, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = ChalkBlue) }
        }
    )
}

@Composable
private fun KillerHeading(text: String) {
    Text(
        text,
        color = BrassLight,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        modifier = Modifier.padding(top = 14.dp, bottom = 2.dp).semantics { heading() }
    )
}
