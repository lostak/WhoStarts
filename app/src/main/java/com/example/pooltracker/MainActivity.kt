@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.pooltracker

import androidx.compose.ui.res.stringResource
import android.content.ActivityNotFoundException
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Draw behind the system bars on every Android version (15+ does anyway), with
        // status and nav bar icons that read on the chosen theme (PoolTrackerTheme keeps
        // them in step when it changes); the Scaffold keeps content clear of the status
        // bar, nav bar and any camera cutout.
        applyPoolSystemBars(Storage.loadThemeMode(this).isDark(systemInDarkMode()))
        super.onCreate(savedInstanceState)
        setContent {
            val viewModel: PoolViewModel = viewModel()
            PoolTrackerTheme(viewModel.themeMode) {
                PoolTrackerApp(viewModel)
            }
        }
        AgeSignalsCheck.run(this)
    }
}

/** Largest number of teams a single matchup may hold. */
const val MAX_TEAMS = 8

/** Room under the last card for the round + button: its 56dp, the 16dp below it and the list's own 12dp gap. */
val AddButtonRoom = 84.dp

const val PRIVACY_POLICY_URL = "https://github.com/lostak/WhoStarts/blob/master/PRIVACY.md"

/** Preset palette offered when picking a team color. */
val TeamColorChoices: List<Color> = TeamColorArgbs.map { Color(it) }

/** Fallback color for the team at [index] (0-based) when none was chosen. */
fun defaultTeamColor(index: Int): Color = TeamColorChoices[index % TeamColorChoices.size]

/** Resolved colors for every team in a matchup, in order. */
fun Matchup.teamColors(): List<Color> =
    teams.mapIndexed { i, t -> t.color(defaultTeamColor(i)) }

