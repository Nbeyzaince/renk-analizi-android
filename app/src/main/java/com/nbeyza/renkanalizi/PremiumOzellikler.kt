package com.nbeyza.renkanalizi

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.atan2
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.math.pow

// ================================================================ ortak yardımcılar
/** Paletteki en yakın renk (Lab uzayında uzaklık). */
fun enYakinRenk(renk: Color, palet: Palet): RenkOgesi {
    val h = renkLab(renk)
    return palet.renkler.minBy { oge ->
        val p = renkLab(oge.renk)
        (h[0] - p[0]) * (h[0] - p[0]) + (h[1] - p[1]) * (h[1] - p[1]) + (h[2] - p[2]) * (h[2] - p[2])
    }
}

fun intRenk(c: Color): Int =
    (0xFF shl 24) or ((c.red * 255).roundToInt() shl 16) or ((c.green * 255).roundToInt() shl 8) or (c.blue * 255).roundToInt()

fun renkInt(i: Int): Color = Color(((i shr 16) and 0xFF) / 255f, ((i shr 8) and 0xFF) / 255f, (i and 0xFF) / 255f)

/** Uyum skorunu, renk adını ve yorumu gösteren kart. */
@Composable
fun SkorKarti(renk: Color, palet: Palet, baslik: String) {
    val skor = uyumSkoru(renk, palet)
    val (skorRengi, yorum) = uyumYorumu(skor)
    val yakin = enYakinRenk(renk, palet)
    Surface(shape = RoundedCornerShape(18.dp), color = AcikGri, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(renk).border(1.dp, Cizgi, RoundedCornerShape(14.dp)))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(baslik, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Siyah)
                Text(yorum, fontSize = 12.sp, color = Gri)
                Text("Paletindeki en yakın renk: ${yakin.ad}", fontSize = 12.sp, color = Silik)
            }
            Text("%$skor", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = skorRengi)
        }
    }
}

@Composable
fun GeriBaslik(ustYazi: String, baslik: String, aciklama: String, geri: () -> Unit) {
    Text("‹  Geri", fontSize = 14.sp, color = Gri, modifier = Modifier.clickable { geri() })
    Spacer(Modifier.height(10.dp))
    UstBaslik(ustYazi, baslik, aciklama)
    Spacer(Modifier.height(14.dp))
}

// ================================================================ 1. mağaza modu
/**
 * Kamerayı bir kıyafete tut: görüntünün ortasındaki bölgenin ortalama rengi
 * saniyede birkaç kez ölçülür ve paletine uyumu canlı gösterilir.
 */
