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
private fun DrawScope.bookshelf(left: Float, width: Float, alpha: Float = 1f, levels: Int = 3, columns: Float = 9f) {
    val row = size.height / levels
    val unit = width / columns
    for (level in 0 until levels) {
        val floor = row * (level + 1) - 4f
        var x = left
        var i = level
        while (x < left + width - unit * .7f) {
            val h = row * (.5f + ((i * 7) % 5) * .08f)
            val w = unit * (.42f + ((i * 3) % 4) * .09f)
            // Sesekali ada celah dan buku yang disusun mendatar.
            if (i % 7 == 5) {
                for (k in 0..2) drawRoundRect(Spines[(i + k) % Spines.size].copy(alpha = Spines[(i + k) % Spines.size].alpha * alpha), Offset(x, floor - (k + 1) * row * .12f), Size(w * 1.8f, row * .1f), CornerRadius(3f))
                x += w * 2f
            } else {
                drawRoundRect(Spines[i % Spines.size].copy(alpha = Spines[i % Spines.size].alpha * alpha), Offset(x, floor - h), Size(w, h), CornerRadius(4f))
                drawRect(Color(0x80FFFFFF).copy(alpha = .5f * alpha), Offset(x + w * .2f, floor - h * .8f), Size(w * .6f, 3f))
                x += w + 3f
            }
            i++
        }
        drawRoundRect(Shelf.copy(alpha = Shelf.alpha * alpha), Offset(left, floor), Size(width, 6f), CornerRadius(3f))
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

/** Bintang empat sisi (sparkle) vektor, digambar dengan Canvas. */
fun DrawScope.sparkle(center: Offset, radius: Float, color: Color) {
    val path = androidx.compose.ui.graphics.Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticBezierTo(center.x, center.y, center.x + radius, center.y)
        quadraticBezierTo(center.x, center.y, center.x, center.y + radius)
        quadraticBezierTo(center.x, center.y, center.x - radius, center.y)
        quadraticBezierTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.butterfly(center: Offset, size: Float, color: Color) {
    // Dua sayap atas dan bawah, badan kecil di tengah.
    drawOval(color, Offset(center.x - size, center.y - size * .8f), Size(size, size * .8f))
    drawOval(color, Offset(center.x, center.y - size * .8f), Size(size, size * .8f))
    drawOval(color.copy(alpha = color.alpha * .7f), Offset(center.x - size * .8f, center.y), Size(size * .8f, size * .65f))
    drawOval(color.copy(alpha = color.alpha * .7f), Offset(center.x, center.y), Size(size * .8f, size * .65f))
    drawRoundRect(Color(0xFF42365E), Offset(center.x - size * .08f, center.y - size * .7f), Size(size * .16f, size * 1.3f), CornerRadius(size * .08f))
}

/**
 * Maskot Home tanpa terpotong (ContentScale.Fit), dengan rak buku,
 * sparkle, dan kupu-kupu kecil sebagai latar imut.
 */
@Composable
fun HeroMascot(modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.matchParentSize()) {
            sparkle(Offset(size.width * .12f, size.height * .16f), size.minDimension * .09f, Color(0xFFB9A5E8))
            sparkle(Offset(size.width * .88f, size.height * .12f), size.minDimension * .11f, Color(0xFFF0A8C8))
            sparkle(Offset(size.width * .78f, size.height * .38f), size.minDimension * .06f, Color(0xFF9A86C7))
            sparkle(Offset(size.width * .2f, size.height * .42f), size.minDimension * .05f, Color(0xFFF5D8E8))
            butterfly(Offset(size.width * .86f, size.height * .62f), size.minDimension * .07f, Color(0x99F0A8C8))
            // Hati kecil dan titik-titik bintang.
            drawCircle(Color(0x66F0A8C8), size.minDimension * .025f, Offset(size.width * .3f, size.height * .1f))
            drawCircle(Color(0x66B9A5E8), size.minDimension * .02f, Offset(size.width * .62f, size.height * .08f))
            drawCircle(Color(0x66F5D8E8), size.minDimension * .03f, Offset(size.width * .06f, size.height * .55f))
        }
        Image(
            painterResource(R.drawable.mascot_reading),
            contentDescription = tr("Gadis tertidur di atas buku bersama kucing putih", "Girl asleep on a book with a white cat"),
            modifier = Modifier.fillMaxWidth(),
            contentScale = ContentScale.Fit,
        )
    }
}

/** Dekorasi imut di sekitar kitten Settings: zZ bertingkat, sparkle, kupu-kupu. */
@Composable
fun KittenMascot(modifier: Modifier = Modifier) {
    Box(modifier) {
        Canvas(Modifier.matchParentSize()) {
            sparkle(Offset(size.width * .1f, size.height * .22f), size.minDimension * .08f, Color(0xFFB9A5E8))
            sparkle(Offset(size.width * .92f, size.height * .55f), size.minDimension * .06f, Color(0xFFF0A8C8))
            sparkle(Offset(size.width * .16f, size.height * .72f), size.minDimension * .05f, Color(0xFFF5D8E8))
            butterfly(Offset(size.width * .12f, size.height * .45f), size.minDimension * .06f, Color(0x99B9A5E8))
            drawCircle(Color(0x66F0A8C8), size.minDimension * .025f, Offset(size.width * .85f, size.height * .18f))
        }
        Image(
            painterResource(R.drawable.mascot_kitten),
            contentDescription = tr("Maskot kucing putih yang tertidur", "Sleeping white kitten mascot"),
            modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
            contentScale = ContentScale.Fit,
        )
        androidx.compose.foundation.layout.Column(
            Modifier.align(Alignment.TopEnd),
            horizontalAlignment = Alignment.End,
        ) {
            androidx.compose.material3.Text("z", color = Color(0xFF9588AC), style = androidx.compose.material3.MaterialTheme.typography.labelMedium)
            androidx.compose.material3.Text("Z", color = Color(0xFF9A86C7), style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
            androidx.compose.material3.Text("Z", color = Color(0xFF7C68AD), style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
        }
    }
}

/** Ikon pause vektor (dua batang), bukan emoji. */
@Composable
fun PauseIcon(modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    val c = if (color == Color.Unspecified) androidx.compose.material3.MaterialTheme.colorScheme.onSecondaryContainer else color
    Canvas(modifier) {
        val w = size.width * .26f
        val gap = size.width * .16f
        val x = (size.width - w * 2 - gap) / 2f
        drawRoundRect(c, Offset(x, size.height * .12f), Size(w, size.height * .76f), CornerRadius(w * .35f))
        drawRoundRect(c, Offset(x + w + gap, size.height * .12f), Size(w, size.height * .76f), CornerRadius(w * .35f))
    }
}

/** Ikon play vektor (segitiga membulat). */
@Composable
fun PlayIcon(modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    val c = if (color == Color.Unspecified) androidx.compose.material3.MaterialTheme.colorScheme.onSecondaryContainer else color
    Canvas(modifier) {
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(size.width * .28f, size.height * .14f)
            lineTo(size.width * .82f, size.height * .5f)
            lineTo(size.width * .28f, size.height * .86f)
            close()
        }
        drawPath(path, c)
    }
}

/** Ikon matahari vektor untuk mode terang. */
@Composable
fun SunIcon(modifier: Modifier = Modifier, color: Color) {
    Canvas(modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension * .22f
        drawCircle(color, r, center)
        for (i in 0 until 8) {
            val angle = i * Math.PI / 4
            val inner = size.minDimension * .32f
            val outer = size.minDimension * .46f
            drawLine(
                color,
                Offset(center.x + (inner * kotlin.math.cos(angle)).toFloat(), center.y + (inner * kotlin.math.sin(angle)).toFloat()),
                Offset(center.x + (outer * kotlin.math.cos(angle)).toFloat(), center.y + (outer * kotlin.math.sin(angle)).toFloat()),
                strokeWidth = size.minDimension * .07f,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
            )
        }
    }
}

/** Ikon bulan sabit vektor untuk mode gelap. */
@Composable
fun MoonIcon(modifier: Modifier = Modifier, color: Color) {
    Canvas(modifier) {
        val path = androidx.compose.ui.graphics.Path().apply {
            // Bulan sabit: lingkaran luar dipotong lingkaran offset.
            addOval(androidx.compose.ui.geometry.Rect(size.width * .12f, size.height * .08f, size.width * .92f, size.height * .92f))
        }
        val cut = androidx.compose.ui.graphics.Path().apply {
            addOval(androidx.compose.ui.geometry.Rect(size.width * .38f, size.height * .02f, size.width * 1.05f, size.height * .78f))
        }
        drawPath(
            androidx.compose.ui.graphics.Path().apply {
                op(path, cut, androidx.compose.ui.graphics.PathOperation.Difference)
            },
            color,
        )
        sparkle(Offset(size.width * .82f, size.height * .24f), size.minDimension * .1f, color)
    }
}

/** Ikon sistem vektor: lingkaran separuh terisi, ukuran sama dengan matahari/bulan. */
@Composable
fun SystemIcon(modifier: Modifier = Modifier, color: Color) {
    Canvas(modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension * .42f
        drawCircle(color, r, center, style = androidx.compose.ui.graphics.drawscope.Stroke(width = size.minDimension * .08f))
        drawArc(
            color, startAngle = -90f, sweepAngle = 180f, useCenter = true,
            topLeft = Offset(center.x - r, center.y - r), size = Size(r * 2, r * 2),
        )
    }
}

/** Latar rak buku memanjang selebar hero card, plus sparkle halus. */
@Composable
fun HeroBackdrop(modifier: Modifier = Modifier) {
    val dark = androidx.compose.material3.MaterialTheme.colorScheme.background.let {
        (0.299f * it.red + 0.587f * it.green + 0.114f * it.blue) < .5f
    }
    Canvas(modifier) {
        // Buku kecil-kecil dan sangat tipis; di dark mode hampir menyatu dengan latar.
        bookshelf(0f, size.width, alpha = if (dark) .16f else .34f, levels = 2, columns = 18f)
        sparkle(Offset(size.width * .55f, size.height * .18f), size.minDimension * .07f, Color(0x66B9A5E8))
        sparkle(Offset(size.width * .93f, size.height * .3f), size.minDimension * .08f, Color(0x66F0A8C8))
        sparkle(Offset(size.width * .72f, size.height * .55f), size.minDimension * .05f, Color(0x669A86C7))
        drawCircle(Color(0x55F0A8C8), size.minDimension * .02f, Offset(size.width * .38f, size.height * .12f))
        drawCircle(Color(0x55B9A5E8), size.minDimension * .018f, Offset(size.width * .84f, size.height * .14f))
    }
}
