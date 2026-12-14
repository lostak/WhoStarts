package com.example.pooltracker

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZoneId

/** Writes a backup of [matchups] to the file the player just created. Throws on failure. */
fun Context.writeBackup(uri: Uri, matchups: List<Matchup>, savedAt: Long) {
    val out = contentResolver.openOutputStream(uri) ?: throw java.io.IOException("No output stream")
    out.use { it.write(encodeBackup(matchups, savedAt).toByteArray(Charsets.UTF_8)) }
}

/** Reads and checks the backup file the player picked. Throws [BackupException] (or an IO error). */
fun Context.readBackup(uri: Uri): Backup {
    val input = contentResolver.openInputStream(uri) ?: throw BackupException("Couldn't open that file.")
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

/**
 * "Restore this backup?": what the file holds (counts, dates, the matchups it
 * names) and what it replaces on this phone, before anything changes.
 */
@Composable
fun RestoreBackupDialog(
    backup: Backup,
    current: List<Matchup>,
    zone: ZoneId,
    onRestore: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceVariant,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        title = { Text("Restore this backup?", modifier = Modifier.semantics { heading() }) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(contentsLabel(backup.matchups), color = CueCream, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                backup.dateLine(zone)?.let { Text(it, color = OnSurfaceMuted, fontSize = 13.sp) }
                Spacer(modifier = Modifier.height(10.dp))
                backup.previewLines().forEach { line ->
                    Text(line, color = CueCream, fontSize = 14.sp)
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(restoreWarning(current), color = BrassLight, fontSize = 13.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = onRestore) { Text("Restore", color = Brass, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = OnSurfaceMuted) }
        }
    )
}
