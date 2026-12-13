package com.mukimov.salom

import com.mukimov.salom.data.StoryFeed
import com.mukimov.salom.data.StoryItem
import com.mukimov.salom.data.StoryOwner
import com.mukimov.salom.data.StoryPerson
import com.mukimov.salom.data.StoryRing
import org.junit.Assert.assertEquals
import org.junit.Test

class StoryFeedTest {
    private val now = System.currentTimeMillis() / 1000.0
    private fun person(vararg ids: String) = StoryPerson(StoryOwner("me", "Я", "me", ""),
        ids.map { StoryItem(it, "photo", "image/jpeg", 3000, now - 60, now + 3600, viewed = false, liked = false) }, false)

    @Test fun ownStoryTurnsGreyAndStaysGreyAfterRefresh() {
        StoryFeed.update(listOf(person("a1")))
        assertEquals(StoryRing.Unseen, StoryFeed.ring("me"))
        StoryFeed.markViewed("a1")
        assertEquals(StoryRing.Seen, StoryFeed.ring("me"))
        StoryFeed.update(listOf(person("a1")))  // сервер снова прислал viewed=false
        assertEquals(StoryRing.Seen, StoryFeed.ring("me"))
    }

    @Test fun deletedStoryRemovesRing() {
        StoryFeed.update(listOf(person("b1")))
        StoryFeed.remove("b1")
        assertEquals(StoryRing.None, StoryFeed.ring("me"))
    }
}
