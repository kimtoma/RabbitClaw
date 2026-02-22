package com.rabbitclaw.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.rabbitclaw.app.camera.CameraManager
import com.rabbitclaw.app.input.R1KeyMapper
import com.rabbitclaw.app.settings.SettingsManager
import com.rabbitclaw.app.ui.ConversationAdapter
import io.noties.markwon.Markwon
import io.noties.markwon.image.coil.CoilImagesPlugin
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()

    private lateinit var settings: SettingsManager
    private lateinit var keyMapper: R1KeyMapper
    private lateinit var cameraManager: CameraManager
    private lateinit var markwon: Markwon
    private lateinit var adapter: ConversationAdapter

    // Views
    private lateinit var topBar: View
    private lateinit var conversationRecycler: RecyclerView
    private lateinit var connectionDot: View
    private lateinit var connectionStatus: TextView
    private lateinit var cameraContainer: FrameLayout
    private lateinit var statusBar: TextView
    private lateinit var inputBar: MaterialCardView
    private lateinit var editMessage: EditText
    private lateinit var btnCamera: MaterialButton
    private lateinit var btnAction: MaterialButton

    private val requestPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results[Manifest.permission.RECORD_AUDIO] != true) {
            Toast.makeText(this, getString(R.string.permission_audio_rationale), Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        enableImmersiveMode()

        settings = (application as RabbitClawApp).settingsManager
        keyMapper = R1KeyMapper(pttKeyCode = settings.pttKeyCode)
        cameraManager = CameraManager(this)

        markwon = Markwon.builder(this)
            .usePlugin(CoilImagesPlugin.create(this))
            .build()

        bindViews()
        setupRecyclerView()
        setupInputBar()
        setupCameraButtons()
        setupTopBar()
        requestPermissionsIfNeeded()
        observeState()
    }

    private fun bindViews() {
        topBar = findViewById(R.id.topBar)
        conversationRecycler = findViewById(R.id.conversationRecycler)
        connectionDot = findViewById(R.id.connectionDot)
        connectionStatus = findViewById(R.id.connectionStatus)
        cameraContainer = findViewById(R.id.cameraContainer)
        statusBar = findViewById(R.id.statusBar)
        inputBar = findViewById(R.id.inputBar)
        editMessage = findViewById(R.id.editMessage)
        btnCamera = findViewById(R.id.btnCamera)
        btnAction = findViewById(R.id.btnAction)
    }

    private fun setupRecyclerView() {
        adapter = ConversationAdapter(markwon)
        val layoutManager = LinearLayoutManager(this).apply {
            stackFromEnd = true
        }
        conversationRecycler.layoutManager = layoutManager
        conversationRecycler.adapter = adapter
    }

    private fun setupInputBar() {
        // Action button: tap cycles through mic → recording(stop) → send
        btnAction.setOnClickListener {
            when (viewModel.uiState.value) {
                UiState.Recording -> viewModel.stopRecordingAndSend()
                else -> {
                    if (!editMessage.text.isNullOrBlank()) {
                        sendTextMessage()
                    } else {
                        viewModel.startRecording()
                    }
                }
            }
        }

        // Toggle mic/send icon based on text content
        editMessage.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                updateActionButton()
            }
        })

        // IME send action
        editMessage.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendTextMessage()
                true
            } else false
        }

        // Show keyboard when EditText gains focus (fix for immersive mode)
        editMessage.setOnFocusChangeListener { view, hasFocus ->
            if (hasFocus) {
                // Temporarily reveal system bars so keyboard can appear
                window.insetsController?.show(
                    WindowInsets.Type.ime() or WindowInsets.Type.navigationBars()
                )
                view.postDelayed({
                    val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                    imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
                }, 200)
            } else {
                enableImmersiveMode()
            }
        }

        // Camera button
        btnCamera.setOnClickListener {
            if (hasCameraPermission()) {
                viewModel.enterVisionMode()
            } else {
                requestPermissions.launch(arrayOf(Manifest.permission.CAMERA))
            }
        }
    }

    private fun sendTextMessage() {
        val message = editMessage.text?.toString()?.trim() ?: return
        if (message.isEmpty()) return
        editMessage.setText("")
        viewModel.sendText(message)
    }

    private fun updateActionButton() {
        if (viewModel.uiState.value == UiState.Recording) return
        val hasText = !editMessage.text.isNullOrBlank()
        if (hasText) {
            btnAction.setIconResource(R.drawable.ic_send)
            btnAction.iconTint = ColorStateList.valueOf(getColor(R.color.rabbit_orange))
            btnAction.contentDescription = getString(R.string.btn_send)
        } else {
            btnAction.setIconResource(R.drawable.ic_mic)
            btnAction.iconTint = ColorStateList.valueOf(getColor(R.color.md_theme_onSurfaceVariant))
            btnAction.contentDescription = getString(R.string.btn_ptt)
        }
    }

    private fun setupCameraButtons() {
        cameraContainer.findViewById<MaterialButton>(R.id.btnCloseCamera)?.setOnClickListener {
            viewModel.exitVisionMode()
        }
        cameraContainer.findViewById<FloatingActionButton>(R.id.btnCapture)?.setOnClickListener {
            cameraManager.captureImage { jpeg ->
                if (jpeg != null) {
                    viewModel.sendVision(jpeg)
                }
            }
        }
    }

    private fun setupTopBar() {
        findViewById<MaterialButton>(R.id.btnSettingsTop).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        updateUiForState(state)
                    }
                }
                launch {
                    viewModel.conversations.collect { entries ->
                        adapter.submitList(entries) {
                            if (entries.isNotEmpty()) {
                                conversationRecycler.smoothScrollToPosition(entries.size - 1)
                            }
                        }
                    }
                }
                launch {
                    viewModel.isConnected.collect { connected ->
                        updateConnectionStatus(connected)
                    }
                }
            }
        }
    }

    private fun updateUiForState(state: UiState) {
        when (state) {
            UiState.Idle -> {
                statusBar.visibility = View.GONE
                topBar.visibility = View.VISIBLE
                inputBar.visibility = View.VISIBLE
                cameraContainer.visibility = View.GONE
                cameraManager.unbind()
                setInputEnabled(true)
                updateActionButton()
            }
            UiState.Recording -> {
                statusBar.text = getString(R.string.hint_recording)
                statusBar.setTextColor(getColor(R.color.recording_red))
                statusBar.visibility = View.VISIBLE
                // Show stop icon on action button
                btnAction.setIconResource(R.drawable.ic_stop)
                btnAction.iconTint = ColorStateList.valueOf(getColor(R.color.recording_red))
                btnAction.contentDescription = getString(R.string.btn_stop)
                btnAction.isEnabled = true
                editMessage.isEnabled = false
                btnCamera.isEnabled = false
            }
            UiState.Processing -> {
                statusBar.text = getString(R.string.hint_processing)
                statusBar.setTextColor(getColor(R.color.rabbit_orange))
                statusBar.visibility = View.VISIBLE
                setInputEnabled(false)
                updateActionButton()
            }
            UiState.Playing -> {
                statusBar.text = getString(R.string.hint_playing)
                statusBar.setTextColor(getColor(R.color.rabbit_orange_light))
                statusBar.visibility = View.VISIBLE
                setInputEnabled(false)
                updateActionButton()
            }
            UiState.VisionPreview -> {
                // Fullscreen camera — hide top bar and input bar
                statusBar.visibility = View.GONE
                topBar.visibility = View.GONE
                inputBar.visibility = View.GONE
                cameraContainer.visibility = View.VISIBLE
                val previewView = cameraContainer.findViewById<PreviewView>(R.id.previewView)
                cameraManager.bindCamera(this, previewView)
            }
            UiState.VisionProcessing -> {
                statusBar.text = getString(R.string.hint_processing)
                statusBar.setTextColor(getColor(R.color.rabbit_orange))
                statusBar.visibility = View.VISIBLE
                topBar.visibility = View.VISIBLE
                inputBar.visibility = View.VISIBLE
                cameraContainer.visibility = View.GONE
                cameraManager.unbind()
                setInputEnabled(false)
                updateActionButton()
            }
            is UiState.Error -> {
                statusBar.text = state.message
                statusBar.setTextColor(getColor(R.color.md_theme_error))
                statusBar.visibility = View.VISIBLE
                topBar.visibility = View.VISIBLE
                inputBar.visibility = View.VISIBLE
                setInputEnabled(true)
                updateActionButton()
            }
        }
    }

    private fun setInputEnabled(enabled: Boolean) {
        editMessage.isEnabled = enabled
        btnCamera.isEnabled = enabled
        btnAction.isEnabled = enabled
    }

    private fun updateConnectionStatus(connected: Boolean) {
        val dot = connectionDot.background as? GradientDrawable
        if (connected) {
            dot?.setColor(getColor(R.color.connected_green))
            connectionStatus.text = getString(R.string.status_connected)
        } else {
            dot?.setColor(getColor(R.color.disconnected_grey))
            connectionStatus.text = getString(R.string.status_disconnected)
        }
    }

    override fun onResume() {
        super.onResume()
        keyMapper.pttKeyCode = settings.pttKeyCode
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val action = keyMapper.mapKeyEvent(event.keyCode, event.action)
        return when (action) {
            R1KeyMapper.Action.PTT_DOWN -> {
                viewModel.startRecording()
                true
            }
            R1KeyMapper.Action.PTT_UP -> {
                viewModel.stopRecordingAndSend()
                true
            }
            R1KeyMapper.Action.SCROLL_UP -> {
                conversationRecycler.smoothScrollBy(0, -100)
                true
            }
            R1KeyMapper.Action.SCROLL_DOWN -> {
                conversationRecycler.smoothScrollBy(0, 100)
                true
            }
            R1KeyMapper.Action.UNHANDLED -> super.dispatchKeyEvent(event)
        }
    }

    private fun enableImmersiveMode() {
        window.insetsController?.let { controller ->
            controller.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
            controller.systemBarsBehavior =
                WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Don't re-enable immersive mode while user is typing (keyboard visible)
        if (hasFocus && !(::editMessage.isInitialized && editMessage.hasFocus())) {
            enableImmersiveMode()
        }
    }

    private fun requestPermissionsIfNeeded() {
        val needed = mutableListOf<String>()
        if (!hasAudioPermission()) needed.add(Manifest.permission.RECORD_AUDIO)
        if (!hasCameraPermission()) needed.add(Manifest.permission.CAMERA)
        if (needed.isNotEmpty()) {
            requestPermissions.launch(needed.toTypedArray())
        }
    }

    private fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
}
