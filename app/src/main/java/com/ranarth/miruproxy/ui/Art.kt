package com.ranarth.miruproxy.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.ranarth.miruproxy.R
import com.ranarth.miruproxy.tr

private val Shelf = Color(0x599588AC)
private val Spines = listOf(Color(0x66B9A5E8), Color(0x66D6C5F3), Color(0x66F5D8E8), Color(0x669A86C7), Color(0x66E9DDFF))

/** Rak buku lembut di belakang ilustrasi, ukurannya mengikuti lebar layar. */
private fun DrawScope.bookshelf(left: Float, width: Float) {
    val row = size.height / 3f
    val unit = width / 9f
    for (level in 0..2) {
        val floor = row * (level + 1) - 4f
        var x = left
        var i = level
        while (x < left + width - unit * .7f) {
            val h = row * (.5f + ((i * 7) % 5) * .08f)
            val w = unit * (.55f + ((i * 3) % 4) * .12f)
            // Sesekali ada celah dan buku yang disusun mendatar.
            if (i % 7 == 5) {
                for (k in 0..2) drawRoundRect(Spines[(i + k) % Spines.size], Offset(x, floor - (k + 1) * row * .12f), Size(w * 1.8f, row * .1f), CornerRadius(3f))
                x += w * 2f
            } else {
                drawRoundRect(Spines[i % Spines.size], Offset(x, floor - h), Size(w, h), CornerRadius(4f))
                drawRect(Color(0x80FFFFFF), Offset(x + w * .2f, floor - h * .8f), Size(w * .6f, 3f))
                x += w + 3f
            }
            i++
        }
        drawRoundRect(Shelf, Offset(left, floor), Size(width, 6f), CornerRadius(3f))
    }
}

/** Gadis chibi tertidur di atas buku bersama kucing putih, dengan rak buku di kiri dan kanan. */
@Composable
fun ReadingIllustration(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().aspectRatio(2f), contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.matchParentSize()) {
            val side = size.width * .24f
            bookshelf(0f, side)
            bookshelf(size.width - side, side)
        }
        Image(
            painterResource(R.drawable.mascot_reading),
            contentDescription = tr("Gadis tertidur di atas buku bersama kucing putih", "Girl asleep on a book with a white cat"),
            modifier = Modifier.fillMaxWidth(.84f),
            contentScale = ContentScale.FillWidth,
        )
    }
}