/** Picks dark or cream text, whichever reads better on [bg] (a team or medal colour). */
fun contrastingTextColor(bg: Color): Color =
    if (prefersDarkText(bg.toArgb().toLong() and 0xFFFFFFFFL)) Ink else Cream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PoolTrackerApp(viewModel: PoolViewModel = viewModel()) {
    // Which screen or dialog is open is saved state, so turning the phone (or Android
    // reclaiming the app in the background) puts the player back where they were.
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    // The matchup whose History is open, by id (the live matchup is looked up below).
    var historyTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    var showLeaderboard by rememberSaveable { mutableStateOf(false) }
    var showArchive by rememberSaveable { mutableStateOf(false) }
    var showThemeDialog by rememberSaveable { mutableStateOf(false) }
    var showYearReview by rememberSaveable { mutableStateOf(false) }
    // Achievements: the trophy room, and the player whose full list is open from it.
    var showAchievements by rememberSaveable { mutableStateOf(false) }
    var achievementsPlayer by rememberSaveable { mutableStateOf<String?>(null) }
    // Tournaments: the list, setting up a new one, and the one whose bracket is open (by id).
    var showTournaments by rememberSaveable { mutableStateOf(false) }
    var showNewTournament by rememberSaveable { mutableStateOf(false) }
    var openTournamentId by rememberSaveable { mutableStateOf<String?>(null) }
    // Game night: its screen, starting one (or changing who's playing), and a past night's recap.
    var showGameNight by rememberSaveable { mutableStateOf(false) }
    var showStartNight by rememberSaveable { mutableStateOf(false) }
    var editNightPlayers by rememberSaveable { mutableStateOf(false) }
    var pastNightId by rememberSaveable { mutableStateOf<String?>(null) }
    // Whether the leaderboard was opened from the session card (this sitting only).
    var leaderboardForSession by rememberSaveable { mutableStateOf(false) }
    // All time, this month or this year; kept while the app is open.
    var leaderboardPeriod by rememberSaveable { mutableStateOf(Period.ALL_TIME) }
    // The same choice for History, shared by every matchup's History screen.
    var historyPeriod by rememberSaveable { mutableStateOf(Period.ALL_TIME) }
    // The matchup on the full-screen scoreboard, if it's open.
    var scoreboardId by rememberSaveable { mutableStateOf<String?>(null) }
    // The matchup whose points are being counted (or set up), if any.
    var pointsTargets by rememberSaveable { mutableStateOf<List<Int>?>(null) }
    var pointsId by rememberSaveable { mutableStateOf<String?>(null) }
    // Killer: its screen, and setting up a game.
    var showKiller by rememberSaveable { mutableStateOf(false) }
    var showStartKiller by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val homeListState = rememberLazyListState()
    // The "Ann won" bar (Undo, Rematch) for the result just saved, as an encoded
    // [ResultBar], so it survives turning the phone too; null when it's not up.
    var resultBar by rememberSaveable { mutableStateOf<String?>(null) }
    val accessibilityManager = LocalAccessibilityManager.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current

    // Tick once a minute so the session card disappears once the night is over.
    var clock by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            clock = System.currentTimeMillis()
        }
    }
    val zone = remember { ZoneId.systemDefault() }
    // Worked out again only when a game is saved or the minute ticks over, not every
    // time a dialog opens: with years of games these go through every one of them.
    val allMatchups = viewModel.matchups.toList()
    val session = remember(allMatchups, clock) { currentSession(allMatchups, maxOf(clock, System.currentTimeMillis())) }
    // Game nights: the one on now (if any) takes the Tonight card's place, and ending one
    // puts its recap up straight away. A night left on for hours ends by itself.
    val nights = viewModel.gameNights.toList()
    val nightOn = nights.onNow()
    LaunchedEffect(clock) { viewModel.endStaleNight(System.currentTimeMillis()) }
    val nightBoard = remember(nightOn, allMatchups, clock) {
        nightOn?.let { n ->
            val s = n.session(allMatchups, maxOf(clock, System.currentTimeMillis()))
            Triple(s.recap(), n.standings(s), n.stays?.line(allMatchups))
        }
    }
    val tonightShows = tonightCardShows(session, nights)
    // Once the Tonight card has gone (or a game night has ended), the night's recap (MVP,
    // best run) until it's closed.
    val dismissedRecap = viewModel.dismissedRecap
    val recap = remember(allMatchups, clock, dismissedRecap, nights) {
        homeRecap(allMatchups, nights, maxOf(clock, System.currentTimeMillis()), dismissedRecap)
    }
    // Whether the leaderboard was opened from the recap card (that night only).
    var leaderboardForRecap by rememberSaveable { mutableStateOf(false) }

    // Most recently played first (new, unplayed matchups on top). The order is worked
    // out when the screen opens or a matchup is added or removed, not after every
    // result, so a card never jumps out from under your finger mid-game.
    // Archiving or restoring a matchup counts as removing or adding one here.
    val matchupIds = viewModel.matchups.filterNot { it.archived }.map { it.id }.toSet()
    val homeIds = rememberSaveable(matchupIds) { ArrayList(homeOrder(viewModel.matchups)) }
    val byId = viewModel.matchups.associateBy { it.id }
    val orderedMatchups = homeIds.mapNotNull { byId[it] }.filterNot { it.archived }
    val archived = archivedOrder(viewModel.matchups)
    // Tournaments under way first, then finished ones; each under way gets a card on the home screen.
    val tournamentStates = tournamentOrder(viewModel.tournaments.toList())
    val tournamentsUnderWay = tournamentStates.filterNot { it.isFinished }
    val now = maxOf(clock, System.currentTimeMillis())
    val undoLabel = stringResource(R.string.action_undo)
    val raceStoppedMessage = stringResource(R.string.race_stopped_message)

    // Rematch: start the next rack with the breaker the house rule picks, then say
    // so ("Game 9 · Bo breaks · open table"). TalkBack reads the bar.
    val startRematch: (String) -> Unit = { matchupId ->
        val before = viewModel.rematch(matchupId)
        if (before != null) {
            if (viewModel.hapticsOn) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(before.rematchStartedMessage(), duration = SnackbarDuration.Short)
            }
        }
    }

    // Races (first to N): "Race to 5 · Ann breaks" when one starts; stopping one has Undo.
    val startRace: (String, Int, List<Int>) -> Unit = { matchupId, target, targets ->
        val started = viewModel.startRace(matchupId, target, targets)
        if (started != null) {
            if (viewModel.hapticsOn) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(started.raceStartedMessage(), duration = SnackbarDuration.Short)
            }
        }
    }
    val stopRace: (String) -> Unit = { matchupId ->
        val before = viewModel.stopRace(matchupId)
        if (before != null) {
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val action = snackbarHostState.showSnackbar(
                    message = raceStoppedMessage,
                    actionLabel = undoLabel,
                    duration = SnackbarDuration.Short
                )
                if (action == SnackbarResult.ActionPerformed) viewModel.restoreRaces(matchupId, before)
            }
        }
    }

    // Archive: off the home screen, with Undo. Its games still count on the leaderboard.
    val archiveMatchup: (Matchup) -> Unit = { m ->
        viewModel.setArchived(m.id, true)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val action = snackbarHostState.showSnackbar(
                message = m.archivedMessage(),
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short
            )
            if (action == SnackbarResult.ActionPerformed) viewModel.setArchived(m.id, false)
        }
    }

    // The "Ann won" bar after a result: "Ann won", plus anything notable ("· ends Bo's
    // 4-game run", "· 50th win") and, under "loser breaks" or "take turns", who breaks
    // next, with Undo and Rematch. It's saved state, so turning the phone (or Android
    // closing the app in the background) brings it back for the rest of its time,
    // as long as its result is still the matchup's latest game. TalkBack reads it.
    LaunchedEffect(resultBar) {
        val bar = decodeResultBar(resultBar) ?: return@LaunchedEffect
        val remaining = resultBarRemainingMs(bar, viewModel.matchups, System.currentTimeMillis())
        val matchup = viewModel.matchups.find { it.id == bar.matchupId }
        if (remaining == null || matchup == null) {
            resultBar = null
            return@LaunchedEffect
        }
        // Rematch on the same bar: one tap starts the next rack.
        val rematch = matchup.takeIf { it.canRematch }?.rematchDescription(System.currentTimeMillis())
        snackbarHostState.currentSnackbarData?.dismiss()
        // The bar times itself (rather than Material's fixed Long) so it can come back
        // with only the time it had left.
        // A badge the game just earned goes on the end: "Ann won · Ann unlocks Hat trick".
        // Worked out off the main thread: it goes through every game ever played.
        val allNow = viewModel.matchups.toList()
        val tournamentsNow = viewModel.tournaments.toList()
        val unlock = withContext(Dispatchers.Default) {
            badgeBook(allNow, tournamentOrder(tournamentsNow), System.currentTimeMillis(), zone, nights).unlockCallout(matchup)
        }
        val message = withUnlockCallout(matchup.resultMessageWithBreak(), unlock)
        val action = withTimeoutOrNull(remaining) {
            snackbarHostState.showSnackbar(
                ResultSnackbarVisuals(
                    message,
                    undoLabel,
                    rematch,
                    howChoices = HowWon.choices(bar.result.winnerTeam, bar.result.breakerTeam),
                    how = bar.result.how,
                    // The bar comes back up with it noted, for its full time again.
                    onHow = { how ->
                        viewModel.noteHowWon(bar.matchupId, bar.result, how)?.let {
                            resultBar = encodeResultBar(bar.copy(result = it, shownAt = System.currentTimeMillis()))
                        }
                    },
                    onRematch = { startRematch(bar.matchupId) }
                )
            )
        }
        if (action == SnackbarResult.ActionPerformed) viewModel.undoResult(bar.matchupId, bar.result)
        resultBar = null
    }

    // Back up to a file the player picks (Downloads, Drive...) and restore from one,
    // from More options. Restoring asks first, then offers Undo.
    val context = LocalContext.current
    // The backup waiting on "Restore?" lives in the ViewModel, so the dialog survives
    // turning the phone without the file being read again.
    val pendingRestore = viewModel.pendingRestore
    val showMessage: (String) -> Unit = { message ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }

    // End the game night: its recap goes to the top of the home screen straight away (with
    // the MVP and the night's badges), and the bar says how it went, with Undo to carry on.
    val endNight: () -> Unit = {
        val ended = viewModel.endGameNight()
        showGameNight = false
        if (ended != null) {
            val played = ended.session(viewModel.matchups.toList(), ended.endedAt!!)
            val mvp = played.recap().mvpName()
            val message = if (played.games == 0) context.getString(R.string.game_night_ended_empty)
            else context.getString(
                R.string.game_night_ended,
                listOfNotNull(played.gamesAndLength(), mvp?.let { context.getString(R.string.game_night_ended_mvp, it) }).joinToString(" · ")
            )
            if (viewModel.hapticsOn) scope.launch { view.playResultHaptic(ResultFeel.BIG) }
            scope.launch {
                homeListState.animateScrollToItem(0)
                snackbarHostState.currentSnackbarData?.dismiss()
                val action = snackbarHostState.showSnackbar(message = message, actionLabel = undoLabel, duration = SnackbarDuration.Long)
                if (action == SnackbarResult.ActionPerformed) {
                    viewModel.resumeGameNight(ended)
                    showGameNight = true
                }
            }
        }
    }

    // The home-screen widget can save results while the app is in the background:
    // pick those up whenever the app comes back to the front, and check whether a
    // widget has been added since (for the getting-started tip).
    val canPinWidget = remember { WhoStartsWidget.canPin(context) }
    var widgetPlaced by remember { mutableStateOf(WhoStartsWidget.isPlaced(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    // Updates from Google Play: offered when the app comes to the front (never
    // mid-game), downloaded in the background, then the "Update ready" card
    // restarts into them. Later hides the card until the app next opens.
    val updates = remember { PlayUpdates(context.applicationContext) }
    val updateLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { }
    var updateCardHidden by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(updates) {
        updates.start()
        onDispose { updates.stop() }
    }
    // A widget added from the app gets its "Widget shows" picker straight after,
    // when there's more than one matchup to choose from (launchers only open it
    // for widgets dragged from their own list). The launcher's callback can land
    // just before or just after the app comes back, so check on resume and while
    // in front.
    val widgetAsk = remember { WidgetAsk() }
    val setUpAddedWidget: () -> Unit = {
        val pending = Storage.takePendingWidgetSetup(context)
        val at = System.currentTimeMillis()
        if (pending != null && pending.isFresh(at) && WhoStartsWidget.exists(context, pending.widgetId)) {
            widgetAsk.answered()
            widgetPlaced = true
            if (pending.shouldOpenPicker(at, viewModel.matchups)) {
                WhoStartsWidget.openSettings(context, pending.widgetId)
            } else {
                showMessage(context.getString(R.string.widget_added))
            }
        }
    }
    DisposableEffect(lifecycleOwner) {
        var stopWatching: (() -> Unit)? = null
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.reloadIfChanged()
                    widgetPlaced = WhoStartsWidget.isPlaced(context)
                    updates.check(updateLauncher, lastGameAt(viewModel.matchups))
                    setUpAddedWidget()
                    stopWatching = Storage.watchPendingWidgetSetup(context) {
                        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) setUpAddedWidget()
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    widgetAsk.answered()
                    stopWatching?.invoke()
                    stopWatching = null
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            stopWatching?.invoke()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    val addWidget: () -> Unit = {
        if (!WhoStartsWidget.requestPin(context)) {
            showMessage(context.getString(R.string.widget_add_manually))
        } else {
            val ask = widgetAsk.asked()
            showMessage(context.getString(R.string.widget_asked))
            scope.launch {
                delay(WidgetAsk.PATIENCE_MS)
                if (widgetAsk.unanswered(ask)) {
                    widgetAsk.answered()
                    showMessage(context.getString(R.string.widget_add_manually))
                }
            }
        }
    }
    val tip = nextTip(viewModel.matchups, widgetPlaced, viewModel.dismissedTips)
    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val snapshot = viewModel.matchups.toList()
            val haptics = viewModel.hapticsOn
            val tournaments = viewModel.tournaments.toList()
            val gameNights = viewModel.gameNights.toList()
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching { context.writeBackup(uri, snapshot, System.currentTimeMillis(), haptics, tournaments, gameNights) }.isSuccess
                }
                showMessage(if (saved) backedUpMessage(snapshot) else context.getString(R.string.backup_save_failed))
            }
        }
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val read = withContext(Dispatchers.IO) { runCatching { context.readBackup(uri) } }
                read.onSuccess { viewModel.pendingRestore = it }
                    .onFailure { showMessage((it as? BackupException)?.message ?: context.getString(R.string.backup_open_failed)) }
            }
        }
    }

    // The scoreboard takes the whole screen, in place of everything else: the matchups
    // (and a game night or bracket it was opened over) are just as they were behind it.
    val onBoard = scoreboardId?.let { id -> allMatchups.firstOrNull { it.id == id } }
    if (onBoard != null) {
        var raceSetup by rememberSaveable { mutableStateOf(false) }
        val boardNow = maxOf(clock, System.currentTimeMillis())
        ScoreboardScreen(
            matchup = onBoard,
            board = onBoard.scoreboard(nightOn?.startedAt ?: currentSession(allMatchups, boardNow)?.start, boardNow),
            clockSeconds = viewModel.shotClockSeconds,
            clockBeeps = viewModel.shotClockBeeps,
            hapticsOn = viewModel.hapticsOn,
            onGameWon = { team ->
                if (viewModel.recordResult(onBoard, team) == null) null else {
                    val updated = viewModel.matchups.find { it.id == onBoard.id }
                    if (viewModel.hapticsOn) scope.launch { view.playResultHaptic(updated?.resultFeel() ?: ResultFeel.ORDINARY) }
                    updated?.resultMessageWithBreak()
                }
            },
            onUndo = { result -> viewModel.undoResult(onBoard.id, result) },
            onStartRace = { raceSetup = true },
            onRaceAgain = { race -> viewModel.startRace(onBoard.id, race.target, race.race.targets) },
            onClockSeconds = { viewModel.chooseShotClock(it) },
            onClockBeeps = { viewModel.chooseShotClockBeeps(it) },
            onClose = { scoreboardId = null }
        )
        if (raceSetup) {
            StartRaceDialog(
                matchup = onBoard,
                ratings = { playerRatings(viewModel.matchups.toList()) },
                onStart = { target, targets ->
                    raceSetup = false
                    viewModel.startRace(onBoard.id, target, targets)
                },
                onDismiss = { raceSetup = false }
            )
        }
        return
    }

    // Counting points does too; with no game on yet, its set-up opens over the matchups (below).
    val onPoints = pointsId?.let { id -> allMatchups.firstOrNull { it.id == id } }
    val pointsGame = onPoints?.let { viewModel.pointsGames.forMatchup(it) }
    if (onPoints != null && pointsGame != null) {
        PointsScreen(
            matchup = onPoints,
            game = pointsGame,
            onTap = { tap ->
                val won = viewModel.pointsTap(onPoints.id, tap)
                if (viewModel.hapticsOn) {
                    if (won) scope.launch { view.playResultHaptic(ResultFeel.BIG) }
                    else view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                }
            },
            onUndo = { viewModel.undoPointsTap(onPoints.id) },
            onAgain = { viewModel.playPoints(pointsGame.again()) },
            onNewGame = {
                pointsTargets = pointsGame.targets
                viewModel.endPoints(onPoints.id)
            },
            onClose = {
                // A finished game is in the history: next time starts a new one.
                if (pointsGame.savedAt != null) viewModel.endPoints(onPoints.id)
                pointsId = null
            }
        )
        return
    }

    // Killer takes the whole screen the same way.
    val killer = viewModel.killer
    if (showKiller && killer != null) {
        KillerScreen(
            game = killer,
            onShot = { shot ->
                viewModel.killerShot(shot)
                if (viewModel.hapticsOn) {
                    if (viewModel.killer?.savedAt != null) scope.launch { view.playResultHaptic(ResultFeel.BIG) }
                    else view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                }
            },
            onUndo = { viewModel.undoKillerShot() },
            onAgain = { viewModel.playKiller(killer.again()) },
            onNewGame = {
                showKiller = false
                showStartKiller = true
            },
            onClose = { showKiller = false }
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // safeDrawing rather than just the system bars, so a camera cutout in
        // landscape doesn't cover the list, the + button or the snackbar either.
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                val visuals = data.visuals
                if (visuals is ResultSnackbarVisuals) ResultSnackbar(data, visuals) else Snackbar(data)
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EightBallMark(size = 28.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(stringResource(R.string.brand_name), fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    var menuOpen by remember { mutableStateOf(false) }
                    val uriHandler = LocalUriHandler.current
                    if (viewModel.matchups.isNotEmpty()) {
                        IconButton(onClick = { leaderboardForSession = false; leaderboardForRecap = false; showLeaderboard = true }) {
                            Icon(Icons.Default.Star, contentDescription = stringResource(R.string.player_leaderboard), tint = CueCream)
                        }
                    }
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more_options), tint = CueCream)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, tonalElevation = MenuTint) {
                        // Game night: open the one that's on, or start one.
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(stringResource(R.string.game_night))
                                    nightBoard?.let { (r, _) ->
                                        Text(stringResource(R.string.game_night_on_now, r.session.gamesAndLength()), color = OnSurfaceMuted, fontSize = 12.sp)
                                    }
                                }
                            },
                            leadingIcon = { Icon(Icons.Default.Star, contentDescription = null, tint = Brass, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                menuOpen = false
                                if (nightOn != null) showGameNight = true else showStartNight = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.player_leaderboard)) },
                            onClick = {
                                menuOpen = false
                                leaderboardForSession = false
                                leaderboardForRecap = false
                                showLeaderboard = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.year_in_review)) },
                            enabled = viewModel.matchups.any { it.history.isNotEmpty() },
                            onClick = {
                                menuOpen = false
                                showYearReview = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.achievements)) },
                            leadingIcon = { Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(20.dp)) },
                            enabled = viewModel.matchups.any { it.history.isNotEmpty() },
                            onClick = {
                                menuOpen = false
                                showAchievements = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.tournaments)) },
                            leadingIcon = { Icon(TrophyIcon, contentDescription = null, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                menuOpen = false
                                if (viewModel.tournaments.isEmpty()) showNewTournament = true else showTournaments = true
                            }
                        )
                        // Killer: back to the game that's on, or start one.
                        val killerOn = viewModel.killer?.takeIf { it.savedAt == null }?.board()?.takeIf { !it.isOver }
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(stringResource(R.string.killer))
                                    killerOn?.let { b ->
                                        Text(stringResource(R.string.killer_on_now, b.players[b.turn], b.left), color = OnSurfaceMuted, fontSize = 12.sp)
                                    }
                                }
                            },
                            leadingIcon = { Icon(KillerIcon, contentDescription = null, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                menuOpen = false
                                if (killerOn != null) showKiller = true else showStartKiller = true
                            }
                        )
                        val haptics = viewModel.hapticsOn
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.vibrate_on_results)) },
                            trailingIcon = {
                                Switch(
                                    checked = haptics,
                                    onCheckedChange = null,
                                    modifier = Modifier.clearAndSetSemantics { }
                                )
                            },
                            onClick = { viewModel.setHaptics(!haptics) },
                            modifier = Modifier.semantics {
                                role = Role.Switch
                                toggleableState = ToggleableState(haptics)
                            }
                        )
                        val themeSummary = viewModel.themeMode.menuSummary(isSystemInDarkTheme())
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(stringResource(R.string.theme))
                                    Text(themeSummary, color = OnSurfaceMuted, fontSize = 12.sp)
                                }
                            },
                            onClick = {
                                menuOpen = false
                                showThemeDialog = true
                            }
                        )
                        if (canPinWidget) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.add_home_screen_widget)) },
                                onClick = {
                                    menuOpen = false
                                    addWidget()
                                }
                            )
                        }
                        HorizontalDivider(color = OnSurfaceMuted.copy(alpha = 0.2f))
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.back_up_to_file)) },
                            enabled = viewModel.matchups.isNotEmpty(),
                            onClick = {
                                menuOpen = false
                                try {
                                    createBackup.launch(backupFileName(System.currentTimeMillis(), zone))
                                } catch (_: ActivityNotFoundException) {
                                    showMessage(context.getString(R.string.no_picker_to_save))
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.restore_from_backup)) },
                            onClick = {
                                menuOpen = false
                                try {
                                    openBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                                } catch (_: ActivityNotFoundException) {
                                    showMessage(context.getString(R.string.no_picker_to_open))
                                }
                            }
                        )
                        HorizontalDivider(color = OnSurfaceMuted.copy(alpha = 0.2f))
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.privacy_policy)) },
                            onClick = {
                                menuOpen = false
                                uriHandler.openUri(PRIVACY_POLICY_URL)
                            }
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = FeltGreenDark,
                    titleContentColor = CueCream
                ),
                windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = Brass,
                contentColor = OnBrass
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.add_matchup))
            }
        }
    ) { padding ->
        if (orderedMatchups.isEmpty() && archived.isNotEmpty()) {
            // Everything's archived: say so rather than pretending there's nothing.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    EightBallMark(size = 56.dp)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(stringResource(R.string.all_archived_title), color = OnSurfaceMuted, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(R.string.all_archived_body),
                        color = OnSurfaceMuted,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = { showArchive = true },
                        modifier = Modifier.semantics { contentDescription = archiveLinkDescription(archived.size) }
                    ) {
                        Text(archiveLinkLabel(archived.size), color = ChalkBlue)
                    }
                }
            }
        } else if (viewModel.matchups.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    EightBallMark(size = 56.dp)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(stringResource(R.string.no_matchups_title), color = OnSurfaceMuted, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(R.string.no_matchups_body),
                        color = OnSurfaceMuted,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { showAddDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Brass, contentColor = OnBrass)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.add_first_matchup), fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = { if (viewModel.tournaments.isEmpty()) showNewTournament = true else showTournaments = true }) {
                        Icon(TrophyIcon, contentDescription = null, tint = ChalkBlue, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.start_a_tournament), color = ChalkBlue)
                    }
                }
            }
        } else {
            // The list scrolls behind the see-through nav bar; its padding keeps the
            // first and last cards clear of the bars (and of a cutout in landscape).
            // On a tablet or a phone on its side the cards stay a readable width,
            // centred, rather than stretching across the whole screen.
            val direction = LocalLayoutDirection.current
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    state = homeListState,
                    modifier = Modifier
                        .fillMaxHeight()
                        .widthIn(max = 640.dp)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = padding.calculateStartPadding(direction) + 12.dp,
                        top = padding.calculateTopPadding() + 12.dp,
                        end = padding.calculateEndPadding(direction) + 12.dp,
                        // The last card scrolls clear of the round + button, which stands over its History.
                        bottom = padding.calculateBottomPadding() + AddButtonRoom
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (updates.readyToInstall && !updateCardHidden) {
                        item(key = "update") {
                            UpdateReadyCard(onRestart = { updates.install() }, onLater = { updateCardHidden = true })
                        }
                    }
                    if (nightBoard != null) {
                        // A game night on: its card, one tap from logging games.
                        item(key = "game-night") {
                            GameNightCard(recap = nightBoard.first, standings = nightBoard.second, line = nightBoard.third, onOpen = { showGameNight = true })
                        }
                    } else if (session != null && tonightShows) {
                        item(key = "session") {
                            SessionCard(
                                session = session,
                                zone = zone,
                                onOpen = { leaderboardForSession = true; leaderboardForRecap = false; showLeaderboard = true },
                                onGameNight = { showStartNight = true }
                            )
                        }
                    }
                    if (recap != null) {
                        item(key = "recap") {
                            // The badges earned that night, worked out once per recap (off the main thread).
                            val recapBadges by produceState<String?>(null, recap.session.start, recap.session.end, allMatchups.size, nights) {
                                val all = viewModel.matchups.toList()
                                val tournamentsNow = viewModel.tournaments.toList()
                                val at = now
                                value = withContext(Dispatchers.Default) {
                                    badgeBook(all, tournamentOrder(tournamentsNow), at, zone, nights).nightLine(recap.session.start, recap.session.end)
                                }
                            }
                            RecapCard(
                                recap = recap,
                                now = now,
                                zone = zone,
                                badges = recapBadges,
                                onOpen = { leaderboardForRecap = true; leaderboardForSession = false; showLeaderboard = true },
                                onClose = { viewModel.dismissRecap(recap.session.start) }
                            )
                        }
                    }
                    // A tournament under way: who's on the table or up next, one tap from the bracket.
                    tournamentsUnderWay.forEach { t ->
                        item(key = "tournament-" + t.tournament.id) {
                            TournamentCard(state = t, zone = zone, onOpen = { openTournamentId = t.tournament.id })
                        }
                    }
                    if (tip != null) {
                        item(key = "tip") {
                            TipCard(
                                tip = tip,
                                canPinWidget = canPinWidget,
                                onAddWidget = addWidget,
                                onGotIt = { viewModel.dismissTip(tip) },
                                onHideAll = { viewModel.dismissTip(null) }
                            )
                        }
                    }
                    items(orderedMatchups, key = { it.id }) { matchup ->
                        // A race that's a tournament match says which, and opens the bracket.
                        val raceStart = (matchup.currentRace() ?: matchup.justFinishedRace(now))?.race?.startedAt
                        val tournamentMatch = raceStart?.let { start ->
                            tournamentStates.firstNotNullOfOrNull { st ->
                                st.matches.firstOrNull { it.record?.matchupId == matchup.id && it.record.raceStartedAt == start }
                                    ?.let { st to it }
                            }
                        }
                        MatchupRow(
                            matchup = matchup,
                            tournamentMatch = tournamentMatch,
                            onOpenTournament = { tournamentMatch?.let { openTournamentId = it.first.tournament.id } },
                            knownPlayers = viewModel.knownPlayers,
                            now = now,
                            onRematch = { startRematch(matchup.id) },
                            onArchive = { archiveMatchup(matchup) },
                            onScoreboard = { scoreboardId = matchup.id },
                            onPoints = { pointsId = matchup.id },
                            onStartRace = { target, targets -> startRace(matchup.id, target, targets) },
                            // Only worked out when the race dialog opens, for a fair race by rating.
                            ratings = { playerRatings(viewModel.matchups.toList()) },
                            onStopRace = { stopRace(matchup.id) },
                            onToggle = { team ->
                                val saved = viewModel.recordResult(matchup, team)
                                if (saved != null) {
                                    if (viewModel.hapticsOn) {
                                        val allNow = viewModel.matchups.toList()
                                        val tournamentsNow = viewModel.tournaments.toList()
                                        val updated = allNow.find { it.id == matchup.id }
                                        scope.launch {
                                            // Earning a badge always feels like a big one (worked out off the main thread).
                                            val unlocked = updated != null && withContext(Dispatchers.Default) {
                                                badgeBook(allNow, tournamentOrder(tournamentsNow), System.currentTimeMillis(), zone, nights)
                                                    .unlockCallout(updated) != null
                                            }
                                            val feel = if (unlocked) ResultFeel.BIG else updated?.resultFeel() ?: ResultFeel.ORDINARY
                                            view.playResultHaptic(feel)
                                        }
                                    }
                                    // The "Ann won" bar with Undo and Rematch (shown by the
                                    // result-bar effect above). It replaces any earlier one, so Undo always
                                    // refers to the result the player just saved.
                                    val lifetime = accessibilityManager?.calculateRecommendedTimeoutMillis(
                                        RESULT_BAR_MS,
                                        containsIcons = true,
                                        containsText = true,
                                        containsControls = true
                                    ) ?: RESULT_BAR_MS
                                    resultBar = encodeResultBar(
                                        ResultBar(matchup.id, saved, System.currentTimeMillis(), lifetime)
                                    )
                                }
                            },
                            onHistoryClick = { historyTargetId = matchup.id },
                            onDelete = { viewModel.removeMatchup(matchup) },
                            onUpdateTeams = { teams -> viewModel.updateTeams(matchup.id, teams) },
                            onSetSolids = { solids -> viewModel.setSolids(matchup.id, solids) },
                            onSetBreakRule = { rule -> viewModel.setBreakRule(matchup.id, rule) },
                            onFirstBreaker = { team -> viewModel.setFirstBreaker(matchup.id, team) }
                        )
                    }
                    if (archived.isNotEmpty()) {
                        item(key = "archive") {
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                TextButton(
                                    onClick = { showArchive = true },
                                    modifier = Modifier.semantics { contentDescription = archiveLinkDescription(archived.size) }
                                ) {
                                    Icon(ArchiveIcon, contentDescription = null, tint = OnSurfaceMuted, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(archiveLinkLabel(archived.size), color = OnSurfaceMuted)
                                }
                            }
                        }
                    }
                    // Room for the last card's buttons above the floating + button.
                    item(key = "fab-space") { Spacer(modifier = Modifier.height(64.dp)) }
                }
            }
        }
    }

    if (showThemeDialog) {
        ThemeDialog(
            current = viewModel.themeMode,
            onPick = { mode ->
                viewModel.chooseTheme(mode)
                showThemeDialog = false
            },
            onDismiss = { showThemeDialog = false }
        )
    }

    // Close the archive once the last matchup in it has been brought back.
    LaunchedEffect(archived.isEmpty()) { if (archived.isEmpty()) showArchive = false }
    if (showArchive && archived.isNotEmpty()) {
        ArchiveDialog(
            matchups = archived,
            zone = zone,
            onRestore = { m ->
                viewModel.setArchived(m.id, false)
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(m.restoredMessage(), duration = SnackbarDuration.Short)
                }
            },
            onHistory = { m -> historyTargetId = m.id },
            onDismiss = { showArchive = false }
        )
    }

    if (showAddDialog) {
        AddMatchupDialog(
            knownPlayers = viewModel.knownPlayers,
            onDismiss = { showAddDialog = false },
            onConfirm = { teams ->
                viewModel.addMatchup(teams)
                showAddDialog = false
            }
        )
    }

    // Keep the dialog synced to the live matchup object as new results come in.
    val liveHistoryTarget = historyTargetId?.let { id ->
        viewModel.matchups.find { it.id == id }
    }
    liveHistoryTarget?.let { matchup ->
        HistoryDialog(
            matchup = matchup,
            period = historyPeriod,
            onPeriodChange = { historyPeriod = it },
            now = maxOf(clock, System.currentTimeMillis()),
            zone = zone,
            onFixResult = { result, winner, breaker, how -> viewModel.fixResult(matchup.id, result, winner, breaker, how) },
            onDeleteResult = { result -> viewModel.undoResult(matchup.id, result) },
            onDismiss = { historyTargetId = null }
        )
    }

    // Rename (or merge) a player from their card on the leaderboard, with Undo on the card.
    val playerRenaming = PlayerRenaming(
        allMatchups = viewModel.matchups.toList(),
        rename = { from, to -> viewModel.renamePlayer(from, to) },
        undo = { done -> viewModel.undoRename(done) }
    )
    // Everyone's badges, from every game ever played; only worked out while a screen shows them.
    val badges = if (showLeaderboard || showAchievements || achievementsPlayer != null || pastNightId != null) {
        val tournamentList = viewModel.tournaments.toList()
        remember(allMatchups, tournamentList, nights) { badgeBook(allMatchups, tournamentOrder(tournamentList), now, zone, nights) }
    } else BadgeBook.EMPTY
    if (showLeaderboard) {
        // If the session goes stale while its leaderboard is open, fall back to all time.
        val sessionScope = session?.takeIf { leaderboardForSession }
        val recapScope = recap?.takeIf { leaderboardForRecap }
        // Ratings always come from every game ever played; each scope shows how they moved in it.
        val ratingTracks = remember(allMatchups) { playerRatings(allMatchups) }
        if (recapScope != null) {
            LeaderboardDialog(
                scopeLabel = "${recapScope.session.recapTitle(now, zone)} · ${recapScope.session.gamesAndLength()}",
                standings = recapScope.session.standings,
                matchups = recapScope.session.matchups,
                shareText = recapScope.shareText(now, zone),
                ratings = RatingBoard(ratingTracks, RatingWindow.THAT_NIGHT, recapScope.session.start, recapScope.session.end + 1),
                tournaments = TournamentScope(tournamentStates, recapScope.session.start, recapScope.session.end + 1),
                renaming = playerRenaming,
                badges = badges,
                gameNights = nights,
                onDismiss = { showLeaderboard = false }
            )
        } else if (sessionScope != null) {
            LeaderboardDialog(
                scopeLabel = sessionScope.subtitle(zone),
                standings = sessionScope.standings,
                matchups = sessionScope.matchups,
                shareText = sessionScope.shareText(zone),
                ratings = RatingBoard(ratingTracks, RatingWindow.TONIGHT, sessionScope.start),
                tournaments = TournamentScope(tournamentStates, sessionScope.start),
                renaming = playerRenaming,
                badges = badges,
                gameNights = nights,
                onDismiss = { showLeaderboard = false }
            )
        } else {
            val period = leaderboardPeriod
            val scopeLabel = periodScopeLabel(viewModel.matchups, period, now, zone)
            val standings = periodStandings(viewModel.matchups, period, now, zone)
            LeaderboardDialog(
                scopeLabel = scopeLabel,
                standings = standings,
                shareText = leaderboardShareText(scopeLabel, standings),
                matchups = viewModel.matchups.playedSince(period.start(now, zone)),
                emptyMessage = period.emptyMessage(now, zone),
                period = period,
                onPeriodChange = { leaderboardPeriod = it },
                ratings = RatingBoard(ratingTracks, RatingWindow.of(period), period.start(now, zone)),
                tournaments = TournamentScope(tournamentStates, period.start(now, zone)),
                renaming = playerRenaming,
                badges = badges,
                gameNights = nights,
                onOpenYearReview = if (period == Period.THIS_YEAR) ({ showYearReview = true }) else null,
                onDismiss = { showLeaderboard = false }
            )
        }
    }

    if (showAchievements) {
        AchievementsDialog(
            book = badges,
            zone = zone,
            onOpenPlayer = { name -> achievementsPlayer = name },
            onDismiss = { showAchievements = false }
        )
    }
    achievementsPlayer?.let { name ->
        PlayerAchievementsDialog(badges = badges.of(name), zone = zone, onDismiss = { achievementsPlayer = null })
    }

    if (showYearReview) {
        YearReviewDialog(
            matchups = viewModel.matchups.toList(),
            tournaments = tournamentStates,
            gameNights = nights,
            now = now,
            zone = zone,
            onDismiss = { showYearReview = false }
        )
    }

    if (showTournaments) {
        TournamentListDialog(
            states = tournamentStates,
            zone = zone,
            onOpen = { id -> openTournamentId = id },
            onNew = { showNewTournament = true },
            onDismiss = { showTournaments = false }
        )
    }
    if (showNewTournament) {
        NewTournamentDialog(
            knownPlayers = viewModel.knownPlayers,
            ratings = { playerRatings(viewModel.matchups.toList()) },
            zone = zone,
            onCreate = { t ->
                viewModel.addTournament(t)
                showNewTournament = false
                showTournaments = false
                openTournamentId = t.id
            },
            onDismiss = { showNewTournament = false }
        )
    }
    if (onPoints != null) {
        StartPointsDialog(
            matchup = onPoints,
            last = pointsTargets,
            onStart = { targets -> newPointsGame(onPoints, targets)?.let { viewModel.playPoints(it) } },
            onDismiss = { pointsId = null }
        )
    }
    if (showStartKiller) {
        val candidates = remember(allMatchups) { nightCandidates(allMatchups) }
        val last = viewModel.killer
        StartKillerDialog(
            candidates = candidates,
            // Whoever's here tonight, or who played it last.
            initial = nightOn?.players ?: last?.players ?: emptyList(),
            last = last,
            onStart = {
                viewModel.playKiller(it)
                showStartKiller = false
                showKiller = true
            },
            onDismiss = { showStartKiller = false }
        )
    }
    // Game night: start one (or change who's playing), its screen, and a past night's recap.
    LaunchedEffect(nightOn == null) {
        if (nightOn == null) {
            showGameNight = false
            editNightPlayers = false
        }
    }
    if (showStartNight || (editNightPlayers && nightOn != null)) {
        val editing = if (editNightPlayers) nightOn else null
        val candidates = remember(allMatchups) { nightCandidates(allMatchups) }
        val pastNights = remember(nights, allMatchups) { pastGameNights(nights, allMatchups) }
        StartGameNightDialog(
            candidates = candidates,
            // Tonight's games so far can count, unless a game night already covered them.
            tonight = session?.takeIf { tonightShows && editing == null },
            editing = editing,
            pastNights = pastNights,
            zone = zone,
            onStart = { players, countTonight ->
                if (editing != null) {
                    viewModel.setNightPlayers(players)
                    editNightPlayers = false
                } else {
                    val startAt = session?.takeIf { countTonight }?.start ?: System.currentTimeMillis()
                    if (viewModel.startGameNight(players, startAt) != null) {
                        showStartNight = false
                        showGameNight = true
                        if (viewModel.hapticsOn) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    }
                }
            },
            onOpenPast = { n -> pastNightId = n.id },
            onDismiss = {
                showStartNight = false
                editNightPlayers = false
            }
        )
    }
    if (showGameNight && nightOn != null) {
        GameNightDialog(
            night = nightOn,
            matchups = allMatchups,
            now = now,
            zone = zone,
            onGameWon = { matchupId, team ->
                val m = viewModel.matchups.find { it.id == matchupId }
                val saved = m?.let { viewModel.recordResult(it, team) }
                if (saved == null) null else {
                    val updated = viewModel.matchups.find { it.id == matchupId }
                    if (viewModel.hapticsOn) {
                        val feel = updated?.resultFeel() ?: ResultFeel.ORDINARY
                        scope.launch { view.playResultHaptic(feel) }
                    }
                    LoggedGame(matchupId, saved, updated?.resultMessageWithBreak() ?: "")
                }
            },
            onLineWon = { winner ->
                viewModel.recordLineResult(winner)?.also { logged ->
                    if (viewModel.hapticsOn) {
                        val feel = viewModel.matchups.find { it.id == logged.matchupId }?.resultFeel() ?: ResultFeel.ORDINARY
                        scope.launch { view.playResultHaptic(feel) }
                    }
                }
            },
            onHowWon = { logged, how ->
                viewModel.noteHowWon(logged.matchupId, logged.result, how)?.let { noted ->
                    logged.copy(result = noted, message = viewModel.loggedMessage(logged.matchupId, noted))
                }
            },
            onUndoGame = { viewModel.undoLogged(it) },
            onWinnerStays = { viewModel.setWinnerStays(it) },
            onMoveInLine = { player, kind -> viewModel.moveInLine(player, kind) },
            onAddPairing = { a, b -> viewModel.addPairing(a, b) },
            onScoreboard = { scoreboardId = it },
            onEditPlayers = { editNightPlayers = true },
            onEnd = endNight,
            onDismiss = { showGameNight = false }
        )
    }
    val pastNight = remember(pastNightId, nights, allMatchups) {
        pastNightId?.let { id -> pastGameNights(nights, allMatchups).firstOrNull { it.first.id == id } }
    }
    pastNight?.let { (n, pastRecap) ->
        PastGameNightDialog(
            recap = pastRecap,
            now = now,
            zone = zone,
            badges = badges.nightLine(n.startedAt, n.endedAt!!),
            onDismiss = { pastNightId = null }
        )
    }

    // The open bracket follows the live tournament as games come in.
    val openTournament = openTournamentId?.let { id -> tournamentStates.firstOrNull { it.tournament.id == id } }
    LaunchedEffect(openTournamentId, openTournament == null) {
        if (openTournamentId != null && openTournament == null) openTournamentId = null
    }
    openTournament?.let { state ->
        val tournamentId = state.tournament.id
        TournamentDialog(
            state = state,
            matchups = viewModel.matchups.toList(),
            zone = zone,
            onStart = { matchId ->
                if (viewModel.startTournamentMatch(tournamentId, matchId) != null && viewModel.hapticsOn) {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                }
            },
            onGameWon = { matchupId, team ->
                val m = viewModel.matchups.find { it.id == matchupId }
                if (m != null && viewModel.recordResult(m, team) != null && viewModel.hapticsOn) {
                    val feel = viewModel.matchups.find { it.id == matchupId }?.resultFeel() ?: ResultFeel.ORDINARY
                    scope.launch { view.playResultHaptic(feel) }
                }
            },
            onUndoGame = { matchupId, result -> viewModel.undoResult(matchupId, result) },
            onWalkover = { matchId, seed -> viewModel.awardWalkover(tournamentId, matchId, seed) },
            onReopen = { matchId -> viewModel.reopenMatch(tournamentId, matchId) },
            onDelete = {
                openTournamentId = null
                val removed = viewModel.deleteTournament(tournamentId)
                if (removed != null) {
                    scope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        val action = snackbarHostState.showSnackbar(
                            message = context.getString(R.string.tournament_deleted),
                            actionLabel = undoLabel,
                            duration = SnackbarDuration.Short
                        )
                        if (action == SnackbarResult.ActionPerformed) viewModel.restoreTournament(removed.first, removed.second)
                    }
                }
            },
            onDismiss = { openTournamentId = null }
        )
    }

    pendingRestore?.let { backup ->
        RestoreBackupDialog(
            backup = backup,
            current = viewModel.matchups,
            zone = zone,
            onConfirm = { mode ->
                viewModel.pendingRestore = null
                historyTargetId = null
                showLeaderboard = false
                showArchive = false
                openTournamentId = null
                showTournaments = false
                val hapticsBefore = viewModel.hapticsOn
                val message: String
                val before: List<Matchup>
                // Tournaments go first, so saving the matchups brings their scores up to date.
                val tournamentsBefore = viewModel.tournaments.toList()
                val nightsBefore = viewModel.gameNights.toList()
                showGameNight = false
                if (mode == RestoreMode.MERGE) {
                    backup.gameNights?.let { viewModel.replaceGameNights(mergeGameNights(nightsBefore, it)) }
                    // Worked out again from what's here now; this phone's settings stay as they are.
                    val plan = mergeBackup(viewModel.matchups.toList(), backup.matchups)
                    backup.tournaments?.let { viewModel.replaceTournaments(mergeTournaments(tournamentsBefore, it)) }
                    before = viewModel.replaceAll(plan.matchups)
                    message = plan.mergedMessage()
                } else {
                    // A backup from before tournaments leaves this phone's alone.
                    backup.tournaments?.let { viewModel.replaceTournaments(it) }
                    backup.gameNights?.let { viewModel.replaceGameNights(it) }
                    before = viewModel.replaceAll(backup.matchups)
                    backup.hapticsOn?.let { viewModel.setHaptics(it) }
                    message = backup.restoredMessage()
                }
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val action = snackbarHostState.showSnackbar(
                        message = message,
                        actionLabel = undoLabel,
                        duration = SnackbarDuration.Long
                    )
                    if (action == SnackbarResult.ActionPerformed) {
                        viewModel.replaceTournaments(tournamentsBefore)
                        viewModel.replaceGameNights(nightsBefore)
                        viewModel.replaceAll(before)
                        viewModel.setHaptics(hapticsBefore)
                    }
                }
            },
            onDismiss = { viewModel.pendingRestore = null }
        )
    }
}

