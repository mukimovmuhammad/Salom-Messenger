package com.mukimov.salom

import com.mukimov.salom.stories.storyAge
import org.junit.Assert.assertEquals
import org.junit.Test

class StoryTimeTest {
    private fun age(seconds: Long) = storyAge(1_000_000.0, 1_000_000.0 + seconds)

    @Test fun recentUpToThreeMinutes() {
        assertEquals("недавно", age(0)); assertEquals("недавно", age(1)); assertEquals("недавно", age(179))
    }

    @Test fun minutesThenHours() {
        assertEquals("3 мин", age(180)); assertEquals("5 мин", age(5 * 60 + 30)); assertEquals("59 мин", age(3599))
        assertEquals("1 ч", age(3600)); assertEquals("12 ч", age(12 * 3600)); assertEquals("23 ч", age(23 * 3600 + 3599))
    }

    @Test fun neverShowsMoreThan23HoursOrNegative() {
        assertEquals("23 ч", age(24 * 3600)); assertEquals("недавно", age(-30))
    }
}
