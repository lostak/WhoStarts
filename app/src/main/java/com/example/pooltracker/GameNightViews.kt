@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.example.pooltracker

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** A game just logged from the night's screen: where, the result (for Undo) and the "Ann won" message. */
data class LoggedGame(
    val matchupId: String,
    val result: GameResult,
    val message: String,
    /** The matchup was made for this game (two who'd never played), so Undo takes it away again. */
    val addedMatchup: Boolean = false
)

/** "19:30" or "7:30 PM", as the phone tells the time. */
private fun clockTime(time: Long, zone: ZoneId): String =
    Instant.ofEpochMilli(time).atZone(zone).toLocalTime()
        .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault()))

/** "Fri 18 Dec" */
private fun nightDate(time: Long, zone: ZoneId): String =
    Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
        .format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))

/** What the night's banner and card say: the MVP so far, or who leads. */
@Composable
private fun leaderLabel(recap: NightRecap): String =
    stringResource(if (recap.mvps.isNotEmpty()) R.string.game_night_mvp_so_far else R.string.game_night_leader)

/**
 * The game night's card at the top of the home screen while it's on, in place
 * of the Tonight card: the games and how long it's been on, the MVP so far (or
 * who leads), and everyone's won–lost. Tap it to log games and see the standings.
 */
@Composable
fun GameNightCard(recap: NightRecap, standings: List<NightStanding>, line: TableLine?, onOpen: () -> Unit) {
    val session = recap.session
    val (leader, stat) = recap.liveLeader()
    val label = leaderLabel(recap)
    val openLabel = stringResource(R.string.game_night_open)
    val records = standings.filter { it.games > 0 }.joinToString(" ") { "${it.name} ${it.wins} won, ${it.losses} lost." }
    val spoken = stringResource(
        R.string.game_night_card_spoken,
        session.gamesAndLength(),
        if (recap.mvps.isNotEmpty()) "$label: $leader, $stat" else leader
    ) + if (records.isEmpty()) "" else " $records"
    // Winner stays on: who's playing, and who should be putting their chalk down.
    val table = line?.summary()
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpen)
            .clearAndSetSemantics {
                contentDescription = spoken + (table?.let { " $it." } ?: "")
                role = Role.Button
                onClick(label = openLabel) { onOpen(); true }
            },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = FeltGreenDark),
        border = BorderStroke(1.5.dp, Brass),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardHeading(
                    stringResource(R.string.game_night),
                    session.gamesAndLength(),
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Text(stringResource(R.string.game_night_log_a_game), color = BrassLight, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = BrassLight, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.height(6.dp))
            if (recap.mvps.isNotEmpty()) {
                Text(label.uppercase(), color = BrassLight, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
            Text(leader, color = CueCream, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            stat?.let { Text(it, color = BrassLight, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
            table?.let {
                Spacer(modifier = Modifier.height(8.dp))
                NightFact(stringResource(R.string.winner_stays_on_table), it)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                standings.forEach { s ->
                    val top = s.rank == 1
                    Text(
                        "${s.name} ${s.wins}–${s.losses}",
                        color = if (top) OnBrass else if (s.games == 0) OnSurfaceMuted else CueCream,
                        fontSize = 13.sp,
                        fontWeight = if (top) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (top) Brass else SurfaceVariant)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

/**
 * The game night's own screen: the MVP so far, the winner-stays table and its
 * line when they're playing that, the night's standings, who's up next, and every table with a "Ann won" button per team, so a game is logged
 * with one tap (with Undo). Share, Copy, changing who's playing and ending the
 * night are in its top bar.
 */
@Composable
fun GameNightDialog(
    night: GameNight,
    matchups: List<Matchup>,
    now: Long,
    zone: ZoneId,
    onGameWon: (matchupId: String, team: Int) -> LoggedGame?,
    onLineWon: (winner: String) -> LoggedGame?,
    onHowWon: (LoggedGame, HowWon) -> LoggedGame?,
    onUndoGame: (LoggedGame) -> Unit,
    onWinnerStays: (WinnerStays?) -> Unit,
    onMoveInLine: (player: String, kind: LineMoveKind) -> Unit,
    onAddPairing: (String, String) -> Unit,
    onScoreboard: (matchupId: String) -> Unit,
    onEditPlayers: () -> Unit,
    onEnd: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val session = remember(night, matchups, now) { night.session(matchups, now) }
    val recap = remember(session) { session.recap() }
    val standings = remember(night, session) { night.standings(session) }
    val tables = remember(night, matchups, now) { night.tables(matchups, now) }
    val nextUp = remember(night, session) { night.nextUp(session) }
    val line = remember(night, matchups) { night.stays?.line(matchups) }
    var showStartLine by rememberSaveable { mutableStateOf(false) }
    // A second tap within a moment is a bounce: by then the next game's names are on the buttons.
    var lineSavedAt by remember { mutableStateOf<Long?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmEnd by rememberSaveable { mutableStateOf(false) }
    var showPairing by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val undoLabel = stringResource(R.string.action_undo)
    val shareTitle = stringResource(R.string.game_night_share_title)
    val copiedMessage = stringResource(R.string.game_night_copied)
    val shareText = { night.liveShareText(recap, standings, line) }

    // The tables keep their places while the screen is open, so a button never moves from
    // under a finger mid-night; a table that's new (a pairing just added) goes on top.
    val ids = tables.map { it.matchup.id }
    var order by rememberSaveable(night.id) { mutableStateOf(ArrayList<String>()) }
    val shownIds = ids.filter { it !in order } + order.filter { it in ids }
    LaunchedEffect(shownIds) { if (shownIds != order) order = ArrayList(shownIds) }
    val byId = tables.associateBy { it.matchup.id }
    val shown = shownIds.mapNotNull { byId[it] }

    // "Ann won" with Undo and how it was won; saying how puts the bar up afresh with it noted.
    val showLogged: (LoggedGame) -> Unit = { first ->
        scope.launch {
            var logged: LoggedGame? = first
            while (logged != null) {
                val game: LoggedGame = logged
                var picked: HowWon? = null
                snackbar.currentSnackbarData?.dismiss()
                val action = withTimeoutOrNull(RESULT_BAR_MS) {
                    snackbar.showSnackbar(
                        ResultSnackbarVisuals(
                            game.message,
                            undoLabel,
                            rematchDescription = null,
                            howChoices = HowWon.choices(game.result.winnerTeam, game.result.breakerTeam),
                            how = game.result.how,
                            onHow = { picked = it; snackbar.currentSnackbarData?.dismiss() }
                        )
                    )
                }
                if (action == SnackbarResult.ActionPerformed) {
                    onUndoGame(game)
                    lineSavedAt = null
                }
                logged = picked?.let { onHowWon(game, it) }
            }
        }
    }
    val logGame: (Matchup, Int) -> Unit = { m, team -> onGameWon(m.id, team)?.let(showLogged) }
    val logLine: (String) -> Unit = { winner ->
        val at = SystemClock.elapsedRealtime()
        if (scoreboardTakesTap(lineSavedAt, at)) {
            lineSavedAt = at
            onLineWon(winner)?.let(showLogged)
        }
    }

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
            Box(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.background)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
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
                                stringResource(R.string.game_night),
                                color = CueCream,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                lineHeight = 1.25.em,
                                modifier = Modifier.semantics { heading() }
                            )
                            Text(
                                stringResource(R.string.game_night_started_at, clockTime(night.startedAt, zone)) + " · " + session.gamesAndLength(),
                                color = OnSurfaceMuted,
                                fontSize = 12.sp,
                                lineHeight = 1.3.em
                            )
                        }
                        IconButton(onClick = { context.openShareSheet(shareText(), shareTitle) }) {
                            Icon(Icons.Default.Share, contentDescription = stringResource(R.string.game_night_share_description), tint = CueCream)
                        }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more_options), tint = CueCream)
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, tonalElevation = MenuTint) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_copy)) },
                                    leadingIcon = { Icon(CopyIcon, contentDescription = null, modifier = Modifier.size(20.dp)) },
                                    onClick = {
                                        menuOpen = false
                                        context.copyToClipboard(shareTitle, shareText(), copiedMessage)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.game_night_edit_players)) },
                                    onClick = {
                                        menuOpen = false
                                        onEditPlayers()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.game_night_end)) },
                                    onClick = {
                                        menuOpen = false
                                        confirmEnd = true
                                    }
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        LeaderBanner(recap)

                        if (line != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            WinnerStaysCard(line, onWon = logLine, onMove = onMoveInLine, onStop = { onWinnerStays(null) })
                        } else if (night.players.size >= WINNER_STAYS_MIN_PLAYERS) {
                            Spacer(modifier = Modifier.height(12.dp))
                            WinnerStaysOffer(onStart = { showStartLine = true })
                        }

                        NightHeading(stringResource(R.string.game_night_standings))
                        standings.forEach { s -> NightStandingRow(s) }

                        // With a line, who plays next is settled.
                        if (line == null) nextUp?.let { (a, b) ->
                            val pairShown = shown.any { it.matchup.isOneOnOne(a, b) }
                            Spacer(modifier = Modifier.height(8.dp))
                            UpNextCard(a, b, canSetUp = !pairShown, onSetUp = { onAddPairing(a, b) })
                        }

                        NightHeading(stringResource(R.string.game_night_tables))
                        if (shown.isEmpty()) {
                            Text(stringResource(R.string.game_night_no_tables), color = OnSurfaceMuted, fontSize = 13.sp)
                        }
                        shown.forEach { t ->
                            NightTableCard(t, onScoreboard = { onScoreboard(t.matchup.id) }, onWon = { team -> logGame(t.matchup, team) })
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        OutlinedButton(onClick = { showPairing = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = ChalkBlue, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.game_night_add_pairing), color = ChalkBlue)
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { confirmEnd = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Brass, contentColor = OnBrass),
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        ) {
                            Text(stringResource(R.string.game_night_end), fontWeight = FontWeight.Bold)
                        }
                        // Room above the snackbar.
                        Spacer(modifier = Modifier.height(176.dp))
                    }
                }
                SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter)) { data ->
                    (data.visuals as? ResultSnackbarVisuals)?.let { ResultSnackbar(data, it) } ?: Snackbar(data)
                }
            }
        }
    }

    if (showStartLine && night.players.size >= WINNER_STAYS_MIN_PLAYERS) {
        StartWinnerStaysDialog(
            players = night.players,
            onStart = {
                showStartLine = false
                onWinnerStays(it)
            },
            onDismiss = { showStartLine = false }
        )
    }

    if (showPairing) {
        AddPairingDialog(
            players = night.players,
            suggested = nextUp,
            onAdd = { a, b ->
                showPairing = false
                onAddPairing(a, b)
            },
            onDismiss = { showPairing = false }
        )
    }

    if (confirmEnd) {
        val summary = listOfNotNull(session.gamesAndLength(), recap.mvpName()?.let { stringResource(R.string.game_night_ended_mvp, it) })
            .joinToString(" · ")
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            modifier = Modifier.closeOnEscape(onClose = { confirmEnd = false }),
            containerColor = SurfaceVariant,
            tonalElevation = DialogTint,
            titleContentColor = CueCream,
            textContentColor = CueCream,
            title = { Text(stringResource(R.string.game_night_end_title)) },
            text = {
                Text(
                    if (session.games == 0) stringResource(R.string.game_night_end_empty)
                    else stringResource(R.string.game_night_end_body, summary)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmEnd = false
                    onEnd()
                }) { Text(stringResource(R.string.game_night_end), color = BrassLight, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmEnd = false }) { Text(stringResource(R.string.game_night_keep_playing), color = ChalkBlue) }
            }
        )
    }
}

