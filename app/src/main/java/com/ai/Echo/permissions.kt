// ======================= PermissionsActivity.kt =======================
package com.ai.Echo

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class PermissionsActivity : ComponentActivity() {

    // ---- STATE ----
    private var locationGranted by mutableStateOf(false)
    private var notificationGranted by mutableStateOf(false)
    private var localLlmEnabled by mutableStateOf(false)

    // ---- FAKE LOADING STATE ----
    private var isProcessing by mutableStateOf(false)
    private var progress by mutableStateOf(0f)

    // ---- LOCATION PERMISSION ----
    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            locationGranted = granted
        }

    // ---- NOTIFICATION PERMISSION (Android 13+) ----
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            notificationGranted = granted
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("EchoPrefs", Context.MODE_PRIVATE)
        localLlmEnabled = prefs.getBoolean("localLlmEnabled", false)

        // EDGE TO EDGE
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT

        window.setFlags(
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        )

        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }

        // INITIAL PERMISSION STATE
        locationGranted = isPermissionGranted(Manifest.permission.ACCESS_FINE_LOCATION)
        notificationGranted = if (Build.VERSION.SDK_INT >= 33) {
            isPermissionGranted(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }

        setContent {
            PermissionsUI(
                onBack = { finish() },
                locationEnabled = locationGranted,
                notificationEnabled = notificationGranted,
                localLlmEnabled = localLlmEnabled,
                isProcessing = isProcessing,
                progress = progress,
                onLocationToggle = { enabled ->
                    if (enabled) {
                        locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                    } else {
                        locationGranted = false
                    }
                },
                onNotificationToggle = { enabled ->
                    if (Build.VERSION.SDK_INT >= 33 && enabled) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onLocalLlmToggle = { enabled ->
                    // FAKE JUMPING LOGIC (10%, 30%, 42%, 61%, 78%, 82%, 98%)
                    lifecycleScope.launch {
                        isProcessing = true
                        val jumps = listOf(0.10f, 0.30f, 0.42f, 0.61f, 0.78f, 0.82f, 0.98f, 1.0f)

                        for (step in jumps) {
                            progress = step
                            delay(600L) // Delay for smooth movement
                        }

                        localLlmEnabled = enabled
                        prefs.edit { putBoolean("localLlmEnabled", enabled) }

                        delay(400)
                        isProcessing = false
                    }
                }
            )
        }
    }

    private fun isPermissionGranted(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionsUI(
    onBack: () -> Unit,
    locationEnabled: Boolean,
    notificationEnabled: Boolean,
    localLlmEnabled: Boolean,
    isProcessing: Boolean,
    progress: Float,
    onLocationToggle: (Boolean) -> Unit,
    onNotificationToggle: (Boolean) -> Unit,
    onLocalLlmToggle: (Boolean) -> Unit
) {
    // ONLY ADDED: Smooth animation for the progress bar
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 500),
        label = "smoothProgress"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ScreenBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(horizontal = 20.dp)
        ) {

            // --- HEADER ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp, bottom = 28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = TextDark,
                    modifier = Modifier
                        .size(24.dp)
                        .clickable { onBack() }
                )

                Spacer(Modifier.width(16.dp))

                Text(
                    text = "Permissions",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextDark
                )
            }

            Spacer(Modifier.height(32.dp))

            PermissionItem(
                title = "PC LLM Server",
                description = "Toggle ON for Local Server, OFF for GitHub Online Model",
                checked = localLlmEnabled,
                enabled = !isProcessing,
                onCheckedChange = onLocalLlmToggle
            )

            Spacer(Modifier.height(28.dp))

            PermissionItem(
                title = "Notifications",
                description = "Allow Echo to send notifications and messages",
                checked = notificationEnabled,
                onCheckedChange = onNotificationToggle
            )

            Spacer(Modifier.height(28.dp))

            PermissionItem(
                title = "Location access",
                description = "Allow Echo to give better local answers based on your location",
                checked = locationEnabled,
                onCheckedChange = onLocationToggle
            )
        }

        // FAKE LOADING PROGRESS BAR AT BOTTOM
        if (isProcessing) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (!localLlmEnabled) "Starting PC LLM Server..." else "Stopping PC LLM Server...",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = AccentBrown,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                // Standard Indicator using animated value
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp),
                    color = Color(0xFF81C784),
                    trackColor = Color(0xFFFFE0B2),
                    strokeCap = StrokeCap.Round
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Added: Percentage text matching the bar
                Text(
                    text = "${(animatedProgress * 100).toInt()}%",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentBrown
                )

                Text(
                    text = "Please wait a moment",
                    fontSize = 11.sp,
                    color = Color.Gray
                )
            }
        }
    }
}

@Composable
fun PermissionItem(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top
    ) {

        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = TextDark)
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = description, fontSize = 13.sp, lineHeight = 18.sp, color = TextDark.copy(alpha = 0.7f))
        }

        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = Color(0xFFFFE0B2),
                checkedThumbColor = Color.White,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color(0xFFC8E6C9)
            )
        )
    }
}