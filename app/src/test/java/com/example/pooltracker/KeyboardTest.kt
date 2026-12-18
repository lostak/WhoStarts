package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * JVM tests for the hardware keyboard shortcuts (Keyboard.kt): Enter submits a
 * single-line form, Esc closes the dialog, and nothing else is taken from the
 * text field, so Ctrl+C / X / V / A / Z and typing reach it untouched.
 */
class KeyboardTest {

    private val enter = KeyPress(ShortcutKey.ENTER)
    private val numpadEnter = KeyPress(ShortcutKey.NUMPAD_ENTER)
    private val esc = KeyPress(ShortcutKey.ESCAPE)

    // ---- Enter in a single-line field ----

    @Test fun enterSubmitsAReadyForm() {
        assertEquals(KeyAction.SUBMIT, fieldKeyAction(enter, composing = false, canSubmit = true))
    }

    @Test fun theNumpadEnterSubmitsToo() {
        assertEquals(KeyAction.SUBMIT, fieldKeyAction(numpadEnter, composing = false, canSubmit = true))
    }

    @Test fun enterLeavesAnIncompleteFormAlone() {
        // e.g. Rename with the old name still typed, or a tournament with two players.
        assertEquals(KeyAction.NONE, fieldKeyAction(enter, composing = false, canSubmit = false))
    }

    @Test fun enterIsIgnoredWhileTheKeyboardIsComposingAWord() {
        assertEquals(KeyAction.NONE, fieldKeyAction(enter, composing = true, canSubmit = true))
        assertEquals(KeyAction.NONE, fieldKeyAction(numpadEnter, composing = true, canSubmit = true))
    }

    @Test fun onlyTheKeyDownSubmitsSoOnePressSubmitsOnce() {
        assertEquals(KeyAction.NONE, fieldKeyAction(enter.copy(down = false), composing = false, canSubmit = true))
    }

    @Test fun holdingEnterDoesNotSubmitAgain() {
        assertEquals(KeyAction.NONE, fieldKeyAction(enter.copy(repeat = 1), composing = false, canSubmit = true))
        assertEquals(KeyAction.NONE, fieldKeyAction(enter.copy(repeat = 5), composing = false, canSubmit = true))
    }

    @Test fun enterWithAModifierIsLeftAlone() {
        for (press in listOf(enter.copy(ctrl = true), enter.copy(alt = true), enter.copy(shift = true), enter.copy(meta = true))) {
            assertEquals(press.toString(), KeyAction.NONE, fieldKeyAction(press, composing = false, canSubmit = true))
        }
    }

    @Test fun escAndOtherKeysNeverSubmit() {
        assertEquals(KeyAction.NONE, fieldKeyAction(esc, composing = false, canSubmit = true))
        assertEquals(KeyAction.NONE, fieldKeyAction(KeyPress(ShortcutKey.OTHER), composing = false, canSubmit = true))
    }

    // ---- Esc anywhere in a dialog ----

    @Test fun escClosesTheDialog() {
        assertEquals(KeyAction.CLOSE, dialogKeyAction(esc))
        assertEquals(KeyAction.CLOSE, dialogKeyAction(esc, composing = false))
    }

    @Test fun escCancelsTheWordBeingComposedInsteadOfClosing() {
        assertEquals(KeyAction.NONE, dialogKeyAction(esc, composing = true))
    }

    @Test fun escClosesOnceOnTheKeyDownOnly() {
        assertEquals(KeyAction.NONE, dialogKeyAction(esc.copy(down = false)))
        assertEquals(KeyAction.NONE, dialogKeyAction(esc.copy(repeat = 1)))
    }

    @Test fun escWithAModifierIsLeftAlone() {
        for (press in listOf(esc.copy(ctrl = true), esc.copy(alt = true), esc.copy(shift = true), esc.copy(meta = true))) {
            assertEquals(press.toString(), KeyAction.NONE, dialogKeyAction(press))
        }
    }

    @Test fun enterDoesNotCloseADialog() {
        // Enter on a focused button presses it; the dialog never takes it.
        assertEquals(KeyAction.NONE, dialogKeyAction(enter))
        assertEquals(KeyAction.NONE, dialogKeyAction(numpadEnter))
    }

    // ---- The text field's own shortcuts get through ----

    @Test fun clipboardUndoAndSelectAllShortcutsAreNeverIntercepted() {
        // Ctrl+C, Ctrl+X, Ctrl+V, Ctrl+A, Ctrl+Z, Ctrl+Shift+Z and Ctrl+Y are all
        // OTHER keys to the shortcuts here, with Ctrl (and sometimes Shift) held.
        val editing = listOf(
            KeyPress(ShortcutKey.OTHER, ctrl = true),
            KeyPress(ShortcutKey.OTHER, ctrl = true, shift = true),
            KeyPress(ShortcutKey.OTHER, meta = true)
        )
        for (press in editing) {
            for (composing in listOf(false, true)) {
                assertEquals(KeyAction.NONE, fieldKeyAction(press, composing, canSubmit = true))
                assertEquals(KeyAction.NONE, dialogKeyAction(press, composing))
            }
        }
    }

    @Test fun plainTypingIsNeverIntercepted() {
        val typing = listOf(KeyPress(ShortcutKey.OTHER), KeyPress(ShortcutKey.OTHER, shift = true), KeyPress(ShortcutKey.OTHER, repeat = 3))
        for (press in typing) {
            assertEquals(KeyAction.NONE, fieldKeyAction(press, composing = false, canSubmit = true))
            assertEquals(KeyAction.NONE, dialogKeyAction(press))
        }
    }

    @Test fun everyCombinationActsOnlyOnAFreshPlainEnterOrEsc() {
        // Exhaustive over keys, up/down, repeats, modifiers, composing and canSubmit:
        // exactly the expected presses act.
        var submits = 0
        var closes = 0
        for (key in ShortcutKey.values()) for (mask in 0 until 128) for (composing in listOf(false, true)) for (can in listOf(false, true)) {
            val press = KeyPress(
                key = key,
                down = mask and 1 != 0,
                repeat = if (mask and 2 != 0) 1 else 0,
                ctrl = mask and 4 != 0,
                alt = mask and 8 != 0,
                shift = mask and 16 != 0,
                meta = mask and 32 != 0
            )
            val fresh = press.down && press.repeat == 0 && press.plain
            val field = fieldKeyAction(press, composing, can)
            val dialog = dialogKeyAction(press, composing)
            val enterKey = key == ShortcutKey.ENTER || key == ShortcutKey.NUMPAD_ENTER
            assertEquals(press.toString(), if (enterKey && fresh && !composing && can) KeyAction.SUBMIT else KeyAction.NONE, field)
            assertEquals(press.toString(), if (key == ShortcutKey.ESCAPE && fresh && !composing) KeyAction.CLOSE else KeyAction.NONE, dialog)
            if (field == KeyAction.SUBMIT) submits++
            if (dialog == KeyAction.CLOSE) closes++
        }
        // Bit 64 of the mask is unused, so each fresh plain press is counted twice.
        assertEquals(2 * 2, submits) // ENTER and NUMPAD_ENTER, x2 for bit 64
        assertEquals(2 * 2, closes)  // ESCAPE, x2 for bit 64, x2 for canSubmit
    }
}
