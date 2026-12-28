package dev.fufi.voiceisland

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import org.json.JSONObject
import java.net.BindException
import java.security.SecureRandom
import java.util.concurrent.CopyOnWriteArraySet

class CallService : Service() {
    data class ServiceSnapshot(
        val running: Boolean = false,
        val connected: Boolean = false,
        val connectionDetail: String = "Dienst gestoppt",
        val activeCallTitle: String = "",
        val activeGuildName: String = "",
        val activeChannelId: String = "",
        val activeKind: String = "",
        val startedAt: Long = 0L,
        val muted: Boolean = false,
        val deafened: Boolean = false,
        val selfMuted: Boolean = false,
        val selfDeafened: Boolean = false,
        val serverMuted: Boolean = false,
        val serverDeafened: Boolean = false,
        val speaking: Boolean = false,
        val selfSpeaking: Boolean = false,
        val speakingNames: List<String> = emptyList(),
        val memberCount: Int = 0,
        val members: List<VoiceIslandSpec.CallMember> = emptyList(),
        val lastEvent: VoiceIslandSpec.CallEvent? = null,
        val video: Boolean = false,
        val screenShare: Boolean = false,
        val isTesting: Boolean = false,
        val isFallback: Boolean = false,
        val hasPromotableCharacteristics: Boolean? = null,
        val isFlagPromotedOngoing: Boolean? = null,
        val lastError: String = ""
    )

