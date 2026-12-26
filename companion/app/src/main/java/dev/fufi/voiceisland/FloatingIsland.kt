package dev.fufi.voiceisland

import android.app.KeyguardManager
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.provider.Settings
import android.view.*
import android.widget.*
import kotlin.math.roundToInt

internal class FloatingIsland(
    private val context: Context,
    private val control: (String, Boolean, String) -> Unit
) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private val lock = context.getSystemService(KeyguardManager::class.java)
    private fun dp(n: Int) = (n * context.resources.displayMetrics.density).roundToInt()
    private val window = WindowManager.LayoutParams(
        -2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_SECURE,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(4) }
    private fun pill(hex: String) = GradientDrawable().apply {
        setColor(Color.parseColor(hex))
        cornerRadius = dp(24).toFloat()
    }
    private fun row() = LinearLayout(context).apply { gravity = Gravity.CENTER }
    private fun label(size: Float) = TextView(context).apply {
        textSize = size
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        setSingleLine()
        ellipsize = android.text.TextUtils.TruncateAt.END
    }
    private val root = row().apply {
        orientation = LinearLayout.VERTICAL
        background = pill("#101117")
        setPadding(dp(10), dp(3), dp(10), dp(3))
    }
    private val title = label(15f)
    private val faces = row()
    private val actions = row()
    private val timer = Chronometer(context).apply { setTextColor(Color.WHITE); textSize = 14f }
    private var expanded = false
    private var attached = false
    private var current: VoiceIslandSpec.NotificationSpec? = null
    private val wave = object : View(context) {
        val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeWidth = dp(3).toFloat()
        }
        val bars = FloatArray(6)
        override fun onDraw(canvas: Canvas) {
            val state = current ?: return
            val snapshot = CallService.currentSnapshot
            val levels = if (snapshot.usingRealFft) snapshot.waveLevels else
                VoiceIslandSpec.synthesizeSpeechBands(SystemClock.uptimeMillis() / 1000.0)
            brush.color = when {
                state.fullMuted -> Color.rgb(255, 103, 128)
                state.speaking -> Color.rgb(53, 233, 142)
                else -> Color.LTGRAY
            }
            for (i in bars.indices) {
                val target = if (state.speaking) levels.getOrNull(i) ?: 0f else 0f
                bars[i] += (target - bars[i]) * .35f
                val x = width * (i + .5f) / 6
                val half = dp(1) + bars[i] * height * .38f
                canvas.drawLine(x, height / 2f - half, x, height / 2f + half, brush)
            }
            if (state.speaking || bars.any { it > .01f }) postInvalidateOnAnimation()
        }
    }

    init {
        val header = row()
        header.addView(wave, dp(36), dp(30))
        header.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(timer)
        root.addView(header, -1, dp(36))
        root.addView(faces, -1, -2)
        root.addView(actions, -1, -2)
        root.setOnClickListener {
            expanded = !expanded
            layout()
            if (runCatching { wm.updateViewLayout(root, window) }.isFailure) hide()
        }
    }

    private fun layout() {
        window.width = if (expanded) minOf(dp(360), wm.currentWindowMetrics.bounds.width() - dp(16))
            else if (current?.showDuration == true) dp(148) else dp(68)
        val mode = if (expanded) View.VISIBLE else View.GONE
        title.visibility = mode
        faces.visibility = mode
        actions.visibility = mode
        root.contentDescription = if (expanded) "Anruf einklappen" else "Anruf aufklappen"
    }

    fun hide() {
        timer.stop()
        if (attached) runCatching { wm.removeViewImmediate(root) }
        attached = false
        expanded = false
        current = null
    }

    fun show(spec: VoiceIslandSpec.NotificationSpec, state: VoiceIslandSpec.CallState): Boolean {
        if (!context.getSharedPreferences("floating", 0).getBoolean("enabled", false) ||
            !Settings.canDrawOverlays(context) || lock.isKeyguardLocked) {
            hide()
            return false
        }
        return runCatching {
            if (current?.channelId != spec.channelId) expanded = false
            if (current?.startedAt != spec.startedAt)
                timer.base = SystemClock.elapsedRealtime() - (System.currentTimeMillis() - spec.startedAt).coerceAtLeast(0L)
            current = spec
            timer.visibility = if (spec.showDuration) View.VISIBLE else View.GONE
            if (spec.showDuration) timer.start() else timer.stop()
            title.text = VoiceIslandSpec.formatCallEventBanner(state.lastEvent, System.currentTimeMillis()) ?: spec.title
            wave.invalidate()
            layout()
            faces.removeAllViews()
            val count = minOf(8, state.members.size)
            val more = state.memberCount - count
            val size = minOf(dp(44), (minOf(dp(360), wm.currentWindowMetrics.bounds.width()) - dp(76)) / maxOf(1, count))
            for (member in state.members.take(8)) {
                val face = FrameLayout(context)
                val color = when {
                    member.soundboard -> "#398BFF"
                    member.speaking -> "#38E794"
                    else -> "#363849"
                }
                face.background = pill(color)
                val photo = ImageView(context).apply {
                    background = pill("#292C37")
                    clipToOutline = true
                    contentDescription = member.name
                }
                face.addView(photo, FrameLayout.LayoutParams(-1, -1).apply { setMargins(dp(2),dp(2),dp(2),dp(2)) })
                val image = AvatarLoader.cached(member.avatarUrl)
                if (image != null) photo.setImageBitmap(image)
                else face.addView(label(12f).apply { text = member.name.take(1) }, -1, -1)
                if (member.muted || member.deafened) {
                    val badge = ImageView(context).apply {
                        setImageResource(if (member.deafened) R.drawable.ic_headset_off else R.drawable.ic_mic_off)
                        setColorFilter(Color.WHITE)
                        background = pill(if (member.deafened) "#BF3154" else "#484E66")
                        setPadding(dp(2),dp(2),dp(2),dp(2))
                    }
                    face.addView(badge, FrameLayout.LayoutParams(dp(16),dp(16),Gravity.BOTTOM or Gravity.END))
                }
                faces.addView(face, LinearLayout.LayoutParams(size, size).apply { marginEnd = dp(2) })
            }
            if (more > 0) faces.addView(label(12f).apply { text = "+$more" })
            actions.removeAllViews()
            actions.setPadding(0,dp(9),0,dp(6))
            fun button(name: String, color: String, action: String, value: Boolean) {
                val view = label(13f).apply {
                    text = name
                    background = pill(color)
                    setOnClickListener {
                        if (!lock.isKeyguardLocked && current?.channelId == spec.channelId)
                            control(action, value, spec.channelId)
                    }
                }
                actions.addView(view, LinearLayout.LayoutParams(0,dp(46),1f).apply {
                    setMargins(dp(2),0,dp(2),0)
                })
            }
            if (spec.showLeave) button("Auflegen", "#CF304D", "leave", true)
            if (spec.showMute) button(if (state.selfMuted) "Mikro an" else "Stumm", "#215ED2", "mute", spec.muteTargetValue)
            if (spec.showDeafen) button(if (state.selfDeafened) "Ton an" else "Full Mute", "#6342BD", "deafen", spec.deafenTargetValue)
            if (attached) wm.updateViewLayout(root, window) else wm.addView(root, window)
            attached = true
            true
        }.getOrElse { hide(); false }
    }
}
