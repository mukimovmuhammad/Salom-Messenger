package com.mukimov.salom

import com.mukimov.salom.ui.preview.SampleChannel
import com.mukimov.salom.ui.preview.SampleReactionPicker
import com.mukimov.salom.ui.preview.SampleAuth
import com.mukimov.salom.ui.preview.SampleStory
import com.mukimov.salom.ui.preview.SampleCall
import com.mukimov.salom.ui.preview.SampleAppearance
import com.mukimov.salom.ui.preview.SampleGroupChat
import com.mukimov.salom.ui.preview.SampleGroupCall
import com.mukimov.salom.ui.preview.SampleOwnChannel
import com.mukimov.salom.ui.preview.SampleShorts
import com.mukimov.salom.ui.preview.SampleShortComposer
import com.mukimov.salom.ui.preview.SampleShortsFeed
import com.mukimov.salom.ui.preview.SampleShortMenu
import com.mukimov.salom.ui.preview.SampleShortReport
import com.mukimov.salom.ui.preview.SampleSmartSearch
import com.mukimov.salom.ui.preview.SampleGroupMembers
import com.mukimov.salom.ui.preview.SampleAttachGallery
import com.mukimov.salom.ui.preview.SampleAttachFilesAccess
import com.mukimov.salom.ui.preview.SampleStoryViewers
import com.mukimov.salom.ui.preview.SampleStoriesOpen
import com.mukimov.salom.ui.preview.SampleChannelCatalog
import com.mukimov.salom.ui.preview.SampleBottomBars
import com.mukimov.salom.ui.preview.SampleComposer
import com.mukimov.salom.ui.preview.SampleShareProfile
import com.mukimov.salom.ui.preview.SamplePeerProfile
import com.mukimov.salom.ui.preview.SampleConnecting
import com.mukimov.salom.ui.preview.SampleEditProfile
import com.mukimov.salom.ui.preview.SampleProfile
import com.mukimov.salom.ui.preview.SampleProfileThemePicker
import com.mukimov.salom.ui.preview.SampleSettingsMenu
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
    @Test fun bottomBarLight() = shot("bottom-bar", false) { SampleBottomBars() }
    @Test fun bottomBarDark() = shot("bottom-bar", true) { SampleBottomBars() }
    @Test fun peerProfileLight() = shot("peer-profile", false) { SamplePeerProfile() }
    @Test fun peerProfileDark() = shot("peer-profile", true) { SamplePeerProfile() }
    @Test fun shareProfileLight() = shot("share-profile", false) { SampleShareProfile() }
    @Test fun shareProfileDark() = shot("share-profile", true) { SampleShareProfile() }
    @Test fun storiesOpenLight() = shot("stories-open", false) { SampleStoriesOpen() }
    @Test fun storiesOpenDark() = shot("stories-open", true) { SampleStoriesOpen() }
    @Test fun storyLight() = shot("story", false) { SampleStory() }
    @Test fun storyDark() = shot("story", true) { SampleStory() }
    @Test fun callIncoming() = shot("call-incoming", true) { SampleCall(true) }
    @Test fun callActive() = shot("call-active", true) { SampleCall(false) }
    @Test fun appearanceLight() = shot("appearance", false) { SampleAppearance() }
    @Test fun appearanceDark() = shot("appearance", true) { SampleAppearance() }
    @Test fun attachGalleryLight() = shot("attach-gallery", false) { SampleAttachGallery() }
    @Test fun attachGalleryDark() = shot("attach-gallery", true) { SampleAttachGallery() }
    @Test fun attachFilesLight() = shot("attach-files", false) { SampleAttachFilesAccess() }
    @Test fun attachFilesDark() = shot("attach-files", true) { SampleAttachFilesAccess() }
    @Test fun groupChatLight() = shot("group-chat", false) { SampleGroupChat() }
    @Test fun groupChatDark() = shot("group-chat", true) { SampleGroupChat() }
    @Test fun groupMembersLight() = shot("group-members", false) { SampleGroupMembers() }
    @Test fun groupMembersDark() = shot("group-members", true) { SampleGroupMembers() }
    @Test fun groupCallDark() = shot("group-call", true) { SampleGroupCall() }
    @Test fun ownChannelLight() = shot("own-channel", false) { SampleOwnChannel() }
    @Test fun ownChannelDark() = shot("own-channel", true) { SampleOwnChannel() }
    @Test fun shortsLight() = shot("shorts", false) { SampleShorts() }
    @Test fun shortsDark() = shot("shorts", true) { SampleShorts() }
    @Test fun shortComposerLight() = shot("short-composer", false) { SampleShortComposer() }
    @Test fun shortComposerDark() = shot("short-composer", true) { SampleShortComposer() }
    @Test fun shortsFeedDark() = shot("shorts-feed", true) { SampleShortsFeed() }
    @Test fun shortMenuLight() = shot("short-menu", false) { SampleShortMenu() }
    @Test fun shortMenuDark() = shot("short-menu", true) { SampleShortMenu() }
    @Test fun shortReportLight() = shot("short-report", false) { SampleShortReport() }
    @Test fun shortReportDark() = shot("short-report", true) { SampleShortReport() }
    @Test fun smartSearchLight() = shot("smart-search", false) { SampleSmartSearch() }
    @Test fun smartSearchDark() = shot("smart-search", true) { SampleSmartSearch() }
    @Test fun storyViewersLight() = shot("story-viewers", false) { SampleStoryViewers() }
    @Test fun storyViewersDark() = shot("story-viewers", true) { SampleStoryViewers() }
    @Test fun authLight() = shot("auth", false) { SampleAuth() }
    @Test fun authDark() = shot("auth", true) { SampleAuth() }
    @Test fun reactionPickerLight() = shot("reaction-picker", false) { SampleReactionPicker() }
    @Test fun reactionPickerDark() = shot("reaction-picker", true) { SampleReactionPicker() }
    @Test fun channelLight() = shot("channel", false) { SampleChannel() }
    @Test fun channelDark() = shot("channel", true) { SampleChannel() }
    @Test fun conversationLight() = shot("conversation", false) { SampleConversation() }
    @Test fun conversationDark() = shot("conversation", true) { SampleConversation() }
    @Test fun conversationChromeLight() = shot("conversation-chrome", false) { SampleConversationChrome() }
    @Test fun conversationChromeDark() = shot("conversation-chrome", true) { SampleConversationChrome() }
    @Test fun composerLight() = shot("composer", false) { SampleComposer() }
    @Test fun composerDark() = shot("composer", true) { SampleComposer() }
    @Test fun profileLight() = shot("profile", false) { SampleProfile(theme = 2) }
    @Test fun profileDark() = shot("profile", true) { SampleProfile(theme = 1) }
    @Test fun profileThemesLight() = shot("profile-themes", false) { SampleProfileThemePicker(theme = 3) }
    @Test fun profileThemesDark() = shot("profile-themes", true) { SampleProfileThemePicker(theme = 1) }
    @Test fun editProfileLight() = shot("edit-profile", false) { SampleEditProfile() }
    @Test fun editProfileDark() = shot("edit-profile", true) { SampleEditProfile() }
    @Test fun settingsLight() = shot("settings", false) { SampleSettingsMenu() }
    @Test fun settingsDark() = shot("settings", true) { SampleSettingsMenu() }
    @Test fun connectingLight() = shot("connecting", false) { SampleConnecting() }
    @Test fun connectingDark() = shot("connecting", true) { SampleConnecting() }
    @Test fun channelCatalogLight() = shot("channel-catalog", false) { SampleChannelCatalog() }
    @Test fun channelCatalogDark() = shot("channel-catalog", true) { SampleChannelCatalog() }
}
