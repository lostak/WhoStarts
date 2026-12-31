package com.example.pooltracker

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** How long the "Ann won · on the hill" line stays in place of the status. */
private const val CALLOUT_MS = 6_000L

/** The dark strip along the top, the same in both themes: this screen is all team colour. */
private val BoardInk = Color(0xFF0B1511)

private val SHOT_CLOCK_SIZE = 124.dp

/** Two numbers side by side: Material has no such icon. */
val ScoreboardIcon: ImageVector by lazy {
    icon("Scoreboard", "M3,5h18c1.1,0 2,0.9 2,2v10c0,1.1 -0.9,2 -2,2H3c-1.1,0 -2,-0.9 -2,-2V7c0,-1.1 0.9,-2 2,-2z" +
        "M3,7v10h8V7H3zM13,7v10h8V7h-8zM6,9h2v6H6zM16,9h2v6h-2z")
}

/** A plus and a one: counting points. */
val PointsIcon: ImageVector by lazy {
    icon("Points", "M10,7H8v4H4v2h4v4h2v-4h4v-2h-4V7zM20,18h-2V7.38L15,8.4V6.7L19.7,5H20V18z")
}

/** A target: Killer's icon in the menu. */
val KillerIcon: ImageVector by lazy {
    icon("Killer", "M12,2a10,10 0 1,0 0.01,0zM12,4.5a7.5,7.5 0 1,1 -0.01,0zM12,7.5a4.5,4.5 0 1,0 0.01,0zM12,10a2,2 0 1,1 -0.01,0z")
}

private val PauseIcon: ImageVector by lazy { icon("Pause", "M6,19h4V5H6v14zM14,5v14h4V5h-4z") }
private val PlayIcon: ImageVector by lazy { icon("Play", "M8,5v14l11,-7z") }
private val StopwatchIcon: ImageVector by lazy {
    icon("Stopwatch", "M15,1H9v2h6V1zM11,14h2V8h-2v6zM19.03,7.39l1.42,-1.42c-0.43,-0.51 -0.9,-0.99 -1.41,-1.41l-1.42,1.42" +
        "C16.07,4.74 14.12,4 12,4c-4.97,0 -9,4.03 -9,9s4.02,9 9,9 9,-4.03 9,-9c0,-2.12 -0.74,-4.07 -1.97,-5.61z" +
        "M12,20c-3.87,0 -7,-3.13 -7,-7s3.13,-7 7,-7 7,3.13 7,7 -3.13,7 -7,7z")
}

private fun icon(name: String, path: String): ImageVector = ImageVector.Builder(
    name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f
).addPath(
    pathData = addPathNodes(path),
    pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd,
    fill = SolidColor(Color.Black)
).build()

/**
 * A size given in dp, for the few letters here meant to be read from across the
 * room: they already fill the space there is, so a larger font size can't grow them.
 */
@Composable
internal fun Dp.asText(): TextUnit = with(LocalDensity.current) { this@asText.toSp() }

/**
 * The scoreboard: the whole screen in the teams' colours with the score as big as it
 * fits, to stand beside the table. Tap a side when they win a game; Undo takes it
 * back. The screen stays on while it's open. A race shows each side's pips and stops
 * at the winner with Race again; without one it counts this session's games. The
 * shot clock (off until it's picked) sits in the middle.
 *
 * [callout] is what the last saved game was worth saying ("Ann won · Ann on the hill").
 */
