package com.example.pooltracker

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZoneId

/** Writes a backup of [matchups] to the file the player just created. Throws on failure. */
fun Context.writeBackup(
    uri: Uri,
    matchups: List<Matchup>,
    savedAt: Long,
    hapticsOn: Boolean? = null,
    tournaments: List<Tournament>? = null,
    gameNights: List<GameNight>? = null
) {
    val out = contentResolver.openOutputStream(uri) ?: throw java.io.IOException("No output stream")
    out.use { it.write(encodeBackup(matchups, savedAt, hapticsOn, tournaments, gameNights).toByteArray(Charsets.UTF_8)) }
}

/** Reads and checks the backup file the player picked. Throws [BackupException] (or an IO error). */
fun Context.readBackup(uri: Uri): Backup {
    val input = contentResolver.openInputStream(uri) ?: throw BackupException(getString(R.string.backup_open_failed))
    return decodeBackup(input.use { readBackupText(it) })
}

/** Hands [text] to the share sheet (Messages, WhatsApp, email...). */
fun Context.openShareSheet(text: String, chooserTitle: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    try {
        startActivity(Intent.createChooser(send, chooserTitle))
    } catch (_: ActivityNotFoundException) {
        // Nothing on the phone can share text; nothing to do.
    }
}

/** The two ways to restore a backup when this phone already has games on it. */
enum class RestoreMode { MERGE, REPLACE }

/**
 * "Restore this backup?": what the file holds (counts, dates, the matchups it
 * names), then, when this phone already has matchups, a choice: **Merge into
 * this phone** (the default: adds only what's new, with a preview of it) or
 * **Replace everything** (with what it replaces). Nothing changes until the
 * button is pressed, and both offer Undo afterwards.
 */
@Composable
fun RestoreBackupDialog(
    backup: Backup,
    current: List<Matchup>,
    zone: ZoneId,
    onConfirm: (RestoreMode) -> Unit,
    onDismiss: () -> Unit
) {
    val snapshot = current.toList()
    val plan = remember(backup, snapshot) { mergeBackup(snapshot, backup.matchups) }
    var mode by rememberSaveable { mutableStateOf(RestoreMode.MERGE) }
    val canChoose = snapshot.isNotEmpty()
    val effective = if (canChoose) mode else RestoreMode.REPLACE
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.closeOnEscape(onClose = onDismiss),
        containerColor = SurfaceVariant,
        tonalElevation = DialogTint,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        title = { Text(stringResource(R.string.restore_this_backup), modifier = Modifier.semantics { heading() }) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(contentsLabel(backup.matchups), color = CueCream, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                backup.dateLine(zone)?.let { Text(it, color = OnSurfaceMuted, fontSize = 13.sp) }
                backup.tournaments?.takeIf { it.isNotEmpty() }?.let {
                    Text(pluralText(R.plurals.backup_tournaments, it.size, it.size), color = OnSurfaceMuted, fontSize = 13.sp)
                }
                if (!canChoose) {
                    Spacer(modifier = Modifier.height(10.dp))
                    backup.previewLines().forEach { line -> Text(line, color = CueCream, fontSize = 14.sp) }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(restoreWarning(snapshot), color = BrassLight, fontSize = 13.sp)
                } else {
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(modifier = Modifier.selectableGroup()) {
                        RestoreChoice(
                            selected = mode == RestoreMode.MERGE,
                            title = stringResource(R.string.merge_into_phone),
                            subtitle = stringResource(R.string.merge_into_phone_hint),
                            onClick = { mode = RestoreMode.MERGE }
                        )
                        RestoreChoice(
                            selected = mode == RestoreMode.REPLACE,
                            title = stringResource(R.string.replace_everything),
                            subtitle = stringResource(R.string.replace_everything_hint),
                            onClick = { mode = RestoreMode.REPLACE }
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    if (mode == RestoreMode.MERGE) {
                        Text(
                            plan.summary(),
                            color = if (plan.nothingNew) OnSurfaceMuted else CueCream,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        plan.detailLines().forEach { line -> Text(line, color = CueCream, fontSize = 14.sp) }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(plan.footnote(), color = BrassLight, fontSize = 13.sp)
                    } else {
                        backup.previewLines().forEach { line -> Text(line, color = CueCream, fontSize = 14.sp) }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(restoreWarning(snapshot), color = BrassLight, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {
            val label = stringResource(
                when {
                    !canChoose -> R.string.action_restore
                    mode == RestoreMode.MERGE -> R.string.action_merge
                    else -> R.string.action_replace
                }
            )
            TextButton(
                onClick = { onConfirm(effective) },
                enabled = !(effective == RestoreMode.MERGE && plan.nothingNew)
            ) { Text(label, color = if (effective == RestoreMode.MERGE && plan.nothingNew) OnSurfaceMuted else Brass, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = OnSurfaceMuted) }
        }
    )
}

/** One of the restore dialog's choices: a radio row with a title and a line under it. */
@Composable
private fun RestoreChoice(selected: Boolean, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) FeltGreen else Color.Transparent)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = Brass, unselectedColor = OnSurfaceMuted)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(title, color = CueCream, fontSize = 15.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
            Text(subtitle, color = OnSurfaceMuted, fontSize = 13.sp)
        }
    }
}
