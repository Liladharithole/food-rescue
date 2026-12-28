package com.foodrescue.watcher.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.foodrescue.watcher.alert.AlertDispatcher
import com.foodrescue.watcher.alert.LocalAlarmChannel
import com.foodrescue.watcher.alert.WebhookAlertChannel
import com.foodrescue.watcher.data.DealHistoryStore
import com.foodrescue.watcher.data.PrefsManager
import com.foodrescue.watcher.model.DealAlert
import com.foodrescue.watcher.service.FoodRescueAccessibilityService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val WatcherColorScheme = lightColorScheme(
    primary = Color(0xFFD93829),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD6),
    onPrimaryContainer = Color(0xFF410002),
    secondary = Color(0xFF2E7D32),
    surface = Color(0xFFFAFAFA),
    background = Color(0xFFF5F5F7)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LocalAlarmChannel.ensureChannel(this)
        val prefs = PrefsManager(this)
        val historyStore = DealHistoryStore(this)

        setContent {
            MaterialTheme(colorScheme = WatcherColorScheme) {
                WatcherSetupScreen(
                    prefs = prefs,
                    historyStore = historyStore
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WatcherSetupScreen(
    prefs: PrefsManager,
    historyStore: DealHistoryStore
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var watcherEnabled by remember { mutableStateOf(prefs.isWatcherEnabled) }
    var keywords by remember { mutableStateOf(prefs.keywordsCsv) }
    var maxPrice by remember { mutableStateOf(if (prefs.maxPriceInr > 0) prefs.maxPriceInr.toString() else "") }
    var cooldown by remember { mutableStateOf(prefs.cooldownSeconds.toString()) }
    var webhookUrl by remember { mutableStateOf(prefs.webhookUrl) }
    var autoRefresh by remember { mutableStateOf(prefs.autoRefreshEnabled) }
    var refreshInterval by remember { mutableStateOf(prefs.autoRefreshIntervalSeconds.toString()) }
    var savedMessage by remember { mutableStateOf("") }
    var recentDeals by remember { mutableStateOf(historyStore.getRecent()) }
    var serviceRunning by remember { mutableStateOf(FoodRescueAccessibilityService.isServiceRunning) }

    fun checkNotificationPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    var hasNotificationPermission by remember { mutableStateOf(checkNotificationPermission()) }

    // Refresh service status, notification permission, and deal history when returning from Settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                serviceRunning = FoodRescueAccessibilityService.isServiceRunning
                hasNotificationPermission = checkNotificationPermission()
                recentDeals = historyStore.getRecent()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    val testDispatcher = remember {
        AlertDispatcher(
            channels = listOf(
                LocalAlarmChannel(),
                WebhookAlertChannel { webhookUrl.trim() }
            )
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Food Rescue Watcher",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Real-time Zomato deal monitor",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Service Status & Permissions Card
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Watcher Service",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (serviceRunning) {
                                    "Monitoring Zomato in real time"
                                } else {
                                    "Enable Accessibility to start watching"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        StatusPill(active = serviceRunning)
                    }

                    Button(
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            if (serviceRunning) "Manage Accessibility Settings"
                            else "Enable in Accessibility Settings"
                        )
                    }

                    if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        FilledTonalButton(
                            onClick = {
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Grant Notification Permission")
                        }
                    }
                }
            }

            // 2. Configuration Card
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Active Monitoring",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Pause or resume detection anytime",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = watcherEnabled,
                            onCheckedChange = {
                                watcherEnabled = it
                                prefs.isWatcherEnabled = it
                            }
                        )
                    }

                    HorizontalDivider()

                    OutlinedTextField(
                        value = keywords,
                        onValueChange = { keywords = it },
                        label = { Text("Match Keywords (comma-separated)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = maxPrice,
                        onValueChange = { maxPrice = it.filter(Char::isDigit) },
                        label = { Text("Max Price in ₹ (blank = any price)") },
                        placeholder = { Text("e.g. 200") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = cooldown,
                        onValueChange = { cooldown = it.filter(Char::isDigit) },
                        label = { Text("Alert Cooldown (seconds)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = webhookUrl,
                        onValueChange = { webhookUrl = it },
                        label = { Text("Optional Webhook / ntfy.sh URL") },
                        placeholder = { Text("https://ntfy.sh/my-food-rescue-topic") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto Pull-to-Refresh Zomato",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Swipes down periodically when Zomato is open",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = autoRefresh,
                            onCheckedChange = {
                                autoRefresh = it
                                prefs.autoRefreshEnabled = it
                            }
                        )
                    }

                    if (autoRefresh) {
                        OutlinedTextField(
                            value = refreshInterval,
                            onValueChange = { refreshInterval = it.filter(Char::isDigit) },
                            label = { Text("Refresh Interval (seconds, min 5)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                prefs.keywordsCsv = keywords
                                prefs.maxPriceInr = maxPrice.toIntOrNull() ?: 0
                                prefs.cooldownSeconds = cooldown.toIntOrNull()
                                    ?: PrefsManager.DEFAULT_COOLDOWN_SECONDS
                                prefs.webhookUrl = webhookUrl
                                prefs.autoRefreshEnabled = autoRefresh
                                prefs.autoRefreshIntervalSeconds = refreshInterval.toIntOrNull()
                                    ?: PrefsManager.DEFAULT_REFRESH_SECONDS
                                savedMessage = "Settings saved."
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Save Settings")
                        }

                        OutlinedButton(
                            onClick = {
                                val testAlert = DealAlert(
                                    sourcePackage = "com.application.zomato",
                                    sourceName = "Zomato",
                                    title = "Food Rescue Spotted! (Test)",
                                    snippet = "Test alert: Food Rescue deal detected!",
                                    matchedKeyword = "food rescue"
                                )
                                historyStore.record(testAlert)
                                recentDeals = historyStore.getRecent()
                                testDispatcher.dispatch(context, testAlert)
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors()
                        ) {
                            Text("Test Alert")
                        }
                    }

                    if (savedMessage.isNotEmpty()) {
                        Text(
                            text = savedMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF2E7D32),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // 3. Recent Detections Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Detections",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (recentDeals.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            historyStore.clear()
                            recentDeals = emptyList()
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Clear")
                    }
                }
            }

            if (recentDeals.isEmpty()) {
                OutlinedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = "No deals detected yet. Tap \"Test Alert\" above to verify notifications.",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
                recentDeals.take(10).forEach { deal ->
                    OutlinedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = deal.sourceName,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    text = timeFmt.format(Date(deal.timestampMs)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = deal.snippet,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun StatusPill(active: Boolean) {
    val bgColor = if (active) Color(0xFFE8F5E9) else Color(0xFFFFF3E0)
    val dotColor = if (active) Color(0xFF2E7D32) else Color(0xFFE65100)
    val label = if (active) "ACTIVE" else "INACTIVE"

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = dotColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
