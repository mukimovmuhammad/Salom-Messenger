package com.mukimov.salom.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.mukimov.salom.R

/**
 * Шрифты из APK (res/font, Google Fonts: OFL / UFL / Apache 2.0), все с кириллицей, работают без сети.
 * Вариативные файлы (один .ttf на все толщины) раскрываем в 4 толщины через FontVariation.
 */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
internal object BundledFonts {
    private val weights = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

    private fun variable(res: Int) = FontFamily(weights.map { weight ->
        Font(res, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    })

    private fun pair(regular: Int, bold: Int) = FontFamily(
        Font(regular, FontWeight.Normal), Font(regular, FontWeight.Medium),
        Font(bold, FontWeight.SemiBold), Font(bold, FontWeight.Bold),
    )

    val all: List<AppFont> = listOf(
        AppFont("inter", "Inter", variable(R.font.inter)),
        AppFont("open_sans", "Open Sans", variable(R.font.open_sans)),
        AppFont("montserrat", "Montserrat", variable(R.font.montserrat)),
        AppFont("pt_sans", "PT Sans", pair(R.font.pt_sans_regular, R.font.pt_sans_bold)),
        AppFont("pt_serif", "PT Serif", pair(R.font.pt_serif_regular, R.font.pt_serif_bold)),
        AppFont("fira_sans", "Fira Sans", pair(R.font.fira_sans_regular, R.font.fira_sans_bold)),
        AppFont("ibm_plex_sans", "IBM Plex", variable(R.font.ibm_plex_sans)),
        AppFont("jetbrains_mono", "JetBrains Mono", variable(R.font.jetbrains_mono)),
        AppFont("ubuntu", "Ubuntu", pair(R.font.ubuntu_regular, R.font.ubuntu_bold)),
        AppFont("rubik", "Rubik", variable(R.font.rubik)),
        AppFont("manrope", "Manrope", variable(R.font.manrope)),
        AppFont("comfortaa", "Comfortaa", variable(R.font.comfortaa)),
        AppFont("lora", "Lora", variable(R.font.lora)),
        AppFont("nunito", "Nunito", variable(R.font.nunito)),
        AppFont("roboto_slab", "Roboto Slab", variable(R.font.roboto_slab)),
    )
}
