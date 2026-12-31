package com.example.pooltracker

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One side of a finished race, for its picture. */
data class RacePictureSide(val name: String, val badge: String, val games: Int, val target: Int, val won: Boolean)

/** What a finished race's picture says. Worked out from the history like everything else; [drawRacePicture] draws it. */
data class RacePicture(
    /** "RACE TO 5", or "RACE TO 5/3" with the winner's number first. */
    val title: String,
    val winner: String,
    /** The winner's games first: "5–3". */
    val score: String,
    val date: String,
    val sides: List<RacePictureSide>,
    /** Who won each game of the race, in the order they were played (0 = the first side). */
    val games: List<Int>
)

/** The picture of [state], or null while it isn't over. */
fun Matchup.racePicture(state: RaceState, zone: ZoneId, locale: Locale = Locale.getDefault()): RacePicture? {
    val w = state.winner ?: return null
    val ended = state.endedAt ?: return null
    val badges = formBadges()
    val order = listOf(w) + (1..teamCount).filter { it != w }
    return RacePicture(
        title = "RACE TO ${state.lengthFrom(w)}",
        winner = teamName(w),
        score = order.joinToString("–") { "${state.scores[it - 1]}" },
        date = Instant.ofEpochMilli(ended).atZone(zone).format(DateTimeFormatter.ofPattern("d MMMM yyyy", locale)),
        sides = (1..teamCount).map { t -> RacePictureSide(teamName(t), badges[t - 1], state.scores[t - 1], state.targetFor(t), t == w) },
        games = history.filter { it.timestamp in state.race.startedAt..ended && it.winnerTeam in 1..teamCount }.map { it.winnerTeam - 1 }
    )
}

const val PICTURE_WIDTH = 1080
const val PICTURE_HEIGHT = 1350

/** How [count] balls fill [width] by [height]: how many in a row, and the room each has (its ball is a little smaller). */
fun ballGrid(count: Int, width: Float, height: Float, largest: Float = 96f): Pair<Int, Float> {
    if (count <= 0) return 1 to largest
    var cell = minOf(largest, sqrt(width * height / count))
    while (floor(width / cell) * floor(height / cell) < count) cell -= 1f
    return minOf(count, floor(width / cell).toInt()) to cell
}

private val PictureInk = Color(0xFF0B1511)
private val PicturePanel = Color(0xFF16241E)

/** The largest size up to [size] at which [text] is no wider than [width], but at least [least]. */
private fun Paint.fit(text: String, size: Float, width: Float, least: Float = 34f) {
    textSize = size
    val wide = measureText(text)
    if (wide > width) textSize = maxOf(least, size * width / wide)
}

/** [text], cut with "…" when it's still too wide. */
private fun Paint.cut(text: String, width: Float): String {
    if (measureText(text) <= width) return text
    var n = text.length
    while (n > 1 && measureText(text.take(n).trimEnd() + "…") > width) n--
    return text.take(n).trimEnd() + "…"
}