@Composable
fun ScoreboardScreen(
    matchup: Matchup,
    board: Scoreboard,
    clockSeconds: Int,
    clockBeeps: Boolean,
    hapticsOn: Boolean,
    onGameWon: (team: Int) -> String?,
    onUndo: (GameResult) -> Unit,
    onStartRace: () -> Unit,
    onRaceAgain: (RaceState) -> Unit,
    onClockSeconds: (Int) -> Unit,
    onClockBeeps: (Boolean) -> Unit,
    onClose: () -> Unit
) {
    val view = LocalView.current
    // Nobody touches the phone for minutes at a time while a game is on.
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

    var savedAt by remember { mutableStateOf<Long?>(null) }
    var callout by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(callout) {
        if (callout != null) {
            delay(CALLOUT_MS)
            callout = null
        }
    }

    var encodedClock by rememberSaveable { mutableStateOf<String?>(null) }
    val clock = if (clockSeconds == 0) null else {
        decodeShotClock(encodedClock, SystemClock.elapsedRealtime())?.takeIf { it.lengthMs == clockSeconds * 1000L }
            ?: ShotClock(clockSeconds * 1000L)
    }
    val setClock: (ShotClock) -> Unit = { encodedClock = it.encode() }
    if (clock != null) ShotClockCues(clock, clockBeeps, hapticsOn)

    val win: (Int) -> Unit = { team ->
        val at = SystemClock.elapsedRealtime()
        if (!board.isOver && scoreboardTakesTap(savedAt, at)) {
            savedAt = at
            callout = onGameWon(team)
            // The next rack starts with a new shot, when the breaker's ready.
            clock?.let { setClock(it.reset()) }
        }
    }

    Column(
        modifier = Modifier
            .closeOnEscape(onClose = onClose)
            .fillMaxSize()
            .background(BoardInk)
    ) {
        ScoreboardBar(
            board = board,
            status = callout ?: board.status,
            clockSeconds = clockSeconds,
            clockBeeps = clockBeeps,
            onUndo = {
                board.undo?.let(onUndo)
                savedAt = null
                callout = null
            },
            onStartRace = onStartRace,
            onClockSeconds = onClockSeconds,
            onClockBeeps = onClockBeeps,
            onClose = onClose
        )
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
            val landscape = maxWidth > maxHeight
            // On its side a small phone hasn't the height for the full clock with a button above and below.
            val clockSize = if (landscape) (maxHeight - 136.dp).coerceIn(72.dp, SHOT_CLOCK_SIZE) else SHOT_CLOCK_SIZE
            val rows = scoreboardRows(board.sides.size, landscape)
            val colors = matchup.teamColors()
            val headToHead = board.sides.size == 2
            // The clock sits over the line between two sides; with more there's no such place, so it goes underneath.
            val clockOver = clock != null && !board.isOver && headToHead
            val clockUnder = clock != null && !board.isOver && !headToHead
            // Two halves run on behind the nav bar; a grid stops above it, so its rows are all one height.
            val gridBottom = if (headToHead) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
            Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(gridBottom)) {
                var first = 0
                rows.forEachIndexed { r, inRow ->
                    val start = first
                    first += inRow
                    Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        for (i in start until start + inRow) {
                            val side = board.sides[i]
                            key(side.team) {
                                ScoreboardHalf(
                                    side = side,
                                    color = colors[i],
                                    dimmed = board.isOver && !side.won,
                                    enabled = !board.isOver,
                                    // Room for the clock, on the side that faces it.
                                    clockRoom = if (!clockOver) PaddingValues(0.dp)
                                    else if (landscape) PaddingValues(start = if (i == 1) 72.dp else 0.dp, end = if (i == 0) 72.dp else 0.dp)
                                    else PaddingValues(top = if (i == 1) 66.dp else 0.dp, bottom = if (i == 0) 66.dp else 0.dp),
                                    // Clear of the nav bar and any cutout at the edges this side touches.
                                    insets = sideInsets(
                                        start = i == start,
                                        end = i == start + inRow - 1,
                                        bottom = headToHead && r == rows.lastIndex
                                    ),
                                    onWin = { win(side.team) },
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
                            }
                        }
                    }
                }
                if (clockUnder && clock != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .padding(6.dp),
                        contentAlignment = Alignment.Center
                    ) { ShotClockControls(clock, sideways = false, size = 84.dp, onChange = setClock) }
                }
            }
            if (clockOver && clock != null) {
                Box(modifier = Modifier.align(Alignment.Center)) {
                    ShotClockControls(clock, sideways = landscape, size = clockSize, onChange = setClock)
                }
            }
            board.race?.takeIf { it.isOver }?.let { race ->
                RaceWonPanel(
                    matchup = matchup,
                    race = race,
                    onRaceAgain = {
                        savedAt = null
                        callout = null
                        onRaceAgain(race)
                    },
                    onDone = onClose,
                    // Under the numbers when the sides are next to each other, between them when they're stacked.
                    modifier = if (landscape) {
                        Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                    } else Modifier.align(Alignment.Center)
                )
            }
        }
    }
}