/**
 * Buzz for a saved result: a confirm click, and a second, firmer pulse when the
 * result was a big one ([ResultFeel.BIG]). Uses the view's haptics, so it needs
 * no vibrate permission and follows the phone's own touch-feedback setting.
 */
suspend fun View.playResultHaptic(feel: ResultFeel) {
    val click = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM
    else HapticFeedbackConstants.VIRTUAL_KEY
    repeat(feel.pulses) { i ->
        if (i > 0) delay(140)
        performHapticFeedback(if (i == 0) click else HapticFeedbackConstants.LONG_PRESS)
    }
}

/**
 * A card's small header, "TONIGHT · 22 games": the title in brass capitals and the
 * detail after it, as one piece of text so it wraps as a whole at a large font
 * size instead of squeezing the detail into a sliver beside the title.
 */
@Composable
fun CardHeading(title: String, detail: String, modifier: Modifier = Modifier) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = Brass, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)) { append(title.uppercase()) }
            // A number stays on the same line as its unit ("22 games", "3 hr").
            withStyle(SpanStyle(color = OnSurfaceMuted)) { append("  ·  " + detail.replace(Regex("""(\d) """), "$1\u00A0")) }
        },
        fontSize = 12.sp,
        lineHeight = 1.4.em,
        modifier = modifier
    )
}

/**
 * An AlertDialog title with a line or two under it. The title slot's own text style
 * has a 32sp line height (made for one 24sp headline), which left wide gaps between
 * wrapped lines of the smaller title and subtitle text here, worst at a large font size.
 */
@Composable
fun DialogTitleColumn(content: @Composable ColumnScope.() -> Unit) {
    ProvideTextStyle(LocalTextStyle.current.copy(lineHeight = 1.3.em)) {
        Column(content = content)
    }
}

/**
 * Dialogs full of names and numbers (History, the leaderboard, a player card, a
 * rivalry, the year in review, the matchup and tournament forms) use the phone's
 * width, less a 16dp margin, rather than Android's narrow default (about two
 * thirds of it), so rows, chips and long names fit, above all at a large font
 * size. A tablet keeps the usual centred dialog. A phone on its side has width to
 * spare and little height, and Android's default there (about 320dp) stacked the
 * chips until no player was on screen: it gets [sideDialogWidthDp].
 */
@Composable
fun wideDialogProperties(): DialogProperties =
    DialogProperties(usePlatformDefaultWidth = LocalConfiguration.current.screenWidthDp >= WIDE_DIALOG_MAX_SCREEN_DP && dialogWidthOnSide() == null)

/** [sideDialogWidthDp] for the screen as it is now. */
@Composable
fun dialogWidthOnSide(): Int? = LocalConfiguration.current.let { sideDialogWidthDp(it.screenWidthDp, it.screenHeightDp) }

@Composable
fun Modifier.wideDialog(): Modifier =
    dialogWidthOnSide()?.let { this.width(it.dp).aboveNavigationBar() }
    ?: if (LocalConfiguration.current.screenWidthDp >= WIDE_DIALOG_MAX_SCREEN_DP) this
    else this.fillMaxWidth().padding(horizontal = 16.dp).aboveNavigationBar()

/**
 * Keeps a long dialog's buttons above the navigation bar. Android starts a dialog's window under the status bar and
 * lets it be as tall as the whole screen, so on a small phone Copy and Back were under the bar at the bottom.
 */
@Composable
private fun Modifier.aboveNavigationBar(): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return this
    val context = LocalContext.current
    val screen = LocalConfiguration.current
    val most = remember(screen, context) {
        val metrics = context.getSystemService(WindowManager::class.java).currentWindowMetrics
        val bars = metrics.windowInsets.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout())
        tallestDialogPx(metrics.bounds.height(), bars.top, bars.bottom)
    }
    return heightIn(max = with(LocalDensity.current) { most.toDp() })
}

/**
 * [wideDialog] for a form with names to type: it stays between the status bar and
 * the phone's keyboard, so Add and Save can be tapped while typing. Android only
 * slides a dialog up until the field shows, which left the buttons under the
 * keyboard. Goes with [formDialogProperties].
 */
@Composable
fun Modifier.formDialog(): Modifier =
    if (LocalConfiguration.current.screenWidthDp >= WIDE_DIALOG_MAX_SCREEN_DP) this
    else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) wideDialog()
    else this
        .wholeScreenWindow()
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 16.dp)
        .wrapContentHeight()

@Composable
fun formDialogProperties(): DialogProperties {
    val wide = LocalConfiguration.current.screenWidthDp >= WIDE_DIALOG_MAX_SCREEN_DP
    return DialogProperties(usePlatformDefaultWidth = wide, decorFitsSystemWindows = wide || Build.VERSION.SDK_INT < Build.VERSION_CODES.R)
}

/**
 * For a dialog that is a screen of its own (a game night, a tournament), on any width:
 * its window is the whole screen, and its content keeps clear of the bars itself. Left
 * to Android it began under the status bar and ran on past the bottom, where the last
 * button and the result bar's Undo were out of reach. Goes with [screenDialog].
 */
fun screenDialogProperties(): DialogProperties =
    DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = Build.VERSION.SDK_INT < Build.VERSION_CODES.R)

fun Modifier.screenDialog(): Modifier = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) this else wholeScreenWindow()

/**
 * Lets the dialog this sits in cover the whole screen, bars included. Android places a
 * dialog below the status bar, and a screen-high one then reached that much too far down.
 */
