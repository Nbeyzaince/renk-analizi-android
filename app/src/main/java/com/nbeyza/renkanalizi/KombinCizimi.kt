package com.nbeyza.renkanalizi

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

/*
 * Kombinin "sanal" çizimi: üst parça, alt parça ve bir vurgu parçası (çanta ya da ayakkabı),
 * kombinin renkleriyle boyanır. Şekiller tarza göre değişir:
 *   Minimal: tişört + pantolon + çanta     Klasik  : gömlek + pantolon + çanta
 *   Bohem  : bluz + etek + çanta           Sportif : hoodie + jogger + spor ayakkabı
 *   Romantik: bluz + etek + babet          Sokak   : hoodie + bol pantolon + spor ayakkabı
 * Kıyafetler sade bir vitrin mankeninin üzerine giydirilir.
 * Çizim 100 x 150 birimlik bir alana göre yapılır ve kutuya ölçeklenir.
 */
enum class Ust { TISORT, GOMLEK, HOODIE, BLUZ }
enum class Alt { PANTOLON, ETEK, JOGGER, BOL }
enum class Vurgu { CANTA, AYAKKABI }

fun parcalar(tarz: String?): Triple<Ust, Alt, Vurgu> = when (tarz) {
    "Klasik" -> Triple(Ust.GOMLEK, Alt.PANTOLON, Vurgu.CANTA)
    "Bohem" -> Triple(Ust.BLUZ, Alt.ETEK, Vurgu.CANTA)
    "Sportif" -> Triple(Ust.HOODIE, Alt.JOGGER, Vurgu.AYAKKABI)
    "Romantik" -> Triple(Ust.BLUZ, Alt.ETEK, Vurgu.AYAKKABI)
    "Sokak" -> Triple(Ust.HOODIE, Alt.BOL, Vurgu.AYAKKABI)
    else -> Triple(Ust.TISORT, Alt.PANTOLON, Vurgu.CANTA)
}

/** Rengin biraz koyusu (kenar çizgisi ve gölge için), Lab uzayında L azaltılarak. */
private fun koyu(c: Color, miktar: Double = 18.0): Color {
    val lab = renkLab(c)
    return labRenk((lab[0] - miktar).coerceAtLeast(0.0), lab[1], lab[2])
}

private fun acik(c: Color, miktar: Double = 10.0): Color {
    val lab = renkLab(c)
    return labRenk((lab[0] + miktar).coerceAtMost(100.0), lab[1], lab[2])
}