/** Close, what's being played and how it stands, then Undo, Start a race and the shot clock's settings. */
@Composable
private fun ScoreboardBar(
    board: Scoreboard,
    status: String,
    clockSeconds: Int,
    clockBeeps: Boolean,
    onUndo: () -> Unit,
    onStartRace: () -> Unit,
    onClockSeconds: (Int) -> Unit,
    onClockBeeps: (Boolean) -> Unit,
    onClose: () -> Unit
) {
    var clockMenu by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onClose) {
            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.scoreboard_close), tint = Cream)
        }
        Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(
                board.title,
                color = BrassGoldLight,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                status,
                color = Cream,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                // TalkBack says how the game just saved changed things.
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
        val undoName = board.undoName
        if (undoName != null) {
            val undoDescription = stringResource(R.string.scoreboard_undo_description, undoName)
            TextButton(onClick = onUndo, modifier = Modifier.semantics { contentDescription = undoDescription }) {
                Text(stringResource(R.string.action_undo), color = BrassGoldLight, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
        if (board.race == null) {
            IconButton(onClick = onStartRace) {
                Icon(FlagIcon, contentDescription = stringResource(R.string.start_a_race), tint = Cream)
            }
        }
        Box {
            IconButton(onClick = { clockMenu = true }) {
                Icon(
                    StopwatchIcon,
                    contentDescription = stringResource(R.string.shot_clock_settings),
                    tint = if (clockSeconds > 0) BrassGoldLight else Cream
                )
            }
            DropdownMenu(expanded = clockMenu, onDismissRequest = { clockMenu = false }, tonalElevation = MenuTint) {
                Text(
                    stringResource(R.string.shot_clock),
                    color = OnSurfaceMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).semantics { heading() }
                )
                SHOT_CLOCK_CHOICES.forEach { seconds ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (seconds == 0) stringResource(R.string.shot_clock_off)
                                else stringResource(R.string.shot_clock_seconds, seconds)
                            )
                        },
                        leadingIcon = {
                            RadioButton(selected = seconds == clockSeconds, onClick = null, modifier = Modifier.clearAndSetSemantics { })
                        },
                        modifier = Modifier.semantics {
                            role = Role.RadioButton
                            toggleableState = ToggleableState(seconds == clockSeconds)
                        },
                        onClick = {
                            clockMenu = false
                            onClockSeconds(seconds)
                        }
                    )
                }
                HorizontalDivider(color = OnSurfaceMuted.copy(alpha = 0.2f))
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.shot_clock_beep)) },
                    trailingIcon = { Switch(checked = clockBeeps, onCheckedChange = null, modifier = Modifier.clearAndSetSemantics { }) },
                    modifier = Modifier.semantics {
                        role = Role.Switch
                        toggleableState = ToggleableState(clockBeeps)
                    },
                    onClick = { onClockBeeps(!clockBeeps) }
                )
            }
        }
    }
}