    private lateinit var notifier: VoiceLiveNotification
    private val manager get() = getSystemService(NotificationManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var server: LocalServer? = null
    private var dismissedChannelId: String? = null
    private var testState: VoiceIslandSpec.CallState? = null
    private var lastCallState: VoiceIslandSpec.CallState? = null
    private var activeRenderState: VoiceIslandSpec.CallState? = null
    private var lastPosted: VoiceIslandSpec.NotificationSpec? = null
    private val clearEventRunnable = Runnable {
        val state = activeRenderState ?: return@Runnable
        render(state.copy(lastEvent = null))
    }

    private val inspectPosted = Runnable {
        val active = runCatching {
            manager.activeNotifications.firstOrNull { it.id == VoiceLiveNotification.CALL_ID }?.notification
        }.getOrNull() ?: return@Runnable
        val diag = notifier.inspectPromotion(active)
        updateSnapshot {
            it.copy(
                hasPromotableCharacteristics = diag.hasPromotableCharacteristics,
                isFlagPromotedOngoing = diag.isFlagPromotedOngoing,
                isFallback = lastPosted?.isFallback == true || diag.isFlagPromotedOngoing == false
            )
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        notifier = VoiceLiveNotification(this)
        notifier.ensureChannels()
        showIdle()
        updateSnapshot { it.copy(running = true, lastError = "", connectionDetail = "Starte lokalen Server…") }
        startServer()
    }

    private fun startServer() {
        server?.stop()
        server = null
        try {
            server = LocalServer(
                token = token(this),
                onState = { message ->
                    main.post {
                        val parsed = parseState(message)
                        lastCallState = parsed
                        if (testState == null) render(parsed)
                    }
                },
                onConnection = { connected, detail ->
                    main.post {
                        updateSnapshot {
                            it.copy(
                                running = true,
                                connected = connected,
                                connectionDetail = detail
                            )
                        }
                    }
                }
            ).also { it.start() }
        } catch (e: BindException) {
            val msg = "Port ${Protocol.DEFAULT_PORT} bereits belegt"
            updateSnapshot { it.copy(running = false, connected = false, lastError = msg, connectionDetail = msg) }
            stopSelf()
        } catch (e: Exception) {
            val msg = "Serverfehler: ${e.message ?: e.javaClass.simpleName}"
            updateSnapshot { it.copy(running = false, connected = false, lastError = msg, connectionDetail = msg) }
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_MUTE -> handleControl("mute", intent.getBooleanExtra("value", true), intent.getStringExtra("channelId").orEmpty())
            ACTION_DEAFEN -> handleControl("deafen", intent.getBooleanExtra("value", true), intent.getStringExtra("channelId").orEmpty())
            ACTION_LEAVE -> handleControl("leave", true, intent.getStringExtra("channelId").orEmpty())
            ACTION_DISMISSED -> {
                val ch = intent.getStringExtra("channelId").orEmpty()
                if (ch.isNotEmpty() && ch == activeRenderState?.channelId) {
                    if (testState != null) stopTestCall()
                    else {
                        dismissedChannelId = ch
                        showIdle()
                    }
                }
            }
            ACTION_TEST -> startTestCall()
            ACTION_TEST_SPEAK -> toggleTestSpeaking()
            ACTION_TEST_EVENT -> triggerTestEvent()
            ACTION_TEST_STOP -> stopTestCall()
            ACTION_RELOAD_TOKEN -> {
                lastCallState = null
                if (testState == null) render(null)
                startServer()
            }
            ACTION_REFRESH -> {
                render(testState ?: lastCallState)
            }
            ACTION_STOP -> {
                testState = null
                lastCallState = null
                dismissedChannelId = null
                stopForeground(STOP_FOREGROUND_REMOVE)
                notifier.cancel(VoiceLiveNotification.CALL_ID)
                notifier.cancel(VoiceLiveNotification.IDLE_ID)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    private fun handleControl(action: String, value: Boolean, channelId: String) {
        if (channelId.isEmpty() || channelId != activeRenderState?.channelId) return
        val testing = testState
        if (testing != null) {
            when (action) {
                "mute" -> {
                    testState = testing.copy(muted = value, selfMuted = value)
                    syncTestProfile()
                }
                "deafen" -> {
                    testState = testing.copy(
                        deafened = value,
                        selfDeafened = value,
                        muted = if (value) true else testing.selfMuted
                    )
                    syncTestProfile()
                }
                "leave" -> stopTestCall()
            }
            return
        }
        server?.command(action, value, channelId)
    }

    private fun syncTestProfile() {
        val state = testState ?: return
        val talking = state.speaking && !state.muted && !state.deafened
        testState = state.copy(
            selfSpeaking = talking,
            members = state.members.map {
                if (it.isMe) it.copy(muted = state.muted, deafened = state.deafened, speaking = talking) else it
            }
        )
        render(testState)
    }

    private fun startTestCall() {
        dismissedChannelId = null
        testState = VoiceIslandSpec.CallState(
            inCall = true,
            channelId = "test-channel",
            kind = "guild",
            title = "Testanruf",
            guildName = "Voice Island",
            muted = false,
            deafened = false,
            selfMuted = false,
            selfDeafened = false,
            speaking = false,
            selfSpeaking = false,
            speakingNames = emptyList(),
            memberCount = 8,
            members = listOf(
                VoiceIslandSpec.CallMember(id = "me", name = "Du", isMe = true),
                VoiceIslandSpec.CallMember(id = "u2", name = "Alex", video = true),
                VoiceIslandSpec.CallMember(id = "u3", name = "Mia", muted = true),
                VoiceIslandSpec.CallMember(id = "u4", name = "Jonas", deafened = true, muted = true),
                VoiceIslandSpec.CallMember("u5", "Noah", screenShare = true),
                VoiceIslandSpec.CallMember("u6", "Kim"),
                VoiceIslandSpec.CallMember("u7", "Ella"),
                VoiceIslandSpec.CallMember("u8", "Ben")
            ),
            video = false,
            screenShare = false,
            startedAt = System.currentTimeMillis(),
            showDuration = true,
            showMicStatus = true,
            showSpeakingIndicator = true,
            showMute = true,
            showDeafen = true,
            showLeave = true,
            lockscreenPublic = true,
            allowFallback = true
        )
        render(testState)
    }

    private fun toggleTestSpeaking() {
        val testing = testState ?: return
        val next = !testing.speaking
        val updatedMembers = testing.members.map { m ->
            when (m.id) {
                "me" -> m.copy(speaking = next && !testing.muted && !testing.deafened)
                "u2" -> m.copy(speaking = next)
                else -> m.copy(speaking = false)
            }
        }
        testState = testing.copy(
            speaking = next,
            selfSpeaking = next && !testing.muted && !testing.deafened,
            speakingNames = if (next) listOf("Du", "Alex") else emptyList(),
            members = updatedMembers
        )
        render(testState)
    }


    private fun triggerTestEvent() {
        val testing = testState ?: return
        val joining = testing.members.none { it.id == "guest" }
        val roster = if (joining) testing.members + VoiceIslandSpec.CallMember("guest", "Sam")
            else testing.members.filterNot { it.id == "guest" }
        val evt = VoiceIslandSpec.CallEvent(if (joining) "join" else "leave", "Sam", System.currentTimeMillis())
        testState = testing.copy(lastEvent = evt, members = roster, memberCount = roster.size)
        render(testState)
    }

    private fun stopTestCall() {
        testState = null
        main.removeCallbacks(clearEventRunnable)
        render(lastCallState)
    }

    override fun onDestroy() {
        activeRenderState = null
        main.removeCallbacks(clearEventRunnable)
        server?.stop()
        server = null
        main.removeCallbacksAndMessages(null)
        notifier.cancel(VoiceLiveNotification.CALL_ID)
        updateSnapshot {
            ServiceSnapshot(
                running = false,
                connected = false,
                connectionDetail = "Dienst gestoppt",
                lastError = it.lastError
            )
        }
        super.onDestroy()
    }

    private fun startForegroundCompat(id: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(id, notification)
        }
    }

    private fun showIdle() {
        main.removeCallbacks(clearEventRunnable)
        main.removeCallbacks(inspectPosted)
        lastPosted = null
        activeRenderState = null
        val openSettings = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        startForegroundCompat(VoiceLiveNotification.IDLE_ID, notifier.buildIdleNotification(openSettings))
        notifier.cancel(VoiceLiveNotification.CALL_ID)
        updateSnapshot {
            it.copy(
                activeCallTitle = "",
                activeGuildName = "",
                activeChannelId = "",
                activeKind = "",
                startedAt = 0L,
                muted = false,
                deafened = false,
                selfMuted = false,
                selfDeafened = false,
                serverMuted = false,
                serverDeafened = false,
                speaking = false,
                selfSpeaking = false,
                speakingNames = emptyList(),
                memberCount = 0,
                members = emptyList(),
                lastEvent = null,
                video = false,
                screenShare = false,
                isTesting = testState != null,
                isFallback = false,
                hasPromotableCharacteristics = null,
                isFlagPromotedOngoing = null
            )
        }
    }

    private fun servicePendingIntent(action: String, reqCode: Int, value: Boolean, channelId: String): PendingIntent {
        val intent = Intent(this, CallService::class.java)
            .setAction(action)
            .setIdentifier("$channelId:$value")
            .putExtra("value", value)
            .putExtra("channelId", channelId)
        return PendingIntent.getService(
            this,
            reqCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun render(state: VoiceIslandSpec.CallState?) {
        main.removeCallbacks(clearEventRunnable)
        if (state == null || !state.inCall || state.channelId != dismissedChannelId) {
            dismissedChannelId = null
        }
        val now = System.currentTimeMillis()
        val spec = VoiceIslandSpec.buildNotificationSpec(
            state = state,
            canPromote = notifier.canPostPromoted(),
            dismissedChannelId = dismissedChannelId,
            nowMs = now
        )
        if (state == null || spec == null) {
            if (activeRenderState != null) showIdle()
            return
        }

        activeRenderState = state
        val event = state.lastEvent
        if (event != null && VoiceIslandSpec.formatCallEventBanner(event, now) != null) {
            main.postDelayed(clearEventRunnable, VoiceIslandSpec.EVENT_TTL_MS - (now - event.at))
        }

        // Repost only when visible system content changes. SystemUI owns the timer and icon.
        val changed = spec != lastPosted
        if (changed) {
            postCallNotification(spec)
            lastPosted = spec
            main.removeCallbacks(inspectPosted)
            main.postDelayed(inspectPosted, 350L)
        }
        updateSnapshot {
            it.copy(
                activeCallTitle = spec.title,
                activeGuildName = state.guildName,
                activeChannelId = spec.channelId,
                activeKind = state.kind,
                startedAt = spec.startedAt,
                muted = state.muted,
                deafened = state.deafened,
                selfMuted = state.selfMuted,
                selfDeafened = state.selfDeafened,
                serverMuted = state.serverMuted,
                serverDeafened = state.serverDeafened,
                speaking = spec.speaking,
                selfSpeaking = state.selfSpeaking,
                speakingNames = state.speakingNames,
                memberCount = state.memberCount,
                members = state.members,
                lastEvent = event?.takeIf { VoiceIslandSpec.formatCallEventBanner(it, now) != null },
                video = state.video,
                screenShare = state.screenShare,
                isTesting = testState != null,
                isFallback = if (changed) spec.isFallback else it.isFallback,
                hasPromotableCharacteristics = if (changed) null else it.hasPromotableCharacteristics,
                isFlagPromotedOngoing = if (changed) null else it.isFlagPromotedOngoing
            )
        }
    }

    private fun postCallNotification(spec: VoiceIslandSpec.NotificationSpec) {
        val mutePi = if (spec.showMute) servicePendingIntent(ACTION_MUTE, 1, spec.muteTargetValue, spec.channelId) else null
        val deafenPi = if (spec.showDeafen) servicePendingIntent(ACTION_DEAFEN, 2, spec.deafenTargetValue, spec.channelId) else null
        val leavePi = if (spec.showLeave) servicePendingIntent(ACTION_LEAVE, 3, true, spec.channelId) else null
        val deletePi = servicePendingIntent(ACTION_DISMISSED, 4, true, spec.channelId)

        val notification = notifier.buildCallNotification(
            spec = spec,
            openAppIntent = PendingIntent.getActivity(
                this, 10, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            ),
            deleteIntent = deletePi,
            muteIntent = mutePi,
            deafenIntent = deafenPi,
            leaveIntent = leavePi,
        )
        startForegroundCompat(VoiceLiveNotification.CALL_ID, notification)
        notifier.cancel(VoiceLiveNotification.IDLE_ID)
    }

    private fun parseState(message: JSONObject?): VoiceIslandSpec.CallState? {
        if (message == null || !message.optBoolean("inCall")) return null
        val muted = message.optBoolean("muted")
        val deafened = message.optBoolean("deafened")
        val namesArray = message.optJSONArray("speakingNames")
        val speakingNames = mutableListOf<String>()
        if (namesArray != null) {
            for (i in 0 until minOf(namesArray.length(), 3)) {
                val item = namesArray.optString(i).trim()
                if (item.isNotEmpty()) speakingNames.add(item)
            }
        }
        val membersArray = message.optJSONArray("members")
        val members = mutableListOf<VoiceIslandSpec.CallMember>()
        if (membersArray != null) {
            for (i in 0 until minOf(membersArray.length(), 12)) {
                val obj = membersArray.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val name = obj.optString("name").trim().ifEmpty { "Nutzer" }
                members.add(
                    VoiceIslandSpec.CallMember(
                        id = id.ifEmpty { "m-$i" },
                        name = name,
                        avatarUrl = obj.optString("avatarUrl", ""),
                        muted = obj.optBoolean("muted", false),
                        deafened = obj.optBoolean("deafened", false),
                        speaking = obj.optBoolean("speaking", false),
                        video = obj.optBoolean("video", false),
                        screenShare = obj.optBoolean("screenShare", false),
                        soundboard = obj.optBoolean("soundboard", false),
                        isMe = obj.optBoolean("isMe", false)
                    )
                )
            }
        }
        val eventObj = message.optJSONObject("event")
        val lastEvent = if (eventObj != null) {
            val eType = eventObj.optString("type", "")
            val eName = eventObj.optString("name", "")
            val eAt = eventObj.optLong("at", 0L)
            if (eType.isNotEmpty() && eName.isNotEmpty() && eAt > 0L) {
                VoiceIslandSpec.CallEvent(type = eType, name = eName, at = eAt)
            } else null
        } else null
        return VoiceIslandSpec.CallState(
            inCall = true,
            channelId = message.optString("channelId"),
            kind = message.optString("kind", "guild"),
            title = message.optString("title", "Discord-Anruf"),
            guildName = message.optString("guildName", ""),
            muted = muted,
            deafened = deafened,
            selfMuted = message.optBoolean("selfMuted", muted),
            selfDeafened = message.optBoolean("selfDeafened", deafened),
            serverMuted = message.optBoolean("serverMuted", false),
            serverDeafened = message.optBoolean("serverDeafened", false),
            speaking = message.optBoolean("speaking", false),
            selfSpeaking = message.optBoolean("selfSpeaking", false),
            speakingNames = speakingNames,
            memberCount = message.optInt("memberCount", 0).coerceAtLeast(0),
            members = members,
            lastEvent = lastEvent,
            video = message.optBoolean("video", false),
            screenShare = message.optBoolean("screenShare", false),
            startedAt = message.optLong("startedAt", System.currentTimeMillis()),
            showDuration = message.optBoolean("duration", true),
            showMicStatus = message.optBoolean("micStatus", true),
            showSpeakingIndicator = message.optBoolean("speakingIndicator", true),
            showMute = message.optBoolean("mute", true),
            showDeafen = message.optBoolean("deafen", true),
            showLeave = message.optBoolean("leave", true),
            lockscreenPublic = message.optBoolean("lockscreen", true),
            allowFallback = message.optBoolean("fallback", true)
        )
    }

    companion object {
        const val ACTION_MUTE = "dev.fufi.voiceisland.MUTE"
        const val ACTION_DEAFEN = "dev.fufi.voiceisland.DEAFEN"
        const val ACTION_LEAVE = "dev.fufi.voiceisland.LEAVE"
        const val ACTION_DISMISSED = "dev.fufi.voiceisland.DISMISSED"
        const val ACTION_TEST = "dev.fufi.voiceisland.TEST"
        const val ACTION_TEST_SPEAK = "dev.fufi.voiceisland.TEST_SPEAK"
        const val ACTION_TEST_EVENT = "dev.fufi.voiceisland.TEST_EVENT"
        const val ACTION_TEST_STOP = "dev.fufi.voiceisland.TEST_STOP"
        const val ACTION_RELOAD_TOKEN = "dev.fufi.voiceisland.RELOAD_TOKEN"
        const val ACTION_REFRESH = "dev.fufi.voiceisland.REFRESH"
        const val ACTION_STOP = "dev.fufi.voiceisland.STOP"

        private const val PREFS = "pairing"
        private const val KEY_TOKEN = "token"
        private const val KEY_APPEARANCE_MODE = "appearance_mode"
        private const val KEY_REDUCED_TRANSPARENCY = "reduced_transparency"
        private const val KEY_AUDIO_PITCH_FFT = "audio_pitch_fft"

        @Volatile
        var currentSnapshot: ServiceSnapshot = ServiceSnapshot()
            private set

        private val listeners = CopyOnWriteArraySet<(ServiceSnapshot) -> Unit>()

        fun addStatusListener(listener: (ServiceSnapshot) -> Unit) {
            listeners.add(listener)
            listener(currentSnapshot)
        }

        fun removeStatusListener(listener: (ServiceSnapshot) -> Unit) {
            listeners.remove(listener)
        }

        private fun updateSnapshot(transform: (ServiceSnapshot) -> ServiceSnapshot) {
            val next = transform(currentSnapshot)
            currentSnapshot = next
            listeners.forEach { it(next) }
        }

        fun token(context: Context): String {
            val prefs = context.getSharedPreferences(PREFS, MODE_PRIVATE)
            return prefs.getString(KEY_TOKEN, null) ?: generateAndSaveToken(context)
        }

        fun generateAndSaveToken(context: Context): String {
            val next = ByteArray(16)
                .also { SecureRandom().nextBytes(it) }
                .joinToString("") { "%02x".format(it) }
            context.getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_TOKEN, next).apply()
            return next
        }

        fun appearanceMode(context: Context): String =
            context.getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_APPEARANCE_MODE, "system") ?: "system"

        fun setAppearanceMode(context: Context, mode: String) {
            context.getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_APPEARANCE_MODE, mode).apply()
        }

        fun isReducedTransparency(context: Context): Boolean =
            context.getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_REDUCED_TRANSPARENCY, false)

        fun setReducedTransparency(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_REDUCED_TRANSPARENCY, enabled).apply()
        }

        fun isAudioPitchEnabled(context: Context): Boolean =
            context.getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_AUDIO_PITCH_FFT, false)

        fun setAudioPitchEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_AUDIO_PITCH_FFT, enabled).apply()
        }
    }
}