@RequiresApi(Build.VERSION_CODES.R)
private fun Modifier.wholeScreenWindow(): Modifier = composed {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    SideEffect {
        if (window != null && window.attributes.fitInsetsTypes != 0) {
            window.attributes = window.attributes.apply {
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
    }
    this
}

/** Screens this wide (dp) or more keep Android's own dialog width. */
const val WIDE_DIALOG_MAX_SCREEN_DP = 600

/** A round badge's size ([badgeSizeDp]) at the phone's current font size. */
@Composable
fun badgeSize(baseDp: Int): Dp = badgeSizeDp(baseDp.toFloat(), LocalDensity.current.fontScale).dp

/** A small stylized eight-ball mark used as the in-app logo. */
@Composable
fun EightBallMark(size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        drawCircle(color = Color(0xFF1A1A1A), radius = r, center = center)
        drawCircle(
            color = Color(0x33FFFFFF),
            radius = r * 0.28f,
            center = Offset(center.x - r * 0.32f, center.y - r * 0.35f)
        )
        drawCircle(color = Cream, radius = r * 0.46f, center = center)
        drawCircle(color = Color(0xFF1A1A1A), radius = r * 0.18f, center = Offset(center.x, center.y - r * 0.18f))
        drawCircle(color = Color(0xFF1A1A1A), radius = r * 0.22f, center = Offset(center.x, center.y + r * 0.2f))
    }
}

/**
 * Describes a confirmed win handed to [WinnerTile] so it knows to run its
 * celebration. [seq] increments on each confirmation so repeat wins by the
 * same team still retrigger the animation.
 */
data class ConfirmRequest(
    val side: Int = 1,
    val tapOffset: Offset = Offset.Zero,
    val tileCoords: LayoutCoordinates? = null,
    val seq: Int = 0
)

@Composable
fun MatchupRow(
    matchup: Matchup,
    knownPlayers: List<String>,
    onToggle: (Int) -> Unit,
    onHistoryClick: () -> Unit,
    onDelete: () -> Unit,
    onUpdateTeams: (List<Team>) -> Unit,
    onSetSolids: (Int?) -> Unit = {},
    onSetBreakRule: (BreakRule) -> Unit = {},
    onFirstBreaker: (Int) -> Unit = {},
    now: Long = System.currentTimeMillis(),
    onRematch: () -> Unit = {},
    onArchive: () -> Unit = {},
    onScoreboard: () -> Unit = {},
    onPoints: () -> Unit = {},
    onStartRace: (Int, List<Int>) -> Unit = { _, _ -> },
    onStopRace: () -> Unit = {},
    ratings: () -> Map<String, RatingTrack> = { emptyMap() },
    // The tournament match this card's race is, if any, and opening its bracket.
    tournamentMatch: Pair<TournamentState, BracketMatch>? = null,
    onOpenTournament: () -> Unit = {}
) {
    val lastWinner = matchup.lastWinner
    // The race being played, or one just won (until the next game).
    val race = matchup.currentRace() ?: matchup.justFinishedRace(now)
    val racing = race != null && !race.isOver
    // Saved per card (the list keys each card by its matchup id), so a dialog that's
    // open, or a winner tapped but not yet confirmed, is still there after turning the phone.
    var showStartRace by rememberSaveable { mutableStateOf(false) }
    val colors = matchup.teamColors()
    var showTiebreaker by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    // Long-press quick actions, opened where the finger landed.
    var quickMenuOpen by remember { mutableStateOf(false) }
    var quickMenuAt by remember { mutableStateOf(Offset.Zero) }
    val view = LocalView.current

    var burstSide by remember { mutableStateOf(1) }
    var burstTrigger by remember { mutableStateOf(0) }
    var burstOrigin by remember { mutableStateOf<Offset?>(null) }
    var cardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    // Staged (tapped but not yet confirmed) winner, plus where the tap landed so
    // the celebration can still originate from the finger once confirmed.
    var stagedWinner by rememberSaveable { mutableStateOf<Int?>(null) }
    // How many games the matchup had when that winner was tapped: a result saved
    // since (here or from the widget) clears it, but turning the phone doesn't.
    var stagedAtGames by rememberSaveable { mutableStateOf(matchup.history.size) }
    val pendingWinner = stagedWinnerFor(stagedWinner, stagedAtGames, matchup.history.size, matchup.teamCount)
    var pendingTapOffset by remember { mutableStateOf(Offset.Zero) }
    var pendingTileCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var confirmTrigger by remember { mutableStateOf(ConfirmRequest()) }
    val stageWinner: (Int?) -> Unit = { team ->
        stagedWinner = team
        stagedAtGames = matchup.history.size
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { cardCoords = it }
                // Long-press anywhere that isn't a button: rematch, history, settings, archive.
                // TalkBack gets the same actions on the matchup's title (below).
                .pointerInput(Unit) {
                    detectTapGestures(onLongPress = { at ->
                        quickMenuAt = at
                        quickMenuOpen = true
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    })
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(FeltGreenDark, SurfaceVariant, SurfaceVariant)))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val stopRaceAction = stringResource(R.string.stop_race)
                        val startRaceAction = stringResource(R.string.start_a_race)
                        val archiveAction = stringResource(R.string.archive_matchup)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .semantics(mergeDescendants = true) {
                                    heading()
                                    customActions = buildList {
                                        if (matchup.canRematch) {
                                            add(CustomAccessibilityAction(matchup.rematchDescription(now)) { onRematch(); true })
                                        }
                                        add(
                                            if (racing) CustomAccessibilityAction(stopRaceAction) { onStopRace(); true }
                                            else CustomAccessibilityAction(startRaceAction) { showStartRace = true; true }
                                        )
                                        add(CustomAccessibilityAction(archiveAction) { onArchive(); true })
                                    }
                                }
                        ) {
                            Text(
                                text = matchup.teams.joinToString("  vs  ") { it.displayName() },
                                fontWeight = FontWeight.Bold,
                                color = CueCream
                            )
                            if (!matchup.isHeadToHead) {
                                Text(
                                    text = stringResource(R.string.n_way, matchup.teamCount),
                                    fontSize = 11.sp,
                                    color = OnSurfaceMuted
                                )
                            }
                        }
                        IconButton(onClick = onScoreboard) {
                            Icon(ScoreboardIcon, contentDescription = stringResource(R.string.scoreboard), tint = ChalkBlue)
                        }
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.matchup_settings), tint = OnSurfaceMuted)
                        }
                    }

                    // Who breaks the next rack, under this table's house rule.
                    Spacer(modifier = Modifier.height(6.dp))
                    NextBreakRow(matchup = matchup, colors = colors, now = now, onSetRule = onSetBreakRule)

                    // First to N: the score, or who just won the race.
                    if (race != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        tournamentMatch?.let { (t, match) -> TournamentMatchTag(t, match, onOpenTournament) }
                        RaceRow(
                            matchup = matchup,
                            state = race,
                            colors = colors,
                            onRaceAgain = { onStartRace(race.target, race.race.targets) },
                            onStop = onStopRace
                        )
                    }

                    // Solids/stripes only makes sense head-to-head.
                    if (matchup.isHeadToHead) {
                        Spacer(modifier = Modifier.height(8.dp))
                        BallAssignmentRow(
                            teamAName = matchup.teamName(1),
                            teamBName = matchup.teamName(2),
                            solidsTeam = matchup.solidsTeam,
                            colorA = colors[0],
                            colorB = colors[1],
                            onAssign = onSetSolids
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    WinnerTile(
                        teamNames = matchup.teams.map { it.displayName() },
                        segmentStates = (1..matchup.teamCount).map { matchup.winnerSegmentState(it, pendingWinner) },
                        colors = colors,
                        lastWinner = lastWinner,
                        pendingWinner = pendingWinner,
                        confirmRequest = confirmTrigger,
                        onStageWinner = { side, tapOffset, tileCoords ->
                            stageWinner(if (pendingWinner == side) null else side)
                            pendingTapOffset = tapOffset
                            pendingTileCoords = tileCoords
                        },
                        onConfirmedBurst = { side, tapOffset, tileCoords ->
                            burstSide = side
                            // Translate the tap from the tile's coordinate space into
                            // the card's, so the explosion originates exactly where
                            // the finger landed even though it renders card-wide.
                            burstOrigin = if (tileCoords != null && cardCoords != null) {
                                cardCoords!!.localPositionOf(tileCoords, tapOffset)
                            } else null
                            burstTrigger++
                        }
                    )

                    // Confirmation step: a deliberate second action guards against
                    // an accidental tap being saved as a game result.
                    AnimatedVisibility(visible = pendingWinner != null) {
                        val stagedSide = pendingWinner ?: 1
                        val stagedName = matchup.teamName(stagedSide)
                        val stagedColor = colors.getOrElse(stagedSide - 1) { BrassGold }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { stageWinner(null) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(stringResource(R.string.action_cancel), color = OnSurfaceMuted)
                                }
                                Button(
                                    onClick = {
                                        val side = stagedSide
                                        val off = pendingTapOffset
                                        val coords = pendingTileCoords
                                        stageWinner(null)
                                        confirmTrigger = ConfirmRequest(side, off, coords, confirmTrigger.seq + 1)
                                        onToggle(side)
                                    },
                                    modifier = Modifier.weight(2f),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = stagedColor,
                                        contentColor = contrastingTextColor(stagedColor)
                                    )
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        stringResource(R.string.team_won, stagedName),
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    if (lastWinner == null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(
                            onClick = { showTiebreaker = true },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text(
                                if (matchup.isHeadToHead) stringResource(R.string.coin_flip_prompt)
                                else stringResource(R.string.wheel_spin_prompt),
                                color = ChalkBlue,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // At a large font size the last winner gets the card's full width,
                    // with Race and History under it, rather than a narrow column of broken words.
                    val stackFooter = LocalDensity.current.fontScale >= STACK_FONT_SCALE
                    if (stackFooter) {
                        Text(
                            text = matchup.lastWinnerLabel(),
                            style = MaterialTheme.typography.bodySmall,
                            color = OnSurfaceMuted
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (stackFooter) Arrangement.End else Arrangement.SpaceBetween
                    ) {
                        if (!stackFooter) {
                            Text(
                                text = matchup.lastWinnerLabel(),
                                style = MaterialTheme.typography.bodySmall,
                                color = OnSurfaceMuted,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (!racing) {
                            val startRaceDescription = stringResource(R.string.start_a_race)
                            TextButton(
                                onClick = { showStartRace = true },
                                modifier = Modifier.semantics { contentDescription = startRaceDescription }
                            ) {
                                Icon(FlagIcon, contentDescription = null, tint = ChalkBlue, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.race), color = ChalkBlue)
                            }
                        }
                        TextButton(onClick = onHistoryClick) {
                            Text(stringResource(R.string.history_count, matchup.history.size), color = ChalkBlue)
                        }
                    }
                }
            }

            // The long-press menu, anchored where the finger landed.
            Box(modifier = Modifier.offset { IntOffset(quickMenuAt.x.roundToInt(), quickMenuAt.y.roundToInt()) }) {
                MatchupQuickMenu(
                    expanded = quickMenuOpen,
                    matchup = matchup,
                    now = now,
                    onDismiss = { quickMenuOpen = false },
                    onRematch = onRematch,
                    onScoreboard = onScoreboard,
                    onPoints = onPoints,
                    onStartRace = { showStartRace = true },
                    onStopRace = onStopRace,
                    onFlipCoin = { showTiebreaker = true },
                    onHistory = onHistoryClick,
                    onSettings = { showSettings = true },
                    onArchive = onArchive
                )
            }

            // Explosion overlay spans the entire card so the burst has room to breathe.
            BurstEffect(
                trigger = burstTrigger,
                color = colors.getOrElse(burstSide - 1) { BrassGold },
                originPx = burstOrigin,
                originXFraction = (burstSide - 0.5f) / matchup.teamCount,
                originYFraction = 0.5f,
                particleCount = 22,
                maxRadiusDp = 110.dp,
                modifier = Modifier.matchParentSize()
            )
        }
    }

    if (showStartRace) {
        StartRaceDialog(
            matchup = matchup,
            ratings = ratings,
            onStart = { target, targets ->
                showStartRace = false
                onStartRace(target, targets)
            },
            onDismiss = { showStartRace = false }
        )
    }

    if (showTiebreaker) {
        TiebreakerDialog(
            teamNames = matchup.teams.map { it.displayName() },
            colors = colors,
            onResult = onFirstBreaker,
            onDismiss = { showTiebreaker = false }
        )
    }

    if (showSettings) {
        MatchupSettingsDialog(
            matchup = matchup,
            knownPlayers = knownPlayers,
            onSave = { teams ->
                onUpdateTeams(teams)
                showSettings = false
            },
            onDelete = {
                onDelete()
                showSettings = false
            },
            onArchive = {
                showSettings = false
                onArchive()
            },
            onDismiss = { showSettings = false }
        )
    }
}

/**
 * "Bo breaks next" in Bo's colour, with the table's house rule beside it. Tap the
 * rule to switch between winner breaks, loser breaks (head-to-head only) and
 * taking turns. Before anyone has broken it asks "Who breaks first?", which the
 * coin flip lower down the card answers.
 */
@Composable
fun NextBreakRow(matchup: Matchup, colors: List<Color>, now: Long, onSetRule: (BreakRule) -> Unit) {
    val breaker = matchup.nextBreaker()
    // After Rematch the pill reads "Game 9 · Bo's break" until the result is in.
    val underWay = matchup.rackInProgress(now)
    val accent = breaker?.let { colors.getOrElse(it - 1) { BrassGold } } ?: OnSurfaceMuted
    val rule = matchup.effectiveBreakRule
    var menuOpen by remember { mutableStateOf(false) }

    // The pill and the house rule share a line when they fit; otherwise the rule
    // wraps under the pill, so a long name or a large font never cuts the pill short.
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.CenterVertically)
                .clip(RoundedCornerShape(50))
                .background(accent.copy(alpha = if (breaker != null) 0.2f else 0.08f))
                .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(50))
                .clearAndSetSemantics { contentDescription = matchup.breakPillDescription(now) }
                .padding(start = 8.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // A little cue ball, ringed in the breaker's colour (filled in while a game is under way).
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(if (underWay) accent else Cream)
                    .border(2.dp, if (underWay) CueCream else accent, CircleShape)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                matchup.breakPillLabel(now) ?: stringResource(R.string.who_breaks_first),
                color = if (breaker != null) CueCream else OnSurfaceMuted,
                fontSize = 14.sp,
                fontWeight = if (breaker != null) FontWeight.Bold else FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        val houseRuleDescription = stringResource(R.string.house_rule_description, rule.label.lowercase())
        val changeRuleLabel = stringResource(R.string.change_who_breaks)
        Box(modifier = Modifier.align(Alignment.CenterVertically).padding(start = 8.dp)) {
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { menuOpen = true }
                    .clearAndSetSemantics {
                        contentDescription = houseRuleDescription
                        role = Role.DropdownList
                        onClick(label = changeRuleLabel) { menuOpen = true; true }
                    }
                    .padding(start = 8.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(rule.label, color = OnSurfaceMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(
                    Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    tint = OnSurfaceMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, tonalElevation = MenuTint) {
                matchup.availableBreakRules().forEach { option ->
                    val selected = option == rule
                    DropdownMenuItem(
                        text = { Text(option.label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) },
                        leadingIcon = {
                            if (selected) Icon(Icons.Default.Check, contentDescription = null)
                            else Spacer(modifier = Modifier.size(24.dp))
                        },
                        modifier = Modifier.semantics { this.selected = selected },
                        onClick = {
                            onSetRule(option)
                            menuOpen = false
                        }
                    )
                }
            }
        }
    }
}

/**
 * A segmented "who won" control with one tappable segment per team. Tapping a
 * segment *stages* that team (outlined in their color) but records nothing —
 * the caller shows a confirm button, and only on confirmation does the win
 * animation play and the result save. This guards against accidental taps.
 */
@Composable
fun WinnerTile(
    teamNames: List<String>,
    segmentStates: List<String?>,
    colors: List<Color>,
    lastWinner: Int?,
    pendingWinner: Int?,
    confirmRequest: ConfirmRequest,
    onStageWinner: (side: Int, tapOffset: Offset, tileCoords: LayoutCoordinates?) -> Unit,
    onConfirmedBurst: (side: Int, tapOffset: Offset, tileCoords: LayoutCoordinates?) -> Unit
) {
    val count = teamNames.size.coerceAtLeast(2)
    // Position is measured in segment indices (0-based) so the puck can slide
    // between any pair of teams, not just two.
    val posIndex = remember { Animatable(((lastWinner ?: 1) - 1).toFloat()) }
    val pulseScale = remember { Animatable(1f) }
    var tileCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val indicatorAlpha by animateFloatAsState(
        targetValue = if (lastWinner == null) 0f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "indicatorAlpha"
    )

    LaunchedEffect(confirmRequest.seq) {
        if (confirmRequest.seq == 0) return@LaunchedEffect
        val target = (confirmRequest.side - 1).toFloat()
        val alreadyThere = abs(posIndex.value - target) < 0.01f
        if (alreadyThere) {
            pulseScale.animateTo(1.18f, tween(130, easing = FastOutSlowInEasing))
            onConfirmedBurst(confirmRequest.side, confirmRequest.tapOffset, confirmRequest.tileCoords ?: tileCoords)
            pulseScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
        } else {
            launch {
                delay(110)
                onConfirmedBurst(confirmRequest.side, confirmRequest.tapOffset, confirmRequest.tileCoords ?: tileCoords)
            }
            posIndex.animateTo(
                target,
                animationSpec = spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessLow)
            )
        }
    }

    // Room for two lines of team name at the phone's font size (up to 200%).
    val tileHeight = winnerTileHeightDp(count, LocalDensity.current.fontScale).dp
    val nameSize = when {
        count <= 2 -> 17.sp
        count == 3 -> 15.sp
        count == 4 -> 13.sp
        else -> 11.sp
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(tileHeight)
            .onGloballyPositioned { tileCoords = it }
    ) {
        val segWidth = maxWidth / count
        val measurer = rememberTextMeasurer()
        val room = with(LocalDensity.current) { (segWidth - WINNER_NAME_INSET_DP.dp).toPx() }
        val nameStyle = LocalTextStyle.current.copy(fontSize = nameSize, fontWeight = FontWeight.ExtraBold)
        // The same size for every team, small enough for the longest word: "Christopher" broke into "Christophe" and "r".
        val fittedSize = remember(teamNames, room, nameStyle) {
            val longest = teamNames.flatMap { it.split(Regex("\\s+")) }.maxOfOrNull { measurer.measure(it, nameStyle, softWrap = false, maxLines = 1).size.width } ?: 0
            nameSize * wordFit(longest.toFloat(), room)
        }
        // Blend toward whichever team the puck is currently nearest.
        val lowIdx = posIndex.value.toInt().coerceIn(0, count - 1)
        val highIdx = (lowIdx + 1).coerceAtMost(count - 1)
        val tint = lerp(
            colors.getOrElse(lowIdx) { BrassGold },
            colors.getOrElse(highIdx) { BrassGold },
            posIndex.value - lowIdx
        )
        val gradientCenter = ((posIndex.value + 0.5f) / count).coerceIn(0.06f, 0.94f)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(20.dp))
                .background(FeltGreenDark)
        ) {
            // Gradient fade that always sweeps toward the current leader.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .alpha(indicatorAlpha)
                    .background(
                        Brush.horizontalGradient(
                            0f to FeltGreenDark,
                            gradientCenter to tint.copy(alpha = 0.6f),
                            1f to FeltGreenDark
                        )
                    )
            )

            // Solid puck marking exactly who is winning right now.
            Box(
                modifier = Modifier
                    .offset(x = segWidth * posIndex.value)
                    .width(segWidth)
                    .fillMaxHeight()
                    .alpha(indicatorAlpha)
                    .graphicsLayer {
                        scaleX = pulseScale.value
                        scaleY = pulseScale.value
                    }
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.getOrElse(posIndex.value.roundToInt().coerceIn(0, count - 1)) { BrassGold })
            )

            Row(modifier = Modifier.fillMaxSize()) {
                teamNames.forEachIndexed { i, name ->
                    if (i > 0) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight(0.5f)
                                .align(Alignment.CenterVertically)
                                .background(OnSurfaceMuted.copy(alpha = 0.25f))
                        )
                    }
                    TeamSegment(
                        name = name,
                        stateText = segmentStates.getOrNull(i),
                        isWinner = lastWinner == i + 1,
                        isPending = pendingWinner == i + 1,
                        winnerTextColor = contrastingTextColor(colors.getOrElse(i) { BrassGold }),
                        pendingColor = colors.getOrElse(i) { BrassGold },
                        nameSize = fittedSize,
                        modifier = Modifier.weight(1f),
                        onTap = { offset, segWidthPx ->
                            // Shift the segment-local tap into full-tile space.
                            onStageWinner(i + 1, Offset(offset.x + i * segWidthPx, offset.y), tileCoords)
                        }
                    )
                }
            }
        }
    }
}

