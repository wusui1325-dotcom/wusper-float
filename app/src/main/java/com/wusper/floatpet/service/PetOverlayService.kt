package com.wusper.floatpet.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.wusper.floatpet.MainActivity
import com.wusper.floatpet.WusperFloatApp
import com.wusper.floatpet.model.PetConfig
import com.wusper.floatpet.model.TriggerType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PetOverlayService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: android.view.WindowManager
    private val activeWindows = linkedMapOf<String, PetOverlayWindow>()
    private val intervalJobs = mutableMapOf<String, Job>()
    private var lastBatteryPct = -1

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val engine = WusperFloatApp.instance.logicEngine
            when (intent?.action) {
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                    if (level >= 0 && scale > 0) {
                        val pct = (level * 100) / scale
                        if (pct != lastBatteryPct) {
                            lastBatteryPct = pct
                            engine.onTrigger(TriggerType.BATTERY_CHANGED, param = pct.toString())
                        }
                    }
                }
                Intent.ACTION_POWER_CONNECTED -> {
                    engine.onTrigger(TriggerType.CHARGING_STATE, param = "charging")
                }
                Intent.ACTION_POWER_DISCONNECTED -> {
                    engine.onTrigger(TriggerType.CHARGING_STATE, param = "discharging")
                }
                Intent.ACTION_SCREEN_ON -> {
                    engine.onTrigger(TriggerType.SCREEN_ON)
                }
                Intent.ACTION_SCREEN_OFF -> {
                    engine.onTrigger(TriggerType.SCREEN_OFF)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as android.view.WindowManager
        createNotificationChannel()
        startForegroundCompat()

        val app = WusperFloatApp.instance
        app.logicEngine.onVideoControl = { petId, cmd ->
            activeWindows[petId]?.controlVideo(cmd)
        }
        app.logicEngine.onSyncOverlays = {
            scope.launch { syncWindows(app.repository.pets.value) }
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(systemReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(systemReceiver, filter)
        }

        scope.launch {
            app.repository.pets.collectLatest { pets ->
                syncWindows(pets)
                updateNotificationCount(pets.count { it.enabled })
            }
        }

        scope.launch {
            app.repository.rules.collectLatest { rules ->
                syncIntervalTimers(rules)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val (w, h) = currentDisplaySizePx()
        activeWindows.values.forEach { it.clampToDisplayBounds(w, h) }
    }

    private fun currentDisplaySizePx(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_ALL) {
            val repo = WusperFloatApp.instance.repository
            repo.pets.value.forEach { pet ->
                if (pet.enabled) repo.updatePet(pet.id) { it.copy(enabled = false) }
            }
            stopSelf()
            return START_NOT_STICKY
        }
        syncWindows(WusperFloatApp.instance.repository.pets.value)
        return START_STICKY
    }

    private fun syncWindows(pets: List<PetConfig>) {
        if (!Settings.canDrawOverlays(this)) {
            activeWindows.values.forEach { it.detach() }
            activeWindows.clear()
            return
        }

        val enabledMap = pets.filter { it.enabled && it.mediaPath.isNotBlank() }.associateBy { it.id }

        val toRemove = activeWindows.keys.filterNot { it in enabledMap.keys }
        for (id in toRemove) {
            activeWindows.remove(id)?.detach()
        }

        val repo = WusperFloatApp.instance.repository
        val engine = WusperFloatApp.instance.logicEngine
        val (dispW, dispH) = currentDisplaySizePx()

        for ((id, pet) in enabledMap) {
            val existing = activeWindows[id]
            if (existing != null) {
                existing.update(pet)
                existing.clampToDisplayBounds(dispW, dispH)
            } else {
                val win = PetOverlayWindow(
                    context = this,
                    windowManager = windowManager,
                    initialConfig = pet,
                    onTransformCommit = { pid, x, y, wDp, hDp ->
                        repo.updatePet(pid) {
                            it.copy(xPx = x, yPx = y, widthDp = wDp, heightDp = hDp)
                        }
                    },
                    onTap = { pid -> engine.onTrigger(TriggerType.PET_TAP, petId = pid) },
                    onDoubleTap = { pid -> engine.onTrigger(TriggerType.PET_DOUBLE_TAP, petId = pid) },
                    onLongPress = { pid -> engine.onTrigger(TriggerType.PET_LONG_PRESS, petId = pid) },
                )
                win.attach()
                win.clampToDisplayBounds(dispW, dispH)
                activeWindows[id] = win
            }
        }
    }

    private fun syncIntervalTimers(rules: List<com.wusper.floatpet.model.LogicRule>) {
        intervalJobs.values.forEach { it.cancel() }
        intervalJobs.clear()
        val engine = WusperFloatApp.instance.logicEngine
        rules.filter { it.enabled && it.trigger.type == TriggerType.TIME_INTERVAL }.forEach { rule ->
            val seconds = rule.trigger.param.trim().toLongOrNull()?.coerceIn(3L, 86400L) ?: 30L
            intervalJobs[rule.id] = scope.launch(Dispatchers.Default) {
                while (isActive) {
                    delay(seconds * 1000L)
                    engine.onTrigger(TriggerType.TIME_INTERVAL, param = rule.trigger.param)
                }
            }
        }
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL_ID,
            "桌寵懸浮服務",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "保持桌寵在桌面穩定運行"
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(activeCount: Int): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, PetOverlayService::class.java).apply { action = ACTION_STOP_ALL },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("Wusper Float")
            .setContentText("運行中桌寵：$activeCount 個")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "全部暫停", stopIntent)
            .build()
    }

    private fun startForegroundCompat() {
        val notif = buildNotification(WusperFloatApp.instance.repository.pets.value.count { it.enabled })
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun updateNotificationCount(activeCount: Int) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification(activeCount))
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(systemReceiver)
        } catch (_: Exception) {
        }
        activeWindows.values.forEach { it.detach() }
        activeWindows.clear()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "wusper_float_overlay"
        private const val NOTIF_ID = 7001
        const val ACTION_STOP_ALL = "com.wusper.float.ACTION_STOP_ALL"

        fun sync(context: Context) {
            val hasEnabled = WusperFloatApp.instance.repository.pets.value.any { it.enabled }
            val intent = Intent(context, PetOverlayService::class.java)
            if (hasEnabled && Settings.canDrawOverlays(context)) {
                context.startForegroundService(intent)
            } else {
                context.stopService(intent)
            }
        }
    }
}
