package com.nbeyza.renkanalizi

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * Kombini gerçek bir model fotoğrafında gösterir (fotoğraflar: Pexels, ücretsiz lisans).
 * Fotoğraftaki kıyafetler önceden aynı segmentasyon modeliyle bulunup üst ve alt parça
 * maskesi olarak kaydedildi (assets/manken_*_ust.png, manken_*_alt.png).
 * Uygulama her kombin için üst ve alt parçayı Lab uzayında kombinin renklerine boyar.
 */
object MankenDeposu {
    class Manken(val foto: Bitmap, val ust: FloatArray, val alt: FloatArray)

    private val onbellek = HashMap<String, Manken>()

    private fun maske(context: Context, dosya: String, w: Int, h: Int): FloatArray {
        val b = context.assets.open(dosya).use { BitmapFactory.decodeStream(it) }
        val kucuk = if (b.width != w || b.height != h) Bitmap.createScaledBitmap(b, w, h, true) else b
        val px = IntArray(w * h).also { kucuk.getPixels(it, 0, w, 0, 0, w, h) }
        return FloatArray(w * h) { ((px[it] shr 16) and 0xFF) / 255f }
    }

    @Synchronized
    fun yukle(context: Context, ad: String): Manken = onbellek.getOrPut(ad) {
        val foto = context.assets.open("manken_$ad.jpg").use { BitmapFactory.decodeStream(it) }
            .copy(Bitmap.Config.ARGB_8888, false)
        Manken(foto, maske(context, "manken_${ad}_ust.png", foto.width, foto.height),
            maske(context, "manken_${ad}_alt.png", foto.width, foto.height))
    }
}

/** Kayan pencereli kutu bulanıklaştırma; 3 geçiş Gauss bulanıklaştırmaya yaklaşır. Kenarlarda son piksel tekrarlanır. */
private fun kutuBulanik(kaynak: FloatArray, w: Int, h: Int, r: Int): FloatArray {
    val a = kaynak.copyOf()
    val b = FloatArray(w * h)
    val pencere = (2 * r + 1).toFloat()
    repeat(3) {
        for (y in 0 until h) {                                   // yatay
            val o = y * w
            var top = 0f
            for (k in -r..r) top += a[o + k.coerceIn(0, w - 1)]
            for (x in 0 until w) {
                b[o + x] = top / pencere
                top += a[o + (x + r + 1).coerceIn(0, w - 1)] - a[o + (x - r).coerceIn(0, w - 1)]
            }
        }
        for (x in 0 until w) {                                   // dikey
            var top = 0f
            for (k in -r..r) top += b[k.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) {
                a[y * w + x] = top / pencere
                top += b[(y + r + 1).coerceIn(0, h - 1) * w + x] - b[(y - r).coerceIn(0, h - 1) * w + x]
            }
        }
    }
    return a
}

/**
 * Bir parçayı (üst ya da alt) hedef renge boyar; sonuç piksel renkleri döner.
 * Gerçekçilik için kumaşın parlaklığı iki katmana ayrılır:
 *   - büyük gölgeler (bulanıklaştırılmış parlaklık): kol altı, kıvrımlar
 *   - ince doku (parlaklık - büyük gölgeler): dikiş, yaka, kırışık
 * İkisi de hedef rengin parlaklığına eklenir; siyah gibi düz kumaşlarda belirginleştirilir.
 * Gölgede renk biraz daha doygun, ışık alan yerde biraz daha soluk olur (gerçek kumaş gibi).
 */
