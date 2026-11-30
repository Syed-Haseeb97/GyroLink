package com.gyrolink.app

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.gyrolink.app.data.AppSettings
import com.gyrolink.app.engine.GyroRuntimeState
import com.gyrolink.app.service.GyroForegroundService
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Classic View-based settings UI (no Compose) so CI can build a debug APK reliably.
 */
class MainActivity : ComponentActivity() {

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private lateinit var statusText: TextView
    private lateinit var permA11y: TextView
    private lateinit var permOverlay: TextView
    private lateinit var permBattery: TextView
    private lateinit var sensLabel: TextView
    private lateinit var sensBar: SeekBar
    private lateinit var deadLabel: TextView
    private lateinit var deadBar: SeekBar
    private lateinit var smoothLabel: TextView
    private lateinit var smoothBar: SeekBar
    private lateinit var invertSwitch: Switch
    private lateinit var holdSwitch: Switch
    private lateinit var regionSwitch: Switch
    private lateinit var bootSwitch: Switch
    private lateinit var profileLabel: TextView
    private lateinit var profileNameInput: EditText
    private lateinit var biasLabel: TextView

    private var settings: AppSettings = AppSettings()
    private var calibrating = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContentView(buildUi())

        lifecycleScope.launch {
            (application as GyroLinkApp).settingsRepository.settingsFlow.collectLatest { s ->
                settings = s
                applySettingsToUi(s)
            }
        }
        lifecycleScope.launch {
            GyroRuntimeState.serviceRunning.collectLatest { refreshStatus() }
        }
        lifecycleScope.launch {
            GyroRuntimeState.aimingEnabled.collectLatest { refreshStatus() }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
        refreshStatus()
    }

