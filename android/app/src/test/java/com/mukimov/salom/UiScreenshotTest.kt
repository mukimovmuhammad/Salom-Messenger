package com.mukimov.salom

import com.mukimov.salom.ui.preview.SampleComposer
import com.mukimov.salom.ui.preview.SampleConversation
import com.mukimov.salom.ui.preview.SampleConversationChrome
import com.mukimov.salom.ui.preview.SampleMainScreen
import com.mukimov.salom.ui.preview.SamplePage

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Скриншоты ключевых экранов на фейковых данных (UiSamples.kt).
 *
 *   gradlew :app:recordRoborazziDebug   — снять/обновить картинки в app/src/test/screenshots/
 *   gradlew :app:verifyRoborazziDebug   — сравнить с сохранёнными (падает, если UI изменился)
 *   gradlew :app:compareRoborazziDebug  — сохранить diff-картинки в app/build/outputs/roborazzi/
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi", application = Application::class)
class UiScreenshotTest {
    private fun shot(name: String, dark: Boolean, content: @Composable () -> Unit) =
        captureRoboImage("src/test/screenshots/$name-${if (dark) "dark" else "light"}.png") {
            SamplePage(dark) { content() }
        }

    @Test fun chatListLight() = shot("chat-list", false) { SampleMainScreen() }
    @Test fun chatListDark() = shot("chat-list", true) { SampleMainScreen() }
    @Test fun conversationLight() = shot("conversation", false) { SampleConversation() }
    @Test fun conversationDark() = shot("conversation", true) { SampleConversation() }
    @Test fun conversationChromeLight() = shot("conversation-chrome", false) { SampleConversationChrome() }
    @Test fun conversationChromeDark() = shot("conversation-chrome", true) { SampleConversationChrome() }
    @Test fun composerLight() = shot("composer", false) { SampleComposer() }
    @Test fun composerDark() = shot("composer", true) { SampleComposer() }
}
