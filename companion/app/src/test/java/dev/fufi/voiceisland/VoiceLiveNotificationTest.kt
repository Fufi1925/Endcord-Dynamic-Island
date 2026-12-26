package dev.fufi.voiceisland

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceLiveNotificationTest {
    @Test
    fun returnsNullWhenNotInCall() {
        assertNull(VoiceIslandSpec.buildNotificationSpec(null, canPromote = true))
        assertNull(VoiceIslandSpec.buildNotificationSpec(VoiceIslandSpec.CallState(inCall = false), canPromote = true))
    }

    @Test
    fun respectsFallbackGating() {
        val state = VoiceIslandSpec.CallState(inCall = true, channelId = "1", allowFallback = false)
        assertNull(VoiceIslandSpec.buildNotificationSpec(state, canPromote = false))
        assertNotNull(VoiceIslandSpec.buildNotificationSpec(state, canPromote = true))

        val withFallback = state.copy(allowFallback = true)
        val spec = VoiceIslandSpec.buildNotificationSpec(withFallback, canPromote = false)!!
        assertTrue(spec.isFallback)
        assertTrue(spec.requestPromotion)
    }

    @Test
    fun respectsDismissedChannelOnlyForSameChannel() {
        val state = VoiceIslandSpec.CallState(inCall = true, channelId = "ch-1")
        assertNull(VoiceIslandSpec.buildNotificationSpec(state, canPromote = true, dismissedChannelId = "ch-1"))
        assertNotNull(VoiceIslandSpec.buildNotificationSpec(state, canPromote = true, dismissedChannelId = "ch-2"))
    }

    @Test
    fun formatsStatusAndButtonsForSelfAndServerStates() {
        val open = VoiceIslandSpec.CallState(
            inCall = true,
            channelId = "1",
            title = "Lounge",
            guildName = "Team",
            kind = "guild",
            memberCount = 3,
            members = listOf(
                VoiceIslandSpec.CallMember(id = "me", name = "Du", isMe = true),
                VoiceIslandSpec.CallMember(id = "u2", name = "Alex", video = true),
                VoiceIslandSpec.CallMember(id = "u3", name = "Mia", muted = true)
            )
        )
        val openSpec = VoiceIslandSpec.buildNotificationSpec(open, canPromote = true)!!
        assertEquals("Lounge", openSpec.title)
        assertEquals("3 im Call", openSpec.contentText)
        assertEquals("Team", openSpec.subText)
        assertEquals("Voice", openSpec.shortCriticalText)
        assertEquals("Stumm", openSpec.muteLabel)
        assertTrue(openSpec.muteTargetValue)
        assertEquals("Full Mute", openSpec.deafenLabel)
        assertTrue(openSpec.deafenTargetValue)
        assertFalse(openSpec.speaking)
        assertTrue(openSpec.useCallStyle)
        assertFalse(openSpec.isFallback)
        assertTrue(openSpec.expandedText.contains("Alex (Video)"))
        assertTrue(openSpec.expandedText.contains("Mia (Stumm)"))

        // Beim Sprechen: KEIN "Spricht"-Text mehr — nur speaking=true für die grüne Waveform!
        val speaking = open.copy(speaking = true, speakingNames = listOf("Du", "Alex"), video = true)
        val speakSpec = VoiceIslandSpec.buildNotificationSpec(speaking, canPromote = true)!!
        assertEquals("3 im Call", speakSpec.contentText)
        assertEquals("Voice", speakSpec.shortCriticalText)
        assertEquals("Team · Video", speakSpec.subText)
        assertTrue(speakSpec.speaking)
        assertFalse(speakSpec.contentText.contains("Spricht", ignoreCase = true))
        assertFalse(speakSpec.shortCriticalText.contains("Spricht", ignoreCase = true))

        val muted = open.copy(muted = true, selfMuted = true)
        val mutedSpec = VoiceIslandSpec.buildNotificationSpec(muted, canPromote = true)!!
        assertEquals("Stumm", mutedSpec.contentText)
        assertEquals("Stumm", mutedSpec.shortCriticalText)
        assertEquals("Stumm aus", mutedSpec.muteLabel)
        assertFalse(mutedSpec.muteTargetValue)

        val serverMuted = open.copy(muted = true, selfMuted = false, serverMuted = true)
        val serverSpec = VoiceIslandSpec.buildNotificationSpec(serverMuted, canPromote = true)!!
        assertEquals("Stumm (Server)", serverSpec.contentText)
        assertEquals("Stumm", serverSpec.shortCriticalText)

        val deaf = open.copy(muted = true, deafened = true, selfMuted = true, selfDeafened = true, speaking = true)
        val deafSpec = VoiceIslandSpec.buildNotificationSpec(deaf, canPromote = true)!!
        assertEquals("Full-Mute", deafSpec.contentText)
        assertEquals("Full-Mute", deafSpec.shortCriticalText)
        assertEquals("Full Mute aus", deafSpec.deafenLabel)
        assertFalse(deafSpec.deafenTargetValue)
        assertFalse(deafSpec.speaking)

        val serverBoth = open.copy(muted = true, deafened = true, serverMuted = true, serverDeafened = true)
        assertEquals("Full-Mute (Server)", VoiceIslandSpec.formatMicStatus(serverBoth))
    }

    @Test
    fun synthesizesDynamicSixBandAppleSpeechLevels() {
        val silent = VoiceIslandSpec.synthesizeSpeechBands(1.2, speakerCount = 0)
        assertEquals(listOf(0f, 0f, 0f, 0f, 0f, 0f), silent)

        val fullMuted = VoiceIslandSpec.synthesizeSpeechBands(1.2, speakerCount = 2, fullMuted = true)
        assertEquals(listOf(0f, 0f, 0f, 0f, 0f, 0f), fullMuted)

        val t1 = VoiceIslandSpec.synthesizeSpeechBands(0.4, speakerCount = 1)
        val t2 = VoiceIslandSpec.synthesizeSpeechBands(0.9, speakerCount = 1)
        assertEquals(6, t1.size)
        assertEquals(6, t2.size)
        assertTrue(t1.all { it in 0f..1f })
        assertTrue(t1 != t2)
    }

    @Test
    fun formatsJoinAndLeaveCallEventBannersWithTtl() {
        val joinEvent = VoiceIslandSpec.CallEvent(type = "join", name = "Mia", at = 10_000L)
        val leaveEvent = VoiceIslandSpec.CallEvent(type = "leave", name = "Jonas", at = 10_000L)

        assertEquals("Mia ist beigetreten", VoiceIslandSpec.formatCallEventBanner(joinEvent, nowMs = 12_000L))
        assertEquals("Jonas hat den Call verlassen", VoiceIslandSpec.formatCallEventBanner(leaveEvent, nowMs = 12_000L))
        assertNull(VoiceIslandSpec.formatCallEventBanner(joinEvent, nowMs = 15_000L))
        assertNull(VoiceIslandSpec.formatCallEventBanner(null, nowMs = 12_000L))

        val withJoin = VoiceIslandSpec.CallState(
            inCall = true,
            channelId = "1",
            title = "Lounge",
            lastEvent = joinEvent
        )
        val joinSpec = VoiceIslandSpec.buildNotificationSpec(withJoin, canPromote = true, nowMs = 11_000L)!!
        assertEquals("Mia ist beigetreten", joinSpec.contentText)
        assertEquals("Mia ist beigetreten", joinSpec.shortCriticalText)
    }

    @Test
    fun disablesCallStyleWhenLeaveButtonHidden() {
        val state = VoiceIslandSpec.CallState(inCall = true, channelId = "1", showLeave = false, lockscreenPublic = false, showMicStatus = false, kind = "dm", title = "")
        val spec = VoiceIslandSpec.buildNotificationSpec(state, canPromote = true, nowMs = 12345L)!!
        assertEquals("Privater Anruf", spec.title)
        assertEquals("Im Anruf", spec.contentText)
        assertEquals("Anruf", spec.shortCriticalText)
        assertEquals(12345L, spec.startedAt)
        assertFalse(spec.useCallStyle)
        assertFalse(spec.lockscreenPublic)
    }

    @Test
    fun detectsXiaomiAndHyperOsVersions() {
        assertTrue(VoiceIslandSpec.isXiaomiBrand("Xiaomi", "POCO"))
        assertTrue(VoiceIslandSpec.isXiaomiBrand("Xiaomi", "Redmi"))
        assertTrue(VoiceIslandSpec.isXiaomiBrand("BlackShark", "blackshark"))
        assertFalse(VoiceIslandSpec.isXiaomiBrand("Google", "google"))

        assertTrue(VoiceIslandSpec.isHyperOsVersion("OS4.0", "V816"))
        assertTrue(VoiceIslandSpec.isHyperOsVersion("OS3.0.12.0", ""))
        assertTrue(VoiceIslandSpec.isHyperOsVersion("", "V816"))
        assertFalse(VoiceIslandSpec.isHyperOsVersion("", "V140"))
        assertFalse(VoiceIslandSpec.isHyperOsVersion("", ""))
    }

    @Test
    fun buildsValidEscapedHyperOsFocusJson() {
        val json = VoiceIslandSpec.buildHyperOsFocusParamJson(
            title = "Team \"Alpha\"\\Voice",
            contentText = "Line1\nLine2",
            shortText = "Voice"
        )
        assertTrue(json.contains("\"param_v2\""))
        assertTrue(json.contains("\"business\":\"endcord_voice\""))
        assertTrue(json.contains("Team \\\"Alpha\\\"\\\\Voice"))
        assertTrue(json.contains("Line1\\nLine2"))
        assertTrue(json.contains("\"island\":{\"text\":\"Voice\"}"))
        assertTrue(json.length < 3072)
    }
}
