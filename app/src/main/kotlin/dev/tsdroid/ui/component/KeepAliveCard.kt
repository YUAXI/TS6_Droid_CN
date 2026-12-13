package dev.tsdroid.ui.component

import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.tsdroid.han.R
import dev.tsdroid.service.KeepAliveStats
import kotlinx.coroutines.delay

/**
 * "后台保活" — the switch that keeps a session alive across an app kill, and the self-check that
 * explains *why* it still gets killed when it does.
 *
 * The rows are not decoration: on a Chinese ROM a foreground service is only half the story, and the
 * things that actually decide whether the process survives (battery exemption, a visible ongoing
 * notification, exact alarms, the overlay, the vendor's own auto-start switch) are spread over four
 * system screens. Each row both reports its state and opens the screen that fixes it, so a user who
 * says "我开了白名单还是被杀" can see which of the other five is still missing. The numbers at the
 * bottom are the proof: did the watchdog actually bring the session back, and how long has this
 * process been alive?
 */
@Composable
fun KeepAliveSection(
    keepAlive: Boolean,
    onKeepAliveChange: (Boolean) -> Unit,
    wallpaper: ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val stats = remember(context) { KeepAliveStats(context) }
    var checks by remember(context) { mutableStateOf(readChecks(context)) }
    var report by remember(context) { mutableStateOf(stats.report()) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }

    // Coming back from a system page is the moment a permission may have changed; the record may also
    // have been updated by a resurrection while the screen was in the background.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                checks = readChecks(context)
                report = stats.report()
                now = System.currentTimeMillis()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Keeps "本次进程已运行" honest without re-reading storage every frame.
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000L)
            now = System.currentTimeMillis()
        }
    }

    GlassCard(modifier = modifier.fillMaxWidth(), wallpaper = wallpaper) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            Text(
                text = stringResource(R.string.keep_alive_section),
                style = MaterialTheme.typography.labelLarge,
                color = LocalContentColor.current.copy(alpha = 0.75f),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.keep_alive_switch),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = stringResource(R.string.keep_alive_switch_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalContentColor.current.copy(alpha = 0.72f),
                    )
                }
                Switch(checked = keepAlive, onCheckedChange = onKeepAliveChange)
            }

            KeepAliveCheckRow(
                label = stringResource(R.string.keep_alive_check_battery),
                description = null,
                ready = checks.batteryExempt,
                onClick = { openBatteryOptimizationSettings(context) },
            )
            KeepAliveCheckRow(
                label = stringResource(R.string.keep_alive_check_notification),
                description = stringResource(R.string.keep_alive_check_notification_desc),
                ready = checks.notifications,
                onClick = { openNotificationSettings(context) },
            )
            KeepAliveCheckRow(
                label = stringResource(R.string.keep_alive_check_exact_alarm),
                description = stringResource(R.string.keep_alive_check_exact_alarm_desc),
                ready = checks.exactAlarms,
                onClick = { openExactAlarmSettings(context) },
            )
            KeepAliveCheckRow(
                label = stringResource(R.string.keep_alive_check_overlay),
                description = stringResource(R.string.keep_alive_check_overlay_desc),
                ready = checks.overlay,
                onClick = { openOverlaySettings(context) },
            )
            // The vendor switch cannot be read by any app; the row opens the closest screen instead
            // of pretending to know.
            KeepAliveCheckRow(
                label = stringResource(R.string.keep_alive_check_autostart),
                description = stringResource(R.string.keep_alive_check_autostart_desc),
                ready = null,
                onClick = { openAutoStartSettings(context) },
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .height(1.dp)
                    .background(LocalContentColor.current.copy(alpha = 0.12f)),
            )

            Text(
                text = stringResource(R.string.keep_alive_stats_title),
                style = MaterialTheme.typography.labelLarge,
                color = LocalContentColor.current.copy(alpha = 0.75f),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            KeepAliveStatsRow(
                label = stringResource(R.string.keep_alive_stats_runtime),
                // A record that was never written yet (the bookkeeping runs off the main thread at
                // process start) would otherwise read as "has been running since 1970".
                value = formatRuntime(
                    if (report.processStartedAt > 0L) {
                        (now - report.processStartedAt).coerceAtLeast(0L)
                    } else {
                        0L
                    },
                ),
            )
            KeepAliveStatsRow(
                label = stringResource(R.string.keep_alive_stats_recovered),
                value = report.autoRecoveries.toString(),
            )
            KeepAliveStatsRow(
                label = stringResource(R.string.keep_alive_stats_kills),
                value = report.uncleanKills.toString(),
            )
            KeepAliveStatsRow(
                label = stringResource(R.string.keep_alive_stats_last_kill),
                value = if (report.lastKillAt <= 0L) {
                    stringResource(R.string.keep_alive_stats_never)
                } else {
                    DateUtils.getRelativeTimeSpanString(
                        report.lastKillAt,
                        now,
                        DateUtils.MINUTE_IN_MILLIS,
                    ).toString()
                },
            )
            if (report.resumeAttempts > 0) {
                Text(
                    text = stringResource(
                        R.string.keep_alive_stats_attempts,
                        report.resumeAttempts,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

/** One platform permission the keep-alive depends on. `ready = null` means "cannot be read". */
@Composable
private fun KeepAliveCheckRow(
    label: String,
    description: String?,
    ready: Boolean?,
    onClick: () -> Unit,
) {
    val statusColor = when (ready) {
        true -> MaterialTheme.colorScheme.primary
        false -> MaterialTheme.colorScheme.error
        null -> LocalContentColor.current.copy(alpha = 0.6f)
    }
    val statusText = when (ready) {
        true -> stringResource(R.string.keep_alive_state_ready)
        false -> stringResource(R.string.keep_alive_state_missing)
        null -> stringResource(R.string.keep_alive_state_unknown)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(statusColor, CircleShape),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalContentColor.current.copy(alpha = 0.65f),
                )
            }
        }
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodySmall,
            color = statusColor,
        )
    }
}