/** The race as a picture for the group chat, in the teams' [colors], the same whatever the phone's theme or text size. */
fun drawRacePicture(picture: RacePicture, colors: List<Color>): Bitmap {
    val bitmap = Bitmap.createBitmap(PICTURE_WIDTH, PICTURE_HEIGHT, Bitmap.Config.ARGB_8888)
    val c = Canvas(bitmap)
    val width = PICTURE_WIDTH.toFloat()
    val edge = 72f
    val room = width - 2 * edge
    val heavy = Typeface.create("sans-serif-black", Typeface.NORMAL)
    val bold = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    val winnerColor = colors.getOrElse(picture.sides.indexOfFirst { it.won }) { BrassGold }
    val onWinner = contrastingTextColor(winnerColor).toArgb()

    c.drawColor(PictureInk.toArgb())
    // The winner on their own colour.
    fill.color = winnerColor.toArgb()
    c.drawRoundRect(RectF(36f, 36f, width - 36f, 690f), 56f, 56f, fill)
    text.color = onWinner
    text.typeface = bold
    text.letterSpacing = 0.12f
    text.fit(picture.title, 42f, room - 40f)
    c.drawText(picture.title, width / 2, 128f, text)
    text.letterSpacing = 0f
    text.typeface = heavy
    text.fit(picture.winner, 132f, room - 40f, least = 56f)
    c.drawText(text.cut(picture.winner, room - 40f), width / 2, 268f, text)
    text.typeface = bold
    text.textSize = 44f
    c.drawText("won", width / 2, 336f, text)
    text.typeface = heavy
    text.fit(picture.score, 300f, room - 40f)
    c.drawText(picture.score, width / 2, 500f + text.textSize * 0.36f, text)

    // Every side's games, as far along its bar as it got.
    val sidesTop = 726f
    val sidesRoom = 270f
    // Up to three in a list with their bars; more go two by two, without.
    val columns = if (picture.sides.size > 3) 2 else 1
    val row = minOf(110f, sidesRoom / ceil(picture.sides.size / columns.toFloat()))
    val wide = (width - 72f) / columns
    picture.sides.forEachIndexed { i, side ->
        val top = sidesTop + i / columns * row
        val start = 36f + i % columns * wide
        val box = RectF(start, top, start + wide - (if (i % columns < columns - 1) 8f else 0f), top + row - 8f)
        val color = colors.getOrElse(i) { BrassGold }
        fill.color = PicturePanel.toArgb()
        c.drawRoundRect(box, 22f, 22f, fill)
        val size = minOf(46f, row * 0.5f)
        val middle = box.centerY() + size * 0.35f
        fill.color = color.toArgb()
        c.drawCircle(start + 50f, box.centerY(), size * 0.36f, fill)
        text.color = Cream.toArgb()
        text.typeface = bold
        val nameRoom = if (columns == 1) 390f else wide - 180f
        text.fit(side.name, size, nameRoom, least = 28f)
        text.textAlign = Paint.Align.LEFT
        c.drawText(text.cut(side.name, nameRoom), start + 84f, middle, text)
        text.textSize = size
        text.textAlign = Paint.Align.RIGHT
        c.drawText("${side.games}", box.right - 36f, middle, text)
        if (columns > 1) return@forEachIndexed
        val from = 540f
        val to = width - edge - 90f
        val half = minOf(14f, row * 0.16f)
        fill.color = PictureInk.toArgb()
        c.drawRoundRect(RectF(from, box.centerY() - half, to, box.centerY() + half), half, half, fill)
        if (side.games > 0) {
            fill.color = color.toArgb()
            c.drawRoundRect(RectF(from, box.centerY() - half, from + (to - from) * side.games / side.target, box.centerY() + half), half, half, fill)
        }
    }

    // Game by game, a ball in the winner's colour each.
    text.textAlign = Paint.Align.CENTER
    text.color = BrassGoldLight.toArgb()
    text.typeface = bold
    text.textSize = 32f
    c.drawText("Game by game", width / 2, 1046f, text)
    val ballsTop = 1066f
    val ballsRoom = 188f
    val (inRow, cell) = ballGrid(picture.games.size, room, ballsRoom)
    val rows = ceil(picture.games.size / inRow.toFloat()).toInt().coerceAtLeast(1)
    val firstRow = ballsTop + (ballsRoom - rows * cell) / 2 + cell / 2
    picture.games.chunked(inRow).forEachIndexed { r, line ->
        val left = width / 2 - line.size * cell / 2 + cell / 2
        line.forEachIndexed { i, side ->
            val color = colors.getOrElse(side) { BrassGold }
            val x = left + i * cell
            val y = firstRow + r * cell
            fill.color = color.toArgb()
            c.drawCircle(x, y, cell * 0.42f, fill)
            if (cell >= 40f) {
                text.color = contrastingTextColor(color).toArgb()
                text.fit(picture.sides[side].badge, cell * 0.42f, cell * 0.66f, least = 10f)
                c.drawText(picture.sides[side].badge, x, y + text.textSize * 0.36f, text)
            }
        }
    }

    text.color = Cream.toArgb()
    text.textSize = 34f
    c.drawText("${picture.date} · WhoStarts", width / 2, 1310f, text)
    return bitmap
}

/**
 * Hands the race's picture, with its result as the caption, to the share sheet. The picture is
 * drawn off the main thread and kept in the cache, where the next one takes its place.
 */
fun Context.shareRacePicture(matchup: Matchup, state: RaceState, zone: ZoneId = ZoneId.systemDefault()) {
    val picture = matchup.racePicture(state, zone) ?: return
    val caption = matchup.raceResultLabel(state)
    val title = getString(R.string.race_share)
    val colors = matchup.teamColors()
    CoroutineScope(Dispatchers.Default).launch {
        val uri = runCatching {
            val folder = File(cacheDir, "pictures").apply { mkdirs() }
            val file = File(folder, "race-${state.endedAt}.png")
            folder.listFiles()?.filter { it != file }?.forEach { it.delete() }
            file.outputStream().use { drawRacePicture(picture, colors).compress(Bitmap.CompressFormat.PNG, 100, it) }
            FileProvider.getUriForFile(this@shareRacePicture, "$packageName.pictures", file)
        }.getOrNull()
        withContext(Dispatchers.Main) {
            // No room for the picture: the result in words is better than nothing.
            if (uri == null) return@withContext openShareSheet(caption, title)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, caption)
                clipData = ClipData.newRawUri(caption, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                startActivity(Intent.createChooser(send, title))
            } catch (_: ActivityNotFoundException) {
                // Nothing on the phone can share a picture; nothing to do.
            }
        }
    }
}