@Composable
fun MagazaModu(aktivite: ComponentActivity, sonuc: Sonuc, geri: () -> Unit) {
    val context = LocalContext.current
    val palet = remember(sonuc) { kisiselPalet(sonuc) }
    var renk by remember { mutableStateOf<Color?>(null) }
    var dondur by remember { mutableStateOf(false) }
    var onKamera by remember { mutableStateOf(false) }
    val analiz = remember {
        ImageAnalysis.Builder()
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
    }
    val dondurGuncel = remember { mutableStateOf(false) }
    dondurGuncel.value = dondur

    DisposableEffect(Unit) {
        val yurutucu = Executors.newSingleThreadExecutor()
        var son = 0L
        analiz.setAnalyzer(yurutucu) { kare ->
            val simdi = System.currentTimeMillis()
            if (!dondurGuncel.value && simdi - son > 250) {
                son = simdi
                val c = merkezRengi(kare)
                ContextCompat.getMainExecutor(context).execute { renk = c }
            }
            kare.close()
        }
        onDispose {
            analiz.clearAnalyzer()
            yurutucu.shutdown()
        }
    }

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        GeriBaslik("Premium · Mağaza modu", "Bu bana yakışır mı?",
            "Kamerayı kıyafete tut, ortadaki halkayı kumaşın üzerine getir.", geri)

        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(AcikGri)) {
            AnalizKamera(aktivite, onKamera, analiz, Modifier.fillMaxSize())
            // Ortadaki nişangâh: ölçülen bölge
            Canvas(Modifier.fillMaxSize()) {
                val merkez = Offset(size.width / 2, size.height / 2)
                drawCircle(Color.White, radius = 46f, center = merkez, style = Stroke(width = 6f))
                drawCircle(Color.Black.copy(alpha = 0.35f), radius = 52f, center = merkez, style = Stroke(width = 2f))
            }
            Surface(
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                    .clip(RoundedCornerShape(16.dp)).clickable { onKamera = !onKamera },
                shape = RoundedCornerShape(16.dp), color = Color.White.copy(alpha = 0.9f)
            ) {
                Text("↻  Çevir", fontSize = 13.sp, color = Siyah,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        val r = renk
        if (r != null) SkorKarti(r, palet, if (dondur) "Ölçüm donduruldu" else "Canlı ölçüm")
        else Text("Kamera açılıyor…", fontSize = 13.sp, color = Gri)
        Spacer(Modifier.height(10.dp))
        BirincilButon(if (dondur) "▶  Devam et" else "⏸  Dondur") { dondur = !dondur }
    }
}

/** Görüntünün ortasındaki küçük karenin ortalama rengi (RGBA_8888 kare). */
fun merkezRengi(kare: ImageProxy): Color {
    val duzlem = kare.planes[0]
    val tampon = duzlem.buffer
    val satir = duzlem.rowStride
    val adim = duzlem.pixelStride
    val w = kare.width
    val h = kare.height
    val r = max(4, min(w, h) / 24)
    var tr = 0L
    var tg = 0L
    var tb = 0L
    var n = 0
    for (y in h / 2 - r until h / 2 + r step 2) for (x in w / 2 - r until w / 2 + r step 2) {
        val i = y * satir + x * adim
        tr += tampon.get(i).toInt() and 0xFF
        tg += tampon.get(i + 1).toInt() and 0xFF
        tb += tampon.get(i + 2).toInt() and 0xFF
        n++
    }
    return Color(tr / n / 255f, tg / n / 255f, tb / n / 255f)
}

@Composable
fun AnalizKamera(aktivite: ComponentActivity, onKamera: Boolean, analiz: ImageAnalysis, modifier: Modifier) {
    val context = LocalContext.current
    val onizlemeView = remember { PreviewView(context) }
    LaunchedEffect(onKamera) {
        val gelecek = ProcessCameraProvider.getInstance(context)
        gelecek.addListener({
            val saglayici = gelecek.get()
            val onizleme = Preview.Builder().build().also { it.setSurfaceProvider(onizlemeView.surfaceProvider) }
            val secici = if (onKamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            saglayici.unbindAll()
            saglayici.bindToLifecycle(aktivite, secici, onizleme, analiz)
        }, ContextCompat.getMainExecutor(context))
    }
    DisposableEffect(Unit) {
        onDispose { ProcessCameraProvider.getInstance(context).get().unbindAll() }
    }
    AndroidView(factory = { onizlemeView }, modifier = modifier)
}

// ================================================================ 2. gardırop
data class GardiropOgesi(val dosya: String, val renk: Int, val tarih: Long)

/** Gardırop: küçük resimler uygulamanın kendi klasöründe, liste SharedPreferences'ta (JSON). */
object GardiropDeposu {
    private const val DOSYA = "gardirop"

    fun liste(context: Context): List<GardiropOgesi> {
        val json = context.getSharedPreferences(DOSYA, Context.MODE_PRIVATE).getString("liste", "[]") ?: "[]"
        val dizi = JSONArray(json)
        return (0 until dizi.length()).map {
            val o = dizi.getJSONObject(it)
            GardiropOgesi(o.getString("dosya"), o.getInt("renk"), o.getLong("tarih"))
        }.sortedByDescending { it.tarih }
    }

    private fun yaz(context: Context, liste: List<GardiropOgesi>) {
        val dizi = JSONArray()
        liste.forEach { dizi.put(JSONObject().put("dosya", it.dosya).put("renk", it.renk).put("tarih", it.tarih)) }
        context.getSharedPreferences(DOSYA, Context.MODE_PRIVATE).edit().putString("liste", dizi.toString()).apply()
    }

    fun ekle(context: Context, resim: Bitmap, renk: Color) {
        val tarih = System.currentTimeMillis()
        val klasor = File(context.filesDir, "gardirop").apply { mkdirs() }
        val dosya = File(klasor, "$tarih.jpg")
        val olcek = 240f / max(resim.width, resim.height)
        val kucuk = Bitmap.createScaledBitmap(resim, (resim.width * olcek).roundToInt(), (resim.height * olcek).roundToInt(), true)
        dosya.outputStream().use { kucuk.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        yaz(context, liste(context) + GardiropOgesi(dosya.absolutePath, intRenk(renk), tarih))
    }

    fun sil(context: Context, oge: GardiropOgesi) {
        File(oge.dosya).delete()
        yaz(context, liste(context).filter { it.tarih != oge.tarih })
    }
}

/** Galeriden seçilen fotoğrafı küçülterek yükler. */
fun resimYukle(context: Context, uri: Uri, enUzun: Int = 720): Bitmap? {
    val secenek = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, secenek) }
    var oran = 1
    while (max(secenek.outWidth, secenek.outHeight) / (oran * 2) >= enUzun) oran *= 2
    val ham = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = oran })
    } ?: return null
    return ham.copy(Bitmap.Config.ARGB_8888, false)
}

