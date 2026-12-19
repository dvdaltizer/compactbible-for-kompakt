package app.kompakt.bible.ui

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import app.kompakt.bible.R
import app.kompakt.bible.data.ReadingFont

/** The reading fonts. Lato comes with Mudita's MMD; Literata and Atkinson Hyperlegible are open fonts (OFL) in res/font. */
object Fonts {
    val lato = FontFamily(
        Font(com.mudita.mmd.R.font.lato_regular),
        Font(com.mudita.mmd.R.font.lato_bold, FontWeight.Bold),
        Font(com.mudita.mmd.R.font.lato_italic, FontWeight.Normal, FontStyle.Italic),
        Font(com.mudita.mmd.R.font.lato_bold_italic, FontWeight.Bold, FontStyle.Italic),
    )
    private val literata = FontFamily(
        Font(R.font.literata_regular),
        Font(R.font.literata_bold, FontWeight.Bold),
        Font(R.font.literata_italic, FontWeight.Normal, FontStyle.Italic),
    )
    private val atkinson = FontFamily(
        Font(R.font.atkinson_regular),
        Font(R.font.atkinson_bold, FontWeight.Bold),
        Font(R.font.atkinson_italic, FontWeight.Normal, FontStyle.Italic),
    )

    fun of(f: ReadingFont): FontFamily = when (f) {
        ReadingFont.Lato -> lato
        ReadingFont.Literata -> literata
        ReadingFont.Atkinson -> atkinson
        ReadingFont.Serif -> FontFamily.Serif
    }
}