    private fun buildUi(): View {
        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(32))
        }
        scroll.addView(root)

        root.addView(sectionTitle("GyroLink"))

        // Permissions
        root.addView(sectionTitle("Permissions"))
        permA11y = bodyText("Accessibility: …")
        permOverlay = bodyText("Overlay: …")
        permBattery = bodyText("Battery opt: …")
        root.addView(permA11y)
        root.addView(btn("Grant Accessibility") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        root.addView(permOverlay)
        root.addView(btn("Grant Overlay") {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        })
        root.addView(permBattery)
        root.addView(btn("Ignore battery optimization") {
            try {
                startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:$packageName")
                    }
                )
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        })

        // Service
        root.addView(sectionTitle("Service"))
        statusText = bodyText("Status: …")
        root.addView(statusText)
        root.addView(rowButtons(
            "Start" to { GyroForegroundService.start(this@MainActivity) },
            "Stop" to { GyroForegroundService.stop(this@MainActivity) }
        ))
        root.addView(btn("Toggle Aiming") { GyroRuntimeState.toggleAiming() })

        // Sensitivity
        root.addView(sectionTitle("Sensitivity"))
        sensLabel = bodyText("Sensitivity: 1.80")
        sensBar = seek(20, 600) { v ->
            val s = v / 100f
            sensLabel.text = "Sensitivity: ${"%.2f".format(s)}"
        }
        root.addView(sensLabel)
        root.addView(sensBar)
        root.addView(btn("Apply sensitivity") {
            val s = sensBar.progress / 100f
            lifecycleScope.launch {
                (application as GyroLinkApp).settingsRepository.update {
                    it.copy(sensitivityX = s, sensitivityY = s)
                }
            }
        })

        deadLabel = bodyText("Deadzone: 0.015")
        deadBar = seek(0, 80) { v ->
            deadLabel.text = "Deadzone: ${"%.3f".format(v / 1000f)}"
        }
        root.addView(deadLabel)
        root.addView(deadBar)
        root.addView(btn("Apply deadzone") {
            val d = deadBar.progress / 1000f
            lifecycleScope.launch {
                (application as GyroLinkApp).settingsRepository.update { it.copy(deadzone = d) }
            }
        })

        smoothLabel = bodyText("Smoothing: 0.35")
        smoothBar = seek(0, 90) { v ->
            smoothLabel.text = "Smoothing: ${"%.2f".format(v / 100f)}"
        }
        root.addView(smoothLabel)
        root.addView(smoothBar)
        root.addView(btn("Apply smoothing") {
            val sm = smoothBar.progress / 100f
            lifecycleScope.launch {
                (application as GyroLinkApp).settingsRepository.update { it.copy(smoothing = sm) }
            }
        })

        // Toggles
        root.addView(sectionTitle("Options"))
        invertSwitch = Switch(this).apply { text = "Invert Y" }
        holdSwitch = Switch(this).apply { text = "Hold-to-aim" }
        regionSwitch = Switch(this).apply { text = "Show look-region outline" }
        bootSwitch = Switch(this).apply { text = "Auto-start on boot" }
        invertSwitch.setOnCheckedChangeListener { _, c ->
            lifecycleScope.launch {
                (application as GyroLinkApp).settingsRepository.update { it.copy(invertY = c) }
            }
        }
        holdSwitch.setOnCheckedChangeListener { _, c ->
            lifecycleScope.launch {
                (application as GyroLinkApp).settingsRepository.update { it.copy(holdToAim = c) }
                if (c) GyroRuntimeState.setAimingEnabled(false)
            }
        }
        regionSwitch.setOnCheckedChangeListener { _, c ->
            lifecycleScope.launch {
                (application as GyroLinkApp).settingsRepository.update { it.copy(showRegionPreview = c) }
            }
        }
        bootSwitch.setOnCheckedChangeListener { _, c ->
            lifecycleScope.launch {
                (application as GyroLinkApp).settingsRepository.update { it.copy(autoStartOnBoot = c) }
            }
        }
        root.addView(invertSwitch)
        root.addView(holdSwitch)
        root.addView(regionSwitch)
        root.addView(bootSwitch)

        // Profiles
        root.addView(sectionTitle("Profiles"))
        profileLabel = bodyText("Active: Default")
        root.addView(profileLabel)
        profileNameInput = EditText(this).apply {
            hint = "New profile name"
            setSingleLine()
        }
        root.addView(profileNameInput)
        root.addView(btn("Save current as profile") {
            val name = profileNameInput.text.toString().trim().ifBlank { settings.activeProfileName }
            lifecycleScope.launch {
                (application as GyroLinkApp).settingsRepository.saveCurrentAsProfile(name)
                Toast.makeText(this@MainActivity, "Saved \"$name\"", Toast.LENGTH_SHORT).show()
            }
        })
        root.addView(btn("Load Free Fire") {
            lifecycleScope.launch {
                (application as GyroLinkApp).settingsRepository.loadProfile("Free Fire")
            }
        })
        root.addView(btn("Load COD Mobile") {
            lifecycleScope.launch {
                (application as GyroLinkApp).settingsRepository.loadProfile("COD Mobile")
            }
        })

        // Calibration
        root.addView(sectionTitle("Calibration"))
        root.addView(bodyText("Place phone flat & still, then calibrate."))
        biasLabel = bodyText("Bias: …")
        root.addView(biasLabel)
        root.addView(btn("Calibrate (1.2 s)") {
            val engine = GyroForegroundService.sharedEngine
            if (engine == null) {
                Toast.makeText(this, "Start the service first", Toast.LENGTH_SHORT).show()
                return@btn
            }
            if (calibrating) return@btn
            calibrating = true
            Toast.makeText(this, "Hold still…", Toast.LENGTH_SHORT).show()
            engine.startCalibration { bx, by, bz ->
                lifecycleScope.launch {
                    (application as GyroLinkApp).settingsRepository.setBias(bx, by, bz)
                    calibrating = false
                    Toast.makeText(this@MainActivity, "Calibration saved", Toast.LENGTH_SHORT).show()
                }
            }
        })

        // Look region
        root.addView(sectionTitle("Look region"))
        root.addView(btn("Draw look region on screen") {
            startActivity(Intent(this, RegionPickerActivity::class.java))
        })
        root.addView(rowButtons(
            "Right" to {
                lifecycleScope.launch {
                    (application as GyroLinkApp).settingsRepository.setLookRegion(0.55f, 0.15f, 0.95f, 0.75f)
                }
            },
            "Left" to {
                lifecycleScope.launch {
                    (application as GyroLinkApp).settingsRepository.setLookRegion(0.05f, 0.15f, 0.45f, 0.75f)
                }
            },
            "Full" to {
                lifecycleScope.launch {
                    (application as GyroLinkApp).settingsRepository.setLookRegion(0.1f, 0.1f, 0.9f, 0.9f)
                }
            }
        ))

        root.addView(bodyText("Tip: Start → calibrate → set region → open game → tap/hold G bubble."))

        return scroll
    }

    private fun applySettingsToUi(s: AppSettings) {
        sensBar.progress = (s.sensitivityX * 100).toInt().coerceIn(20, 600)
        sensLabel.text = "Sensitivity: ${"%.2f".format(s.sensitivityX)}"
        deadBar.progress = (s.deadzone * 1000).toInt().coerceIn(0, 80)
        deadLabel.text = "Deadzone: ${"%.3f".format(s.deadzone)}"
        smoothBar.progress = (s.smoothing * 100).toInt().coerceIn(0, 90)
        smoothLabel.text = "Smoothing: ${"%.2f".format(s.smoothing)}"
        invertSwitch.isChecked = s.invertY
        holdSwitch.isChecked = s.holdToAim
        regionSwitch.isChecked = s.showRegionPreview
        bootSwitch.isChecked = s.autoStartOnBoot
        profileLabel.text = "Active: ${s.activeProfileName}"
        biasLabel.text =
            "Bias: X=${"%.4f".format(s.biasX)} Y=${"%.4f".format(s.biasY)} Z=${"%.4f".format(s.biasZ)}"
    }

    private fun refreshStatus() {
        if (!::statusText.isInitialized) return
        val running = GyroRuntimeState.serviceRunning.value
        val aiming = GyroRuntimeState.aimingEnabled.value
        statusText.text = when {
            !running -> "Status: Service stopped"
            aiming -> "Status: Aiming ON"
            settings.holdToAim -> "Status: Hold bubble to aim"
            else -> "Status: Service running – aiming OFF"
        }
    }

    private fun refreshPermissions() {
        if (!::permA11y.isInitialized) return
        permA11y.text = "Accessibility: " + if (isAccessibilityEnabled()) "OK" else "REQUIRED"
        permOverlay.text =
            "Overlay: " + if (Settings.canDrawOverlays(this)) "OK" else "REQUIRED"
        permBattery.text =
            "Battery opt: " + if (isBatteryIgnored()) "Ignored" else "Tap to ignore"
    }

    private fun isAccessibilityEnabled(): Boolean {
        val am = getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager
        val enabled = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_GENERIC)
        return enabled.any { it.resolveInfo.serviceInfo.packageName == packageName }
    }

    private fun isBatteryIgnored(): Boolean {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(packageName)
    }

    private fun sectionTitle(t: String): TextView = TextView(this).apply {
        text = t
        textSize = 18f
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(16), 0, dp(8))
        setTextColor(ContextCompat.getColor(this@MainActivity, android.R.color.white))
    }

    private fun bodyText(t: String): TextView = TextView(this).apply {
        text = t
        textSize = 14f
        setPadding(0, dp(4), 0, dp(4))
        setTextColor(0xFFCCCCCC.toInt())
    }

    private fun btn(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4) }
    }

    private fun rowButtons(vararg pairs: Pair<String, () -> Unit>): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            pairs.forEach { (label, action) ->
                addView(Button(this@MainActivity).apply {
                    text = label
                    setOnClickListener { action() }
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
            }
        }

    private fun seek(min: Int, max: Int, onChange: (Int) -> Unit): SeekBar =
        SeekBar(this).apply {
            this.max = max
            if (Build.VERSION.SDK_INT >= 26) this.min = min
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    onChange(progress)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