/**
 * Kıyafetin baskın rengi:
 *  - Fotoğrafta bir insan varsa segmentasyon modeliyle sadece kıyafet pikselleri alınır,
 *  - yoksa (askıdaki ya da yere serili kıyafet) ortadaki bölge alınır, beyaz arka plan atılır.
 * Seçilen pikseller Lab uzayında k-means (k=3) ile kümelenir, en kalabalık kümenin merkezi baskın renktir.
 */
fun baskinRenk(context: Context, foto: Bitmap): Color {
    val w = foto.width
    val h = foto.height
    val px = IntArray(w * h).also { foto.getPixels(it, 0, w, 0, 0, w, h) }
    val alfa = try { Segmentor.kiyafetMaskesi(context, foto) } catch (e: Throwable) { null }

    val ornekler = ArrayList<FloatArray>()
    val adim = max(1, sqrt((w * h) / 4000.0).toInt())
    for (y in 0 until h step adim) for (x in 0 until w step adim) {
        val i = y * w + x
        val sec = if (alfa != null) alfa[i] > 0.6f
                  else x in w / 4 until w * 3 / 4 && y in h / 4 until h * 3 / 4
        if (!sec) continue
        val p = px[i]
        val lab = KiyafetBoyama.rgbLab((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF)
        val kroma = sqrt(lab[1] * lab[1] + lab[2] * lab[2])
        if (alfa == null && lab[0] > 90f && kroma < 8f) continue      // beyaz arka planı atla
        ornekler.add(lab)
    }
    if (ornekler.isEmpty()) {
        val p = px[(h / 2) * w + w / 2]
        return renkInt(p)
    }

    // k-means (k=3): başlangıç merkezleri birbirinden uzak seçilir
    val k = min(3, ornekler.size)
    val merkezler = ArrayList<FloatArray>().apply { add(ornekler[0].copyOf()) }
    while (merkezler.size < k) {
        merkezler.add(ornekler.maxBy { o -> merkezler.minOf { uzaklik(o, it) } }.copyOf())
    }
    val etiket = IntArray(ornekler.size)
    repeat(10) {
        ornekler.forEachIndexed { i, o -> etiket[i] = merkezler.indices.minBy { uzaklik(o, merkezler[it]) } }
        for (c in merkezler.indices) {
            val uyeler = ornekler.filterIndexed { i, _ -> etiket[i] == c }
            if (uyeler.isNotEmpty()) for (j in 0..2) merkezler[c][j] = uyeler.map { it[j] }.average().toFloat()
        }
    }
    val enKalabalik = merkezler.indices.maxBy { c -> etiket.count { it == c } }
    val m = merkezler[enKalabalik]
    val rgb = KiyafetBoyama.labRgb(m[0], m[1], m[2])
    return Color(rgb[0] / 255f, rgb[1] / 255f, rgb[2] / 255f)
}

private fun uzaklik(a: FloatArray, b: FloatArray): Float {
    val dl = a[0] - b[0]; val da = a[1] - b[1]; val db = a[2] - b[2]
    return dl * dl + da * da + db * db
}

@Composable
fun Gardirop(sonuc: Sonuc, geri: () -> Unit) {
    val context = LocalContext.current
    val kapsam = rememberCoroutineScope()
    val palet = remember(sonuc) { kisiselPalet(sonuc) }
    var liste by remember { mutableStateOf(GardiropDeposu.liste(context)) }
    var bekleyen by remember { mutableStateOf<Pair<Bitmap, Color>?>(null) }
    var isleniyor by remember { mutableStateOf(false) }

    val secici = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isleniyor = true
        kapsam.launch {
            bekleyen = withContext(Dispatchers.Default) {
                resimYukle(context, uri)?.let { it to baskinRenk(context, it) }
            }
            isleniyor = false
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        GeriBaslik("Premium · Gardırop", "Gardırobum",
            "Kıyafetlerinin fotoğrafını ekle, hangilerinin sana yakıştığını gör.", geri)

        if (liste.isNotEmpty()) {
            val ortalama = liste.map { uyumSkoru(renkInt(it.renk), palet) }.average().roundToInt()
            val yakisan = liste.count { uyumSkoru(renkInt(it.renk), palet) >= 70 }
            Surface(shape = RoundedCornerShape(18.dp), color = AcikGri, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text("${liste.size} parça · ortalama uyum %$ortalama", fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold, color = Siyah)
                    Text("$yakisan tanesi sana çok yakışıyor.", fontSize = 13.sp, color = Gri)
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        val b = bekleyen
        if (b != null) {
            Image(b.first.asImageBitmap(), contentDescription = "Seçilen kıyafet", contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(18.dp)))
            Spacer(Modifier.height(10.dp))
            SkorKarti(b.second, palet, "Bulunan baskın renk")
            Spacer(Modifier.height(10.dp))
            BirincilButon("＋  Gardıroba ekle") {
                GardiropDeposu.ekle(context, b.first, b.second)
                liste = GardiropDeposu.liste(context)
                bekleyen = null
            }
            Spacer(Modifier.height(8.dp))
            Text("Vazgeç", fontSize = 14.sp, color = Gri, modifier = Modifier.clickable { bekleyen = null })
        } else {
            BirincilButon(if (isleniyor) "Renk bulunuyor…" else "📷  Fotoğraftan kıyafet ekle") {
                if (!isleniyor) secici.launch("image/*")
            }
        }

        Spacer(Modifier.height(18.dp))
        if (liste.isEmpty() && b == null) {
            Text("Gardırobun boş. Bir kıyafet fotoğrafı ekleyerek başla.", fontSize = 13.sp, color = Silik)
        }
        liste.forEach { oge ->
            GardiropSatiri(oge, palet) {
                GardiropDeposu.sil(context, oge)
                liste = GardiropDeposu.liste(context)
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
fun GardiropSatiri(oge: GardiropOgesi, palet: Palet, sil: () -> Unit) {
    val resim = remember(oge.dosya) { BitmapFactory.decodeFile(oge.dosya) }
    val renk = renkInt(oge.renk)
    val skor = uyumSkoru(renk, palet)
    val (skorRengi, _) = uyumYorumu(skor)
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (resim != null) {
            Image(resim.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)))
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(22.dp).clip(CircleShape).background(renk).border(1.dp, Cizgi, CircleShape))
        Spacer(Modifier.width(10.dp))
        Text(enYakinRenk(renk, palet).ad + " tonu", fontSize = 14.sp, color = Siyah, modifier = Modifier.weight(1f))
        Text("%$skor", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = skorRengi)
        Spacer(Modifier.width(12.dp))
        Text("Sil", fontSize = 13.sp, color = HataKirmizi, modifier = Modifier.clickable { sil() })
    }
}

// ================================================================ 3. stil ve kombin
data class StilOnerisi(
    val ruj: List<RenkOgesi>, val allik: List<RenkOgesi>, val far: List<RenkOgesi>,
    val metal: String, val gozluk: String
)

val STIL = mapOf(
    "İlkbahar" to StilOnerisi(
        listOf(RenkOgesi("Mercan", hex("#F27D6B")), RenkOgesi("Şeftali", hex("#F4A582"))),
        listOf(RenkOgesi("Şeftali", hex("#F7B49A"))),
        listOf(RenkOgesi("Altın kahve", hex("#B8864B")), RenkOgesi("Zeytin", hex("#8A8A3D"))),
        "Altın", "Açık kaplumbağa ya da altın metal çerçeve"
    ),
    "Yaz" to StilOnerisi(
        listOf(RenkOgesi("Gül", hex("#C9727F")), RenkOgesi("Pudra", hex("#D99AA5"))),
        listOf(RenkOgesi("Soft pembe", hex("#E8A0B0"))),
        listOf(RenkOgesi("Lila", hex("#A99BC8")), RenkOgesi("Gri mavi", hex("#8696AE"))),
        "Gümüş", "Gümüş metal ya da gri asetat çerçeve"
    ),
    "Sonbahar" to StilOnerisi(
        listOf(RenkOgesi("Kiremit", hex("#A8452F")), RenkOgesi("Tarçın", hex("#9A4B32"))),
        listOf(RenkOgesi("Bronz", hex("#C07A55"))),
        listOf(RenkOgesi("Bakır", hex("#A0522D")), RenkOgesi("Haki", hex("#6B6B3A"))),
        "Altın ya da bronz", "Koyu kaplumbağa ya da bronz metal çerçeve"
    ),
    "Kış" to StilOnerisi(
        listOf(RenkOgesi("Kırmızı", hex("#B01E35")), RenkOgesi("Fuşya", hex("#C2185B"))),
        listOf(RenkOgesi("Soğuk pembe", hex("#D25E8C"))),
        listOf(RenkOgesi("Gümüş gri", hex("#8E8E99")), RenkOgesi("Lacivert", hex("#283C78"))),
        "Gümüş", "Siyah asetat ya da gümüş metal çerçeve"
    )
)

data class TarzOnerisi(
    val kisilik: String, val tanim: String,
    val desenler: String, val kumaslar: String, val kesimler: String,
    val kontrast: String, val kacin: String
)

/** Mevsim tipine göre tarz: desen, kumaş, kesim ve kontrast önerileri. */
val TARZ = mapOf(
    "İlkbahar" to TarzOnerisi(
        "Canlı ve taze", "Enerjik, neşeli ve doğal bir tarz sana yakışır.",
        "Küçük puantiye, pötikare (gingham), ince çizgi, küçük çiçek desenleri",
        "Keten, pamuk, poplin, şifon, hafif örgü",
        "Hafif, akışkan, yumuşak hatlı parçalar",
        "Orta: canlı renkleri birbiriyle ya da kırık beyazla eşleştir",
        "Ağır kadife, çok koyu ve kalın kumaşlar, sert büyük geometrik desenler"
    ),
    "Yaz" to TarzOnerisi(
        "Zarif ve romantik", "Yumuşak, uyumlu ve sakin bir tarz sana yakışır.",
        "Suluboya çiçek, pastel ince çizgi, ince ekose, dantel detaylar",
        "İpek, saten, modal, yumuşak şifon, ince kaşmir",
        "Dökümlü, yumuşak omuzlu, akışkan kesimler",
        "Düşük: ton sür ton giyin, aynı rengin açık-koyu tonlarını birleştir",
        "Neon renkler, sert siyah-beyaz kontrast, kaba ve parlak dokular"
    ),
    "Sonbahar" to TarzOnerisi(
        "Doğal ve zengin", "Sıcak, katmanlı ve dokulu bir tarz sana yakışır.",
        "Ekose (kareli), paisley, leopar, etnik ve yaprak motifleri",
        "Tüvit, süet, kadife, deri, kaba örgü, yün",
        "Katmanlı giyim, oversize ceketler, yapılandırılmış parçalar",
        "Orta: toprak tonlarını katman katman, aynı ailede birleştir",
        "Parlak saten, buz pastel tonlar, gümüş metalik parçalar"
    ),
    "Kış" to TarzOnerisi(
        "Net ve dramatik", "Keskin, şık ve iddialı bir tarz sana yakışır.",
        "Geometrik desenler, kalın çizgi, kazayağı (pied-de-poule), siyah-beyaz",
        "Krep, saten, deri, keskin kesimli yün, koyu kadife",
        "Net hatlı, yapılandırılmış, keskin omuzlu kesimler",
        "Yüksek: siyah-beyaz ya da koyu-canlı renk eşleşmeleri",
        "Soluk bej, tozlu ve gri-kahve tonlar, çok yumuşak ve bulanık dokular"
    )
)

data class Kombin(val ust: RenkOgesi, val alt: RenkOgesi, val vurgu: RenkOgesi)

/**
 * Renk uyumuna göre kombin: üst parça paletten, alt parça paletin en sade (düşük kroma)
 * rengi, vurgu (çanta/ayakkabı/şal) ise renk çemberinde üst parçaya en uzak palet rengi.
 */
fun kombinler(palet: Palet): List<Kombin> {
    fun lab(o: RenkOgesi) = renkLab(o.renk)
    fun kroma(o: RenkOgesi) = lab(o).let { sqrt(it[1] * it[1] + it[2] * it[2]) }
    fun ton(o: RenkOgesi) = lab(o).let { Math.toDegrees(atan2(it[2], it[1])) }
    val sade = palet.renkler.sortedBy { kroma(it) }
    return palet.renkler.sortedByDescending { kroma(it) }.take(3).map { ust ->
        val alt = sade.first { it != ust }
        val vurgu = palet.renkler.filter { it != ust && it != alt }.maxBy {
            val fark = abs(ton(it) - ton(ust)) % 360
            min(fark, 360 - fark)
        }
        Kombin(ust, alt, vurgu)
    }
}

@Composable
fun StilEkrani(sonuc: Sonuc, cinsiyet: Int, ad: String, geri: () -> Unit) {
    val context = LocalContext.current
    val palet = remember(sonuc) { kisiselPalet(sonuc) }
    val stil = STIL.getValue(sonuc.mevsim)
    var tarzAdi by remember { mutableStateOf(TarzDeposu.yukle(context)) }
    var testAcik by remember { mutableStateOf(false) }
    var topluluk by remember { mutableStateOf<List<Paylasim>>(emptyList()) }
    var acikPaylasim by remember { mutableStateOf<Paylasim?>(null) }

    // Topluluk paylaşımlarını canlı dinle (benzer kombinler için)
    DisposableEffect(Unit) {
        val durdur = ToplulukDeposu.akisiDinle { topluluk = it }
        onDispose { durdur() }
    }

    acikPaylasim?.let { pay ->
        PaylasimDetayi(topluluk.find { it.id == pay.id } ?: pay, sonuc, ad) { acikPaylasim = null }
        return
    }

    if (testAcik) {
        TarzTesti(geri = { testAcik = false }) { sonucTarz ->
            TarzDeposu.kaydet(context, sonucTarz)
            tarzAdi = sonucTarz
            testAcik = false
        }
        return
    }
    val kisiselTarz = tarzAdi?.let { TARZLAR[it] }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        GeriBaslik("Premium · Stil ve kombin", sonuc.tip, "Paletine göre hazırlanmış kombinler ve öneriler.", geri)

        // Tarzını keşfet: testin sonucu renk tipiyle birleşir (ör. "Minimal · Sıcak Sonbahar")
        if (kisiselTarz == null) {
            Surface(shape = RoundedCornerShape(20.dp), color = AcikGri,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable { testAcik = true }) {
                Column(Modifier.padding(16.dp)) {
                    Text("✦  Tarzını keşfet", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Siyah)
                    Text("5 kısa soruyla tarzını bul; kombinler tarzına ve renklerine göre hazırlansın.",
                        fontSize = 13.sp, color = Gri)
                    Spacer(Modifier.height(8.dp))
                    Text("Teste başla  →", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Siyah)
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        // Tarz kartı: mevsim tipine göre desen, kumaş, kesim ve kontrast
        val tarz = TARZ.getValue(sonuc.mevsim)
        Surface(shape = RoundedCornerShape(20.dp), color = Siyah, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("TARZIN", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.6f))
                if (kisiselTarz != null) {
                    Text("${kisiselTarz.ad} · ${sonuc.tip}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(kisiselTarz.tanim, fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f))
                    Text("Renklerin: ${tarz.kisilik.lowercase()}. ${tarz.tanim}", fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.6f))
                } else {
                    Text(tarz.kisilik, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(tarz.tanim, fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f))
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    palet.renkler.take(6).forEach {
                        Box(Modifier.size(22.dp).clip(CircleShape).background(it.renk))
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        TarzSatiri("Desenler", tarz.desenler)
        TarzSatiri("Kumaşlar", tarz.kumaslar)
        TarzSatiri("Kesimler", tarz.kesimler)
        TarzSatiri("Kontrast", tarz.kontrast)
        TarzSatiri("Kaçın", tarz.kacin)
        if (kisiselTarz != null) {
            Spacer(Modifier.height(12.dp))
            Text("Gardırobunda olması gerekenler", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Siyah)
            Spacer(Modifier.height(6.dp))
            kisiselTarz.temelParcalar.forEachIndexed { i, parca ->
                val renk = palet.renkler[i % palet.renkler.size]
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
                    Box(Modifier.size(18.dp).clip(CircleShape).background(renk.renk))
                    Spacer(Modifier.width(8.dp))
                    Text("${renk.ad} $parca".replaceFirstChar { it.uppercase() }, fontSize = 13.sp, color = Gri)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("Testi tekrar yap", fontSize = 13.sp, color = Gri, modifier = Modifier.clickable { testAcik = true })
        }
        Spacer(Modifier.height(16.dp))

        Text("Kombin önerileri", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Siyah)
        Spacer(Modifier.height(8.dp))
        kombinler(palet).forEachIndexed { i, k ->
            Surface(shape = RoundedCornerShape(18.dp), color = AcikGri, modifier = Modifier.fillMaxWidth()) {
                // Toplulukta bu kombine renk olarak benzeyen paylaşımlar
                val benzerler = benzerKombinler(k, topluluk)
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Kombin gerçek bir model fotoğrafında; toplulukta fotoğraf yoksa daha büyük gösterilir
                        val genislik = if (benzerler.isEmpty()) 128.dp else 96.dp
                        Box(Modifier.size(width = genislik, height = genislik * 1.5f).clip(RoundedCornerShape(14.dp))
                            .background(Color.White)) {
                            MankenKombin(k, mankenSec(cinsiyet, i), Modifier.fillMaxSize())
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Kombin ${i + 1}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Siyah)
                            Spacer(Modifier.height(6.dp))
                            val adlar = if (kisiselTarz != null) listOf(
                                "${k.ust.ad} ${kisiselTarz.ustler[i % 3]}",
                                "${k.alt.ad} ${kisiselTarz.altlar[i % 3]}",
                                "${k.vurgu.ad} ${kisiselTarz.vurgular[i % 3]}"
                            ) else listOf("Üst: ${k.ust.ad}", "Alt: ${k.alt.ad}", "Vurgu: ${k.vurgu.ad}")
                            listOf(k.ust, k.alt, k.vurgu).zip(adlar).forEach { (oge, ad) ->
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                                    Box(Modifier.size(12.dp).clip(CircleShape).background(oge.renk))
                                    Spacer(Modifier.width(6.dp))
                                    Text(ad.replaceFirstChar { it.uppercase() }, fontSize = 12.sp, color = Gri)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    if (benzerler.isEmpty()) {
                        Text("Toplulukta henüz benzer bir kombin yok; bu kombini senin için mankende hazırladık.",
                            fontSize = 12.sp, color = Silik)
                    } else {
                        Text("Toplulukta benzer kombinler", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Siyah)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            benzerler.forEach { b -> BenzerKucukResim(b) { acikPaylasim = b } }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (cinsiyet != 1) {
            Spacer(Modifier.height(8.dp))
            Text("Makyaj", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Siyah)
            Spacer(Modifier.height(8.dp))
            // Makyaj renkleri de palet gibi kişinin sıcaklık ve derinlik değerine göre Lab uzayında ayarlanır
            fun kisisel(liste: List<RenkOgesi>) = liste.map { RenkOgesi(it.ad, renkAyarla(it.renk, sonuc)) }
            OneriSatiri("Ruj", kisisel(stil.ruj))
            OneriSatiri("Allık", kisisel(stil.allik))
            OneriSatiri("Göz farı", kisisel(stil.far))
        }

        Spacer(Modifier.height(8.dp))
        Text("Aksesuar", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Siyah)
        Spacer(Modifier.height(6.dp))
        Text("Takı ve saat: ${stil.metal}", fontSize = 13.sp, color = Gri)
        Text("Gözlük: ${stil.gozluk}", fontSize = 13.sp, color = Gri)
    }
}

@Composable
fun OneriSatiri(baslik: String, renkler: List<RenkOgesi>) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
        Text(baslik, fontSize = 13.sp, color = Siyah, modifier = Modifier.width(72.dp))
        renkler.forEach { oge ->
            Box(Modifier.size(26.dp).clip(CircleShape).background(oge.renk))
            Spacer(Modifier.width(6.dp))
            Text(oge.ad, fontSize = 12.sp, color = Gri)
            Spacer(Modifier.width(12.dp))
        }
    }
}

@Composable
fun TarzSatiri(baslik: String, metin: String) {
    Row(Modifier.padding(vertical = 5.dp)) {
        Text(baslik, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Siyah, modifier = Modifier.width(80.dp))
        Text(metin, fontSize = 13.sp, color = Gri, modifier = Modifier.weight(1f))
    }
}

/**
 * Topluluktaki paylaşımlardan, baskın rengi bu kombinin üst, alt ya da vurgu rengine
 * Lab uzayında yakın olanlar (CIE76 uzaklığı < 25), en yakından uzağa, en fazla 4 tane.
 */
fun benzerKombinler(k: Kombin, topluluk: List<Paylasim>): List<Paylasim> {
    val hedefler = listOf(k.ust, k.alt, k.vurgu).map { renkLab(it.renk) }
    return topluluk.map { pay ->
        val lab = renkLab(renkInt(pay.renk))
        pay to hedefler.minOf { h -> sqrt((h[0] - lab[0]).pow(2) + (h[1] - lab[1]).pow(2) + (h[2] - lab[2]).pow(2)) }
    }.filter { it.second < 25.0 }.sortedBy { it.second }.take(4).map { it.first }
}

@Composable
fun BenzerKucukResim(p: Paylasim, tikla: () -> Unit) {
    val resim = remember(p.id) { ToplulukDeposu.resimCoz(p.resim) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { tikla() }) {
        if (resim != null) {
            Image(resim.asImageBitmap(), contentDescription = p.ad, contentScale = ContentScale.Crop,
                modifier = Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)))
        } else {
            Box(Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)).background(renkInt(p.renk)))
        }
        Text(p.ad, fontSize = 10.sp, color = Gri)
    }
}