/**
 * One tappable segment of the winner tile. Besides the raw tap (which reports
 * where the finger landed, for the burst), it exposes a proper click action so
 * TalkBack and Switch Access users can pick a winner too; [stateText] is read
 * out after the team name ("Won the last 3 games").
 */
@Composable
fun TeamSegment(
    name: String,
    stateText: String?,
    isWinner: Boolean,
    isPending: Boolean,
    winnerTextColor: Color,
    pendingColor: Color,
    nameSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
    onTap: (Offset, Float) -> Unit
) {
    val pendingBorderAlpha by animateFloatAsState(
        targetValue = if (isPending) 1f else 0f,
        animationSpec = tween(180),
        label = "pendingBorder"
    )
    var segSize by remember { mutableStateOf(IntSize.Zero) }
    val tapLabel = stringResource(if (isPending) R.string.unpick_winner else R.string.pick_as_winner)
    // The finger's listener below starts once and lives on, so it must ask for the tap's action as it is now. Holding the
    // first one, it picked a winner as if no game had been played: after one game, tapping a name did nothing.
    val tapNow by rememberUpdatedState(onTap)
    Box(
        modifier = modifier
            .fillMaxHeight()
            .padding(4.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(
                width = 2.dp,
                color = pendingColor.copy(alpha = pendingBorderAlpha),
                shape = RoundedCornerShape(16.dp)
            )
            .onSizeChanged { segSize = it }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (stateText != null) stateDescription = stateText
                // A screen-reader activation has no finger position: burst from the centre.
                onClick(label = tapLabel) {
                    onTap(Offset(segSize.width / 2f, segSize.height / 2f), segSize.width.toFloat())
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset -> tapNow(offset, size.width.toFloat()) }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = name,
            fontWeight = if (isWinner || isPending) FontWeight.ExtraBold else FontWeight.SemiBold,
            fontSize = nameSize,
            color = if (isWinner) winnerTextColor else CueCream,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

/**
 * A radial particle burst used to punctuate a win. Increment [trigger] to fire
 * it again (even from the same spot) since the value itself, not just its
 * identity, needs to change to relaunch the effect.
 */
@Composable
fun BurstEffect(
    trigger: Int,
    color: Color,
    modifier: Modifier = Modifier,
    originPx: Offset? = null,
    originXFraction: Float = 0.5f,
    originYFraction: Float = 0.5f,
    particleCount: Int = 14,
    maxRadiusDp: Dp = 46.dp
) {
    val progress = remember { Animatable(1f) }
    val angles = remember(trigger) { List(particleCount) { Random.nextDouble(0.0, 2 * PI) } }
    val distances = remember(trigger) { List(particleCount) { 0.55f + Random.nextFloat() * 0.45f } }

    LaunchedEffect(trigger) {
        if (trigger <= 0) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(600, easing = LinearOutSlowInEasing))
    }

    if (progress.value < 1f) {
        Canvas(modifier = modifier) {
            val cx = originPx?.x ?: (size.width * originXFraction)
            val cy = originPx?.y ?: (size.height * originYFraction)
            val maxR = maxRadiusDp.toPx()
            angles.forEachIndexed { i, ang ->
                val dist = distances[i] * maxR * progress.value
                val x = cx + cos(ang).toFloat() * dist
                val y = cy + sin(ang).toFloat() * dist
                val particleAlpha = 1f - progress.value
                val r = 4.dp.toPx() * (1f - progress.value * 0.4f)
                drawCircle(color = color.copy(alpha = particleAlpha), radius = r, center = Offset(x, y))
            }
        }
    }
}

/**
 * Inline, tappable solids/stripes assignment shown directly on the matchup tile.
 * Tap a team to give them solids (the other side automatically gets stripes);
 * tap the team that already has solids to clear the assignment entirely.
 */
@Composable
fun BallAssignmentRow(
    teamAName: String,
    teamBName: String,
    solidsTeam: Int?,
    colorA: Color,
    colorB: Color,
    onAssign: (Int?) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BallChip(
            teamName = teamAName,
            striped = solidsTeam == 2,
            assigned = solidsTeam != null,
            accent = colorA,
            modifier = Modifier.weight(1f),
            onClick = { onAssign(if (solidsTeam == 1) null else 1) }
        )
        BallChip(
            teamName = teamBName,
            striped = solidsTeam == 1,
            assigned = solidsTeam != null,
            accent = colorB,
            modifier = Modifier.weight(1f),
            onClick = { onAssign(if (solidsTeam == 2) null else 2) }
        )
    }
}

/** A tappable chip showing a team's ball group (or an invitation to set one). */
@Composable
fun BallChip(
    teamName: String,
    striped: Boolean,
    assigned: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    // TalkBack: "Ann: solids. Button, double-tap to change", not just "solids".
    val spoken = if (assigned) {
        stringResource(R.string.balls_team_description, teamName, stringResource(if (striped) R.string.balls_stripes else R.string.balls_solids))
    } else {
        stringResource(R.string.balls_team_unset_description, teamName)
    }
    val changeLabel = stringResource(R.string.change_balls)
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (assigned) accent.copy(alpha = 0.16f) else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (assigned) accent.copy(alpha = 0.55f) else OnSurfaceMuted.copy(alpha = 0.3f),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable { onClick() }
            .clearAndSetSemantics {
                contentDescription = spoken
                role = Role.Button
                onClick(label = changeLabel) { onClick(); true }
            }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BallGlyph(striped = striped, dimmed = !assigned, accent = accent)
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(if (assigned) (if (striped) R.string.balls_stripes else R.string.balls_solids) else R.string.balls_unset),
            fontSize = 11.sp,
            fontWeight = if (assigned) FontWeight.SemiBold else FontWeight.Normal,
            color = if (assigned) CueCream else OnSurfaceMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** A tiny pool-ball glyph: solid, or with a stripe band across the middle. */
@Composable
fun BallGlyph(striped: Boolean, dimmed: Boolean, accent: Color) {
    val ballColor = if (dimmed) OnSurfaceMuted.copy(alpha = 0.45f) else accent
    Canvas(modifier = Modifier.size(14.dp)) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        if (striped) {
            drawCircle(color = Cream, radius = r, center = c)
            clipPath(Path().apply { addOval(Rect(center = c, radius = r)) }) {
                drawRect(color = ballColor, topLeft = Offset(0f, c.y - r * 0.5f), size = Size(size.width, r))
            }
            // A thin rim so the white of a striped ball still shows on the light theme.
            if (!isDarkTheme) {
                drawCircle(color = ballColor, radius = r - 0.5.dp.toPx(), center = c, style = Stroke(width = 1.dp.toPx()))
            }
        } else {
            drawCircle(color = ballColor, radius = r, center = c)
            drawCircle(color = Cream, radius = r * 0.38f, center = c)
        }
    }
}

/**
 * Picks who breaks. Two teams get the coin flip; three or more get a spinning
 * wheel. Nothing is added to the matchup's history: [onResult] gets the winner
 * (1-based) so the card can show who breaks first. The result stays up until dismissed.
 */
@Composable
fun TiebreakerDialog(
    teamNames: List<String>,
    colors: List<Color>,
    onResult: (Int) -> Unit = {},
    onDismiss: () -> Unit
) {
    if (teamNames.size == 2) {
        CoinFlipDialog(
            teamAName = teamNames[0],
            teamBName = teamNames[1],
            colorA = colors.getOrElse(0) { defaultTeamColor(0) },
            colorB = colors.getOrElse(1) { BrassGold },
            onResult = onResult,
            onDismiss = onDismiss
        )
    } else {
        WheelSpinDialog(teamNames = teamNames, colors = colors, onResult = onResult, onDismiss = onDismiss)
    }
}

/** A pseudo-3D coin flip for head-to-head matchups. */
@Composable
fun CoinFlipDialog(
    teamAName: String,
    teamBName: String,
    colorA: Color,
    colorB: Color,
    onResult: (Int) -> Unit = {},
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    // The outcome is saved state (it's already the coin toss on the card), so after
    // turning the phone the dialog still says who breaks, with that face up.
    var resultTeam by rememberSaveable { mutableStateOf<Int?>(null) }
    val angle = remember { Animatable(if (resultTeam == 2) 180f else 0f) }
    val lift = remember { Animatable(0f) }
    var isFlipping by remember { mutableStateOf(false) }
    var burstTrigger by remember { mutableStateOf(0) }

    fun startFlip() {
        if (isFlipping) return
        isFlipping = true
        resultTeam = null
        scope.launch {
            val outcome = if (Random.nextBoolean()) 1 else 2
            val spins = Random.nextInt(6, 10)
            val current = angle.value
            val base = current - (current % 360f)
            val finalAngle = base + spins * 360f + if (outcome == 1) 0f else 180f

            launch {
                lift.animateTo(-46f, tween(280, easing = FastOutSlowInEasing))
                lift.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
            }
            angle.animateTo(finalAngle, tween(1500, easing = FastOutSlowInEasing))

            resultTeam = outcome
            onResult(outcome)
            isFlipping = false
            burstTrigger++
        }
    }

    TiebreakerShell(
        title = stringResource(R.string.who_breaks),
        isBusy = isFlipping,
        busyLabel = stringResource(R.string.flipping),
        resultLabel = resultTeam?.let { stringResource(R.string.team_breaks_result, if (it == 1) teamAName else teamBName) },
        resultColor = if (resultTeam == 2) colorB else colorA,
        actionLabel = stringResource(R.string.flip),
        againLabel = stringResource(R.string.flip_again),
        onAction = { startFlip() },
        onDismiss = onDismiss
    ) {
        Box(modifier = Modifier.size(180.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(150.dp)
                    .offset(y = lift.value.dp)
                    .graphicsLayer {
                        rotationY = angle.value
                        cameraDistance = 16f * density
                    }
            ) {
                val normalized = ((angle.value % 360f) + 360f) % 360f
                val showFront = normalized < 90f || normalized > 270f
                if (showFront) {
                    CoinFace(label = teamAName, color = colorA)
                } else {
                    Box(modifier = Modifier.graphicsLayer { rotationY = 180f }) {
                        CoinFace(label = teamBName, color = colorB)
                    }
                }
            }
            BurstEffect(
                trigger = burstTrigger,
                color = if (resultTeam == 2) colorB else colorA,
                modifier = Modifier.matchParentSize(),
                particleCount = 18,
                maxRadiusDp = 90.dp
            )
        }
    }
}

/** One face of the coin: a metallic-looking circle with a team's name centered on it. */
@Composable
fun CoinFace(label: String, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(BrassGoldLight, color)))
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color(0xFF1A1200),
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
            maxLines = 3
        )
    }
}

/** A spinning wheel tiebreaker for matchups with three or more teams. */
@Composable
fun WheelSpinDialog(
    teamNames: List<String>,
    colors: List<Color>,
    onResult: (Int) -> Unit = {},
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val sweep = 360f / teamNames.size
    var resultIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    // Land back on the saved outcome after turning the phone.
    val angle = remember { Animatable(resultIndex?.let { -((it + 0.5f) * sweep) } ?: 0f) }
    var isSpinning by remember { mutableStateOf(false) }
    var burstTrigger by remember { mutableStateOf(0) }
    val textMeasurer = rememberTextMeasurer()

    fun startSpin() {
        if (isSpinning) return
        isSpinning = true
        resultIndex = null
        scope.launch {
            val outcome = Random.nextInt(teamNames.size)
            val spins = Random.nextInt(5, 9)
            // Sector i is centered at (-90 + (i+0.5)*sweep) before rotation; to land
            // it under the pointer at the top we rotate by the negative of that.
            val landing = -((outcome + 0.5f) * sweep)
            val current = angle.value
            val base = current - (current % 360f)
            angle.animateTo(base + spins * 360f + landing, tween(2600, easing = FastOutSlowInEasing))
            resultIndex = outcome
            onResult(outcome + 1)
            isSpinning = false
            burstTrigger++
        }
    }

    TiebreakerShell(
        title = stringResource(R.string.who_breaks),
        isBusy = isSpinning,
        busyLabel = stringResource(R.string.spinning),
        resultLabel = resultIndex?.let { stringResource(R.string.team_breaks_result, teamNames[it]) },
        resultColor = resultIndex?.let { colors.getOrElse(it) { BrassGold } } ?: BrassGold,
        actionLabel = stringResource(R.string.spin),
        againLabel = stringResource(R.string.spin_again),
        onAction = { startSpin() },
        onDismiss = onDismiss
    ) {
        Box(modifier = Modifier.size(220.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(200.dp)) {
                val radius = size.minDimension / 2f
                val center = Offset(size.width / 2f, size.height / 2f)

                rotate(degrees = angle.value, pivot = center) {
                    teamNames.indices.forEach { i ->
                        drawArc(
                            color = colors.getOrElse(i) { BrassGold },
                            startAngle = -90f + i * sweep,
                            sweepAngle = sweep,
                            useCenter = true,
                            topLeft = Offset(center.x - radius, center.y - radius),
                            size = Size(radius * 2, radius * 2)
                        )
                        drawArc(
                            color = FeltGreenDark.copy(alpha = 0.55f),
                            startAngle = -90f + i * sweep,
                            sweepAngle = sweep,
                            useCenter = true,
                            topLeft = Offset(center.x - radius, center.y - radius),
                            size = Size(radius * 2, radius * 2),
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                }

                // Labels are drawn outside the rotation so they stay upright,
                // positioned using the wheel's current angle.
                teamNames.forEachIndexed { i, name ->
                    val deg = -90f + (i + 0.5f) * sweep + angle.value
                    val rad = deg * PI.toFloat() / 180f
                    val lr = radius * 0.6f
                    val laid = textMeasurer.measure(
                        text = name,
                        style = TextStyle(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = contrastingTextColor(colors.getOrElse(i) { BrassGold })
                        )
                    )
                    drawText(
                        textLayoutResult = laid,
                        topLeft = Offset(
                            center.x + cos(rad) * lr - laid.size.width / 2f,
                            center.y + sin(rad) * lr - laid.size.height / 2f
                        )
                    )
                }

                // Hub and pointer.
                drawCircle(color = SurfaceVariant, radius = radius * 0.16f, center = center)
                drawCircle(color = CueCream, radius = radius * 0.16f, center = center, style = Stroke(width = 2.dp.toPx()))
                val tip = Offset(center.x, center.y - radius - 2.dp.toPx())
                drawPath(
                    path = Path().apply {
                        moveTo(tip.x, tip.y + 16.dp.toPx())
                        lineTo(tip.x - 9.dp.toPx(), tip.y - 4.dp.toPx())
                        lineTo(tip.x + 9.dp.toPx(), tip.y - 4.dp.toPx())
                        close()
                    },
                    color = CueCream
                )
            }
            BurstEffect(
                trigger = burstTrigger,
                color = resultIndex?.let { colors.getOrElse(it) { BrassGold } } ?: BrassGold,
                modifier = Modifier.matchParentSize(),
                particleCount = 20,
                maxRadiusDp = 110.dp
            )
        }
    }
}

/** Shared chrome for both tiebreaker dialogs. */
@Composable
fun TiebreakerShell(
    title: String,
    isBusy: Boolean,
    busyLabel: String,
    resultLabel: String?,
    resultColor: Color,
    actionLabel: String,
    againLabel: String,
    onAction: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    Dialog(onDismissRequest = { if (!isBusy) onDismiss() }) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceVariant),
            modifier = Modifier.closeOnEscape(onClose = { if (!isBusy) onDismiss() })
        ) {
            // Scrolls when it can't fit: a phone on its side, or a large font size.
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp)
                    .width(300.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(title, color = CueCream, fontWeight = FontWeight.Bold, fontSize = 18.sp, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    stringResource(R.string.tiebreaker_note),
                    color = OnSurfaceMuted,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))

                content()

                Spacer(modifier = Modifier.height(18.dp))

                when {
                    isBusy -> Text(busyLabel, color = OnSurfaceMuted)
                    resultLabel != null -> {
                        Text(
                            resultLabel,
                            color = readableText(resultColor),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            textAlign = TextAlign.Center,
                            // TalkBack announces the outcome as soon as the coin lands.
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = onAction) { Text(againLabel, color = ChalkBlue) }
                            Button(
                                onClick = onDismiss,
                                colors = ButtonDefaults.buttonColors(containerColor = Brass, contentColor = OnBrass)
                            ) {
                                Text(stringResource(R.string.action_done), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    else -> {
                        Button(
                            onClick = onAction,
                            colors = ButtonDefaults.buttonColors(containerColor = Brass, contentColor = OnBrass)
                        ) {
                            Text(actionLabel, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = OnSurfaceMuted) }
                    }
                }
            }
        }
    }
}