private fun parcaBoya(L: FloatArray, alfa: FloatArray, w: Int, h: Int, renk: Color): IntArray {
    val n = w * h
    val hedef = KiyafetBoyama.rgbLab((renk.red * 255).roundToInt(), (renk.green * 255).roundToInt(), (renk.blue * 255).roundToInt())
    val m = FloatArray(n) { if (alfa[it] > 0.5f) 1f else 0f }
    val bulanikLm = kutuBulanik(FloatArray(n) { L[it] * m[it] }, w, h, 4)
    val bulanikM = kutuBulanik(m, w, h, 4)
    val dusuk = FloatArray(n) { bulanikLm[it] / maxOf(bulanikM[it], 1e-4f) }
    val yuksek = FloatArray(n) { if (alfa[it] > 0.9f) L[it] - dusuk[it] else 0f }

    // istatistikler
    var dTop = 0.0; var dKare = 0.0; var dN = 0
    var yKare = 0.0; var yN = 0
    for (i in 0 until n) {
        if (m[i] > 0f) { dTop += dusuk[i]; dKare += dusuk[i] * dusuk[i]; dN++ }
        if (alfa[i] > 0.9f) { yKare += yuksek[i] * yuksek[i]; yN++ }
    }
    val sonuc = IntArray(n)
    if (dN == 0) return sonuc
    val dOrt = (dTop / dN).toFloat()
    val dSap = sqrt(maxOf(dKare / dN - dOrt * dOrt, 1e-6)).toFloat() + 1e-3f
    val ySap = (if (yN > 0) sqrt(yKare / yN).toFloat() else 1f) + 1e-3f
    val golgeGucu = (hedef[0] * 0.16f).coerceIn(4f, 11f)
    val dokuGucu = (2.5f / ySap).coerceIn(1f, 4f)

    for (i in 0 until n) {
        if (alfa[i] <= 0.01f) continue
        val golge = ((dusuk[i] - dOrt) / dSap).coerceIn(-2.5f, 2.5f)
        val doku = yuksek[i].coerceIn(-3 * ySap, 3 * ySap)
        val yL = (hedef[0] + golge * golgeGucu + doku * dokuGucu).coerceIn(0f, 100f)
        val doygunluk = (1f - 0.35f * (yL - hedef[0]) / 20f).coerceIn(0.6f, 1.4f)
        val rgb = KiyafetBoyama.labRgb(yL, hedef[1] * doygunluk, hedef[2] * doygunluk)
        sonuc[i] = (rgb[0] shl 16) or (rgb[1] shl 8) or rgb[2]
    }
    return sonuc
}

/** Üst ve alt parça orijinal fotoğraftan ayrı ayrı boyanır, sonra tek seferde birleştirilir (kenarda çizgi kalmaz). */
fun mankenBoya(manken: MankenDeposu.Manken, ustRenk: Color, altRenk: Color): Bitmap {
    val f = manken.foto
    val w = f.width
    val h = f.height
    val px = IntArray(w * h).also { f.getPixels(it, 0, w, 0, 0, w, h) }
    val L = FloatArray(w * h) {
        val p = px[it]
        KiyafetBoyama.rgbLab((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF)[0]
    }
    val ust = parcaBoya(L, manken.ust, w, h, ustRenk)
    val alt = parcaBoya(L, manken.alt, w, h, altRenk)
    for (i in px.indices) {
        var au = manken.ust[i]
        var aa = manken.alt[i]
        if (au <= 0.01f && aa <= 0.01f) continue
        val top = maxOf(au + aa, 1f)
        au /= top; aa /= top
        val o = 1f - au - aa
        fun kanal(kaydir: Int) = (((px[i] shr kaydir) and 0xFF) * o +
            ((ust[i] shr kaydir) and 0xFF) * au + ((alt[i] shr kaydir) and 0xFF) * aa).roundToInt().coerceIn(0, 255)
        px[i] = (0xFF shl 24) or (kanal(16) shl 16) or (kanal(8) shl 8) or kanal(0)
    }
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
}

/** Kullanıcının cinsiyetine göre model: kadın, erkek; belirtmeyenlerde kombinler sırayla. */
fun mankenSec(cinsiyet: Int, sira: Int): String = when (cinsiyet) {
    0 -> "kadin"
    1 -> "erkek"
    else -> if (sira % 2 == 0) "kadin" else "erkek"
}

@Composable
fun MankenKombin(k: Kombin, model: String, modifier: Modifier) {
    val context = LocalContext.current
    var resim by remember(k, model) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(k, model) {
        resim = withContext(Dispatchers.Default) {
            try { mankenBoya(MankenDeposu.yukle(context, model), k.ust.renk, k.alt.renk) } catch (e: Exception) { null }
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        val r = resim
        if (r != null) {
            Image(r.asImageBitmap(), contentDescription = "Kombin mankende", contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize())
        } else {
            Text("…", fontSize = 18.sp, color = Silik)
        }
    }
}
