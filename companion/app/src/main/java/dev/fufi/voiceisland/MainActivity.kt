package dev.fufi.voiceisland

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 48, 48, 48) }
        status = TextView(this).apply { textSize = 16f }
        box.addView(status)
        fun button(label: String, run: () -> Unit) =
            box.addView(Button(this).apply { text = label; setOnClickListener { run() } })
        fun service(action: String?) = startForegroundService(Intent(this, CallService::class.java).setAction(action))

        button("1. Dienst starten") { service(null) }
        button("2. Kopplungscode kopieren") {
            val clip = ClipData.newPlainText("Kopplungscode", CallService.token(this))
            if (Build.VERSION.SDK_INT >= 33) clip.description.extras =
                PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
            getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        }
        button("3. Island testen") { service("test") }
        button("Live-Update-Einstellungen") {
            try {
                startActivity(Intent("android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS")
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
        }
        button("Dienst beenden") { service("stop") }
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(box) })
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    }

    override fun onResume() {
        super.onResume()
        val manager = getSystemService(NotificationManager::class.java)
        val promoted = Build.VERSION.SDK_INT >= 36 && manager.canPostPromotedNotifications()
        status.text = "Benachrichtigungen: ${if (manager.areNotificationsEnabled()) "erlaubt" else "blockiert"}\n" +
            "Live Updates: ${if (promoted) "erlaubt" else "nicht erlaubt / nicht verfügbar"}"
    }
}
