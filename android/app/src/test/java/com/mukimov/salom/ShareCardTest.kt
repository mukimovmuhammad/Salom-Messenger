package com.mukimov.salom

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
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
    /** QR на сохраняемой картинке 9:16 читается камерой. */
    @Test fun savedCardDecodesToTheLink() {
        val url = "https://mukimov.site/mukimovmuhammad"
        val card = ProfileShareCard.render(url, "Алия Каримова", "aliya")
        assertEquals(1080, card.width); assertEquals(1920, card.height)
        // Вырезаем область QR с белыми полями, как её увидела бы камера.
        val crop = android.graphics.Bitmap.createBitmap(card, 200, 620, 680, 680)
        val pixels = IntArray(680 * 680).also { crop.getPixels(it, 0, 680, 0, 0, 680, 680) }
        val image = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(680, 680, pixels)))
        assertEquals(url, QRCodeReader().decode(image).text)
    }
}
