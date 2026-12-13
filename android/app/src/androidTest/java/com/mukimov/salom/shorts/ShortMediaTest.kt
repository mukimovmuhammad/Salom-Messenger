package com.mukimov.salom.shorts

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Сжатие Shorts на настоящем кодировщике. Видео кладутся заранее в /data/local/tmp
 * (adb push salom-test-1.mp4 и salom-test-3.mp4), тест копирует их в кэш приложения через shell.
 */
@RunWith(AndroidJUnit4::class)
class ShortMediaTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun source(name: String): File {
        val target = File(context.cacheDir, name)
        val pipe = instrumentation.uiAutomation.executeShellCommand("cat /data/local/tmp/$name")
        android.os.ParcelFileDescriptor.AutoCloseInputStream(pipe).use { input -> target.outputStream().use { input.copyTo(it) } }
        assumeTrue("нет /data/local/tmp/$name", target.length() > 0)
        return target
    }

    private fun check(name: String, startMs: Long, expectedMs: Long) = runBlocking {
        val input = source(name)
        val uri = Uri.fromFile(input)
        val info = ShortMedia.info(context, uri)
        val out = File(context.cacheDir, "$name.out.mp4")
        val result = ShortMedia.compress(context, uri, info, startMs, out) {}
        val poster = File(context.cacheDir, "$name.jpg")
        android.util.Log.i("ShortMediaTest", "$name: ${out.length()} bytes, ${result.width}x${result.height}, ${result.durationMs} ms")
        assertTrue("размер ${out.length()}", out.length() in 1..ShortMedia.MAX_BYTES)
        assertTrue("кадр ${result.width}x${result.height}", minOf(result.width, result.height) in 700..720)
        assertTrue("вертикальное", result.height > result.width)
        assertTrue("длительность ${result.durationMs}", kotlin.math.abs(result.durationMs - expectedMs) < 1500)
        assertTrue("обложка", ShortMedia.poster(out, poster))
        listOf(input, out, poster).forEach { it.delete() }
    }

    @Test fun shortVerticalIsScaledTo720() = check("salom-test-1.mp4", 0, 20_000)

    @Test fun longVideoIsTrimmedTo120s() = check("salom-test-3.mp4", 14_000, 120_000)
}
