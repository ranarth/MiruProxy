package com.ranarth.miruproxy.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val Hair = Color(0xFF8B6BD9)
private val HairLight = Color(0xFFA98CEB)
private val Skin = Color(0xFFFFE3D3)
private val Ink = Color(0xFF3B2E63)
private val Blush = Color(0xFFFFB3C1)
private val Dress = Color(0xFFCBB8FF)
private val Paper = Color(0xFFFFFDF7)

private fun DrawScope.shape(color: Color, build: Path.() -> Unit) = drawPath(Path().apply(build), color)

private fun DrawScope.sparkle(x: Float, y: Float, r: Float, color: Color) = shape(color) {
    moveTo(x, y - r); quadraticTo(x, y, x + r, y); quadraticTo(x, y, x, y + r)
    quadraticTo(x, y, x - r, y); quadraticTo(x, y, x, y - r); close()
}

private fun DrawScope.eye(x: Float, y: Float) = drawArc(Ink, 200f, 140f, false, Offset(x - 5, y - 2), Size(10f, 8f), style = Stroke(2.2f, cap = StrokeCap.Round))

/** Ilustrasi vektor asli: chibi berambut ungu membaca buku, kucing putih, tumpukan buku. Kanvas 320x150. */
@Composable
fun ReadingIllustration(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = "Gadis chibi membaca buku bersama kucing putih" }) {
        val k = minOf(size.width / 320f, size.height / 150f)
        translate((size.width - 320 * k) / 2, size.height - 150 * k) {
            scale(k, k, Offset.Zero) {
                sparkle(40f, 30f, 9f, HairLight); sparkle(268f, 22f, 12f, Color(0xFFF4C95D))
                sparkle(290f, 70f, 6f, HairLight); sparkle(80f, 62f, 5f, Color(0xFFF4C95D))
                listOf(Color(0xFF9DB8F2), Color(0xFFF2A9C4), Color(0xFFB79CFF)).forEachIndexed { i, c ->
                    val y = 132f - i * 14f
                    drawRoundRect(c, Offset(34f + i * 4, y), Size(58f - i * 6, 13f), CornerRadius(3f))
                    drawRect(Paper, Offset(40f + i * 4, y + 3), Size(46f - i * 6, 3f))
                }
                // rambut belakang, badan, kepala
                drawOval(Hair, Offset(116f, 14f), Size(88f, 100f))
                shape(Dress) { moveTo(138f, 90f); lineTo(182f, 90f); lineTo(198f, 148f); lineTo(122f, 148f); close() }
                drawOval(Skin, Offset(128f, 30f), Size(64f, 62f))
                shape(Hair) {
                    moveTo(124f, 62f); cubicTo(120f, 8f, 200f, 8f, 196f, 62f)
                    quadraticTo(184f, 50f, 180f, 42f); quadraticTo(172f, 55f, 156f, 52f)
                    quadraticTo(160f, 45f, 160f, 40f); quadraticTo(146f, 56f, 124f, 62f); close()
                }
                sparkle(184f, 30f, 7f, Paper)
                eye(146f, 66f); eye(174f, 66f)
                drawCircle(Blush, 5f, Offset(138f, 76f)); drawCircle(Blush, 5f, Offset(182f, 76f))
                drawArc(Ink, 20f, 140f, false, Offset(155f, 72f), Size(10f, 8f), style = Stroke(2f, cap = StrokeCap.Round))
                // buku terbuka
                shape(Ink) { moveTo(112f, 98f); quadraticTo(140f, 90f, 160f, 104f); quadraticTo(180f, 90f, 208f, 98f); lineTo(208f, 138f); quadraticTo(180f, 130f, 160f, 144f); quadraticTo(140f, 130f, 112f, 138f); close() }
                shape(Paper) { moveTo(117f, 101f); quadraticTo(141f, 96f, 158f, 108f); lineTo(158f, 137f); quadraticTo(141f, 127f, 117f, 132f); close() }
                shape(Paper) { moveTo(203f, 101f); quadraticTo(179f, 96f, 162f, 108f); lineTo(162f, 137f); quadraticTo(179f, 127f, 203f, 132f); close() }
                for (i in 0..2) {
                    drawLine(Dress, Offset(124f, 108f + i * 7), Offset(150f, 112f + i * 7), 2f)
                    drawLine(Dress, Offset(170f, 112f + i * 7), Offset(196f, 108f + i * 7), 2f)
                }
                drawCircle(Skin, 7f, Offset(116f, 120f)); drawCircle(Skin, 7f, Offset(204f, 120f))
                // kucing putih
                val outline = Color(0xFFB9ADE0)
                drawOval(Paper, Offset(228f, 104f), Size(48f, 44f)); drawOval(outline, Offset(228f, 104f), Size(48f, 44f), style = Stroke(1.5f))
                shape(Paper) { moveTo(230f, 90f); lineTo(232f, 68f); lineTo(247f, 80f); close() }
                shape(Paper) { moveTo(274f, 90f); lineTo(272f, 68f); lineTo(257f, 80f); close() }
                drawOval(Paper, Offset(227f, 75f), Size(50f, 40f)); drawOval(outline, Offset(227f, 75f), Size(50f, 40f), style = Stroke(1.5f))
                eye(242f, 94f); eye(262f, 94f)
                drawCircle(Blush, 4f, Offset(236f, 102f)); drawCircle(Blush, 4f, Offset(268f, 102f))
                drawCircle(Ink, 1.8f, Offset(252f, 101f))
                drawArc(outline, -80f, 200f, false, Offset(264f, 118f), Size(26f, 26f), style = Stroke(6f, cap = StrokeCap.Round))
            }
        }
    }
}
