package com.example.pooltracker

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The phone's own keyboard for a name: a capital first letter, and its corner key goes to the next box, or is a tick in the [last]. */
fun nameKeyboard(last: Boolean): KeyboardOptions = KeyboardOptions(
    capitalization = KeyboardCapitalization.Words,
    imeAction = if (last) ImeAction.Done else ImeAction.Next
)

/** The tick saves the form once it [canSubmit]; until then it just puts the keyboard away. */
fun nameKeyboardActions(canSubmit: Boolean, onSubmit: () -> Unit): KeyboardActions =
    KeyboardActions(onDone = { if (canSubmit) onSubmit() else defaultKeyboardAction(ImeAction.Done) })

/** A Compose key event as the plain [KeyPress] that Keyboard.kt decides on. */
fun KeyEvent.toKeyPress(): KeyPress = KeyPress(
    key = when (key) {
        Key.Enter -> ShortcutKey.ENTER
        Key.NumPadEnter -> ShortcutKey.NUMPAD_ENTER
        Key.Escape -> ShortcutKey.ESCAPE
        else -> ShortcutKey.OTHER
    },
    down = type == KeyEventType.KeyDown,
    repeat = nativeKeyEvent.repeatCount,
    ctrl = isCtrlPressed,
    alt = isAltPressed,
    shift = isShiftPressed,
    meta = isMetaPressed
)

/**
 * Esc closes this dialog or screen, as Back does: put it on the dialog's outer
 * modifier with the same [onClose] as its `onDismissRequest`. It looks at keys
 * on their way to whatever is focused inside, and only takes a plain Esc
 * ([dialogKeyAction]), so typing, Enter and Ctrl+C/X/V/A/Z still reach the
 * fields. [composing] says when a field is mid-word in an IME, which keeps Esc.
 *
 * With nothing focused, Compose sends a key to no one, so the dialog itself
 * takes focus (a bare focus target: nothing for TalkBack to read) when no field
 * or button has it, and hands it on the moment Tab or a tap moves into one.
 */
@Composable
fun Modifier.closeOnEscape(composing: () -> Boolean = { false }, onClose: () -> Unit): Modifier {
    val close by rememberUpdatedState(onClose)
    val isComposing by rememberUpdatedState(composing)
    val requester = remember { FocusRequester() }
    var hasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(hasFocus) {
        // Let a field that focuses itself on opening (Rename) go first; try for a few
        // frames, since the dialog's window may not be attached on the first.
        repeat(10) {
            withFrameNanos { }
            if (hasFocus) return@LaunchedEffect
            runCatching { requester.requestFocus() }
        }
    }
    return this
        .onPreviewKeyEvent { event ->
            if (dialogKeyAction(event.toKeyPress(), isComposing()) == KeyAction.CLOSE) {
                close()
                true
            } else false
        }
        .focusRequester(requester)
        .onFocusChanged { hasFocus = it.hasFocus }
        .focusTarget()
}

/**
 * Enter in this single-line field submits its form ([fieldKeyAction]): put it
 * on the field's modifier. [canSubmit] false (the form isn't complete yet)
 * leaves Enter to the field; any other key always goes to the field.
 */
@Composable
fun Modifier.submitOnEnter(
    canSubmit: Boolean = true,
    composing: () -> Boolean = { false },
    onSubmit: () -> Unit
): Modifier {
    val submit by rememberUpdatedState(onSubmit)
    val can by rememberUpdatedState(canSubmit)
    val isComposing by rememberUpdatedState(composing)
    return onPreviewKeyEvent { event ->
        if (fieldKeyAction(event.toKeyPress(), isComposing(), can) == KeyAction.SUBMIT) {
            submit()
            true
        } else false
    }
}

/** This row kind's fixed height ([RowSpec]) at the screen's density and font size. */
@Composable
fun RowSpec.height(): Dp {
    val density = LocalDensity.current
    return heightDp { lineSp -> with(density) { lineSp.sp.toDp().value } }.dp
}

/** Little room for words here ([Tight]). */
@Composable
fun isTight(): Boolean = LocalConfiguration.current.let { Tight.isTight(it.screenWidthDp.toFloat(), it.fontScale) }

/** maxLines for a text of a list row that has [normal] lines on a roomy screen. */
@Composable
fun lines(normal: Int): Int = Tight.lines(normal, isTight())

/** The one height of this kind of row; on a [Tight] screen as tall as its words, and still tall enough to tap. */
@Composable
fun Modifier.rowHeight(spec: RowSpec): Modifier =
    if (isTight()) heightIn(min = spec.minDp.dp).height(IntrinsicSize.Min) else height(spec.height())

/** A button in such a row: 48dp, or taller where its words wrap. */
@Composable
fun Modifier.rowButtonHeight(): Modifier = if (isTight()) heightIn(min = 48.dp) else height(48.dp)

/**
 * Puts [text] on the clipboard. Android 13 and later show their own "Copied"
 * confirmation; older versions get a short [copiedMessage] toast.
 */
fun Context.copyToClipboard(label: String, text: String, copiedMessage: String) {
    val clipboard = getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(this, copiedMessage, Toast.LENGTH_SHORT).show()
    }
}

/** Material's "content copy" icon (two sheets; not in the core icon set). */
val CopyIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ContentCopy",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = addPathNodes(
            "M16,1H4c-1.1,0 -2,0.9 -2,2v14h2V3h12V1z" +
                "M19,5H8c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h11c1.1,0 2,-0.9 2,-2V7c0,-1.1 -0.9,-2 -2,-2z" +
                "M19,21H8V7h11v14z"
        ),
        fill = SolidColor(Color.Black)
    ).build()
}
