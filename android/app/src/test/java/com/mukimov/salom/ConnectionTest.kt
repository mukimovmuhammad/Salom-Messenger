package com.mukimov.salom

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mukimov.salom.data.Connection
import com.mukimov.salom.data.DirectoryException
import com.mukimov.salom.data.isConnection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class ConnectionTest {
    @Test fun networkAndServerErrorsAreConnectionProblems() {
        assertTrue(DirectoryException("нет сети", network = true).isConnection)
        assertTrue(DirectoryException("502", 502).isConnection)
        assertTrue(DirectoryException("503", 503).isConnection)
    }

    @Test fun requestErrorsAreNotConnectionProblems() {
        assertFalse(DirectoryException("плохой запрос", 400).isConnection)
        assertFalse(DirectoryException("занято", 409).isConnection)
        assertFalse(DirectoryException("проверка").isConnection)
    }

    @Test fun serverProblemStartsAndClears() {
        Connection.reportSuccess()
        assertFalse(Connection.hasProblem)
        assertEquals(0L, Connection.problemSince)

        Connection.reportUnreachable()
        assertTrue(Connection.hasProblem)
        val since = Connection.problemSince
        assertTrue(since > 0L)

        Connection.reportUnreachable()
        assertEquals("повторная ошибка не сбрасывает начало проблемы", since, Connection.problemSince)

        Connection.reportSuccess()
        assertFalse(Connection.hasProblem)
        assertEquals(0L, Connection.problemSince)
    }
}
