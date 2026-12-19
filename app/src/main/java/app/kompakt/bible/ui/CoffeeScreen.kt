package app.kompakt.bible.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.kompakt.bible.BibleApp
import app.kompakt.bible.R
import app.kompakt.bible.Words

/**
 * the author's tip page. Every ask points at slowpixels.com/coffee, which sends people on to his tip page, so the
 * address can change in one place (the website's own redirect), never in the app. Nothing here pops up or comes
 * back: it is only ever opened from its row in Settings or About.
 */
object Coffee {
    const val ADDRESS = "https://www.slowpixels.com/coffee"

    /**
     * [ADDRESS] as a QR code (version 3, medium error correction), one string per row, 1 for a black square. Made
     * once with Apple's own generator (Core Image's CIQRCodeGenerator) and checked by reading it back from the
     * screen's picture, so the app needs no code library. Remake it if [ADDRESS] ever changes.
     */
    val code = listOf(
        "11111110111100011111001111111",
        "10000010101010110010001000001",
        "10111010011011110000001011101",
        "10111010100110001100101011101",
        "10111010010101000101001011101",
        "10000010011000100101001000001",
        "11111110101010101010101111111",
        "00000000101111100110000000000",
        "10110111010001101110001001011",
        "01101000101100011111101110001",
        "00010011100100110010000110110",
        "10110001001001110011110110001",
        "10000110000000000100000001100",
        "01011100110001000001001100111",
        "10100110111010100011010110111",
        "11110100001101011000010110010",
        "01001011110110000001010011010",
        "01101101011001010100100101110",
        "10111111011000011100101100100",
        "00001001011010001110111000100",
        "01100011001101001110111111100",
        "00000000101001101010100011111",
        "11111110111101000001101011010",
        "10000010111110010010100011011",
        "10111010001010110100111110110",
        "10111010111101111000110011001",
        "10111010111100001111010100101",
        "10000010011010001001100101010",
        "11111110100011000011111001010",
    )
}

/**
 * A line, the code to scan with another phone, and the address in plain words. Nothing here can be tapped: people who
 * pressed the button it once had were surprised to land in a web browser.
 */
@Composable
fun CoffeeScreen(nav: Nav) {
    val s by BibleApp.settings.values.collectAsState()
    Page(Words.of(R.string.coffee_title), nav) {
        item { Note(Words.of(R.string.coffee_body)) }
        item {
            Box(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 12.dp), contentAlignment = Alignment.Center) {
                QrCode(Coffee.code, s.dark, Modifier.size(225.dp).semantics {
                    contentDescription = Words.of(R.string.coffee_code); role = Role.Image })
            }
        }
        item { Note(Words.of(R.string.coffee_scan), center = true) }
    }
}

/**
 * A QR code drawn square by square, each square a whole number of pixels so its edges stay sharp on E Ink, with the
 * white border of four squares that cameras need. Dark mode turns the whole screen over, so in dark mode it is drawn
 * the other way round and still comes out black on white: some phone cameras can't read a white-on-black code.
 */
@Composable
fun QrCode(rows: List<String>, dark: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val n = rows.size + 8
        val cell = kotlin.math.floor(minOf(size.width, size.height) / n)
        val side = cell * n
        val left = kotlin.math.floor((size.width - side) / 2)
        val top = kotlin.math.floor((size.height - side) / 2)
        val paper = if (dark) Color.Black else Color.White
        val ink = if (dark) Color.White else Color.Black
        drawRect(paper, Offset(left, top), Size(side, side))
        for ((y, row) in rows.withIndex()) for ((x, c) in row.withIndex()) if (c == '1')
            drawRect(ink, Offset(left + (x + 4) * cell, top + (y + 4) * cell), Size(cell, cell))
    }
}
