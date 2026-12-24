package com.nbeyza.renkanalizi

import android.content.Context
import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

// ---------------------------------------------------------------- veri yapıları
data class RenkOgesi(val ad: String, val renk: Color)

data class Palet(
    val aciklama: String,
    val renkler: List<RenkOgesi>,
    val kacin: List<RenkOgesi>
)

data class Secenek(val ad: String, val s: Double = 0.0, val d: Double = 0.0)

data class Soru(val metin: String, val secenekler: List<Secenek>)

data class Sonuc(
    val mevsim: String,
    val tip: String,
    val altTon: String,
    val sicaklik: Double,   // -1 soğuk ... +1 sıcak
    val derinlik: Double    // -1 açık  ... +1 derin
)

fun hex(kod: String): Color = Color(android.graphics.Color.parseColor(kod))

// ---------------------------------------------------------------- paletler
val PALETLER = mapOf(
    "İlkbahar" to Palet(
        "Canlı ve sıcak tonlar",
        listOf(
            RenkOgesi("Mercan", hex("#F9A07A")), RenkOgesi("Şeftali", hex("#FABE96")),
            RenkOgesi("Sıcak sarı", hex("#FFD166")), RenkOgesi("Açık yeşil", hex("#8BC34A")),
            RenkOgesi("Turkuaz", hex("#40C4B0")), RenkOgesi("Krem", hex("#F6D7A7"))
        ),
        listOf(RenkOgesi("Siyah", hex("#1A1A1A")), RenkOgesi("Fuşya", hex("#C2185B")))
    ),
    "Yaz" to Palet(
        "Pastel ve yumuşak soğuk tonlar",
        listOf(
            RenkOgesi("Pudra mavi", hex("#B8C7E0")), RenkOgesi("Lavanta", hex("#C9A9C9")),
            RenkOgesi("Gül pembe", hex("#E8B4C0")), RenkOgesi("Adaçayı", hex("#9FB8AD")),
            RenkOgesi("Gri mavi", hex("#8E9AAF")), RenkOgesi("Açık gri", hex("#D6D6E2"))
        ),
        listOf(RenkOgesi("Turuncu", hex("#FF8000")), RenkOgesi("Hardal", hex("#D4A017")))
    ),
    "Sonbahar" to Palet(
        "Toprak ve kahve tonları",
        listOf(
            RenkOgesi("Kahve", hex("#8B5A2B")), RenkOgesi("Kiremit", hex("#C1693C")),
            RenkOgesi("Hardal", hex("#D4A017")), RenkOgesi("Zeytin", hex("#6B7B3A")),
            RenkOgesi("Tarçın", hex("#A0522D")), RenkOgesi("Deve tüyü", hex("#E3C9A8"))
        ),
        listOf(RenkOgesi("Buz mavisi", hex("#D2EBFA")), RenkOgesi("Fuşya", hex("#C2185B")))
    ),
    "Kış" to Palet(
        "Mücevher tonları ve yüksek kontrast",
        listOf(
            RenkOgesi("Siyah", hex("#1A1A1A")), RenkOgesi("Beyaz", hex("#FAFAFA")),
            RenkOgesi("Safir", hex("#0F52BA")), RenkOgesi("Yakut", hex("#9B111E")),
            RenkOgesi("Zümrüt", hex("#046307")), RenkOgesi("Fuşya", hex("#C2185B"))
        ),
        listOf(RenkOgesi("Hardal", hex("#D4A017")), RenkOgesi("Turuncu", hex("#FF8000")))
    )
)

// ---------------------------------------------------------------- test soruları
// Sorular zevki değil, aynada görülebilen fiziksel özellikleri sorar.
val SORULAR = listOf(
    Soru("Bileğinin içindeki damarlar ne renk görünüyor?",
        listOf(Secenek("Yeşilimsi", s = 1.0), Secenek("Emin değilim"), Secenek("Mavi / mor", s = -1.0))),
    Soru("Saçın güneş ışığında hangi yansımayı veriyor?",
        listOf(Secenek("Altın / kızıl", s = 1.0), Secenek("Fark etmiyor"), Secenek("Küllü", s = -1.0))),
    Soru("Yanaklarının doğal rengi hangisine yakın?",
        listOf(Secenek("Şeftali", s = 1.0), Secenek("Belirsiz"), Secenek("Pembe", s = -1.0))),
    Soru("Güneşte cildine ne olur?",
        listOf(Secenek("Bronzlaşır", s = 0.5, d = 0.5), Secenek("Önce kızarır"),
            Secenek("Hemen yanar", s = -0.5, d = -0.5))),
    Soru("Doğal saç rengin hangisine yakın?",
        listOf(Secenek("Siyah / koyu", d = 1.0), Secenek("Kumral"), Secenek("Sarı / açık", d = -1.0))),
    Soru("Göz rengin hangisine yakın?",
        listOf(Secenek("Koyu kahve", d = 1.0), Secenek("Ela / yeşil"), Secenek("Mavi / gri", d = -1.0)))
)

