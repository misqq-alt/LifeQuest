package ru.afe.lifequest

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform

internal enum class WorldSymbol {
    Crystal, Star, Trophy, Bolt, Book, Heart, Clock, Plan,
    Streak, Balance, Moon, Fire, Tree, Rug, Sound, Music, Haptic, Shake
}

/** A small set of line icons. Callers provide an accessible label for each action. */
@Composable
internal fun WorldGlyph(symbol: WorldSymbol, tint: Color, modifier: Modifier) {
    Canvas(modifier) {
        val factor = size.minDimension / 24f
        val stroke = Stroke(1.85f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun line(x: Int, y: Int, u: Int, v: Int) {
            drawLine(tint, Offset(x.toFloat(), y.toFloat()), Offset(u.toFloat(), v.toFloat()),
                stroke.width, cap = StrokeCap.Round)
        }
        fun outline(block: Path.() -> Unit) = drawPath(Path().apply(block), tint, style = stroke)
        withTransform({
            translate((size.width - 24f * factor) / 2f, (size.height - 24f * factor) / 2f)
            scale(factor, factor, Offset.Zero)
        }) {
            when (symbol) {
                WorldSymbol.Crystal -> {
                    drawPath(Path().apply {
                        moveTo(12f, 1f); lineTo(21f, 11f); lineTo(12f, 23f); lineTo(3f, 11f); close()
                    }, tint)
                    drawPath(Path().apply {
                        moveTo(12f, 1f); lineTo(12f, 11f); lineTo(3f, 11f); close()
                    }, Color.White.copy(alpha = .47f))
                    drawPath(Path().apply {
                        moveTo(12f, 11f); lineTo(21f, 11f); lineTo(12f, 23f); close()
                    }, Color.Black.copy(alpha = .22f))
                }
                WorldSymbol.Star -> drawPath(Path().apply {
                    moveTo(12f, 1f); lineTo(15f, 8f); lineTo(23f, 9f); lineTo(17f, 14.5f)
                    lineTo(19f, 22f); lineTo(12f, 18f); lineTo(5f, 22f); lineTo(7f, 14.5f)
                    lineTo(1f, 9f); lineTo(9f, 8f); close()
                }, tint)
                WorldSymbol.Trophy -> {
                    outline {
                        moveTo(6f, 3f); lineTo(18f, 3f); lineTo(18f, 8f)
                        cubicTo(18f, 18f, 6f, 18f, 6f, 8f); close()
                        moveTo(6f, 5f); lineTo(2f, 5f); quadraticTo(2f, 11f, 6f, 11f)
                        moveTo(18f, 5f); lineTo(22f, 5f); quadraticTo(22f, 11f, 18f, 11f)
                    }
                    line(12, 16, 12, 21); line(8, 21, 16, 21)
                }
                WorldSymbol.Plan -> {
                    drawCircle(tint, 9.5f, Offset(12f, 12f), style = stroke)
                    outline { moveTo(7f, 12f); lineTo(10.5f, 15.5f); lineTo(17f, 8.5f) }
                }
                WorldSymbol.Bolt -> outline {
                    moveTo(14f, 2f); lineTo(4f, 14f); lineTo(11f, 14f)
                    lineTo(10f, 22f); lineTo(20f, 10f); lineTo(13f, 10f); close()
                }
                WorldSymbol.Book -> {
                    outline {
                        moveTo(12f, 6f); quadraticTo(7f, 3f, 2f, 5f); lineTo(2f, 19f)
                        quadraticTo(7f, 17f, 12f, 20f); quadraticTo(17f, 17f, 22f, 19f)
                        lineTo(22f, 5f); quadraticTo(17f, 3f, 12f, 6f)
                    }
                    line(12, 6, 12, 20)
                }
                WorldSymbol.Heart -> outline {
                    moveTo(12f, 21f); cubicTo(9f, 18f, 2f, 14f, 2f, 9f)
                    cubicTo(2f, 3f, 9f, 2f, 12f, 7f); cubicTo(15f, 2f, 22f, 3f, 22f, 9f)
                    cubicTo(22f, 14f, 15f, 18f, 12f, 21f)
                }
                WorldSymbol.Clock -> {
                    drawCircle(tint, 9.5f, Offset(12f, 12f), style = stroke)
                    line(12, 6, 12, 12); line(12, 12, 16, 14)
                }
                WorldSymbol.Streak -> for (i in 0..2) {
                    val x = 4 + 8 * i
                    drawLine(tint, Offset(x.toFloat(), 19f), Offset(x.toFloat(), 14f - 5f * i),
                        4.5f, cap = StrokeCap.Round)
                }
                WorldSymbol.Balance -> for (i in 0..3) {
                    drawCircle(tint, 3.5f, Offset(7f + i % 2 * 10, 7f + i / 2 * 10), style = stroke)
                }
                WorldSymbol.Moon -> outline {
                    moveTo(21f, 14f); cubicTo(19f, 24f, 3f, 24f, 3f, 12f)
                    quadraticTo(3f, 4f, 11f, 3f); cubicTo(8f, 10f, 14f, 17f, 21f, 14f)
                }
                WorldSymbol.Fire -> outline {
                    moveTo(11f, 2f); quadraticTo(17f, 6f, 15f, 11f)
                    quadraticTo(18f, 10f, 18f, 7f); cubicTo(24f, 16f, 18f, 22f, 12f, 22f)
                    cubicTo(6f, 22f, 1f, 16f, 6f, 9f); lineTo(8f, 12f)
                    quadraticTo(12f, 8f, 11f, 2f)
                }
                WorldSymbol.Tree -> {
                    outline {
                        moveTo(12f, 2f); lineTo(20f, 12f); lineTo(16f, 12f); lineTo(21f, 18f)
                        lineTo(3f, 18f); lineTo(8f, 12f); lineTo(4f, 12f); close()
                    }
                    line(12, 18, 12, 22)
                }
                WorldSymbol.Rug -> {
                    drawRect(tint, Offset(5f, 5f), Size(14f, 14f), style = stroke)
                    for (x in 6..18 step 4) { line(x, 2, x, 5); line(x, 19, x, 22) }
                    outline {
                        moveTo(12f, 8f); lineTo(15f, 12f); lineTo(12f, 16f); lineTo(9f, 12f); close()
                    }
                }
                WorldSymbol.Sound -> {
                    outline {
                        moveTo(3f, 9f); lineTo(7f, 9f); lineTo(12f, 5f); lineTo(12f, 19f)
                        lineTo(7f, 15f); lineTo(3f, 15f); close()
                        moveTo(16f, 9f); quadraticTo(19f, 12f, 16f, 15f)
                        moveTo(19f, 5f); quadraticTo(25f, 12f, 19f, 19f)
                    }
                }
                WorldSymbol.Music -> {
                    line(8, 6, 8, 18); line(8, 6, 20, 3); line(20, 3, 20, 15)
                    drawCircle(tint, 3.3f, Offset(5.7f, 18f)); drawCircle(tint, 3.3f, Offset(17.7f, 15f))
                }
                WorldSymbol.Haptic, WorldSymbol.Shake -> {
                    val horizontal = symbol == WorldSymbol.Shake
                    drawRect(tint, Offset(7f, 4f), Size(10f, 16f), style = stroke)
                    if (horizontal) {
                        line(1, 7, 4, 4); line(1, 7, 4, 10); line(20, 14, 23, 17); line(20, 20, 23, 17)
                    } else {
                        line(3, 8, 3, 16); line(21, 8, 21, 16)
                    }
                }
            }
        }
    }
}