@Composable
fun KombinCizimi(k: Kombin, tarz: String?, modifier: Modifier) {
    val (ust, alt, vurgu) = parcalar(tarz)
    val manken = Color(0xFFE2DCD5)
    val mankenKenar = Color(0xFFBDB5AC)
    Canvas(modifier) {
        val o = minOf(size.width / 100f, size.height / 150f)
        val dx = (size.width - 100f * o) / 2
        val dy = (size.height - 150f * o) / 2
        fun p(x: Float, y: Float) = Offset(dx + x * o, dy + (y + 16f) * o)   // baş için üstte 16 birim pay

        fun parca(yol: Path, renk: Color) {
            // Kumaş hissi: üstten aşağı hafif koyulaşan dolgu + koyu kenar
            drawPath(yol, Brush.verticalGradient(listOf(acik(renk), renk, koyu(renk, 8.0))))
            drawPath(yol, koyu(renk), style = Stroke(width = 1.4f * o))
        }
        fun yol(vararg n: Pair<Float, Float>) = Path().apply {
            moveTo(p(n[0].first, n[0].second).x, p(n[0].first, n[0].second).y)
            for (i in 1 until n.size) lineTo(p(n[i].first, n[i].second).x, p(n[i].first, n[i].second).y)
            close()
        }

        fun mankenParca(yol: Path) {
            drawPath(yol, manken)
            drawPath(yol, mankenKenar, style = Stroke(width = 1f * o))
        }
        val etek = alt == Alt.ETEK
        val ayakY = if (etek) 124f else 119f

        // ---- manken: ayak (stand), bacaklar, kollar, boyun, baş
        drawLine(mankenKenar, p(46f, ayakY + 6f), p(46f, 132f), strokeWidth = 2f * o)
        drawOval(mankenKenar, p(32f, 131f), Size(28f * o, 4f * o))
        mankenParca(yol(34f to 100f, 42f to 100f, 41f to ayakY, 35f to ayakY))        // sol bacak
        mankenParca(yol(50f to 100f, 58f to 100f, 57f to ayakY, 51f to ayakY))        // sağ bacak
        if (ust != Ust.HOODIE) {                                                     // kısa kollu üstlerde kollar görünür
            mankenParca(yol(21f to 25f, 27f to 32f, 25f to 60f, 20f to 59f))
            mankenParca(yol(71f to 25f, 65f to 32f, 67f to 60f, 72f to 59f))
        }
        drawCircle(manken, 3.4f * o, p(22.5f, 62f))
        drawCircle(manken, 3.4f * o, p(69.5f, 62f))
        mankenParca(yol(43f to 2f, 49f to 2f, 49f to 15f, 43f to 15f))                // boyun
        drawCircle(manken, 7f * o, p(46f, -4f))                                        // baş
        drawCircle(mankenKenar, 7f * o, p(46f, -4f), style = Stroke(width = 1f * o))

        // ---- alt parça (önce çizilir, üst parça biraz üstüne biner)
        when (alt) {
            Alt.PANTOLON, Alt.JOGGER, Alt.BOL -> {
                val genis = if (alt == Alt.BOL) 6f else 0f
                val dar = if (alt == Alt.JOGGER) 3f else 0f
                parca(yol(30f to 58f, 62f to 58f, 64f + genis - dar to 118f, 49f to 118f, 46f to 72f,
                    43f to 118f, 28f - genis + dar to 118f), k.alt.renk)
                if (alt == Alt.JOGGER) {          // lastikli paçalar
                    drawRect(koyu(k.alt.renk, 10.0), p(31f, 113f), Size(12f * o, 5f * o))
                    drawRect(koyu(k.alt.renk, 10.0), p(49f, 113f), Size(12f * o, 5f * o))
                }
                drawLine(koyu(k.alt.renk, 25.0), p(46f, 60f), p(46f, 72f), strokeWidth = 1f * o)   // dikiş
            }
            Alt.ETEK -> {
                parca(yol(32f to 58f, 60f to 58f, 72f to 112f, 20f to 112f), k.alt.renk)
                for (x in listOf(34f, 46f, 58f)) {      // pliseler
                    drawLine(koyu(k.alt.renk, 10.0), p(x + 2f, 62f), p(x + (x - 46f) * 0.4f, 110f), strokeWidth = 0.8f * o)
                }
            }
        }

        // ---- üst parça
        val r = k.ust.renk
        when (ust) {
            Ust.TISORT, Ust.GOMLEK, Ust.BLUZ -> {
                parca(yol(34f to 14f, 41f to 12f, 46f to 17f, 51f to 12f, 58f to 14f, 72f to 24f, 66f to 34f,
                    60f to 30f, 61f to 62f, 31f to 62f, 32f to 30f, 26f to 34f, 20f to 24f), r)
                if (ust == Ust.GOMLEK) {
                    parca(yol(41f to 12f, 46f to 22f, 39f to 19f), acik(r, 6.0))         // yaka
                    parca(yol(51f to 12f, 46f to 22f, 53f to 19f), acik(r, 6.0))
                    for (y in listOf(28f, 38f, 48f)) drawCircle(koyu(r, 30.0), 1.2f * o, p(46f, y))
                }
                if (ust == Ust.BLUZ) {          // fırfırlı etek ucu
                    for (i in 0 until 5) drawCircle(acik(r, 4.0), 3.2f * o, p(34f + i * 6f, 62f))
                }
            }
            Ust.HOODIE -> {
                parca(yol(36f to 10f, 56f to 10f, 60f to 16f, 74f to 26f, 72f to 58f, 64f to 58f, 64f to 34f,
                    63f to 64f, 29f to 64f, 28f to 34f, 28f to 58f, 20f to 58f, 18f to 26f, 32f to 16f), r)
                drawArc(koyu(r, 14.0), 0f, 180f, false, p(38f, 6f), Size(16f * o, 14f * o), style = Stroke(1.6f * o))  // kapüşon
                drawRoundRect(koyu(r, 8.0), p(36f, 44f), Size(20f * o, 10f * o), CornerRadius(3f * o))               // kanguru cep
                drawLine(Color.White.copy(alpha = 0.8f), p(43f, 18f), p(42f, 28f), strokeWidth = 0.8f * o)          // ipler
                drawLine(Color.White.copy(alpha = 0.8f), p(49f, 18f), p(50f, 28f), strokeWidth = 0.8f * o)
            }
        }

        if (vurgu == Vurgu.CANTA) {
            ayakkabi(this, koyu(k.alt.renk, 30.0), p(26f, ayakY), o)
            ayakkabi(this, koyu(k.alt.renk, 30.0), p(48f, ayakY), o)
        }

        // ---- vurgu parçası
        val v = k.vurgu.renk
        when (vurgu) {
            Vurgu.CANTA -> {
                // elde tutulan çanta: sap sağ elden geçer
                drawArc(koyu(v), 180f, 180f, false, p(64f, 60f), Size(14f * o, 12f * o), style = Stroke(1.8f * o))
                val canta = Path().apply {
                    addRoundRect(androidx.compose.ui.geometry.RoundRect(
                        p(61f, 66f).x, p(61f, 66f).y, p(81f, 84f).x, p(81f, 84f).y, CornerRadius(3f * o)))
                }
                parca(canta, v)
                drawCircle(manken, 3.4f * o, p(69.5f, 62f))          // el, sapın üstünde
            }
            Vurgu.AYAKKABI -> {
                ayakkabi(this, v, p(26f, ayakY), o)
                ayakkabi(this, v, p(48f, ayakY), o)
            }
        }
    }
}

private fun ayakkabi(d: DrawScope, renk: Color, sol: Offset, olcek: Float) {
    val o = olcek * 0.85f
    val yol = Path().apply {
        moveTo(sol.x, sol.y + 8f * o)
        lineTo(sol.x, sol.y + 2f * o)
        quadraticBezierTo(sol.x + 6f * o, sol.y, sol.x + 12f * o, sol.y + 3f * o)
        quadraticBezierTo(sol.x + 20f * o, sol.y + 4f * o, sol.x + 21f * o, sol.y + 8f * o)
        close()
    }
    d.drawPath(yol, renk)
    d.drawPath(yol, koyu(renk), style = Stroke(width = 1.2f * o))
    d.drawLine(Color.White.copy(alpha = 0.85f), Offset(sol.x, sol.y + 8f * o), Offset(sol.x + 21f * o, sol.y + 8f * o),
        strokeWidth = 1.2f * o)
}