/** A row of tappable color swatches. */
@Composable
fun ColorPickerRow(selected: Color, onSelect: (Color) -> Unit) {
    val names = stringArrayResource(R.array.team_color_names)
    // One radio group: TalkBack reads "Brass, radio button, selected, 2 of 10".
    FlowRow(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        TeamColorChoices.forEachIndexed { i, choice ->
            val isSelected = choice.toArgb() == selected.toArgb()
            val name = names.getOrElse(i) { "${i + 1}" }
            // A 48dp touch target around the 30dp swatch.
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(choice) })
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(choice)
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) CueCream else Color.Black.copy(alpha = 0.35f),
                            shape = CircleShape
                        )
                ) {
                    if (isSelected) {
                        // Not colour alone: a tick on the picked swatch.
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = contrastingTextColor(choice),
                            modifier = Modifier.size(18.dp).align(Alignment.Center)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Editable working copy of a team while a dialog is open. [teamId] carries an
 * existing team's id through the edit, so its results and coin toss stay with it.
 */
class TeamDraft(
    initialName: String = "",
    initialPlayers: List<String> = emptyList(),
    initialColor: Color,
    val teamId: String = UUID.randomUUID().toString()
) {
    /** What's been typed so far, as plain values for saved state. */
    fun values(): DraftValues = DraftValues(name, players.toList(), color.toArgb(), teamId)

    companion object {
        fun from(values: DraftValues): TeamDraft =
            TeamDraft(values.name, values.players, Color(values.colorArgb), values.teamId)
    }

    var name by mutableStateOf(initialName)
    var color by mutableStateOf(initialColor)
    val players = mutableStateListOf<String>().apply { addAll(initialPlayers) }

    fun toTeam(): Team = Team(
        name = name.trim().ifBlank { null },
        players = players.map { it.trim() }.filter { it.isNotEmpty() },
        colorArgb = color.toArgb(),
        id = teamId
    )

    val isValid: Boolean
        get() = name.isNotBlank() || players.any { it.isNotBlank() }

    fun resolvedName(fallback: String): String = when {
        name.isNotBlank() -> name.trim()
        players.any { it.isNotBlank() } -> players.filter { it.isNotBlank() }.joinToString(" & ")
        else -> fallback
    }
}

/**
 * Saves the teams being typed into New matchup or Matchup settings, so turning the
 * phone (or Android closing the app in the background) doesn't wipe them.
 */
val TeamDraftsSaver: Saver<SnapshotStateList<TeamDraft>, String> = Saver(
    save = { drafts -> encodeDrafts(drafts.map { it.values() }) },
    restore = { text ->
        decodeDrafts(text)?.let { values -> mutableStateListOf<TeamDraft>().apply { addAll(values.map(TeamDraft::from)) } }
    }
)

/**
 * Editor for the full list of teams in a matchup: add or remove teams, rename
 * them, manage their players, and pick their colors.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TeamDraftEditor(
    drafts: SnapshotStateList<TeamDraft>,
    knownPlayers: List<String>,
    canSubmit: Boolean = false,
    onSubmit: () -> Unit = {},
    refused: Int = 0
) {
    // Add or Save was tapped with a team still empty: that team says so, and is scrolled to.
    val firstEmpty = drafts.indexOfFirst { !it.isValid }
    val emptySpot = remember { BringIntoViewRequester() }
    LaunchedEffect(refused) { if (refused > 0 && firstEmpty >= 0) emptySpot.bringIntoView() }

    Column {
        drafts.forEachIndexed { index, draft ->
            if (index > 0) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(stringResource(R.string.versus), color = OnSurfaceMuted, modifier = Modifier.align(Alignment.CenterHorizontally))
                Spacer(modifier = Modifier.height(12.dp))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (index == firstEmpty) Modifier.bringIntoViewRequester(emptySpot) else Modifier),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(draft.color)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.team_number, index + 1), color = Brass, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                if (drafts.size > 2) {
                    val removeTeam = stringResource(R.string.remove_team_n, index + 1)
                    TextButton(
                        onClick = { drafts.removeAt(index) },
                        modifier = Modifier.semantics { contentDescription = removeTeam }
                    ) {
                        Text(stringResource(R.string.action_remove), color = OnSurfaceMuted, fontSize = 12.sp)
                    }
                }
            }

            if (refused > 0 && !draft.isValid) {
                Text(
                    stringResource(R.string.team_needs_name),
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 13.sp,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
            Spacer(modifier = Modifier.height(4.dp))

            TeamInputSection(
                teamName = draft.name,
                onTeamNameChange = { draft.name = it },
                players = draft.players,
                knownPlayers = knownPlayers,
                last = index == drafts.lastIndex,
                canSubmit = canSubmit,
                onSubmit = onSubmit
            )

            Spacer(modifier = Modifier.height(8.dp))
            Text(stringResource(R.string.color), color = OnSurfaceMuted, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(6.dp))
            ColorPickerRow(selected = draft.color, onSelect = { draft.color = it })
        }

        if (drafts.size < MAX_TEAMS) {
            Spacer(modifier = Modifier.height(14.dp))
            OutlinedButton(
                onClick = {
                    drafts.add(TeamDraft(initialPlayers = listOf(""), initialColor = defaultTeamColor(drafts.size)))
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp), tint = ChalkBlue)
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.add_team_count, drafts.size, MAX_TEAMS), color = ChalkBlue)
            }
        }
    }
}

@Composable
fun AddMatchupDialog(
    knownPlayers: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (List<Team>) -> Unit
) {
    val drafts = rememberSaveable(saver = TeamDraftsSaver) {
        mutableStateListOf(
            // A box for a name is there from the start; one left empty doesn't count.
            TeamDraft(initialPlayers = listOf(""), initialColor = defaultTeamColor(0)),
            TeamDraft(initialPlayers = listOf(""), initialColor = defaultTeamColor(1))
        )
    }
    val canAdd = drafts.size >= 2 && drafts.all { it.isValid }
    var refused by rememberSaveable { mutableIntStateOf(0) }
    val add: () -> Unit = { if (drafts.size >= 2 && drafts.all { it.isValid }) onConfirm(drafts.map { it.toTeam() }) else refused++ }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.formDialog().closeOnEscape(onClose = onDismiss),
        properties = formDialogProperties(),
        containerColor = SurfaceVariant,
        tonalElevation = DialogTint,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        title = { Text(stringResource(R.string.new_matchup)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                TeamDraftEditor(drafts = drafts, knownPlayers = knownPlayers, canSubmit = canAdd, onSubmit = add, refused = refused)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    stringResource(R.string.new_matchup_hint),
                    color = OnSurfaceMuted,
                    fontSize = 11.sp
                )
            }
        },
        confirmButton = {
            TextButton(onClick = add) { Text(stringResource(R.string.action_add), color = Brass, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = OnSurfaceMuted) }
        }
    )
}

/**
 * Settings for an existing matchup: add/remove teams, rename them, manage
 * players, pick colors, or delete the matchup entirely.
 */
@Composable
fun MatchupSettingsDialog(
    matchup: Matchup,
    knownPlayers: List<String>,
    onSave: (List<Team>) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    onArchive: () -> Unit = {}
) {
    val drafts = rememberSaveable(matchup.id, saver = TeamDraftsSaver) {
        mutableStateListOf<TeamDraft>().apply {
            matchup.teams.forEachIndexed { i, t ->
                add(
                    TeamDraft(
                        initialName = t.name ?: "",
                        initialPlayers = t.players,
                        initialColor = t.color(defaultTeamColor(i)),
                        teamId = t.id
                    )
                )
            }
        }
    }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val canSave = drafts.size >= 2 && drafts.all { it.isValid }
    // Results, solids and the coin toss follow each team by id.
    var refused by rememberSaveable { mutableIntStateOf(0) }
    val save: () -> Unit = { if (drafts.size >= 2 && drafts.all { it.isValid }) onSave(drafts.map { it.toTeam() }) else refused++ }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.formDialog().closeOnEscape(onClose = onDismiss),
        properties = formDialogProperties(),
        containerColor = SurfaceVariant,
        tonalElevation = DialogTint,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        title = { Text(stringResource(R.string.matchup_settings)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                TeamDraftEditor(drafts = drafts, knownPlayers = knownPlayers, canSubmit = canSave, onSubmit = save, refused = refused)

                if (matchup.history.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.remove_team_warning),
                        color = OnSurfaceMuted,
                        fontSize = 11.sp
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))
                HorizontalDivider(color = OnSurfaceMuted.copy(alpha = 0.2f))
                Spacer(modifier = Modifier.height(10.dp))

                if (!confirmDelete) {
                    // Done with a matchup but want to keep its record? Archive it instead.
                    TextButton(onClick = onArchive) {
                        Icon(
                            ArchiveIcon,
                            contentDescription = null,
                            tint = ChalkBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.archive_matchup), color = ChalkBlue)
                    }
                    Text(
                        stringResource(R.string.archive_matchup_hint),
                        color = OnSurfaceMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(start = 12.dp, bottom = 4.dp)
                    )
                    TextButton(onClick = { confirmDelete = true }) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.delete_matchup), color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    Text(
                        pluralText(R.plurals.delete_matchup_confirm, matchup.history.size, matchup.history.size),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_keep), color = OnSurfaceMuted) }
                        Button(
                            onClick = onDelete,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            )
                        ) { Text(stringResource(R.string.action_delete), fontWeight = FontWeight.Bold) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = save) { Text(stringResource(R.string.action_save), color = Brass, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = OnSurfaceMuted) }
        }
    )
}

/** Optional team name plus zero or more player name fields. */
@Composable
fun TeamInputSection(
    teamName: String,
    onTeamNameChange: (String) -> Unit,
    players: SnapshotStateList<String>,
    knownPlayers: List<String>,
    last: Boolean = false,
    canSubmit: Boolean = false,
    onSubmit: () -> Unit = {}
) {
    Column {
        OutlinedTextField(
            value = teamName,
            onValueChange = onTeamNameChange,
            label = { Text(stringResource(R.string.team_name_optional)) },
            singleLine = true,
            keyboardOptions = nameKeyboard(last && players.isEmpty()),
            keyboardActions = nameKeyboardActions(canSubmit, onSubmit),
            // Enter on a hardware keyboard saves the form, as its Add / Save button does.
            modifier = Modifier
                .fillMaxWidth()
                .submitOnEnter(canSubmit = canSubmit, onSubmit = onSubmit),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Brass, cursorColor = Brass)
        )

        Spacer(modifier = Modifier.height(8.dp))

        players.forEachIndexed { index, playerName ->
            PlayerInputRow(
                value = playerName,
                onValueChange = { players[index] = it },
                onRemove = { players.removeAt(index) },
                knownPlayers = knownPlayers,
                alreadyChosen = players.filterIndexed { i, _ -> i != index },
                last = last && index == players.lastIndex,
                canSubmit = canSubmit,
                onSubmit = onSubmit
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        TextButton(onClick = { players.add("") }) {
            Icon(Icons.Default.Add, contentDescription = null, tint = ChalkBlue, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(stringResource(R.string.add_player), color = ChalkBlue)
        }
    }
}

/** A single player name field with a remove button and inline autocomplete chips. */
@Composable
fun PlayerInputRow(
    value: String,
    onValueChange: (String) -> Unit,
    onRemove: () -> Unit,
    knownPlayers: List<String>,
    alreadyChosen: List<String>,
    last: Boolean = false,
    canSubmit: Boolean = false,
    onSubmit: () -> Unit = {}
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = { Text(stringResource(R.string.player_name)) },
                singleLine = true,
                keyboardOptions = nameKeyboard(last),
                keyboardActions = nameKeyboardActions(canSubmit, onSubmit),
                modifier = Modifier
                    .weight(1f)
                    .submitOnEnter(canSubmit = canSubmit, onSubmit = onSubmit),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Brass, cursorColor = Brass)
            )
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.remove_player), tint = OnSurfaceMuted)
            }
        }

        val suggestions = remember(value, knownPlayers, alreadyChosen) {
            if (value.isBlank()) emptyList()
            else knownPlayers.filter { candidate ->
                candidate.contains(value, ignoreCase = true) &&
                    !candidate.equals(value, ignoreCase = true) &&
                    alreadyChosen.none { it.equals(candidate, ignoreCase = true) }
            }.take(5)
        }

        if (suggestions.isNotEmpty()) {
            FlowRow(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, start = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                suggestions.forEach { suggestion ->
                    SuggestionChip(
                        onClick = { onValueChange(suggestion) },
                        label = { Text(suggestion, fontSize = 12.sp) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = FeltGreenDark,
                            labelColor = CueCream
                        ),
                        border = null
                    )
                }
            }
        }
    }
}

/**
 * Cumulative wins per team over the course of the matchup — one line per team,
 * in that team's color. Works for any number of teams.
 */
@Composable
fun CumulativeWinsChart(
    series: List<List<Int>>,
    colors: List<Color>,
    modifier: Modifier = Modifier
) {
    val maxWins = max(series.maxOfOrNull { s -> s.maxOrNull() ?: 0 } ?: 1, 1)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val pad = 8f
        val usableH = h - pad * 2
        val pointCount = series.firstOrNull()?.size ?: 0
        if (pointCount < 2) return@Canvas
        val stepX = w / (pointCount - 1)

        drawLine(
            color = OnSurfaceMuted.copy(alpha = 0.25f),
            start = Offset(0f, h - pad),
            end = Offset(w, h - pad),
            strokeWidth = 1.dp.toPx()
        )

        series.forEachIndexed { teamIdx, values ->
            val path = Path()
            values.forEachIndexed { i, v ->
                val x = i * stepX
                val y = h - pad - (v.toFloat() / maxWins) * usableH
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = colors.getOrElse(teamIdx) { BrassGold },
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            val lastX = (values.size - 1) * stepX
            val lastY = h - pad - (values.last().toFloat() / maxWins) * usableH
            drawCircle(
                color = colors.getOrElse(teamIdx) { BrassGold },
                radius = 4.dp.toPx(),
                center = Offset(lastX, lastY)
            )
        }
    }
}

/**
 * Head-to-head momentum: the running win differential (team 1 minus team 2).
 * Rises when the first team is on top, dips when the second is.
 */
@Composable
fun MomentumLineChart(
    history: List<GameResult>,
    diffs: List<Int>,
    colorA: Color,
    colorB: Color,
    modifier: Modifier = Modifier
) {
    val maxAbs = (diffs.maxOfOrNull { abs(it) } ?: 1).coerceAtLeast(1)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val topPad = 10f
        val usableH = h - topPad * 2
        val midY = h / 2f
        val stepX = if (diffs.size > 1) w / (diffs.size - 1) else w

        drawLine(
            color = OnSurfaceMuted.copy(alpha = 0.25f),
            start = Offset(0f, midY),
            end = Offset(w, midY),
            strokeWidth = 1.dp.toPx()
        )

        val points = diffs.mapIndexed { i, d ->
            Offset(i * stepX, midY - (d.toFloat() / maxAbs) * (usableH / 2f))
        }

        val path = Path().apply {
            points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
        }
        drawPath(
            path = path,
            color = Brass,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // A dot per game in the winner's colour while they have room; with hundreds of
        // games they'd melt into a blob, so then only the latest game gets one.
        val showAll = chartShowsEveryDot(points.size, w, 12.dp.toPx())
        points.forEachIndexed { i, p ->
            if (showAll || i == points.lastIndex) {
                drawCircle(
                    color = if (history[i].winnerTeam == 1) colorA else colorB,
                    radius = 4.5.dp.toPx(),
                    center = p
                )
            }
        }
    }
}

/**
 * History's "The break" section: how often the breaker wins in these games,
 * a meter against an even share (50% head-to-head), whether breaking pays off,
 * and each team's record on its own break and everyone else's. TalkBack reads
 * the whole section as one summary.
 */
