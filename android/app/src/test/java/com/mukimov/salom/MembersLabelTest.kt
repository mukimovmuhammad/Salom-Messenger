package com.mukimov.salom

import com.mukimov.salom.ui.components.membersLabel
import org.junit.Assert.assertEquals
import org.junit.Test

class MembersLabelTest {
    @Test fun russianPlurals() {
        assertEquals("1 участник", membersLabel(1))
        assertEquals("2 участника", membersLabel(2))
        assertEquals("4 участника", membersLabel(4))
        assertEquals("5 участников", membersLabel(5))
        assertEquals("11 участников", membersLabel(11))
        assertEquals("14 участников", membersLabel(14))
        assertEquals("21 участник", membersLabel(21))
        assertEquals("22 участника", membersLabel(22))
        assertEquals("111 участников", membersLabel(111))
    }
}
