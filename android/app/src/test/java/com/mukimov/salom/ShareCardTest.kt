package com.mukimov.salom

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.mukimov.salom.profile.ProfileQrStyle
import com.mukimov.salom.profile.ProfileShareCard
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShareCardTest {
    /** QR на готовой картинке 9:16 читается в каждом цвете. */
    @Test fun everyCardColourDecodesToTheLink() {
        val url = "https://mukimov.site/mukimovmuhammad"
        ProfileQrStyle.entries.forEach { style ->
            val card = ProfileShareCard.render(url, "Алия Каримова", "aliya", style, "💙")
            assertEquals(1080, card.width); assertEquals(1920, card.height)
            // Вырезаем белую карточку с QR, как это сделала бы камера, наведённая на неё.
            val crop = android.graphics.Bitmap.createBitmap(card, 180, 520, 720, 720)
            val pixels = IntArray(720 * 720).also { crop.getPixels(it, 0, 720, 0, 0, 720, 720) }
            val image = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(720, 720, pixels)))
            assertEquals(style.name, url, QRCodeReader().decode(image).text)
        }
    }
}