/** What a side keeps clear of at the screen edges it touches: the nav bar and any camera cutout. */
@Composable
private fun sideInsets(start: Boolean, end: Boolean, bottom: Boolean): WindowInsets {
    var insets = WindowInsets(0, 0, 0, 0)
    if (start) insets = insets.union(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
    if (end) insets = insets.union(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
    if (bottom) insets = insets.union(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
    return insets
}

/** One team's part of the board, all of it a button: "Ann won" is a tap anywhere on Ann's colour. */
@Composable
private fun ScoreboardHalf(
    side: ScoreboardSide,
    color: Color,
    dimmed: Boolean,
    enabled: Boolean,
    clockRoom: PaddingValues,
    insets: WindowInsets,
    onWin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ink = contrastingTextColor(color)
    // A little depth, always away from the text's own shade so it stays as readable as the flat colour.
    val deep = lerp(color, if (ink == Cream) Color.Black else Color.White, 0.16f)
    val fade by animateColorAsState(if (dimmed) BoardInk.copy(alpha = 0.62f) else Color.Transparent, tween(500), label = "dim")
    val recordWin = stringResource(R.string.game_night_record_win, side.name)
    val spoken = side.description()
    BoxWithConstraints(
        modifier = modifier
            .border(0.5.dp, BoardInk)
            .background(Brush.verticalGradient(listOf(color, deep)))
            .clickable(enabled = enabled, onClick = onWin)
            .clearAndSetSemantics {
                contentDescription = spoken
                role = Role.Button
                if (enabled) onClick(label = recordWin) { onWin(); true } else disabled()
            }
            .drawWithContent {
                drawContent()
                if (fade.alpha > 0f) drawRect(fade)
            }
            .windowInsetsPadding(insets)
            .padding(clockRoom)
            .padding(10.dp)
    ) {
        val small = maxHeight < 190.dp
        val nameHeight = if (small) 30.dp else 44.dp
        val footHeight = if (small) 28.dp else 40.dp
        val digits = "${side.score}"
        val size = scoreSizeDp(maxWidth.value, (maxHeight - nameHeight - footHeight).value, digits.length)
        Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(modifier = Modifier.fillMaxWidth().height(nameHeight), contentAlignment = Alignment.Center) {
                Text(
                    side.name,
                    color = ink,
                    fontSize = (if (small) 22.dp else 32.dp).asText(),
                    lineHeight = nameHeight.asText(),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                AnimatedContent(
                    targetState = side.score,
                    transitionSpec = {
                        // Up for a game won, back down for Undo.
                        val up = if (targetState >= initialState) 1 else -1
                        (slideInVertically(tween(320)) { up * it / 2 } + fadeIn(tween(220)))
                            .togetherWith(slideOutVertically(tween(320)) { -up * it / 2 } + fadeOut(tween(180)))
                    },
                    label = "score"
                ) { score ->
                    Text(
                        "$score",
                        color = ink,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        fontSize = size.dp.asText(),
                        lineHeight = (size * 1.1f).dp.asText(),
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            Row(
                modifier = Modifier.height(footHeight),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (side.breaks) BoardTag(stringResource(R.string.scoreboard_breaks), ink, color, filled = true, ball = true)
                if (side.pips > 0) Pips(side.score, side.pips, ink, if (small) 8.dp else 11.dp)
                if (side.onTheHill) BoardTag(stringResource(R.string.scoreboard_on_the_hill), ink, color, filled = false)
            }
        }
    }
}

/** A small label on a side: "Breaks" (with the cue ball) or "On the hill". */
@Composable
private fun BoardTag(text: String, ink: Color, paper: Color, filled: Boolean, ball: Boolean = false) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (filled) ink else Color.Transparent)
            .border(1.5.dp, ink, RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val on = if (filled) paper else ink
        if (ball) {
            Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(on))
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(text, color = on, fontSize = 13.dp.asText(), lineHeight = 17.dp.asText(), fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** The games a side needs, filled in as they're won. */
@Composable
private fun Pips(won: Int, of: Int, ink: Color, size: Dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(size / 2)) {
        repeat(of) { i ->
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(if (i < won) ink else Color.Transparent)
                    .border(1.5.dp, ink, CircleShape)
            )
        }
    }
}

/** The race is won: who and by how much, with the same race again or back to the matchups. */
@Composable
private fun RaceWonPanel(
    matchup: Matchup,
    race: RaceState,
    onRaceAgain: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .widthIn(max = 380.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(BoardInk)
            .border(2.dp, BrassGold, RoundedCornerShape(22.dp))
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val spoken = matchup.raceResultDescription(race)
        Text(
            matchup.raceResultLabel(race),
            color = Cream,
            fontSize = 19.sp,
            lineHeight = 25.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { contentDescription = spoken }
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onDone) { Text(stringResource(R.string.action_done), color = Cream, maxLines = 1) }
            val context = LocalContext.current
            IconButton(onClick = { context.shareRacePicture(matchup, race) }) {
                Icon(Icons.Default.Share, contentDescription = stringResource(R.string.race_share), tint = BrassGoldLight)
            }
            Button(
                onClick = onRaceAgain,
                colors = ButtonDefaults.buttonColors(containerColor = BrassGold, contentColor = Ink)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.race_again), fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

/** The clock with +30 and pause either side of it (above and below when the phone's on its side). */
@Composable
private fun ShotClockControls(clock: ShotClock, sideways: Boolean, size: Dp, onChange: (ShotClock) -> Unit) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(clock) {
        now = SystemClock.elapsedRealtime()
        while (clock.isRunning && !clock.isTimeUp(now)) {
            delay(50)
            now = SystemClock.elapsedRealtime()
        }
    }
    val at = { SystemClock.elapsedRealtime() }
    val extend: @Composable () -> Unit = {
        ClockButton(
            enabled = clock.canExtend(now),
            description = stringResource(R.string.shot_clock_extend_description),
            onClick = { onChange(clock.extendedBy(at())) }
        ) { tint -> Text(stringResource(R.string.shot_clock_extend), color = tint, fontSize = 14.dp.asText(), lineHeight = 18.dp.asText(), fontWeight = FontWeight.Bold, maxLines = 1) }
    }
    val pause: @Composable () -> Unit = {
        val paused = !clock.isRunning && !clock.isReady
        ClockButton(
            enabled = !clock.isReady && !clock.isTimeUp(now),
            description = stringResource(if (paused) R.string.shot_clock_resume else R.string.shot_clock_pause),
            onClick = { onChange(if (paused) clock.resumed(at()) else clock.paused(at())) }
        ) { tint -> Icon(if (paused) PlayIcon else PauseIcon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) }
    }
    if (sideways) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            extend()
            ShotClockFace(clock, now, size) { onChange(clock.tapped(at())) }
            pause()
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            extend()
            ShotClockFace(clock, now, size) { onChange(clock.tapped(at())) }
            pause()
        }
    }
}

@Composable
private fun ClockButton(enabled: Boolean, description: String, onClick: () -> Unit, content: @Composable (Color) -> Unit) {
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(BoardInk)
            .border(1.5.dp, if (enabled) BrassGold else Color(0xFF3A4A43), CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) { Box(modifier = Modifier.clearAndSetSemantics { }) { content(if (enabled) Cream else Color(0xFF8A9A92)) } }
}

/** The seconds left inside a ring that empties, brass until the last ten, then red. Tap for the next shot. */
@Composable
private fun ShotClockFace(clock: ShotClock, now: Long, size: Dp, onTap: () -> Unit) {
    val up = clock.isTimeUp(now)
    val late = clock.leftAt(now) <= SHOT_WARNING_MS
    val ring = if (late) Color(0xFFFF6B57) else BrassGoldLight
    val left = clock.fractionAt(now)
    // TalkBack hears each second only if it looks; it isn't read out over the players.
    val spoken = clock.description(now)
    val tap = stringResource(if (clock.isReady) R.string.shot_clock_start else R.string.shot_clock_next)
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (up) Color(0xFFB3261E) else BoardInk)
            .clickable(onClick = onTap)
            .clearAndSetSemantics {
                contentDescription = spoken
                role = Role.Button
                onClick(label = tap) { onTap(); true }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(5.dp)) {
            val stroke = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
            val inset = stroke.width / 2
            val arc = Size(this.size.width - stroke.width, this.size.height - stroke.width)
            drawArc(Color(0xFF2A3A33), 0f, 360f, false, Offset(inset, inset), arc, style = stroke)
            if (left > 0f) drawArc(ring, -90f, 360f * left, false, Offset(inset, inset), arc, style = stroke)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (up) stringResource(R.string.shot_clock_time) else "${clock.secondsAt(now)}",
                color = Cream,
                style = TextStyle(fontFeatureSettings = "tnum"),
                fontSize = (size * if (up) 0.24f else 0.4f).asText(),
                lineHeight = (size * 0.44f).asText(),
                fontWeight = FontWeight.Black,
                maxLines = 1
            )
            if (size >= 104.dp) {
                Text(
                    stringResource(
                        when {
                            up || clock.isRunning -> R.string.shot_clock_next_short
                            clock.isReady -> R.string.shot_clock_start_short
                            else -> R.string.shot_clock_paused_short
                        }
                    ),
                    color = Cream,
                    fontSize = 12.dp.asText(),
                    lineHeight = 15.dp.asText(),
                    maxLines = 1,
                    modifier = Modifier.alpha(0.85f)
                )
            }
        }
    }
}

/** Plays the clock's cues: a beep and a buzz at ten seconds, on each of the last five, and when time's up. */
@Composable
private fun ShotClockCues(clock: ShotClock, beeps: Boolean, hapticsOn: Boolean) {
    val view = LocalView.current
    val beepNow by rememberUpdatedState(beeps)
    val buzzNow by rememberUpdatedState(hapticsOn)
    // Some phones have no tone generator to give (it's shared); the clock then only buzzes.
    val tones = remember { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 90) }.getOrNull() }
    DisposableEffect(tones) { onDispose { tones?.release() } }
    LaunchedEffect(clock) {
        var seen = SystemClock.elapsedRealtime()
        while (clock.isRunning && !clock.isTimeUp(seen)) {
            delay(50)
            val now = SystemClock.elapsedRealtime()
            clock.cueBetween(seen, now)?.let { cue ->
                if (beepNow) runCatching {
                    when (cue) {
                        ShotCue.WARNING -> tones?.startTone(ToneGenerator.TONE_PROP_BEEP2, 250)
                        ShotCue.TICK -> tones?.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
                        ShotCue.TIME -> tones?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 700)
                    }
                }
                if (buzzNow) view.performHapticFeedback(
                    if (cue == ShotCue.TICK) HapticFeedbackConstants.CLOCK_TICK else HapticFeedbackConstants.LONG_PRESS
                )
            }
            seen = now
        }
    }
}
