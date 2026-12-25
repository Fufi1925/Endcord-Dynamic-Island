package dev.fufi.voiceisland

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.*
import org.json.JSONObject

class CallService : Service() {
    private var server: LocalServer? = null
    private val main = Handler(Looper.getMainLooper())
    private val manager get() = getSystemService(NotificationManager::class.java)
    private var testing = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        manager.createNotificationChannel(NotificationChannel("idle", "Bereitschaft", NotificationManager.IMPORTANCE_MIN))
        manager.createNotificationChannel(NotificationChannel("call", "Anruf", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { setSound(null, null); enableVibration(false) })
        idle()
        try {
            server = LocalServer(token(this)) { state -> main.post { if (!testing) render(state) } }.also { it.start() }
        } catch (e: Exception) {
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val channel = intent?.getStringExtra("channelId") ?: ""
        when (val action = intent?.action) {
            "mute", "deafen", "leave" ->
                if (testing) { testing = false; idle() }
                else server?.command(action, intent.getBooleanExtra("value", true), channel)
            "test" -> {
                testing = true
                render(JSONObject().put("inCall", true).put("title", "Testanruf").put("channelId", "test")
                    .put("startedAt", System.currentTimeMillis()))
            }
            "stop" -> { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        server?.stop()
        main.removeCallbacksAndMessages(null)
        manager.cancel(CALL_ID)
        super.onDestroy()
    }

    private fun foreground(id: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(id, notification)
    }

    private fun idle() {
        foreground(IDLE_ID, Notification.Builder(this, "idle")
            .setSmallIcon(android.R.drawable.stat_sys_phone_call)
            .setContentTitle("Voice Island wartet auf einen Anruf")
            .setContentIntent(activity(Intent(this, MainActivity::class.java)))
            .build())
        manager.cancel(CALL_ID)
    }

    private fun activity(intent: Intent) =
        PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun action(name: String, value: Boolean, channel: String): PendingIntent =
        PendingIntent.getService(this, listOf("mute", "deafen", "leave").indexOf(name) + 1,
            Intent(this, CallService::class.java).setAction(name)
                .putExtra("value", value).putExtra("channelId", channel),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun endcord(): Intent {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val app = packageManager.queryIntentActivities(launcher, 0)
            .firstOrNull { it.loadLabel(packageManager).toString().equals("Endcord", true) }
        val name = app?.activityInfo?.packageName ?: "com.discord"
        return packageManager.getLaunchIntentForPackage(name) ?: Intent(this, MainActivity::class.java)
    }

    private fun render(state: JSONObject?) {
        if (state == null || !state.optBoolean("inCall")) { idle(); return }
        val promotable = Build.VERSION.SDK_INT >= 36 && manager.canPostPromotedNotifications()
        if (!promotable && !state.optBoolean("fallback", true)) { idle(); return }

        val channel = state.optString("channelId")
        val muted = state.optBoolean("muted")
        val deafened = state.optBoolean("deafened")
        val title = state.optString("title", "Discord-Anruf")
        val visibility = if (state.optBoolean("lockscreen", true)) Notification.VISIBILITY_PUBLIC
            else Notification.VISIBILITY_SECRET
        val builder = Notification.Builder(this, "call")
            .setSmallIcon(android.R.drawable.stat_sys_phone_call)
            .setContentTitle(title)
            .setContentText(if (!state.optBoolean("micStatus", true)) "Im Anruf"
                else if (deafened) "Taub und stumm" else if (muted) "Mikrofon stumm" else "Mikrofon an")
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(visibility)
            .setContentIntent(activity(endcord()))
            .setShowWhen(state.optBoolean("duration", true))
            .setUsesChronometer(state.optBoolean("duration", true))
            .setWhen(state.optLong("startedAt", System.currentTimeMillis()))
        builder.addExtras(Bundle().apply { putBoolean("android.requestPromotedOngoing", true) })

        fun button(label: String, intent: PendingIntent) {
            val b = Notification.Action.Builder(null, label, intent)
            if (Build.VERSION.SDK_INT >= 31) b.setAuthenticationRequired(true)
            builder.addAction(b.build())
        }
        if (state.optBoolean("mute", true))
            button(if (muted) "Unmute" else "Mute", action("mute", !muted, channel))
        if (state.optBoolean("deafen", true))
            button(if (deafened) "Undeafen" else "Deafen", action("deafen", !deafened, channel))

        // CallStyle bringt die Auflegen-Taste selbst mit; ohne diese Taste normale Vorlage
        if (state.optBoolean("leave", true)) {
            val person = Person.Builder().setName(title).setImportant(true).build()
            builder.style = Notification.CallStyle.forOngoingCall(person, action("leave", true, channel))
        }
        foreground(CALL_ID, builder.build())
        manager.cancel(IDLE_ID)
    }

    companion object {
        private const val IDLE_ID = 1
        private const val CALL_ID = 2

        fun token(context: Context): String {
            val prefs = context.getSharedPreferences("pairing", MODE_PRIVATE)
            return prefs.getString("token", null) ?: ByteArray(16)
                .also { java.security.SecureRandom().nextBytes(it) }
                .joinToString("") { "%02x".format(it) }
                .also { prefs.edit().putString("token", it).apply() }
        }
    }
}
