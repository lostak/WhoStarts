package com.example.pooltracker

/**
 * Hardware keyboard shortcuts (a Chromebook, a tablet keyboard, a Bluetooth
 * keyboard on a phone), decided here in plain Kotlin so the JVM tests can check
 * them. KeyboardViews.kt turns a Compose key event into a [KeyPress] and acts on
 * the answer:
 *
 * - **Enter** in a single-line field submits its form (add matchup, matchup
 *   settings, rename, new tournament), or adds the typed player in the
 *   tournament's "Add a player" field.
 * - **Esc** closes the dialog or screen that's open, as Back does.
 *
 * Everything else passes straight through to the text field, so Ctrl+C, Ctrl+X,
 * Ctrl+V, Ctrl+A and Ctrl+Z (Compose's own cut, copy, paste, select all and undo)
 * and plain typing are never swallowed. Nothing fires while a keyboard is still
 * composing a word (the IME owns Enter and Esc then), on a held key's repeats,
 * or with Ctrl, Alt, Shift or Meta held.
 */
enum class ShortcutKey { ENTER, NUMPAD_ENTER, ESCAPE, OTHER }

/** One key event, reduced to what the shortcuts look at. */
data class KeyPress(
    val key: ShortcutKey,
    val down: Boolean = true,
    /** 0 for the first press; a held key repeats with 1, 2, ... */
    val repeat: Int = 0,
    val ctrl: Boolean = false,
    val alt: Boolean = false,
    val shift: Boolean = false,
    val meta: Boolean = false
) {
    /** No modifier held: Ctrl+Enter, Shift+Esc and the like are left alone. */
    val plain: Boolean get() = !ctrl && !alt && !shift && !meta

    /** The first key-down of an unmodified key: the only event a shortcut acts on. */
    val isFreshPlainPress: Boolean get() = down && repeat == 0 && plain
}

enum class KeyAction { NONE, SUBMIT, CLOSE }

/**
 * What a key does in a single-line text field whose form submits on Enter:
 * [KeyAction.SUBMIT] for a fresh, unmodified Enter (main or numpad) when the
 * form [canSubmit] and nothing is [composing]; otherwise [KeyAction.NONE], which
 * lets the field handle the key itself.
 */
fun fieldKeyAction(press: KeyPress, composing: Boolean, canSubmit: Boolean): KeyAction =
    if (press.isEnter && press.isFreshPlainPress && !composing && canSubmit) KeyAction.SUBMIT
    else KeyAction.NONE

/**
 * What a key does anywhere in an open dialog or screen: [KeyAction.CLOSE] for a
 * fresh, unmodified Esc while nothing is [composing] (an IME uses Esc to cancel
 * the word it's building), otherwise [KeyAction.NONE].
 */
fun dialogKeyAction(press: KeyPress, composing: Boolean = false): KeyAction =
    if (press.key == ShortcutKey.ESCAPE && press.isFreshPlainPress && !composing) KeyAction.CLOSE
    else KeyAction.NONE

private val KeyPress.isEnter: Boolean get() = key == ShortcutKey.ENTER || key == ShortcutKey.NUMPAD_ENTER