@Composable
fun BreakStatsSection(matchup: Matchup, colors: List<Color>, scope: String?) {
    val stats = matchup.breakStats()
    val spoken = matchup.breakStatsDescription(stats, scope)
    Spacer(modifier = Modifier.height(16.dp))
    Text(
        stringResource(R.string.the_break),
        style = MaterialTheme.typography.labelMedium,
        color = OnSurfaceMuted,
        modifier = Modifier.semantics { heading() }
    )
    Spacer(modifier = Modifier.height(6.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = spoken }
    ) {
        stats.headline()?.let { headline ->
            Text(headline, color = CueCream, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            stats.verdict()?.let { verdict ->
                Text(verdict, color = Brass, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(modifier = Modifier.height(6.dp))
            // The breaker's win rate, with a tick where an even share would be.
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(OnSurfaceMuted.copy(alpha = 0.2f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(stats.breakerPercent / 100f)
                        .background(Brass)
                )
                Box(
                    modifier = Modifier
                        .offset(x = maxWidth * (stats.evenPercent / 100f) - 1.dp)
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(CueCream.copy(alpha = 0.85f))
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            stats.teams.forEach { record ->
                val line = matchup.breakRecordLabel(record) ?: return@forEach
                Row(
                    modifier = Modifier.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(colors.getOrElse(record.team - 1) { BrassGold })
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(matchup.teamName(record.team), color = CueCream, fontSize = 13.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(line, color = OnSurfaceMuted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                }
            }
        }
        stats.coverageNote()?.let { note ->
            Spacer(modifier = Modifier.height(4.dp))
            Text(note, color = OnSurfaceMuted, fontSize = 11.sp)
        }
    }
}

/** How games were won, for the ones that say so: each team's break and runs, table runs and so on. Nothing until one does. */
@Composable
private fun HowWonSection(matchup: Matchup, colors: List<Color>) {
    val byTeam = matchup.howWonByTeam()
    if (byTeam.all { it.isEmpty() }) return
    Spacer(modifier = Modifier.height(16.dp))
    Text(
        stringResource(R.string.how_games_were_won),
        style = MaterialTheme.typography.labelMedium,
        color = OnSurfaceMuted,
        modifier = Modifier.semantics { heading() }
    )
    Spacer(modifier = Modifier.height(4.dp))
    byTeam.forEachIndexed { i, counts ->
        val line = howWonLabel(counts) ?: return@forEachIndexed
        Row(
            modifier = Modifier.padding(vertical = 2.dp).semantics(mergeDescendants = true) { },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colors.getOrElse(i) { BrassGold })
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(matchup.teamName(i + 1), color = CueCream, fontSize = 13.sp)
            Spacer(modifier = Modifier.width(8.dp))
            Text(line, color = OnSurfaceMuted, fontSize = 12.sp, modifier = Modifier.weight(1f))
        }
    }
    matchup.howWonNote()?.let { note ->
        Spacer(modifier = Modifier.height(4.dp))
        Text(note, color = OnSurfaceMuted, fontSize = 11.sp)
    }
}

/**
 * A matchup's History: score summary, win share, chart, the break, recent form
 * and every game. Chips at the top narrow it all to [period] (this month or this year);
 * fixing or deleting a game still works on the full history.
 */
@Composable
fun HistoryDialog(
    matchup: Matchup,
    period: Period,
    onPeriodChange: (Period) -> Unit,
    now: Long,
    zone: ZoneId,
    onFixResult: (GameResult, Int, Int?, HowWon?) -> Unit,
    onDeleteResult: (GameResult) -> Unit,
    onDismiss: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }
    // The game being fixed, by when it was played, so the dialog survives turning the phone.
    var editingAt by rememberSaveable { mutableStateOf<Long?>(null) }
    val editing = editingAt?.let { at -> matchup.history.firstOrNull { it.timestamp == at } }
    // How many games Full history lists; more come a page at a time. Back to one page when the period changes.
    var fullHistoryShown by rememberSaveable(period) { mutableStateOf(FULL_HISTORY_PAGE) }
    val colors = matchup.teamColors()
    // Everything below is built from the games in the chosen period.
    val shown = matchup.inPeriod(period, now, zone)
    val scope = period.scopeOrNull(now, zone)
    val wins = (1..shown.teamCount).map { shown.winsFor(it) }
    val percents = shown.winPercentages()
    val bestStreaks = (1..shown.teamCount).map { shown.longestStreakFor(it) }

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
                Text(matchup.teams.joinToString(" vs ") { it.displayName() }, fontSize = 17.sp, modifier = Modifier.semantics { heading() })
                if (matchup.history.isNotEmpty()) {
                    // Announced when a chip changes the period: "December 2026 · 5 of 40 games".
                    Text(
                        matchup.historyScopeLabel(period, now, zone),
                        color = OnSurfaceMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 470.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (matchup.history.isNotEmpty()) {
                    PeriodChips(selected = period, onSelect = onPeriodChange)
                    Spacer(modifier = Modifier.height(10.dp))
                }
                if (shown.history.isEmpty()) {
                    Text(matchup.historyEmptyMessage(period, now, zone), color = OnSurfaceMuted)
                } else {
                    // Per-team score summary.
                    matchup.teams.forEachIndexed { i, team ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(colors[i])
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(team.displayName(), color = CueCream, fontSize = 14.sp)
                                if (bestStreaks[i] >= 2) {
                                    Text(
                                        pluralText(R.plurals.best_streak, bestStreaks[i], bestStreaks[i]),
                                        color = OnSurfaceMuted,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            Text(
                                "${wins[i]}  ·  ${percents[i]}%",
                                color = readableText(colors[i]),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Weighted win-share bar.
                    val winShareText = shown.winShareDescription(scope)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .clearAndSetSemantics { contentDescription = winShareText }
                    ) {
                        wins.forEachIndexed { i, w ->
                            Box(
                                modifier = Modifier
                                    .weight(w.toFloat().coerceAtLeast(0.001f))
                                    .fillMaxHeight()
                                    .background(colors[i])
                            )
                        }
                    }

                    if (shown.history.size >= 2) {
                        Spacer(modifier = Modifier.height(18.dp))
                        Text(
                            stringResource(if (matchup.isHeadToHead) R.string.momentum else R.string.cumulative_wins),
                            style = MaterialTheme.typography.labelMedium,
                            color = OnSurfaceMuted,
                            modifier = Modifier.semantics { heading() }
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        // The charts are pure drawing, so give TalkBack a spoken summary of each.
                        if (matchup.isHeadToHead) {
                            val momentumText = shown.momentumDescription(scope)
                            MomentumLineChart(
                                history = shown.history,
                                diffs = shown.momentum(),
                                colorA = colors[0],
                                colorB = colors[1],
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(90.dp)
                                    .clearAndSetSemantics { contentDescription = momentumText }
                            )
                        } else {
                            val cumulativeText = shown.cumulativeWinsDescription(scope)
                            CumulativeWinsChart(
                                series = shown.cumulativeWins(),
                                colors = colors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp)
                                    .clearAndSetSemantics { contentDescription = cumulativeText }
                            )
                        }
                    }

                    BreakStatsSection(matchup = shown, colors = colors, scope = scope)
                    HowWonSection(matchup = shown, colors = colors)

                    // Races are worked out on the full history, then kept if they began in the period.
                    val races = matchup.racesSince(period.start(now, zone))
                    if (races.isNotEmpty()) {
                        RacesSection(matchup = matchup, states = races, colors = colors, scope = scope, zone = zone)
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        stringResource(R.string.recent_form),
                        style = MaterialTheme.typography.labelMedium,
                        color = OnSurfaceMuted,
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    // TalkBack reads the whole strip as one sentence instead of a run of bare letters.
                    val formText = shown.recentFormDescription(12, scope)
                    val badges = matchup.formBadges()
                    FlowRow(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clearAndSetSemantics { contentDescription = formText },
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        shown.history.takeLast(12).forEach { result ->
                            val c = colors.getOrElse(result.winnerTeam - 1) { BrassGold }
                            val initial = badges.getOrElse(result.winnerTeam - 1) { "?" }
                            Box(
                                modifier = Modifier
                                    .size(badgeSize(26))
                                    .clip(CircleShape)
                                    .background(c),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = initial,
                                    fontSize = if (initial.length > 1) 10.sp else 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = contrastingTextColor(c)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        stringResource(R.string.full_history),
                        style = MaterialTheme.typography.labelMedium,
                        color = OnSurfaceMuted,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        stringResource(R.string.full_history_hint),
                        color = OnSurfaceMuted,
                        fontSize = 11.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))

                    val (listed, older) = shown.fullHistoryPage(fullHistoryShown)
                    listed.forEach { result ->
                        val c = colors.getOrElse(result.winnerTeam - 1) { BrassGold }
                        // Every game the same height: long team names end in "…" (TalkBack still reads it all).
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .rowHeight(RowSpecs.FULL_HISTORY)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClickLabel = stringResource(R.string.fix_or_delete)) { editingAt = result.timestamp }
                                .padding(vertical = 4.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(c)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                stringResource(R.string.history_line_won, formatter.format(Date(result.timestamp)), matchup.teamName(result.winnerTeam)) +
                                    (result.pointsLine()?.let { " · $it" } ?: "") +
                                    (matchup.howLine(result)?.let { " · $it" } ?: "") +
                                    (result.breakerTeam?.let { stringResource(R.string.history_line_broke, matchup.teamName(it)) } ?: ""),
                                fontSize = 13.sp,
                                lineHeight = LineSp.BODY.sp,
                                color = CueCream,
                                maxLines = lines(1),
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = null,
                                tint = OnSurfaceMuted.copy(alpha = 0.6f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (older > 0) {
                        val more = minOf(older, FULL_HISTORY_PAGE)
                        TextButton(
                            onClick = { fullHistoryShown += FULL_HISTORY_PAGE },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                pluralText(R.plurals.full_history_show_more, older, more, older),
                                color = ChalkBlue,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close), color = Brass, fontWeight = FontWeight.Bold) }
        }
    )

    // Only offer to edit a game that's still in the (live) history.
    editing?.takeIf { matchup.gameNumberOf(it) != null }?.let { result ->
        EditResultDialog(
            matchup = matchup,
            result = result,
            dateText = formatter.format(Date(result.timestamp)),
            onSave = { winner, breaker, how ->
                onFixResult(result, winner, breaker, how)
                editingAt = null
            },
            onDelete = {
                onDeleteResult(result)
                editingAt = null
            },
            onDismiss = { editingAt = null }
        )
    }
}

/**
 * Fix a past game: pick who really won, or delete the game. Opened by tapping a
 * row in History's "Full history", so a mis-tap can be corrected long after the
 * Undo bar has gone.
 */
@Composable
fun EditResultDialog(
    matchup: Matchup,
    result: GameResult,
    dateText: String,
    onSave: (winner: Int, breaker: Int?, how: HowWon?) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = matchup.teamColors()
    var selected by rememberSaveable(result) { mutableStateOf(result.winnerTeam) }
    var breaker by rememberSaveable(result) { mutableStateOf(result.breakerTeam) }
    var how by rememberSaveable(result) { mutableStateOf(result.how) }
    val howChoices = HowWon.choices(selected, breaker)
    var confirmDelete by rememberSaveable(result) { mutableStateOf(false) }
    val gameNumber = matchup.gameNumberOf(result) ?: return

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.closeOnEscape(onClose = onDismiss),
        containerColor = SurfaceVariant,
        tonalElevation = DialogTint,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        title = {
            DialogTitleColumn {
                Text(stringResource(R.string.game_n_of_m, gameNumber, matchup.history.size), fontSize = 18.sp, modifier = Modifier.semantics { heading() })
                Text(dateText, color = OnSurfaceMuted, fontSize = 13.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    stringResource(R.string.who_won),
                    style = MaterialTheme.typography.labelMedium,
                    color = OnSurfaceMuted,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(modifier = Modifier.height(4.dp))
                matchup.teams.forEachIndexed { i, team ->
                    val teamNumber = i + 1
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .selectable(
                                selected = selected == teamNumber,
                                role = Role.RadioButton,
                                onClick = { selected = teamNumber }
                            )
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected == teamNumber,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(selectedColor = Brass, unselectedColor = OnSurfaceMuted)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(colors[i])
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(team.displayName(), color = CueCream, fontSize = 15.sp)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    stringResource(R.string.who_broke),
                    style = MaterialTheme.typography.labelMedium,
                    color = OnSurfaceMuted,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(modifier = Modifier.height(4.dp))
                // Each team, plus "Not sure" for a game nobody remembers (or played before it was saved).
                val breakerChoices: List<Int?> = matchup.teams.indices.map { it + 1 } + listOf(null)
                Column(modifier = Modifier.selectableGroup()) {
                    breakerChoices.forEach { choice ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .selectable(
                                    selected = breaker == choice,
                                    role = Role.RadioButton,
                                    onClick = { breaker = choice }
                                )
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = breaker == choice,
                                onClick = null,
                                colors = RadioButtonDefaults.colors(selectedColor = Brass, unselectedColor = OnSurfaceMuted)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            if (choice != null) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(colors[choice - 1])
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(matchup.teamName(choice), color = CueCream, fontSize = 15.sp)
                            } else {
                                Text(stringResource(R.string.not_sure), color = OnSurfaceMuted, fontSize = 15.sp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    stringResource(R.string.how_was_it_won),
                    style = MaterialTheme.typography.labelMedium,
                    color = OnSurfaceMuted,
                    modifier = Modifier.semantics { heading() }
                )
                // Only what fits who won and who broke; tapping the picked one clears it.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    howChoices.forEach { choice ->
                        FilterChip(
                            selected = how == choice,
                            onClick = { how = if (how == choice) null else choice },
                            label = { Text(choice.chip) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Brass,
                                selectedLabelColor = OnBrass,
                                labelColor = CueCream
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = OnSurfaceMuted.copy(alpha = 0.2f))
                Spacer(modifier = Modifier.height(8.dp))

                if (!confirmDelete) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.delete_this_game), color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    Text(
                        stringResource(R.string.delete_game_confirm, gameNumber, matchup.teamName(result.winnerTeam)),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_keep), color = OnSurfaceMuted) }
                        Button(
                            onClick = onDelete,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            )
                        ) { Text(stringResource(R.string.action_delete), fontWeight = FontWeight.Bold) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val fits = how?.takeIf { it in howChoices }
                    if (selected == result.winnerTeam && breaker == result.breakerTeam && fits == result.how) onDismiss()
                    else onSave(selected, breaker, fits)
                },
                enabled = !confirmDelete
            ) { Text(stringResource(R.string.action_save), color = if (confirmDelete) OnSurfaceMuted else Brass, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = OnSurfaceMuted) }
        }
    )
}

/** Medal tint for the top three places; null for everyone else. */
internal fun medalColor(rank: Int?): Color? = when (rank) {
    1 -> Brass
    2 -> MedalSilver
    3 -> MedalBronze
    else -> null
}

/**
 * Every player's record in [matchups], most wins first: all time, this month or
 * year, or just this session's games. Tap a player for their head-to-head card.
 * With [onPeriodChange] set, chips at the top switch between the [Period]s.
 */
@Composable
fun LeaderboardDialog(
    scopeLabel: String,
    standings: List<PlayerStanding>,
    matchups: List<Matchup>,
    emptyMessage: String = stringResource(R.string.leaderboard_empty),
    period: Period? = null,
    onPeriodChange: ((Period) -> Unit)? = null,
    shareText: String? = null,
    ratings: RatingBoard? = null,
    tournaments: TournamentScope = TournamentScope.EMPTY,
    renaming: PlayerRenaming? = null,
    badges: BadgeBook? = null,
    gameNights: List<GameNight> = emptyList(),
    onOpenYearReview: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    // Most wins (the default) or by skill rating.
    var byRating by rememberSaveable { mutableStateOf(false) }
    val ratingBoard = ratings?.takeIf { byRating }
    val rows = ratingBoard?.sortByRating(standings) ?: standings
    val ranks = ratingBoard?.ratingRanks(rows) ?: leaderboardRanks(standings)
    val context = LocalContext.current
    val anyGames = standings.any { it.games > 0 }
    var profileOf by rememberSaveable { mutableStateOf<String?>(null) }
    // The opponent whose rivalry with [profileOf] is open, from their player card.
    var rivalOf by rememberSaveable { mutableStateOf<String?>(null) }
    // The player whose full achievements list is open from their card.
    var achievementsOf by rememberSaveable { mutableStateOf<String?>(null) }
    // The player being renamed from their card, and the rename just saved (for Undo).
    var renamingName by rememberSaveable { mutableStateOf<String?>(null) }
    var renamed by remember { mutableStateOf<RenameDone?>(null) }
    val copyClipLabel = stringResource(R.string.player_leaderboard)
    val copiedMessage = stringResource(R.string.copied)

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
                Text(stringResource(R.string.player_leaderboard), fontSize = 18.sp, modifier = Modifier.semantics { heading() })
                Text(scopeLabel, color = OnSurfaceMuted, fontSize = 13.sp)
            }
        },
        text = {
            // The chips scroll with the table (as in History), so at a large font size
            // the players get the room rather than the controls above them.
            Column(
                modifier = Modifier
                    .heightIn(max = 540.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                val periods = period != null && onPeriodChange != null
                val sorts = ratings != null && anyGames
                if (periods && sorts && dialogWidthOnSide() != null) {
                    // On its side: both rows of chips beside each other, the height is for the players.
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1.15f)) { PeriodChips(selected = period, onSelect = onPeriodChange) }
                        Box(Modifier.weight(1f)) { LeaderboardSortChips(byRating = byRating, onSelect = { byRating = it }) }
                    }
                } else {
                    if (periods) {
                        PeriodChips(selected = period, onSelect = onPeriodChange)
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    if (sorts) {
                        LeaderboardSortChips(byRating = byRating, onSelect = { byRating = it })
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
                if (!anyGames) {
                    Text(emptyMessage, color = OnSurfaceMuted)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (onOpenYearReview != null) {
                            // This year's leaderboard leads into the year in review.
                            TextButton(
                                onClick = onOpenYearReview,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Star, contentDescription = null, tint = BrassLight, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.year_in_review_open), color = BrassLight, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Text(
                            if (ratingBoard != null) stringResource(R.string.rating_explainer, START_RATING, RATING_SETTLED_GAMES)
                            else stringResource(R.string.leaderboard_tap_hint),
                            color = OnSurfaceMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                        // One row height for the whole table: room for the most detail lines any player has.
                        val detailLines = leaderboardDetailLines(
                            rows.map { s -> s.leaderboardDetailCount(hasRating = ratings != null, tournamentsEntered = tournaments.tally(s.name).entered) }
                        )
                        rows.forEachIndexed { i, s ->
                            LeaderboardRow(
                                standing = s,
                                rank = ranks[i],
                                ratings = ratings,
                                byRating = ratingBoard != null,
                                tournaments = tournaments.tally(s.name),
                                detailLines = detailLines,
                                // Long-press copies the row: "1. Ann · 12–8 · 60%".
                                onCopy = { context.copyToClipboard(copyClipLabel, s.copyLine(ranks[i]), copiedMessage) },
                                onSelect = { profileOf = s.name }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close), color = Brass, fontWeight = FontWeight.Bold) }
        },
        // Share the standings as text, e.g. to the group chat after a night's play,
        // or Copy the same text to paste anywhere.
        dismissButton = if (shareText != null && anyGames) {
            {
                val shareTitle = stringResource(R.string.share_standings_title)
                val shareDescription = stringResource(R.string.share_standings_description)
                val copyDescription = stringResource(R.string.copy_standings_description)
                FlowRow {
                    TextButton(
                        onClick = { context.copyToClipboard(copyClipLabel, shareText, copiedMessage) },
                        modifier = Modifier.semantics { contentDescription = copyDescription }
                    ) {
                        Icon(CopyIcon, contentDescription = null, tint = ChalkBlue, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_copy), color = ChalkBlue)
                    }
                    TextButton(
                        onClick = { context.openShareSheet(shareText, shareTitle) },
                        modifier = Modifier.semantics { contentDescription = shareDescription }
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = ChalkBlue, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_share), color = ChalkBlue)
                    }
                }
            }
        } else null
    )

    // Built once per player (and again when a game is saved), not on every redraw:
    // "MVP of the night" goes through every night ever played.
    val profile = remember(matchups, profileOf) { profileOf?.let { name -> playerProfile(matchups, name) } }
    val mvp = remember(matchups, profile?.name, gameNights) { profile?.let { mvpHighlight(matchups, it.name, System.currentTimeMillis(), gameNights) } }
    profile?.let { profile ->
        PlayerProfileDialog(
            profile = profile,
            scopeLabel = scopeLabel,
            mvp = mvp,
            rating = ratings?.highlight(profile.name),
            tournaments = tournaments.tally(profile.name),
            achievements = badges?.of(profile.name),
            onOpenAchievements = { achievementsOf = profile.name },
            onOpenRival = { opponent -> rivalOf = opponent },
            onRename = renaming?.let { { renamingName = profile.name } },
            renamed = renamed?.takeIf { playerKey(it.plan.to) == playerKey(profile.name) },
            onUndoRename = renaming?.let { r ->
                {
                    renamed?.let { done ->
                        r.undo(done)
                        profileOf = done.plan.from
                    }
                    renamed = null
                }
            },
            onDismiss = { profileOf = null; rivalOf = null; achievementsOf = null; renamed = null }
        )
    }

    // A player's full achievements open on top of their card; Back returns to the card.
    val achievementsName = achievementsOf
    if (badges != null && profileOf != null && achievementsName != null) {
        PlayerAchievementsDialog(
            badges = badges.of(achievementsName),
            zone = remember { ZoneId.systemDefault() },
            onDismiss = { achievementsOf = null }
        )
    }

    // Rename the player on the open card everywhere; the card follows the new name.
    val renameFrom = renamingName
    if (renaming != null && renameFrom != null) {
        RenamePlayerDialog(
            from = renameFrom,
            allMatchups = renaming.allMatchups,
            onRename = { to ->
                renaming.rename(renameFrom, to)?.let { done ->
                    renamed = done
                    rivalOf = null
                    profileOf = done.plan.to
                }
                renamingName = null
            },
            onDismiss = { renamingName = null }
        )
    }

    // A rivalry opens on top of the player card; Back returns to the card.
    val rivalPlayer = profileOf
    val rivalOpponent = rivalOf
    val rivalry = remember(matchups, rivalPlayer, rivalOpponent) {
        if (rivalPlayer != null && rivalOpponent != null) pairRivalry(matchups, rivalPlayer, rivalOpponent) else null
    }
    if (rivalPlayer != null && rivalOpponent != null) {
        rivalry?.let { rivalry ->
            RivalryDialog(
                rivalry = rivalry,
                zone = remember { ZoneId.systemDefault() },
                odds = ratings?.tracks?.oddsLine(rivalPlayer, rivalOpponent),
                tournamentMeetings = tournaments.meetings(rivalry.a, rivalry.b),
                onDismiss = { rivalOf = null }
            )
        }
    }
}

/**
 * All time / This month / This year. TalkBack reads each chip's selected state,
 * and the row is one selectable group.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeriodChips(selected: Period, onSelect: (Period) -> Unit) {
    FlowRow(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Period.values().forEach { p ->
            val isSelected = p == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(p) },
                label = { Text(p.label, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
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

/**
 * Most wins / Rating: how the leaderboard is ordered. One selectable group, so
 * TalkBack reads which one is on.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaderboardSortChips(byRating: Boolean, onSelect: (Boolean) -> Unit) {
    FlowRow(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(stringResource(R.string.sort_by), color = OnSurfaceMuted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterVertically))
        listOf(false to R.string.sort_most_wins, true to R.string.sort_rating).forEach { (rating, label) ->
            val isSelected = rating == byRating
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(rating) },
                label = { Text(stringResource(label), fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = Color.Transparent,
                    labelColor = OnSurfaceMuted,
                    selectedContainerColor = ChalkBlue,
                    selectedLabelColor = contrastingTextColor(ChalkBlue)
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = OnSurfaceMuted.copy(alpha = 0.4f),
                    selectedBorderColor = ChalkBlue
                )
            )
        }
    }
}

/**
 * One player on the leaderboard: place, name, win rate (or rating when sorted
 * by it), record, races and, with [ratings], their rating line. Every row of a
 * leaderboard is the same height ([RowSpecs.leaderboard] with the list's
 * [detailLines]): each line is one line with an ellipsis, a player with fewer
 * lines gets blank space, and the win-rate bar sits on the row's bottom edge.
 * A long-press copies the row ([onCopy]), with a "Copy" action for TalkBack.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LeaderboardRow(
    standing: PlayerStanding,
    rank: Int?,
    ratings: RatingBoard? = null,
    byRating: Boolean = false,
    tournaments: TournamentTally? = null,
    detailLines: Int = 3,
    onCopy: (() -> Unit)? = null,
    onSelect: () -> Unit
) {
    val ratingLine = ratings?.takeIf { standing.games > 0 }?.rowLabel(standing.name)
    // "Tournaments won 2 of 3 · runner-up 1", once they've played in a finished one.
    val tournamentLine = tournaments?.takeIf { it.entered > 0 }?.let { t ->
        if (t.runnerUp > 0) stringResource(R.string.leaderboard_tournaments_runner_up, t.won, t.entered, t.runnerUp)
        else stringResource(R.string.leaderboard_tournaments, t.won, t.entered)
    }
    val tournamentSpoken = tournaments?.takeIf { it.entered > 0 }?.let { t ->
        if (t.runnerUp > 0) stringResource(R.string.leaderboard_tournaments_runner_up_spoken, t.won, t.entered, t.runnerUp)
        else stringResource(R.string.leaderboard_tournaments_spoken, t.won, t.entered)
    }
    val spoken = standing.spokenSummary(rank) +
        (ratings?.takeIf { standing.games > 0 }?.let { ", " + it.spokenRow(standing.name) } ?: "") +
        (tournamentSpoken?.let { ", $it" } ?: "")
    val selectLabel = stringResource(R.string.show_head_to_head)
    val copyLabel = stringResource(R.string.action_copy)
    val medal = medalColor(rank)
    // Rating, races and tournaments, in that order; the list's other rows may have more.
    val details = listOfNotNull(
        ratingLine?.let { it to ChalkBlue },
        standing.raceLabel()?.let { it to BrassLight },
        tournamentLine?.let { it to BrassLight }
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .rowHeight(RowSpecs.leaderboard(maxOf(detailLines, details.size)))
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(onClick = onSelect, onLongClick = onCopy)
            .clearAndSetSemantics {
                contentDescription = spoken
                role = Role.Button
                onClick(label = selectLabel) { onSelect(); true }
                if (onCopy != null) onLongClick(label = copyLabel) { onCopy(); true }
            }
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
                rank?.toString() ?: "–",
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
                    standing.name,
                    color = CueCream,
                    fontSize = 15.sp,
                    lineHeight = LineSp.NAME.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = lines(1),
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (standing.games > 0) {
                    Text(
                        if (byRating && ratings != null) "${ratings.trackFor(standing.name).rating}" else "${standing.winPercent}%",
                        color = medal ?: OnSurfaceMuted,
                        fontSize = 14.sp,
                        lineHeight = LineSp.NAME.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
            RowLine(standing.recordLabel(), OnSurfaceMuted)
            details.forEach { (line, color) ->
                RowLine(line, color, bold = color == BrassLight)
            }
            // The bar sits at the bottom whatever the lines above it.
            Spacer(modifier = Modifier.weight(1f))
            if (standing.games > 0) {
                // Win-rate bar: filled share is wins out of games played.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(OnSurfaceMuted.copy(alpha = 0.18f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(standing.wins.toFloat() / standing.games)
                            .fillMaxHeight()
                            .background(medal ?: FeltGreenLight)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = OnSurfaceMuted.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp)
        )
    }
}

/** One 12sp detail line of a fixed-height row: one line, cut off with "…" if it's long (on a [Tight] screen it wraps). */
@Composable
fun RowLine(text: String, color: Color, bold: Boolean = false, fontSize: Float = 12f, lineHeight: Float = LineSp.DETAIL) {
    Text(
        text,
        color = color,
        fontSize = fontSize.sp,
        lineHeight = lineHeight.sp,
        fontWeight = if (bold) FontWeight.SemiBold else null,
        maxLines = lines(1),
        overflow = TextOverflow.Ellipsis
    )
}


/**
 * The "tonight" card at the top of the home screen: how many games this sitting,
 * who's leading, and everyone's won–lost. Tapping it opens the leaderboard for
 * just these games.
 */
@Composable
fun SessionCard(session: Session, zone: ZoneId, onOpen: () -> Unit, onGameNight: (() -> Unit)? = null) {
    val spoken = session.spokenSummary(zone)
    val openLabel = stringResource(R.string.open_session_leaderboard)
    val gameNightLabel = stringResource(R.string.game_night_start_from_tonight)
    val topWins = session.standings.maxOfOrNull { it.wins } ?: 0
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpen)
            .clearAndSetSemantics {
                contentDescription = spoken
                role = Role.Button
                onClick(label = openLabel) { onOpen(); true }
                // The Game night button below, for TalkBack (the card reads as one button).
                if (onGameNight != null) customActions = listOf(CustomAccessibilityAction(gameNightLabel) { onGameNight(); true })
            },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = FeltGreenDark),
        border = BorderStroke(1.dp, Brass.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = if (onGameNight != null) 4.dp else 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardHeading(
                    session.title(zone),
                    pluralText(R.plurals.games_count, session.games, session.games),
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Text(stringResource(R.string.standings), color = BrassLight, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = BrassLight,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(session.headline(), color = CueCream, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            session.raceLine()?.let { line ->
                Spacer(modifier = Modifier.height(2.dp))
                Text(line, color = BrassLight, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                session.standings.forEach { s ->
                    val leading = s.wins == topWins && topWins > 0
                    Text(
                        s.sessionChip(),
                        color = if (leading) OnBrass else CueCream,
                        fontSize = 13.sp,
                        fontWeight = if (leading) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (leading) Brass else SurfaceVariant)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
            // Make tonight a game night: its own screen with one-tap logging and a recap at the end.
            if (onGameNight != null) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onGameNight) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = BrassLight, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.game_night_from_tonight), color = BrassLight, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/** A small section heading inside a dialog, marked as a heading for TalkBack. */
@Composable
private fun DialogSectionHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = OnSurfaceMuted,
        modifier = Modifier
            .padding(top = 14.dp, bottom = 6.dp)
            .semantics { heading() }
    )
}

/**
 * One line of a player card: a name, a won–lost record, and a bar split into
 * wins (green), losses (red) and, in three-ways, games someone else won (grey).
 */
@Composable
private fun RecordRow(
    name: String,
    record: String,
    wins: Int,
    losses: Int,
    others: Int,
    spoken: String,
    onClick: (() -> Unit)? = null,
    clickLabel: String? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            // Every opponent and partner row the same height (48dp or more), tappable or not.
            .rowHeight(RowSpecs.PLAYER_RECORD)
            .then(
                // A tappable row is a button, with TalkBack's action named.
                if (onClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onClick)
                } else Modifier
            )
            .padding(vertical = 5.dp)
            .clearAndSetSemantics { contentDescription = spoken },
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                name,
                color = CueCream,
                fontSize = 15.sp,
                lineHeight = LineSp.NAME.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = lines(1),
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                record,
                color = OnSurfaceMuted,
                fontSize = 13.sp,
                lineHeight = LineSp.NAME.sp,
                fontWeight = FontWeight.Medium,
                maxLines = lines(1),
                overflow = TextOverflow.Ellipsis
            )
            if (onClick != null) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = OnSurfaceMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(OnSurfaceMuted.copy(alpha = 0.18f))
        ) {
            listOf(wins to WinGreen, losses to LossRed, others to OnSurfaceMuted.copy(alpha = 0.45f))
                .filter { it.first > 0 }
                .forEach { (n, c) -> Box(modifier = Modifier.weight(n.toFloat()).fillMaxHeight().background(c)) }
        }
    }
}

/**
 * One highlight on a player card ("Best run" / "6 in a row"). Good news gets a
 * brass edge; the rest (toughest opponent, cooling off) stay neutral. TalkBack
 * reads the whole tile as one sentence.
 */
@Composable
private fun HighlightTile(highlight: Highlight, modifier: Modifier = Modifier) {
    val accent = if (highlight.good) Brass else LossRed
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(FeltGreenDark)
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .clearAndSetSemantics { contentDescription = highlight.spoken }
    ) {
        // Two lines for the title and three for the value, so large text wraps rather than cutting words off.
        Text(highlight.title, color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            highlight.value,
            color = CueCream,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * A player's card, opened from the leaderboard: their current run, recent form,
 * record against each opponent, and how they do with each partner.
 */
@Composable
fun PlayerProfileDialog(
    profile: PlayerProfile,
    scopeLabel: String,
    mvp: Highlight? = null,
    rating: Highlight? = null,
    tournaments: TournamentTally? = null,
    achievements: PlayerBadges? = null,
    onOpenAchievements: (() -> Unit)? = null,
    onOpenRival: ((String) -> Unit)? = null,
    onRename: (() -> Unit)? = null,
    renamed: RenameDone? = null,
    onUndoRename: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val rivals = profile.rivals.filter { it.games > 0 }
    val partners = profile.partners.filter { it.games > 0 }
    val highlights = withTournamentHighlight(listOfNotNull(rating) + withMvpHighlight(profile.highlights(), mvp), tournaments)
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.wideDialog().closeOnEscape(onClose = onDismiss),
        properties = wideDialogProperties(),
        containerColor = SurfaceVariant,
        tonalElevation = DialogTint,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        title = {
            // The name and record can be selected and copied with a long-press.
            DialogTitleColumn { SelectionContainer { Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        profile.name,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false).semantics { heading() }
                    )
                    // Rename (or merge) this player in every matchup.
                    if (onRename != null) {
                        IconButton(onClick = onRename) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = stringResource(R.string.rename_player_description, profile.name),
                                tint = OnSurfaceMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                val pct = if (profile.games == 0) 0 else Math.round(profile.wins * 100.0 / profile.games).toInt()
                Text(
                    if (profile.games == 0) scopeLabel
                    else "${profile.wins}–${profile.losses} · $pct% · $scopeLabel",
                    color = OnSurfaceMuted,
                    fontSize = 13.sp
                )
            } } }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (renamed != null && onUndoRename != null) RenameDoneBanner(renamed, onUndo = onUndoRename)
                if (profile.games == 0) {
                    Text(stringResource(R.string.no_games_yet), color = OnSurfaceMuted)
                } else {
                    profile.runLabel()?.let { run ->
                        Text(
                            run,
                            color = if (profile.currentRun > 0) Brass else OnSurfaceMuted,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    }

                    DialogSectionHeading(stringResource(R.string.recent_form))
                    val formText = profile.recentFormDescription()
                    FlowRow(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clearAndSetSemantics { contentDescription = formText },
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        profile.recentForm.forEach { won ->
                            // Letters as well as colour, so W and L don't rely on colour alone.
                            Box(
                                modifier = Modifier
                                    .size(badgeSize(26))
                                    .clip(CircleShape)
                                    .background(if (won) WinGreen else Color.Transparent)
                                    .border(1.5.dp, if (won) WinGreen else LossRed, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    stringResource(if (won) R.string.form_win_letter else R.string.form_loss_letter),
                                    color = if (won) Cream else LossRed,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (highlights.isNotEmpty()) {
                        DialogSectionHeading(stringResource(R.string.highlights))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Two tiles a row, or one at a large font size so the words in them don't break.
                            val perRow = if (LocalDensity.current.fontScale >= STACK_FONT_SCALE) 1 else 2
                            highlights.chunked(perRow).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { h -> HighlightTile(h, Modifier.weight(1f)) }
                                    if (pair.size < perRow) Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    // Badges are for every game ever played, whatever period the card is showing.
                    if (achievements != null && onOpenAchievements != null) {
                        PlayerAchievementsSection(achievements, remember { ZoneId.systemDefault() }, onOpen = onOpenAchievements)
                    }

                    if (rivals.isNotEmpty()) {
                        DialogSectionHeading(stringResource(R.string.head_to_head))
                        if (onOpenRival != null) {
                            Text(
                                stringResource(R.string.rivalry_tap_hint),
                                color = OnSurfaceMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }
                        rivals.forEach { r ->
                            RecordRow(
                                name = stringResource(R.string.versus_name, r.opponent),
                                record = r.recordLabel(),
                                wins = r.wins,
                                losses = r.losses,
                                others = r.othersWon,
                                spoken = r.spokenSummary(),
                                onClick = onOpenRival?.let { open -> { open(r.opponent) } },
                                clickLabel = stringResource(R.string.open_rivalry_with, r.opponent)
                            )
                        }
                    }

                    if (partners.isNotEmpty()) {
                        DialogSectionHeading(stringResource(R.string.partners))
                        partners.forEach { p ->
                            RecordRow(
                                name = stringResource(R.string.with_name, p.partner),
                                record = p.recordLabel(),
                                wins = p.wins,
                                losses = p.losses,
                                others = 0,
                                spoken = p.spokenSummary()
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_back), color = Brass, fontWeight = FontWeight.Bold) }
        },
        // Copy the whole card as text: record, run, highlights, opponents and partners.
        dismissButton = {
            val copyDescription = stringResource(R.string.copy_player_card_description, profile.name)
            val copiedMessage = stringResource(R.string.copied)
            TextButton(
                onClick = {
                    val text = profile.copyText(
                        scopeLabel = scopeLabel,
                        highlights = highlights,
                        achievements = achievements?.countLabel(),
                        versus = { context.getString(R.string.versus_name, it) },
                        with = { context.getString(R.string.with_name, it) }
                    )
                    context.copyToClipboard(profile.name, text, copiedMessage)
                },
                modifier = Modifier.semantics { contentDescription = copyDescription }
            ) {
                Icon(CopyIcon, contentDescription = null, tint = ChalkBlue, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_copy), color = ChalkBlue)
            }
        }
    )
}