private val EN_FAZLA_S = SORULAR.sumOf { q -> q.secenekler.maxOf { abs(it.s) } }
private val EN_FAZLA_D = SORULAR.sumOf { q -> q.secenekler.maxOf { abs(it.d) } }

private fun sinirla(x: Double) = x.coerceIn(-1.0, 1.0)

// ---------------------------------------------------------------- karar
fun sonucOlustur(sicaklik: Double, derinlik: Double): Sonuc {
    val mevsim = if (sicaklik >= 0) {
        if (derinlik >= 0) "Sonbahar" else "İlkbahar"
    } else {
        if (derinlik >= 0) "Kış" else "Yaz"
    }
    val altTip = when {
        max(abs(sicaklik), abs(derinlik)) < 0.25 -> "Yumuşak"
        abs(sicaklik) >= abs(derinlik) -> if (sicaklik > 0) "Sıcak" else "Soğuk"
        else -> if (derinlik > 0) "Derin" else "Açık"
    }
    val altTon = when {
        sicaklik > 0.15 -> "Sıcak"
        sicaklik < -0.15 -> "Soğuk"
        else -> "Nötr"
    }
    return Sonuc(mevsim, "$altTip $mevsim", altTon, sicaklik, derinlik)
}

fun sonucHesapla(cevaplar: List<Int?>): Sonuc {
    var s = 0.0
    var d = 0.0
    SORULAR.forEachIndexed { i, soru ->
        val secim = cevaplar[i] ?: return@forEachIndexed
        s += soru.secenekler[secim].s
        d += soru.secenekler[secim].d
    }
    return sonucOlustur(sinirla(s / EN_FAZLA_S), sinirla(d / EN_FAZLA_D))
}

// ---------------------------------------------------------------- Lab dönüşümleri
private fun lineer(c: Double) = if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
private fun gamma(c: Double) = if (c <= 0.0031308) 12.92 * c else 1.055 * c.pow(1 / 2.4) - 0.055

fun renkLab(renk: Color): DoubleArray {
    val r = lineer(renk.red.toDouble())
    val g = lineer(renk.green.toDouble())
    val b = lineer(renk.blue.toDouble())
    val x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047
    val y = (0.2126 * r + 0.7152 * g + 0.0722 * b)
    val z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883
    fun f(t: Double) = if (t > 0.008856) cbrt(t) else 7.787 * t + 16.0 / 116
    return doubleArrayOf(116 * f(y) - 16, 500 * (f(x) - f(y)), 200 * (f(y) - f(z)))
}

fun labRenk(L: Double, a: Double, b: Double): Color {
    val fy = (L + 16) / 116
    val fx = fy + a / 500
    val fz = fy - b / 200
    fun ters(t: Double) = if (t * t * t > 0.008856) t * t * t else (t - 16.0 / 116) / 7.787
    val x = ters(fx) * 0.95047
    val y = ters(fy)
    val z = ters(fz) * 1.08883
    val r = gamma(3.2406 * x - 1.5372 * y - 0.4986 * z).coerceIn(0.0, 1.0)
    val g = gamma(-0.9689 * x + 1.8758 * y + 0.0415 * z).coerceIn(0.0, 1.0)
    val bl = gamma(0.0557 * x - 0.2040 * y + 1.0570 * z).coerceIn(0.0, 1.0)
    return Color(r.toFloat(), g.toFloat(), bl.toFloat())
}

/** Rengi kişinin sıcaklık ve derinlik değerine göre Lab uzayında ayarlar. */
fun renkAyarla(renk: Color, sonuc: Sonuc): Color {
    val s = sonuc.sicaklik
    val d = sonuc.derinlik
    val belirginlik = minOf(1.0, max(abs(s), abs(d)) / 0.6)
    val kroma = 0.75 + 0.35 * belirginlik
    val lab = renkLab(renk)
    val L = (lab[0] - 10.0 * d).coerceIn(8.0, 97.0)
    val a = lab[1] * kroma - 2.0 * s
    val b = lab[2] * kroma + 10.0 * s
    return labRenk(L, a, b)
}

