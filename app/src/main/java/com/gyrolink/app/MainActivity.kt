package com.gyrolink.app

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier.modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.gyrolink.app.data.AppSettings
import com.gyrolink.app.data.SettingsRepository
import com.gyrolink.app.engine.GyroRuntimeState
import com.gyrolink.app.service.GyroForegroundService
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                GyroLinkScreen(
                    settingsRepository = (application as GyroLinkApp).settingsRepository
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GyroLinkScreen(settingsRepository: SettingsRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val aiming by GyroRuntimeState.aimingEnabled.collectAsState()
    val serviceRunning by GyroRuntimeState.serviceRunning.collectAsState()
    val previewDx by GyroRuntimeState.previewDx.collectAsState()
    val previewDy by GyroRuntimeState.previewDy.collectAsState()

    var localSensX by remember(settings.sensitivityX) { mutableFloatStateOf(settings.sensitivityX) }
    var localSensY by remember(settings.sensitivityY) { mutableFloatStateOf(settings.sensitivityY) }
    var localDeadzone by remember(settings.deadzone) { mutableFloatStateOf(settings.deadzone) }
    var localSmoothing by remember(settings.smoothing) { mutableFloatStateOf(settings.smoothing) }
    var calibrating by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }

    // Accumulated preview position for the crosshair
    var previewPosX by remember { mutableFloatStateOf(0f) }
    var previewPosY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(previewDx, previewDy) {
        previewPosX = (previewPosX + previewDx * 0.6f).coerceIn(-80f, 80f)
        previewPosY = (previewPosY + previewDy * 0.6f).coerceIn(-80f, 80f)
    }
    // Slowly drift back to center when still
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(50)
            previewPosX *= 0.92f
            previewPosY *= 0.92f
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("GyroLink") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Permissions
            Card {
                Column(Modifier = Modifier.padding(16.dp)) {
                    Text("Permissions", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier = Modifier.height(8.dp))
                    PermissionRow(
                        label = "Accessibility (gesture injection)",
                        granted = isAccessibilityEnabled(context),
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                    )
                    PermissionRow(
                        label = "Display over other apps",
                        granted = Settings.canDrawOverlays(context),
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        }
                    )
                    PermissionRow(
                        label = "Ignore battery optimization",
                        granted = isBatteryOptimizationIgnored(context),
                        onClick = { requestIgnoreBatteryOptimization(context) }
                    )
                }
            }

            // Service
            Card {
                Column(Modifier = Modifier.padding(16.dp)) {
                    Text("Service", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { GyroForegroundService.start(context) },
                            enabled = !serviceRunning,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PlayArrow, null)
                            Text(" Start")
                        }
                        Button(
                            onClick = { GyroForegroundService.stop(context) },
                            enabled = serviceRunning,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Stop, null)
                            Text(" Stop")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        when {
                            !serviceRunning -> "Status: Service stopped"
                            aiming -> "Status: Aiming ON"
                            settings.holdToAim -> "Status: Hold bubble to aim"
                            else -> "Status: Service running – aiming OFF"
                        }
                    )
                    if (serviceRunning && !settings.holdToAim) {
                        Spacer(Modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = { GyroRuntimeState.toggleAiming() }) {
                            Text(if (aiming) "Turn Aiming OFF" else "Turn Aiming ON")
                        }
                    }
                }
            }

            // Sensitivity + live preview
            Card {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Sensitivity", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Tilt the phone to see the preview crosshair move. Adjust sliders until it feels right.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    // Preview box
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .background(Color(0xFF1A1A1A))
                            .border(1.dp, Color(0xFF333333)),
                        contentAlignment = Alignment.Center
                    ) {
                        // Center crosshair guides
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cx = size.width / 2
                            val cy = size.height / 2
                            drawLine(Color(0xFF444444), Offset(cx, 0f), Offset(cx, size.height), 1f)
                            drawLine(Color(0xFF444444), Offset(0f, cy), Offset(size.width, cy), 1f)
                        }
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(previewPosX.roundToInt(), previewPosY.roundToInt())
                                }
                                .size(16.dp)
                                .background(Color(0xFF4CAF50), CircleShape)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    SwitchRow(
                        label = "Link X & Y sensitivity",
                        checked = settings.linkSensitivityXY,
                        onCheckedChange = { checked ->
                            scope.launch {
                                settingsRepository.update { it.copy(linkSensitivityXY = checked) }
                            }
                        }
                    )

                    Text("Sensitivity X: ${"%.2f".format(localSensX)}")
                    Slider(
                        value = localSensX,
                        onValueChange = {
                            localSensX = it
                            if (settings.linkSensitivityXY) localSensY = it
                        },
                        onValueChangeFinished = {
                            scope.launch {
                                settingsRepository.update {
                                    it.copy(
                                        sensitivityX = localSensX,
                                        sensitivityY = if (it.linkSensitivityXY) localSensX else localSensY
                                    )
                                }
                            }
                        },
                        valueRange = 0.2f..6f
                    )

                    if (!settings.linkSensitivityXY) {
                        Text("Sensitivity Y: ${"%.2f".format(localSensY)}")
                        Slider(
                            value = localSensY,
                            onValueChange = { localSensY = it },
                            onValueChangeFinished = {
                                scope.launch {
                                    settingsRepository.update { it.copy(sensitivityY = localSensY) }
                                }
                            },
                            valueRange = 0.2f..6f
                        )
                    }

                    Text("Deadzone: ${"%.3f".format(localDeadzone)}")
                    Slider(
                        value = localDeadzone,
                        onValueChange = { localDeadzone = it },
                        onValueChangeFinished = {
                            scope.launch {
                                settingsRepository.update { it.copy(deadzone = localDeadzone) }
                            }
                        },
                        valueRange = 0f..0.08f
                    )

                    Text("Smoothing: ${"%.2f".format(localSmoothing)}")
                    Slider(
                        value = localSmoothing,
                        onValueChange = { localSmoothing = it },
                        onValueChangeFinished = {
                            scope.launch {
                                settingsRepository.update { it.copy(smoothing = localSmoothing) }
                            }
                        },
                        valueRange = 0f..0.9f
                    )
                }
            }

            // Profiles
            Card {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Profiles", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Active: ${settings.activeProfileName}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    settings.profiles.forEach { profile ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(profile.name)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedButton(onClick = {
                                    scope.launch { settingsRepository.loadProfile(profile.name) }
                                }) { Text("Load") }
                                if (settings.profiles.size > 1) {
                                    OutlinedButton(onClick = {
                                        scope.launch { settingsRepository.deleteProfile(profile.name) }
                                    }) { Text("Del") }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newProfileName,
                        onValueChange = { newProfileName = it },
                        label = { Text("New profile name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(onClick = {
                        val name = newProfileName.trim().ifBlank { settings.activeProfileName }
                        scope.launch {
                            settingsRepository.saveCurrentAsProfile(name)
                            newProfileName = ""
                            Toast.makeText(context, "Saved \"$name\"", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Text("Save current as profile")
                    }
                }
            }

            // Toggles
            Card {
                Column(modifier = Modifier.padding(16.dp)) {
                    SwitchRow(
                        label = "Invert Y axis",
                        checked = settings.invertY,
                        onCheckedChange = { c ->
                            scope.launch { settingsRepository.update { it.copy(invertY = c) } }
                        }
                    )
                    SwitchRow(
                        label = "Hold-to-aim (press bubble)",
                        checked = settings.holdToAim,
                        onCheckedChange = { c ->
                            scope.launch {
                                settingsRepository.update { it.copy(holdToAim = c) }
                                if (c) GyroRuntimeState.setAimingEnabled(false)
                            }
                        }
                    )
                    SwitchRow(
                        label = "Show look-region outline",
                        checked = settings.showRegionPreview,
                        onCheckedChange = { c ->
                            scope.launch {
                                settingsRepository.update { it.copy(showRegionPreview = c) }
                            }
                        }
                    )
                    SwitchRow(
                        label = "Auto-start on boot",
                        checked = settings.autoStartOnBoot,
                        onCheckedChange = { c ->
                            scope.launch {
                                settingsRepository.update { it.copy(autoStartOnBoot = c) }
                            }
                        }
                    )
                }
            }

            // Calibration
            Card {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Calibration", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Place phone flat & still, then calibrate (~1.2 s).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            val engine = GyroForegroundService.sharedEngine
                            if (engine == null) {
                                Toast.makeText(
                                    context,
                                    "Start the service first",
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@Button
                            }
                            calibrating = true
                            Toast.makeText(context, "Hold still…", Toast.LENGTH_SHORT).show()
                            engine.startCalibration { bx, by, bz ->
                                scope.launch {
                                    settingsRepository.setBias(bx, by, bz)
                                    calibrating = false
                                    Toast.makeText(context, "Calibration saved", Toast.LENGTH_SHORT)
                                        .show()
                                }
                            }
                        },
                        enabled = !calibrating
                    ) {
                        Text(if (calibrating) "Calibrating…" else "Calibrate (1.2 s)")
                    }
                    Text(
                        "Bias: X=${"%.4f".format(settings.biasX)}  " +
                                "Y=${"%.4f".format(settings.biasY)}  " +
                                "Z=${"%.4f".format(settings.biasZ)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            // Look region
            Card {
                Column(Modifier = Modifier.padding(16.dp)) {
                    Text("Look region", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "L=${"%.0f".format(settings.lookRegionLeft * 100)}%  " +
                                "T=${"%.0f".format(settings.lookRegionTop * 100)}%  " +
                                "R=${"%.0f".format(settings.lookRegionRight * 100)}%  " +
                                "B=${"%.0f".format(settings.lookRegionBottom * 100)}%",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier = Modifier.height(8.dp))
                    Button(onClick = {
                        context.startActivity(Intent(context, RegionPickerActivity::class.java))
                    }) {
                        Text("Draw look region on screen")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            scope.launch {
                                settingsRepository.setLookRegion(0.55f, 0.15f, 0.95f, 0.75f)
                            }
                        }) { Text("Right") }
                        OutlinedButton(onClick = {
                            scope.launch {
                                settingsRepository.setLookRegion(0.05f, 0.15f, 0.45f, 0.75f)
                            }
                        }) { Text("Left") }
                        OutlinedButton(onClick = {
                            scope.launch {
                                settingsRepository.setLookRegion(0.1f, 0.1f, 0.9f, 0.9f)
                            }
                        }) { Text("Full") }
                    }
                }
            }

            Text(
                "Tip: Start service → calibrate → set region → open game → tap/hold the G bubble.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (granted) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.padding(4.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
        if (!granted) {
            OutlinedButton(onClick = onClick) { Text("Grant") }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun isAccessibilityEnabled(context: Context): Boolean {
    val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    val enabled = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_GENERIC)
    return enabled.any { it.resolveInfo.serviceInfo.packageName == context.packageName }
}

private fun isBatteryOptimizationIgnored(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

private fun requestIgnoreBatteryOptimization(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
}