@Composable
private fun NightHeading(text: String) {
    Text(
        text,
        color = BrassLight,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        modifier = Modifier
            .padding(top = 14.dp, bottom = 6.dp)
            .semantics { heading() }
    )
}

/** The MVP so far (or who leads), the best run and the night's races. */
@Composable
private fun LeaderBanner(recap: NightRecap) {
    val (leader, stat) = recap.liveLeader()
    val hasMvp = recap.mvps.isNotEmpty()
    val label = leaderLabel(recap)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(FeltGreenDark)
            .border(1.dp, Brass.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .padding(14.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (hasMvp) Brass else SurfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Star, contentDescription = null, tint = if (hasMvp) OnBrass else OnSurfaceMuted, modifier = Modifier.size(26.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                if (hasMvp) Text(label.uppercase(), color = BrassLight, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text(leader, color = CueCream, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                stat?.let { Text(it, color = BrassLight, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        recap.bestRunLine()?.let { line ->
            Spacer(modifier = Modifier.height(8.dp))
            NightFact(stringResource(R.string.best_run), line)
        }
        recap.session.raceLine()?.let { line ->
            Spacer(modifier = Modifier.height(4.dp))
            NightFact(stringResource(R.string.races), line)
        }
        recap.session.finishesLine()?.let { line ->
            Spacer(modifier = Modifier.height(4.dp))
            NightFact(stringResource(R.string.finishes), line)
        }
    }
}

@Composable
private fun NightFact(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = OnSurfaceMuted, fontSize = 12.sp, modifier = Modifier.widthIn(min = 72.dp).padding(end = 8.dp))
        Text(value, color = CueCream, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** One player on the night's standings; every row the same height. */
@Composable
private fun NightStandingRow(s: NightStanding) {
    val medal = medalColor(s.rank)
    val spoken = s.spoken()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(RowSpecs.NIGHT_STANDING.height())
            .clearAndSetSemantics { contentDescription = spoken }
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(badgeSize(30))
                .clip(CircleShape)
                .background(medal ?: FeltGreen),
            contentAlignment = Alignment.Center
        ) {
            Text(
                s.rank?.toString() ?: "–",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                color = if (medal != null) contrastingTextColor(medal) else CueCream
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    s.name,
                    color = if (s.games == 0) OnSurfaceMuted else CueCream,
                    fontSize = 15.sp,
                    lineHeight = LineSp.NAME.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (s.games > 0) {
                    Text(
                        "${s.wins}–${s.losses}",
                        color = CueCream,
                        fontSize = 15.sp,
                        lineHeight = LineSp.NAME.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        "  ${s.winPercent}%",
                        color = medal ?: OnSurfaceMuted,
                        fontSize = 13.sp,
                        lineHeight = LineSp.NAME.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
            RowLine(s.detailLine(), if (s.run >= 2) BrassLight else OnSurfaceMuted, bold = s.run >= 2)
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(OnSurfaceMuted.copy(alpha = 0.18f))
            ) {
                if (s.games > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(s.wins.toFloat() / s.games)
                            .fillMaxHeight()
                            .background(medal ?: FeltGreenLight)
                    )
                }
            }
        }
    }
}

/** Who should play next, with a button to put their table on when it isn't there yet. */
@Composable
private fun UpNextCard(a: String, b: String, canSetUp: Boolean, onSetUp: () -> Unit) {
    val spoken = stringResource(R.string.game_night_up_next_spoken, a, b)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceVariant)
            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).clearAndSetSemantics { contentDescription = spoken }) {
            Text(stringResource(R.string.game_night_up_next).uppercase(), color = BrassLight, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text(
                stringResource(R.string.game_night_up_next_pair, a, b),
                color = CueCream,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(stringResource(R.string.game_night_up_next_reason), color = OnSurfaceMuted, fontSize = 12.sp)
        }
        if (canSetUp) {
            TextButton(onClick = onSetUp) {
                Text(stringResource(R.string.game_night_set_up), color = ChalkBlue, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** A table: its name, tonight's score and who breaks, its scoreboard, and one "Ann won" button per team. */
@Composable
private fun NightTableCard(table: NightTable, onScoreboard: () -> Unit, onWon: (Int) -> Unit) {
    val m = table.matchup
    val colors = m.teamColors()
    val detail = table.detailLine()
    val title = m.title()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(RowSpecs.NIGHT_TABLE.height())
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceVariant)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f).clearAndSetSemantics { contentDescription = "$title. $detail." }) {
                Text(
                    title,
                    color = CueCream,
                    fontSize = 15.sp,
                    lineHeight = LineSp.NAME.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                RowLine(detail, OnSurfaceMuted)
            }
            val openBoard = stringResource(R.string.scoreboard_for, title)
            IconButton(onClick = onScoreboard) {
                Icon(ScoreboardIcon, contentDescription = openBoard, tint = ChalkBlue)
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            m.teams.forEachIndexed { i, _ ->
                val team = i + 1
                val name = m.teamName(team)
                val color = colors.getOrElse(i) { defaultTeamColor(i) }
                val record = stringResource(R.string.game_night_record_win, name)
                Button(
                    onClick = { onWon(team) },
                    colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = contrastingTextColor(color)),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .semantics { contentDescription = record }
                ) {
                    Text(
                        stringResource(R.string.game_night_won, name),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/**
 * Pick two of the night's players for a one-on-one table (their existing
 * matchup, or a new one). The suggested pair from Up next is picked to start with.
 */
@Composable
private fun AddPairingDialog(
    players: List<String>,
    suggested: Pair<String, String>?,
    onAdd: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var picked by rememberSaveable { mutableStateOf(ArrayList(suggested?.toList() ?: emptyList())) }
    fun toggle(p: String) {
        val key = playerKey(p)
        picked = ArrayList(
            if (picked.any { playerKey(it) == key }) picked.filterNot { playerKey(it) == key }
            else (picked + p).takeLast(2) // a third pick replaces the first
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.wideDialog().closeOnEscape(onClose = onDismiss),
        properties = wideDialogProperties(),
        containerColor = SurfaceVariant,
        tonalElevation = DialogTint,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        title = { Text(stringResource(R.string.game_night_pairing_title), modifier = Modifier.semantics { heading() }) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.game_night_pairing_hint), color = OnSurfaceMuted, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    players.forEach { p ->
                        FilterChip(
                            selected = picked.any { playerKey(it) == playerKey(p) },
                            onClick = { toggle(p) },
                            label = { Text(p) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Brass,
                                selectedLabelColor = OnBrass,
                                labelColor = CueCream
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (picked.size == 2) onAdd(picked[0], picked[1]) }, enabled = picked.size == 2) {
                Text(
                    if (picked.size == 2) stringResource(R.string.game_night_pairing_add, picked[0], picked[1]) else stringResource(R.string.action_add),
                    color = if (picked.size == 2) BrassLight else OnSurfaceMuted,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = ChalkBlue) }
        }
    )
}

/**
 * Start a game night (or, with [editing], change who's playing in the one on):
 * tick who's playing from everyone who's played (most recent first), add new
 * names, and, when a session is already going ([tonight]), choose to count its
 * games. Past game nights are listed underneath, each opening its recap.
 */
@Composable
fun StartGameNightDialog(
    candidates: List<String>,
    tonight: Session?,
    editing: GameNight?,
    pastNights: List<Pair<GameNight, NightRecap>>,
    zone: ZoneId,
    onStart: (players: List<String>, countTonight: Boolean) -> Unit,
    onOpenPast: (GameNight) -> Unit,
    onDismiss: () -> Unit
) {
    val initial = editing?.players ?: tonight?.standings?.map { it.name } ?: emptyList()
    var picked by rememberSaveable { mutableStateOf(ArrayList(initial)) }
    var added by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    var typed by rememberSaveable { mutableStateOf("") }
    var countTonight by rememberSaveable { mutableStateOf(true) }
    val everyone = (initial + candidates + added).distinctBy { playerKey(it) }
    val ready = picked.size >= GAME_NIGHT_MIN_PLAYERS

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
        if (ready) onStart(picked, countTonight && tonight != null && editing == null)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.formDialog().closeOnEscape(onClose = onDismiss),
        properties = formDialogProperties(),
        containerColor = SurfaceVariant,
        tonalElevation = DialogTint,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        icon = { Icon(Icons.Default.Star, contentDescription = null, tint = Brass) },
        title = {
            Text(
                stringResource(if (editing != null) R.string.game_night_players_title else R.string.game_night_start_title),
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (editing == null && tonight != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = countTonight, role = Role.Switch, onValueChange = { countTonight = it })
                            .heightIn(min = 48.dp)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pluralText(R.plurals.game_night_count_tonight, tonight.games, tonight.games), color = CueCream)
                            Text(
                                stringResource(R.string.game_night_count_tonight_hint, clockTime(tonight.start, zone)),
                                color = OnSurfaceMuted,
                                fontSize = 12.sp
                            )
                        }
                        Switch(checked = countTonight, onCheckedChange = null)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Text(
                    stringResource(R.string.game_night_who, picked.size),
                    color = BrassLight,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 6.dp).semantics { heading() }
                )
                if (everyone.isEmpty()) {
                    Text(stringResource(R.string.game_night_need_two), color = OnSurfaceMuted, fontSize = 13.sp)
                }
                everyone.forEach { player ->
                    val checked = picked.any { playerKey(it) == playerKey(player) }
                    // One height for every player: a long name ends in "…".
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { toggle(player) })
                            .height(RowSpecs.NIGHT_PICK.height()),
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
                if (!ready && everyone.isNotEmpty()) {
                    Text(stringResource(R.string.game_night_need_two), color = OnSurfaceMuted, fontSize = 12.sp)
                }
                if (editing == null && pastNights.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.game_night_past),
                        color = BrassLight,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 6.dp).semantics { heading() }
                    )
                    pastNights.take(10).forEach { (n, recap) ->
                        val title = stringResource(R.string.game_night_past_row, nightDate(n.startedAt, zone), recap.session.gamesAndLength())
                        val detail = recap.mvpName()?.let { "${stringResource(R.string.mvp)} $it · ${recap.mvpStat()}" }
                            ?: recap.noMvpLine() ?: recap.session.headline()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onOpenPast(n) }
                                .height(RowSpecs.NIGHT_PAST.height())
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(title, color = CueCream, fontWeight = FontWeight.SemiBold, lineHeight = LineSp.NAME.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                RowLine(detail, OnSurfaceMuted)
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = OnSurfaceMuted, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { start() }, enabled = ready) {
                Text(
                    stringResource(if (editing != null) R.string.action_save else R.string.game_night_start),
                    color = if (ready) BrassLight else OnSurfaceMuted,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = ChalkBlue) }
        }
    )
}

/** A past game night's recap, with Share: from Past game nights. */
@Composable
fun PastGameNightDialog(recap: NightRecap, now: Long, zone: ZoneId, badges: String?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val session = recap.session
    val shareTitle = stringResource(R.string.share_recap_title)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.wideDialog().closeOnEscape(onClose = onDismiss),
        properties = wideDialogProperties(),
        containerColor = SurfaceVariant,
        tonalElevation = DialogTint,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        icon = { Icon(Icons.Default.Star, contentDescription = null, tint = Brass) },
        title = {
            DialogTitleColumn {
                Text(stringResource(R.string.game_night_past_title, nightDate(session.start, zone)), modifier = Modifier.semantics { heading() })
                Text(session.gamesAndLength(), color = OnSurfaceMuted, fontSize = 13.sp)
            }
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                val name = recap.mvpName()
                if (name != null) {
                    Text(stringResource(R.string.mvp), color = BrassLight, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text(name, color = CueCream, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    recap.mvpStat()?.let { Text(it, color = BrassLight, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                } else {
                    Text(recap.noMvpLine() ?: session.headline(), color = CueCream, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                recap.bestRunLine()?.let { Spacer(modifier = Modifier.height(8.dp)); NightFact(stringResource(R.string.best_run), it) }
                session.raceLine()?.let { Spacer(modifier = Modifier.height(4.dp)); NightFact(stringResource(R.string.races), it) }
                session.finishesLine()?.let { Spacer(modifier = Modifier.height(4.dp)); NightFact(stringResource(R.string.finishes), it) }
                badges?.let { Spacer(modifier = Modifier.height(4.dp)); NightFact(stringResource(R.string.new_badges), it) }
                Spacer(modifier = Modifier.height(10.dp))
                rankedShareLines(session.standings).forEach { line ->
                    Text(line, color = CueCream, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { context.openShareSheet(recap.shareText(now, zone, badges), shareTitle) }) {
                Icon(Icons.Default.Share, contentDescription = null, tint = BrassLight, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_share), color = BrassLight, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close), color = ChalkBlue) }
        }
    )
}
