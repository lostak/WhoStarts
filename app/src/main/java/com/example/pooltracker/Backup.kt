package com.example.pooltracker

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Backups: every matchup, with its whole history, races, colours and house rule,
 * written to a file the player picks (Downloads, Drive...) and read back on this
 * phone or a new one. Nothing leaves the phone unless they choose where it goes.
 */

/** The backup layout this version writes; a newer one is refused rather than half-read. */
const val BACKUP_FORMAT = 1

/** A real backup is a few hundred KB at most; anything past this isn't one. */
const val BACKUP_MAX_BYTES = 10 * 1024 * 1024

private const val BACKUP_APP = "WhoStarts"

/**
 * A backup read from a file: its matchups, when it was made (null for a bare
 * save), the Vibrate on results setting (null in backups made before it was kept)
 * and its tournaments (null in backups made before tournaments, which then leave
 * this phone's tournaments alone), and its game nights (null in backups made
 * before them, likewise).
 */
data class Backup(
    val matchups: List<Matchup>,
    val savedAt: Long?,
    val hapticsOn: Boolean? = null,
    val tournaments: List<Tournament>? = null,
    val gameNights: List<GameNight>? = null
)

/** Why a file couldn't be restored, in words the player can act on. */
class BackupException(message: String) : Exception(message)

/**
 * The backup file's text: a small header (app, format, when) around the same
 * matchup JSON the app saves on the phone, so a restore goes through the same
 * loader, older-save fixes included. Settings go in an optional "settings"
 * object, which older versions of the app simply ignore.
 */
fun encodeBackup(
    matchups: List<Matchup>,
    savedAt: Long,
    hapticsOn: Boolean? = null,
    tournaments: List<Tournament>? = null,
    gameNights: List<GameNight>? = null
): String {
    val obj = JSONObject()
        .put("app", BACKUP_APP)
        .put("format", BACKUP_FORMAT)
        .put("savedAt", savedAt)
    if (hapticsOn != null) obj.put("settings", JSONObject().put(SETTING_VIBRATE, hapticsOn))
    obj.put("matchups", JSONArray(Storage.encode(matchups)))
    // Older versions of the app read "matchups" only, so they still restore the games.
    if (tournaments != null) obj.put("tournaments", JSONArray(Storage.encodeTournaments(tournaments)))
    if (gameNights != null) obj.put("gameNights", JSONArray(encodeGameNights(gameNights)))
    return obj.toString(2)
}

private const val SETTING_VIBRATE = "vibrateOnResults"

/**
 * Reads a backup file's [text]. Also takes the bare matchup list the app keeps
 * on the phone. Throws [BackupException] with a message for the player when the
 * file isn't a backup, is from a newer version, or holds no matchups.
 */
fun decodeBackup(text: String): Backup {
    val trimmed = text.removePrefix("\uFEFF").trim()
    if (trimmed.isEmpty()) throw BackupException("That file is empty.")
    val notABackup = "That file isn't a WhoStarts backup."
    try {
        var hapticsOn: Boolean? = null
        var tournaments: List<Tournament>? = null
        var gameNights: List<GameNight>? = null
        val (matchupsJson, savedAt) = when (trimmed.first()) {
            '[' -> trimmed to null
            '{' -> {
                val obj = JSONObject(trimmed)
                val app = obj.optString("app", "")
                if (app != BACKUP_APP || !obj.has("matchups")) throw BackupException(notABackup)
                if (obj.optInt("format", 0) > BACKUP_FORMAT) {
                    throw BackupException("This backup is from a newer version of WhoStarts. Update the app, then try again.")
                }
                val arr = obj.optJSONArray("matchups") ?: throw BackupException(notABackup)
                // A setting that's missing or garbled is left as it is on the phone.
                hapticsOn = obj.optJSONObject("settings")?.opt(SETTING_VIBRATE) as? Boolean
                // Tournaments that can't be read are left out; the games still restore.
                tournaments = obj.optJSONArray("tournaments")?.let { arr ->
                    runCatching { Storage.decodeTournaments(arr.toString()) }.getOrElse { emptyList() }
                }
                // Game nights likewise (a night that doesn't make sense is skipped).
                gameNights = obj.optJSONArray("gameNights")?.let { decodeGameNights(it.toString()) }
                arr.toString() to (if (obj.has("savedAt") && !obj.isNull("savedAt")) obj.optLong("savedAt") else null)
            }
            else -> throw BackupException(notABackup)
        }
        // The same id twice would make two cards fight over one matchup; keep the first.
        val matchups = Storage.decode(matchupsJson).distinctBy { it.id }
        if (matchups.isEmpty()) throw BackupException("That backup has no matchups in it.")
        return Backup(matchups, savedAt, hapticsOn, tournaments, gameNights)
    } catch (e: BackupException) {
        throw e
    } catch (e: JSONException) {
        throw BackupException(notABackup)
    } catch (e: RuntimeException) {
        throw BackupException(notABackup)
    }
}

