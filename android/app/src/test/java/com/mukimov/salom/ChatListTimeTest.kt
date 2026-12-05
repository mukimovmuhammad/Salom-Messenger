package com.mukimov.salom

import java.time.Instant
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatListTimeTest {
    private val zone = TimeZone.getTimeZone("Asia/Dushanbe")
    private val message = Instant.parse("2026-07-22T07:23:00Z").epochSecond

    @Test fun changesToClockTimeAtFiveMinutes() {
        assertEquals("недавно", chatListTime(message, message + 299, zone))
        assertEquals("12:23", chatListTime(message, message + 300, zone))
    }

    @Test fun usesLocalDateAndKeepsRecentMessageAcrossMidnight() {
        val midnight = Instant.parse("2026-07-22T19:00:00Z").epochSecond
        assertEquals("22.07.2026", chatListTime(message, midnight, zone))
        assertEquals("недавно", chatListTime(midnight - 60, midnight, zone))
    }

    @Test fun hidesMissingTimeAndShowsClockForFutureMessage() {
        assertEquals("", chatListTime(0, message, zone))
        assertEquals("", chatListTime(Long.MAX_VALUE, message, zone))
        assertEquals("12:23", chatListTime(message, message - 60, zone))
    }
}
