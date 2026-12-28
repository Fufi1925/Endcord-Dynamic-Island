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
        assertFalse(spec.requestPromotion)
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
        assertEquals("Alex, Mia", openSpec.contentText)
        assertEquals("Team", openSpec.subText)
        assertEquals("Voice", openSpec.shortCriticalText)
        assertEquals("Stumm", openSpec.muteLabel)
        assertTrue(openSpec.muteTargetValue)
        assertEquals("Full Mute", openSpec.deafenLabel)
        assertTrue(openSpec.deafenTargetValue)
        assertFalse(openSpec.speaking)
        assertTrue(openSpec.useCallStyle)
        assertFalse(openSpec.isFallback)
        val expanded = VoiceIslandSpec.buildNotificationSpec(open.copy(showLeave = false), true)!!
        assertTrue(expanded.expandedText.contains("Alex (Video)"))
        assertTrue(expanded.expandedText.contains("Mia (Stumm)"))

        // Aktive Sprecher erscheinen kurz in der zweiten Zeile.
        val speaking = open.copy(speaking = true, speakingNames = listOf("Du", "Alex"), video = true)
        val speakSpec = VoiceIslandSpec.buildNotificationSpec(speaking, canPromote = true)!!
        assertEquals("● Du, Alex", speakSpec.contentText)
        assertEquals("Voice", speakSpec.shortCriticalText)
        assertEquals("Team · Video", speakSpec.subText)
        assertTrue(speakSpec.speaking)
        assertFalse(speakSpec.contentText.contains("Spricht", ignoreCase = true))
        assertFalse(speakSpec.shortCriticalText.contains("Spricht", ignoreCase = true))

        val muted = open.copy(muted = true, selfMuted = true)
        val mutedSpec = VoiceIslandSpec.buildNotificationSpec(muted, canPromote = true)!!
        assertEquals("Stumm", mutedSpec.contentText)
        assertEquals("Stumm", mutedSpec.shortCriticalText)
        assertEquals("Mikro an", mutedSpec.muteLabel)
        assertFalse(mutedSpec.muteTargetValue)

        val serverMuted = open.copy(muted = true, selfMuted = false, serverMuted = true)
        val serverSpec = VoiceIslandSpec.buildNotificationSpec(serverMuted, canPromote = true)!!
        assertEquals("Stumm (Server)", serverSpec.contentText)
        assertEquals("Stumm", serverSpec.shortCriticalText)

        val deaf = open.copy(muted = true, deafened = true, selfMuted = true, selfDeafened = true, speaking = true)
        val deafSpec = VoiceIslandSpec.buildNotificationSpec(deaf, canPromote = true)!!
        assertEquals("Full-Mute", deafSpec.contentText)
        assertEquals("Ton ×", deafSpec.shortCriticalText)
        assertEquals("Ton an", deafSpec.deafenLabel)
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
        assertEquals("Voice", joinSpec.shortCriticalText)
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
    fun showsParticipantsAndPrioritizesTemporaryActivity() {
        val people = listOf(VoiceIslandSpec.CallMember("self", "Du", isMe = true)) +
            (1..7).map { VoiceIslandSpec.CallMember("$it", "Gast $it") }
        val call = VoiceIslandSpec.CallState(inCall = true, memberCount = 10, members = people)
        assertEquals("Gast 1, Gast 2, Gast 3 +6", VoiceIslandSpec.formatCallLine(call))
        val effect = call.copy(members = people + VoiceIslandSpec.CallMember("8", "Kim", soundboard = true))
        assertEquals("Soundboard · Kim", VoiceIslandSpec.formatCallLine(effect))
        assertEquals("Full-Mute", VoiceIslandSpec.formatCallLine(effect.copy(deafened = true)))
        val event = VoiceIslandSpec.CallEvent("join", "Sam", 1000)
        val state = effect.copy(lastEvent = event, startedAt = 500)
        val during = VoiceIslandSpec.buildNotificationSpec(state, true, nowMs = 5499)!!
        val after = VoiceIslandSpec.buildNotificationSpec(state, true, nowMs = 5500)!!
        assertEquals("Sam ist beigetreten", during.contentText)
        assertEquals("Soundboard · Kim", after.contentText)
        assertEquals(during.startedAt, after.startedAt)
    }

    @Test
    fun respectsHiddenDetailsAndSuppressesSpeakerWhenDeafened() {
        val call = VoiceIslandSpec.CallState(inCall = true, speaking = true,
            speakingNames = listOf("Mia"), showSpeakingIndicator = false)
        val spec = VoiceIslandSpec.buildNotificationSpec(call, true)!!
        assertFalse(spec.speaking)
        assertFalse(spec.contentText.contains("Mia"))
        val hidden = call.copy(muted = true, deafened = true, showMicStatus = false,
            showSpeakingIndicator = true, speakingNames = emptyList())
        val privateSpec = VoiceIslandSpec.buildNotificationSpec(hidden, true)!!
        assertFalse(privateSpec.speaking)
        assertEquals("Im Anruf", privateSpec.contentText)
        assertEquals("Voice", privateSpec.shortCriticalText)
    }
}
