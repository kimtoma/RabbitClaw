package com.rabbitclaw.app.input

import android.view.KeyEvent

class R1KeyMapper(
    var pttKeyCode: Int = KeyEvent.KEYCODE_VOLUME_DOWN,
    var scrollUpKeyCode: Int = KeyEvent.KEYCODE_DPAD_UP,
    var scrollDownKeyCode: Int = KeyEvent.KEYCODE_DPAD_DOWN
) {

    enum class Action {
        PTT_DOWN,
        PTT_UP,
        SCROLL_UP,
        SCROLL_DOWN,
        UNHANDLED
    }

    var calibrationMode = false
    var onKeyDetected: ((Int, String) -> Unit)? = null

    fun mapKeyEvent(keyCode: Int, action: Int): Action {
        if (calibrationMode) {
            if (action == KeyEvent.ACTION_DOWN) {
                val name = KeyEvent.keyCodeToString(keyCode)
                onKeyDetected?.invoke(keyCode, name)
            }
            return Action.UNHANDLED
        }

        if (keyCode == pttKeyCode) {
            return when (action) {
                KeyEvent.ACTION_DOWN -> Action.PTT_DOWN
                KeyEvent.ACTION_UP -> Action.PTT_UP
                else -> Action.UNHANDLED
            }
        }

        if (action == KeyEvent.ACTION_DOWN) {
            return when (keyCode) {
                scrollUpKeyCode -> Action.SCROLL_UP
                scrollDownKeyCode -> Action.SCROLL_DOWN
                else -> Action.UNHANDLED
            }
        }

        return Action.UNHANDLED
    }

    companion object {
        val PTT_KEY_CANDIDATES = listOf(
            KeyEvent.KEYCODE_VOLUME_DOWN to "VOLUME_DOWN",
            KeyEvent.KEYCODE_FOCUS to "FOCUS",
            KeyEvent.KEYCODE_BUTTON_L2 to "BUTTON_L2",
            KeyEvent.KEYCODE_HEADSETHOOK to "HEADSETHOOK"
        )
    }
}