@Composable
private fun KeepAliveStatsRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = LocalContentColor.current.copy(alpha = 0.72f),
            modifier = Modifier.weight(1f),
        )
        Text(text = value, style = MaterialTheme.typography.bodySmall)
    }
}

/** "1 小时 3 分" without an extra set of plural strings: `DateUtils` already speaks the locale. */
private fun formatRuntime(millis: Long): String {
    if (millis <= 0L) return "00:00"
    return DateUtils.formatElapsedTime(millis / 1000)
}

private data class KeepAliveChecks(
    val batteryExempt: Boolean,
    val notifications: Boolean,
    val exactAlarms: Boolean,
    val overlay: Boolean,
)

private fun readChecks(context: Context): KeepAliveChecks = KeepAliveChecks(
    batteryExempt = isIgnoringBatteryOptimizations(context),
    notifications = NotificationManagerCompat.from(context).areNotificationsEnabled(),
    exactAlarms = canScheduleExactAlarms(context),
    overlay = canDrawOverlays(context),
)

private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val manager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
    return runCatching { manager.isIgnoringBatteryOptimizations(context.packageName) }
        .getOrDefault(false)
}

private fun canDrawOverlays(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

private fun canScheduleExactAlarms(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
    return runCatching { manager.canScheduleExactAlarms() }.getOrDefault(false)
}

private fun openBatteryOptimizationSettings(context: Context) {
    val direct = Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:${context.packageName}"),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    // Some ROMs refuse the direct dialog; the exemption list is the fallback.
    if (!launch(context, direct)) {
        launch(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
}

private fun openNotificationSettings(context: Context) {
    launch(
        context,
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
    )
}

private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        launch(
            context,
            Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:${context.packageName}"),
            ),
        )
    } else {
        openAppDetails(context)
    }
}

private fun openOverlaySettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        launch(
            context,
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            ),
        )
    } else {
        openAppDetails(context)
    }
}

/**
 * The vendor's auto-start screen, which has no public API.
 *
 * Every ROM ships its own activity name; the first one that resolves wins, and anything that does not
 * resolve (a new ROM, a renamed activity) falls back to the app's own details page, where the switch
 * lives under "Battery"/"Permissions" on every one of these skins.
 */
private fun openAutoStartSettings(context: Context) {
    for (component in AUTO_START_SCREENS) {
        val intent = Intent().apply {
            this.component = component
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (context.packageManager.resolveActivity(intent, 0) != null && launch(context, intent)) {
            return
        }
    }
    openAppDetails(context)
}

private fun openAppDetails(context: Context) = launch(
    context,
    Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}"),
    ),
)

private fun launch(context: Context, intent: Intent): Boolean = try {
    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: Throwable) {
    false
}

private val AUTO_START_SCREENS = listOf(
    // MIUI / HyperOS
    ComponentName(
        "com.miui.securitycenter",
        "com.miui.permcenter.autostart.AutoStartManagementActivity",
    ),
    // MIUI battery saver whitelist
    ComponentName(
        "com.miui.powerkeeper",
        "com.miui.powerkeeper.ui.HiddenAppsConfigActivity",
    ),
    // EMUI / HarmonyOS
    ComponentName(
        "com.huawei.systemmanager",
        "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
    ),
    ComponentName(
        "com.huawei.systemmanager",
        "com.huawei.systemmanager.optimize.process.ProtectActivity",
    ),
    // Honor
    ComponentName(
        "com.hihonor.systemmanager",
        "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
    ),
    // ColorOS (new / old package names)
    ComponentName(
        "com.coloros.safecenter",
        "com.coloros.safecenter.permission.startup.StartupAppListActivity",
    ),
    ComponentName(
        "com.coloros.safecenter",
        "com.coloros.safecenter.startupapp.StartupAppListActivity",
    ),
    ComponentName(
        "com.oppo.safe",
        "com.oppo.safe.permission.startup.StartupAppListActivity",
    ),
    // vivo / iQOO
    ComponentName(
        "com.vivo.permissionmanager",
        "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
    ),
    ComponentName(
        "com.iqoo.secure",
        "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity",
    ),
    // Meizu
    ComponentName("com.meizu.safe", "com.meizu.safe.permission.SmartBGActivity"),
    // Letv
    ComponentName(
        "com.letv.android.letvsafe",
        "com.letv.android.letvsafe.AutobootManageActivity",
    ),
    // Samsung
    ComponentName(
        "com.samsung.android.lool",
        "com.samsung.android.sm.ui.battery.BatteryActivity",
    ),
)
