package com.example.pooltracker

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Rename a player everywhere, from their player card. The field starts with the
 * current name selected; as you type, the dialog says what saving would do
 * ("Changes 3 matchups · 120 games", or a merge into a player who's already on the
 * leaderboard), and why it can't when the two play at the same table. Other
 * players' names show as chips, so merging a second spelling is one tap.
 */
@Composable
fun RenamePlayerDialog(
    from: String,
    allMatchups: List<Matchup>,
    onRename: (String) -> Unit,
    onDismiss: () -> Unit
) {
    // What's been typed survives turning the phone.
    var field by rememberSaveable(from, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(from, TextRange(0, from.length)))
    }
    val plan = remember(field.text, allMatchups) { planPlayerRename(allMatchups, from, field.text) }
    val others = remember(allMatchups) {
        playerStandings(allMatchups).map { it.name }.filter { playerKey(it) != playerKey(from) }
    }
    val suggestions = remember(field.text, others) {
        val typed = cleanPlayerName(field.text)
        if (typed.isEmpty() || playerKey(typed) == playerKey(from)) emptyList()
        else others.filter { it.contains(typed, ignoreCase = true) && playerKey(it) != playerKey(typed) }.take(5)
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        // Esc stays with the keyboard while it's still building a word.
        modifier = Modifier.formDialog().closeOnEscape(composing = { field.composition != null }, onClose = onDismiss),
        properties = formDialogProperties(),
        containerColor = SurfaceVariant,
        tonalElevation = DialogTint,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        title = { Text(stringResource(R.string.rename_player_title, from)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 2.dp)
            ) {
                Text(stringResource(R.string.rename_player_hint), color = OnSurfaceMuted, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = field,
                    onValueChange = { field = it },
                    label = { Text(stringResource(R.string.new_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { if (plan.canApply) onRename(field.text) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus)
                        // A hardware keyboard's Enter renames (or merges), like the soft keyboard's Done.
                        .submitOnEnter(canSubmit = plan.canApply, composing = { field.composition != null }) { onRename(field.text) },
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Brass, cursorColor = Brass)
                )
                if (suggestions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 4.dp, start = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        suggestions.forEach { name ->
                            SuggestionChip(
                                onClick = { field = TextFieldValue(name, TextRange(name.length)) },
                                label = { Text(name, fontSize = 12.sp) },
                                colors = SuggestionChipDefaults.suggestionChipColors(
                                    containerColor = FeltGreenDark,
                                    labelColor = CueCream
                                ),
                                border = null
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                RenamePreview(plan)
            }
        },
        confirmButton = {
            TextButton(onClick = { onRename(field.text) }, enabled = plan.canApply) {
                Text(
                    stringResource(if (plan.isMerge) R.string.action_merge else R.string.action_rename),
                    color = if (plan.canApply) Brass else OnSurfaceMuted,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = OnSurfaceMuted) }
        }
    )
}

/** What saving would do, read out by TalkBack as it changes. */
@Composable
private fun RenamePreview(plan: PlayerRenamePlan) {
    val live = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    when {
        plan.problem == RenameProblem.SAME_TABLE -> {
            val where = plan.clashes.joinToString(", ") { it.title() }
            Text(
                stringResource(R.string.rename_clash, plan.from, plan.to, where),
                color = LossRed,
                fontSize = 13.sp,
                modifier = live
            )
        }
        plan.canApply -> Column(modifier = live) {
            if (plan.isMerge) {
                Text(
                    stringResource(R.string.rename_merge_preview, plan.to, plan.from),
                    color = Brass,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                Text(
                    stringResource(
                        R.string.rename_merge_detail,
                        plan.to,
                        pluralText(R.plurals.games_count, plan.mergeGames, plan.mergeGames)
                    ),
                    color = OnSurfaceMuted,
                    fontSize = 12.sp
                )
            }
            Text(
                pluralText(
                    R.plurals.rename_changes,
                    plan.changedMatchups,
                    plan.changedMatchups,
                    pluralText(R.plurals.games_count, plan.changedGames, plan.changedGames)
                ),
                color = OnSurfaceMuted,
                fontSize = 12.sp
            )
        }
    }
}

/**
 * The strip on a player card straight after a rename: "Renamed from Ann" or
 * "Merged Ann into Bo", with Undo.
 */
@Composable
fun RenameDoneBanner(done: RenameDone, onUndo: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(FeltGreenDark)
            .padding(start = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            if (done.plan.isMerge) stringResource(R.string.renamed_merged, done.plan.from, done.plan.to)
            else stringResource(R.string.renamed_from, done.plan.from),
            color = CueCream,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onUndo, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.action_undo), color = Brass, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * What a player card needs to rename someone: every matchup (the rename reaches
 * archived ones and games outside the leaderboard's period too), and the calls
 * that save a rename and undo it.
 */
class PlayerRenaming(
    val allMatchups: List<Matchup>,
    val rename: (from: String, to: String) -> RenameDone?,
    val undo: (RenameDone) -> Unit
)