/** Her mevsim için ek renkler: temel 6 renkle birlikte 12 renklik bir havuz oluşturur. */
val EK_RENKLER = mapOf(
    "İlkbahar" to listOf(
        RenkOgesi("Altın sarı", hex("#E8B84A")), RenkOgesi("Elma yeşili", hex("#7CB342")),
        RenkOgesi("Sıcak pembe", hex("#F4848C")), RenkOgesi("Su yeşili", hex("#7FD1B9")),
        RenkOgesi("Bal", hex("#D9A35B")), RenkOgesi("Sıcak lacivert", hex("#4A6FA5"))
    ),
    "Yaz" to listOf(
        RenkOgesi("Mürdüm", hex("#8E5A7E")), RenkOgesi("Toz pembe", hex("#D7A1A9")),
        RenkOgesi("Deniz mavisi", hex("#6C8EBF")), RenkOgesi("Lila", hex("#B6A0D4")),
        RenkOgesi("Kül grisi", hex("#A3A3AD")), RenkOgesi("Nane", hex("#A8D5BA"))
    ),
    "Sonbahar" to listOf(
        RenkOgesi("Bordo", hex("#7B2E2E")), RenkOgesi("Petrol", hex("#2F5D62")),
        RenkOgesi("Somon", hex("#D98B6A")), RenkOgesi("Bakır", hex("#B87333")),
        RenkOgesi("Haki", hex("#7A7550")), RenkOgesi("Bal kabağı", hex("#E07B39"))
    ),
    "Kış" to listOf(
        RenkOgesi("Lacivert", hex("#1B2A5C")), RenkOgesi("Mor", hex("#5B2A86")),
        RenkOgesi("Buz pembe", hex("#F3D6E4")), RenkOgesi("Kömür", hex("#36454F")),
        RenkOgesi("Kraliyet mavisi", hex("#2D4FD6")), RenkOgesi("Buz limon", hex("#F2F0A1"))
    )
)

/**
 * Kişiye özel palet: mevsimin 12 renklik havuzundan kişiye en uygun 6 renk seçilir.
 *   - Derinlik yüksekse koyu, düşükse açık renkler (hedef parlaklık L)
 *   - Belirginlik yüksekse canlı, düşükse sakin/tozlu renkler (hedef kroma)
 *   - Birbirine çok benzeyen renkler (Lab uzaklığı < 18) aynı palete girmez
 * Seçilen renkler ayrıca kişinin sıcaklık ve derinliğine göre Lab uzayında ayarlanır.
 */
fun kisiselPalet(sonuc: Sonuc): Palet {
    val temel = PALETLER.getValue(sonuc.mevsim)
    val havuz = temel.renkler + EK_RENKLER.getValue(sonuc.mevsim)
    val belirginlik = minOf(1.0, max(abs(sonuc.sicaklik), abs(sonuc.derinlik)) / 0.6)
    val hedefL = 62.0 - 18.0 * sonuc.derinlik
    val hedefKroma = 22.0 + 28.0 * belirginlik

    fun puan(o: RenkOgesi): Double {
        val lab = renkLab(o.renk)
        val kroma = sqrt(lab[1] * lab[1] + lab[2] * lab[2])
        return abs(lab[0] - hedefL) / 18.0 + abs(kroma - hedefKroma) / 25.0
    }
    fun uzaklik(x: RenkOgesi, y: RenkOgesi): Double {
        val a = renkLab(x.renk); val b = renkLab(y.renk)
        return sqrt((a[0] - b[0]).pow(2) + (a[1] - b[1]).pow(2) + (a[2] - b[2]).pow(2))
    }

    val sirali = havuz.sortedBy { puan(it) }
    val secilen = mutableListOf<RenkOgesi>()
    for (o in sirali) {
        if (secilen.size == 6) break
        if (secilen.all { uzaklik(it, o) >= 18.0 }) secilen.add(o)
    }
    for (o in sirali) {                       // çeşitlilik yüzünden 6'ya ulaşılmadıysa tamamla
        if (secilen.size == 6) break
        if (o !in secilen) secilen.add(o)
    }
    return Palet(temel.aciklama, secilen.map { RenkOgesi(it.ad, renkAyarla(it.renk, sonuc)) }, temel.kacin)
}

/** Bir rengin palete uyumu (0-100). Lab uzayında en yakın palet rengine uzaklık (CIE76). */
fun uyumSkoru(renk: Color, palet: Palet): Int {
    val hedef = renkLab(renk)
    val enYakin = palet.renkler.minOf { oge ->
        val p = renkLab(oge.renk)
        sqrt((hedef[0] - p[0]).pow(2) + (hedef[1] - p[1]).pow(2) + (hedef[2] - p[2]).pow(2))
    }
    return (100 - 1.5 * enYakin).toInt().coerceIn(0, 100)
}

// ---------------------------------------------------------------- profil kaydı
object ProfilDeposu {
    private const val DOSYA = "renk_profili"

    fun kaydet(context: Context, sonuc: Sonuc, cinsiyet: Int) {
        context.getSharedPreferences(DOSYA, Context.MODE_PRIVATE).edit()
            .putFloat("sicaklik", sonuc.sicaklik.toFloat())
            .putFloat("derinlik", sonuc.derinlik.toFloat())
            .putInt("cinsiyet", cinsiyet)
            .apply()
    }

    fun sonucYukle(context: Context): Sonuc? {
        val p = context.getSharedPreferences(DOSYA, Context.MODE_PRIVATE)
        if (!p.contains("sicaklik")) return null
        return sonucOlustur(p.getFloat("sicaklik", 0f).toDouble(), p.getFloat("derinlik", 0f).toDouble())
    }

    fun cinsiyetYukle(context: Context): Int =
        context.getSharedPreferences(DOSYA, Context.MODE_PRIVATE).getInt("cinsiyet", 2)
}
