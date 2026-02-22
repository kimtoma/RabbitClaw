package com.rabbitclaw.app

import android.os.Bundle
import android.view.KeyEvent
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.rabbitclaw.app.input.R1KeyMapper
import com.rabbitclaw.app.settings.SettingsManager

class SettingsActivity : AppCompatActivity() {

    private lateinit var settings: SettingsManager
    private lateinit var keyMapper: R1KeyMapper

    private lateinit var editUrl: TextInputEditText
    private lateinit var editToken: TextInputEditText
    private lateinit var editLang: TextInputEditText
    private lateinit var btnCalibrate: MaterialButton
    private lateinit var pttLabel: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        settings = (application as RabbitClawApp).settingsManager
        keyMapper = R1KeyMapper(pttKeyCode = settings.pttKeyCode)

        bindViews()
        loadSettings()
        setupCalibration()
    }

    private fun bindViews() {
        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.setNavigationOnClickListener { saveAndFinish() }

        editUrl = findViewById(R.id.editServerUrl)
        editToken = findViewById(R.id.editAuthToken)
        editLang = findViewById(R.id.editLanguage)
        btnCalibrate = findViewById(R.id.btnCalibrate)
        pttLabel = findViewById(R.id.pttKeyLabel)
    }

    private fun loadSettings() {
        editUrl.setText(settings.bridgeUrl)
        editToken.setText(settings.authToken)
        editLang.setText(settings.language)
        pttLabel.text = "PTT 키: ${KeyEvent.keyCodeToString(settings.pttKeyCode)}"
    }

    private fun setupCalibration() {
        btnCalibrate.setOnClickListener {
            btnCalibrate.text = getString(R.string.settings_press_key)
            keyMapper.calibrationMode = true
            keyMapper.onKeyDetected = { keyCode, name ->
                keyMapper.calibrationMode = false
                keyMapper.pttKeyCode = keyCode
                settings.pttKeyCode = keyCode
                pttLabel.text = "PTT 키: $name ($keyCode)"
                btnCalibrate.text = getString(R.string.settings_calibrate)
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (keyMapper.calibrationMode && event.action == KeyEvent.ACTION_DOWN) {
            val name = KeyEvent.keyCodeToString(event.keyCode)
            keyMapper.onKeyDetected?.invoke(event.keyCode, name)
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun saveAndFinish() {
        settings.bridgeUrl = editUrl.text.toString().trim()
        settings.authToken = editToken.text.toString().trim()
        settings.language = editLang.text.toString().trim()
        keyMapper.calibrationMode = false
        finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        saveAndFinish()
    }
}