/**
 * The whole of [input] as text, refusing anything past [maxBytes] (someone
 * picked a video by mistake) before it fills the memory.
 */
fun readBackupText(input: InputStream, maxBytes: Int = BACKUP_MAX_BYTES): String {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        out.write(buffer, 0, n)
        if (out.size() > maxBytes) throw BackupException("That file is too big to be a WhoStarts backup.")
    }
    return out.toString(Charsets.UTF_8.name())
}

/** The suggested file name, dated so a folder of them sorts: "WhoStarts backup 2026-12-14.json". */
fun backupFileName(now: Long, zone: ZoneId): String =
    "WhoStarts backup " + Instant.ofEpochMilli(now).atZone(zone).toLocalDate() + ".json"

private fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"

/** "4 matchups · 120 games" (archived ones included). */
fun contentsLabel(matchups: List<Matchup>): String =
    count(matchups.size, "matchup", "matchups") + " · " + count(matchups.sumOf { it.history.size }, "game", "games")

/** The snackbar after saving a backup: "Backed up 4 matchups · 120 games". */
fun backedUpMessage(matchups: List<Matchup>): String = "Backed up " + contentsLabel(matchups)

/** The snackbar after a restore: "Restored 4 matchups · 120 games". */
fun Backup.restoredMessage(): String = "Restored " + contentsLabel(matchups)

/**
 * The restore dialog's date line: "Backed up 14 Dec 2026 · last game 12 Dec 2026",
 * just "Last game 12 Dec 2026" for a bare save, or null when neither is known.
 */
fun Backup.dateLine(zone: ZoneId, locale: Locale = Locale.getDefault()): String? {
    val fmt = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
    fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().format(fmt)
    val lastGame = matchups.flatMap { m -> m.history.map { it.timestamp } }.maxOrNull()
    val parts = listOfNotNull(savedAt?.let { "Backed up ${day(it)}" }, lastGame?.let { "last game ${day(it)}" })
    if (parts.isEmpty()) return null
    return parts.joinToString(" · ").replaceFirstChar { it.uppercase() }
}

/**
 * What a restore will do to what's on the phone now: nothing to lose, or
 * "This replaces the 2 matchups and 40 games on this phone."
 */
fun restoreWarning(current: List<Matchup>): String {
    if (current.isEmpty()) return "There's nothing on this phone yet, so nothing will be replaced."
    val games = current.sumOf { it.history.size }
    return "This replaces the " + count(current.size, "matchup", "matchups") + " and " +
        count(games, "game", "games") + " on this phone. You can undo straight after."
}

/**
 * The matchups the restore dialog names, most recently played first, so the
 * player can tell it's the right file: "Ann vs Bo", "Cy vs Ed", "and 3 more".
 */
fun Backup.previewLines(max: Int = 4): List<String> {
    val ordered = matchups.sortedByDescending { m -> m.history.maxOfOrNull { it.timestamp } ?: Long.MIN_VALUE }
    val shown = ordered.take(max).map { it.title() }
    val rest = matchups.size - shown.size
    return if (rest > 0) shown + "and $rest more" else shown
}
