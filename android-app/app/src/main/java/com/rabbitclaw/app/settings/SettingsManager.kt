package com.rabbitclaw.app.settings

import android.content.Context
import android.content.SharedPreferences
import android.view.KeyEvent

class SettingsManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("rabbitclaw_prefs", Context.MODE_PRIVATE)

    var bridgeUrl: String
        get() = prefs.getString(KEY_BRIDGE_URL, DEFAULT_BRIDGE_URL) ?: DEFAULT_BRIDGE_URL
        set(value) = prefs.edit().putString(KEY_BRIDGE_URL, value).apply()

    var authToken: String
        get() = prefs.getString(KEY_AUTH_TOKEN, "") ?: ""
        set(value) = prefs.edit().putString(KEY_AUTH_TOKEN, value).apply()

    var language: String
        get() = prefs.getString(KEY_LANGUAGE, DEFAULT_LANGUAGE) ?: DEFAULT_LANGUAGE
        set(value) = prefs.edit().putString(KEY_LANGUAGE, value).apply()

    var pttKeyCode: Int
        get() = prefs.getInt(KEY_PTT_KEYCODE, DEFAULT_PTT_KEYCODE)
        set(value) = prefs.edit().putInt(KEY_PTT_KEYCODE, value).apply()

    companion object {
        private const val KEY_BRIDGE_URL = "bridge_url"
        private const val KEY_AUTH_TOKEN = "auth_token"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_PTT_KEYCODE = "ptt_keycode"

        const val DEFAULT_BRIDGE_URL = "http://192.168.1.100:8420"
        const val DEFAULT_LANGUAGE = "ko"
        val DEFAULT_PTT_KEYCODE = KeyEvent.KEYCODE_VOLUME_DOWN
    }
}
