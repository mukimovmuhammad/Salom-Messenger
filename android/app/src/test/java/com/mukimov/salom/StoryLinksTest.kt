package com.mukimov.salom

import com.mukimov.salom.stories.StoryLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StoryLinksTest {
    private val id = "0f8fad5b-d9cb-469f-a165-70867728950e"

    @Test fun parsesShareLinks() {
        assertEquals(id, StoryLinks.id("https://mukimov.site/s/$id"))
        assertEquals(id, StoryLinks.id("https://MUKIMOV.site/s/${id.uppercase()}/"))
        assertEquals(id, StoryLinks.id("salom://story/$id"))
        assertNull(StoryLinks.id("https://evil.site/s/$id"))
        assertNull(StoryLinks.id("https://mukimov.site/s/not-an-id"))
        assertNull(StoryLinks.id("https://user@mukimov.site/s/$id"))
    }

    @Test fun replyRoundTrip() {
        val text = StoryLinks.reply(id, "  Классно!  ")
        assertEquals("https://mukimov.site/s/$id\nКлассно!", text)
        assertEquals(id to "Классно!", StoryLinks.splitReply(text))
        assertEquals("Ответ на историю: Классно!", StoryLinks.preview(text))
        assertNull(StoryLinks.splitReply("Смотри https://mukimov.site/s/$id"))
        assertEquals("Привет", StoryLinks.preview("Привет"))
    }
}
