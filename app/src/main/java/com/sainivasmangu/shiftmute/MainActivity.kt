package com.sainivasmangu.shiftmute

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.json.JSONArray
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val scheduleStore = ScheduleDataStore(this)
        scheduleStore.promoteNextWeekShiftIfMonday()
        SaturdayReminderReceiver.ensureChannel(this)
        SaturdayReminderReceiver.scheduleSaturdayReminder(this)

        setContent {
            val context = LocalContext.current
            val isDark = isSystemInDarkTheme()
            val colorScheme = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && isDark -> dynamicDarkColorScheme(context)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !isDark -> dynamicLightColorScheme(context)
                isDark -> darkColorScheme()
                else -> lightColorScheme()
            }

            MaterialTheme(colorScheme = colorScheme) {
                ShiftMuteApp(scheduleStore = scheduleStore)
            }
        }
    }
}

private enum class AppTab(val icon: ImageVector, val label: String) {
    HOME(Icons.Default.Home, "Home"),
    HISTORY(Icons.Default.Notifications, "History")
}

@Composable
private fun ShiftMuteApp(scheduleStore: ScheduleDataStore) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = AppTab.entries

    val scheduleState by scheduleStore.state.collectAsState()
    var evaluation by remember { mutableStateOf(scheduleStore.evaluateState()) }
    var targetApps by remember { mutableStateOf(AppScanner.getTargetApps(context)) }
    var logs by remember { mutableStateOf(loadMutedLogs(context)) }
    var listenerEnabled by remember { mutableStateOf(isNotificationListenerEnabled(context)) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    fun refreshAll() {
        scheduleStore.promoteNextWeekShiftIfMonday()
        scheduleStore.refresh()
        evaluation = scheduleStore.evaluateState()
        targetApps = AppScanner.getTargetApps(context)
        logs = loadMutedLogs(context)
        listenerEnabled = isNotificationListenerEnabled(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshAll()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(scheduleState) {
        evaluation = scheduleStore.evaluateState()
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTabIndex == index,
                        onClick = {
                            selectedTabIndex = index
                            if (tab == AppTab.HISTORY) {
                                logs = loadMutedLogs(context)
                            }
                        },
                        icon = { Icon(imageVector = tab.icon, contentDescription = tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        when (tabs[selectedTabIndex]) {
            AppTab.HOME -> HomeTab(
                modifier = Modifier.padding(innerPadding),
                state = scheduleState,
                evaluation = evaluation,
                listenerEnabled = listenerEnabled,
                targetApps = targetApps,
                onSelectShift = { shift ->
                    scheduleStore.setCurrentShift(shift)
                },
                onToggleMaster = { enabled ->
                    scheduleStore.setMasterEnabled(enabled)
                },
                onToggleCompOff = { active ->
                    if (active) {
                        scheduleStore.setCompOffWindow(null, null)
                    } else {
                        val now = System.currentTimeMillis()
                        scheduleStore.setCompOffWindow(now, now + 8L * 60L * 60L * 1000L)
                    }
                },
                onOpenListenerSettings = {
                    context.startActivity(
                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                },
                onRequestPostNotifications = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                },
                onTestSaturdayReminder = {
                    SaturdayReminderReceiver.ensureChannel(context)
                    SaturdayReminderReceiver.triggerTestReminder(context)
                }
            )

            AppTab.HISTORY -> HistoryTab(
                modifier = Modifier.padding(innerPadding),
                logs = logs,
                onClear = {
                    clearMutedLogs(context)
                    logs = emptyList()
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeTab(
    modifier: Modifier,
    state: ShiftScheduleState,
    evaluation: ShiftEvaluationResult,
    listenerEnabled: Boolean,
    targetApps: List<ScannedApp>,
    onSelectShift: (ShiftType) -> Unit,
    onToggleMaster: (Boolean) -> Unit,
    onToggleCompOff: (Boolean) -> Unit,
    onOpenListenerSettings: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onTestSaturdayReminder: () -> Unit
) {
    val compOffActive = state.hasActiveCompOff()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (evaluation.state == NotificationState.MUTED) "MUTED" else "ALLOWED",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${evaluation.reason} · ${evaluation.untilLabel}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        Switch(
                            checked = state.isMasterEnabled,
                            onCheckedChange = onToggleMaster
                        )
                    }
                    state.nextWeekShift?.let { next ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Queued for Monday: ${next.label}",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Shift", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ShiftType.entries.forEach { shift ->
                            FilterChip(
                                selected = state.currentShift == shift,
                                onClick = { onSelectShift(shift) },
                                label = { Text(shift.label) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { onToggleCompOff(compOffActive) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (compOffActive) "End Comp-Off Override" else "Comp-Off Override (8h)")
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (listenerEnabled) "Listener: Active" else "Listener: Disabled",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Button(
                        onClick = onOpenListenerSettings,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Notification Access Settings")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onRequestPostNotifications,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Alert Perm")
                        }
                        OutlinedButton(
                            onClick = onTestSaturdayReminder,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Test Sat 6PM")
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Watched Apps (${targetApps.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (targetApps.isEmpty()) {
            item {
                Text(
                    text = "No Microsoft or Telegram packages installed on this emulator.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        } else {
            items(targetApps, key = { it.packageName }) { app ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(app.appName, fontWeight = FontWeight.Medium)
                        Text(
                            text = app.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryTab(
    modifier: Modifier,
    logs: List<MutedNotificationEntry>,
    onClear: () -> Unit
) {
    val formatter = remember { DateTimeFormatter.ofPattern("HH:mm") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Muted (12h)", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onClear, enabled = logs.isNotEmpty()) {
                Text("Clear")
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        if (logs.isEmpty()) {
            Text(
                text = "No muted alerts in the last 12 hours.",
                style = MaterialTheme.typography.bodyMedium
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(logs, key = { it.id }) { item ->
                    val timeStr = Instant.ofEpochMilli(item.postedAtEpochMs)
                        .atZone(ZoneId.systemDefault())
                        .toLocalTime()
                        .format(formatter)
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(item.appLabel.ifBlank { item.packageName }, fontWeight = FontWeight.SemiBold)
                                Text(timeStr, style = MaterialTheme.typography.bodySmall)
                            }
                            if (item.title.isNotBlank()) {
                                Text(item.title, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (item.text.isNotBlank()) {
                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun isNotificationListenerEnabled(context: android.content.Context): Boolean {
    val enabled = Settings.Secure.getString(
        context.contentResolver,
        "enabled_notification_listeners"
    ).orEmpty()
    return enabled.contains(context.packageName)
}

private fun logFile(context: android.content.Context): File =
    File(context.filesDir, "muted_notifications_v1.json")

private fun loadMutedLogs(context: android.content.Context): List<MutedNotificationEntry> {
    val file = logFile(context)
    if (!file.exists()) return emptyList()
    val cutoff = System.currentTimeMillis() - (12L * 60L * 60L * 1000L)
    return try {
        val array = JSONArray(file.readText())
        buildList(array.length()) {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val postedAt = obj.optLong("postedAtEpochMs", 0L)
                if (postedAt < cutoff) continue
                add(
                    MutedNotificationEntry(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        packageName = obj.optString("packageName", ""),
                        appLabel = obj.optString("appLabel", ""),
                        title = obj.optString("title", ""),
                        text = obj.optString("text", ""),
                        postedAtEpochMs = postedAt
                    )
                )
            }
        }.sortedByDescending { it.postedAtEpochMs }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun clearMutedLogs(context: android.content.Context) {
    val file = logFile(context)
    if (file.exists()) {
        file.writeText("[]")
    }
}