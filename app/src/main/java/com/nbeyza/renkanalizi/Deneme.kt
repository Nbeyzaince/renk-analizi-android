package com.nbeyza.renkanalizi

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.ComponentActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

// ================================================================ görüntü işleme
/**
 * Fotoğraftaki kıyafeti bulur. Python projesindeki modelin aynısı (selfie_multiclass_256x256)
 * TensorFlow Lite ile doğrudan, sadece işlemcide (CPU) çalıştırılır; ekran kartı gerekmez.
 *   Girdi : 1 x 256 x 256 x 3, RGB, 0..1 arası
 *   Çıktı : 1 x 256 x 256 x 6, her sınıf için skor
 *   Sınıflar: 0 arka plan, 1 saç, 2 vücut derisi, 3 yüz derisi, 4 kıyafet, 5 diğer
 */
object Segmentor {
    private const val KIYAFET = 4
    private const val BOYUT = 256
    private const val SINIF = 6
    private var yorumlayici: Interpreter? = null

    /** Son fotoğrafta her sınıfın yüzdesi (hata ayıklama için ekranda gösterilir). */
    var sonDagilim: String = ""
        private set

    private fun al(context: Context): Interpreter = yorumlayici ?: run {
        val baytlar = context.assets.open("selfie_multiclass.tflite").use { it.readBytes() }
        val model = ByteBuffer.allocateDirect(baytlar.size).order(ByteOrder.nativeOrder())
        model.put(baytlar).rewind()
        Interpreter(model, Interpreter.Options().setNumThreads(4)).also { yorumlayici = it }
    }

    /** Her piksel için 0..1 arası kıyafet maskesi (kenarları yumuşatılmış) ya da kıyafet yoksa null. */
    fun kiyafetMaskesi(context: Context, foto: Bitmap): FloatArray? {
        // 1) Fotoğrafı 256x256'ya küçült ve 0..1 arası RGB değerlerine çevir
        val kucuk = Bitmap.createScaledBitmap(foto, BOYUT, BOYUT, true)
        val px = IntArray(BOYUT * BOYUT).also { kucuk.getPixels(it, 0, BOYUT, 0, 0, BOYUT, BOYUT) }
        val girdi = ByteBuffer.allocateDirect(BOYUT * BOYUT * 3 * 4).order(ByteOrder.nativeOrder())
        for (p in px) {
            girdi.putFloat(((p shr 16) and 0xFF) / 255f)
            girdi.putFloat(((p shr 8) and 0xFF) / 255f)
            girdi.putFloat((p and 0xFF) / 255f)
        }
        girdi.rewind()

        // 2) Modeli çalıştır
        val cikti = ByteBuffer.allocateDirect(BOYUT * BOYUT * SINIF * 4).order(ByteOrder.nativeOrder())
        al(context).run(girdi, cikti)
        cikti.rewind()
        val skorlar = cikti.asFloatBuffer()

        // 3) Her piksel için en yüksek skorlu sınıf (argmax)
        val sinifHaritasi = ByteArray(BOYUT * BOYUT)
        val sinifSayilari = IntArray(SINIF)
        for (i in 0 until BOYUT * BOYUT) {
            var enIyi = 0
            var enIyiSkor = skorlar.get(i * SINIF)
            for (k in 1 until SINIF) {
                val s = skorlar.get(i * SINIF + k)
                if (s > enIyiSkor) { enIyiSkor = s; enIyi = k }
            }
            sinifHaritasi[i] = enIyi.toByte()
            sinifSayilari[enIyi]++
        }
        val adlar = listOf("arka plan", "saç", "ten", "yüz", "kıyafet", "diğer")
        sonDagilim = sinifSayilari.withIndex().filter { it.value > 0 }
            .joinToString(", ") { "${adlar[it.index]} %${it.value * 100 / (BOYUT * BOYUT)}" }

        // 4) 256x256 maskeyi fotoğraf boyutuna büyüt (en yakın komşu)
        val w = foto.width
        val h = foto.height
        var ikili = ByteArray(w * h)
        var sayi = 0
        for (y in 0 until h) {
            val my = y * BOYUT / h
            for (x in 0 until w) {
                if (sinifHaritasi[my * BOYUT + x * BOYUT / w].toInt() == KIYAFET) {
                    ikili[y * w + x] = 1
                    sayi++
                }
            }
        }
        if (sayi < w * h / 100) return null          // fotoğrafın %1'inden azsa kıyafet bulunamadı

        // 5) Morfolojik kapama (genişlet + aşındır): baskı, düğme gibi küçük delikleri kapatır
        ikili = asindir(genislet(ikili, w, h, 3), w, h, 3)

        // 6) Kenarları yumuşat: iki kez 3x3 kutu bulanıklaştırma
        var alfa = FloatArray(w * h) { ikili[it].toFloat() }
        repeat(2) { alfa = kutuBulanik(alfa, w, h) }
        return alfa
    }

    private fun genislet(m: ByteArray, w: Int, h: Int, r: Int): ByteArray {
        val yatay = ByteArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var v: Byte = 0
            for (dx in -r..r) { val xx = x + dx; if (xx in 0 until w && m[y * w + xx].toInt() == 1) { v = 1; break } }
            yatay[y * w + x] = v
        }
        val sonuc = ByteArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var v: Byte = 0
            for (dy in -r..r) { val yy = y + dy; if (yy in 0 until h && yatay[yy * w + x].toInt() == 1) { v = 1; break } }
            sonuc[y * w + x] = v
        }
        return sonuc
    }

    private fun asindir(m: ByteArray, w: Int, h: Int, r: Int): ByteArray {
        val ters = ByteArray(w * h) { (1 - m[it]).toByte() }
        val g = genislet(ters, w, h, r)
        return ByteArray(w * h) { (1 - g[it]).toByte() }
    }

    private fun kutuBulanik(a: FloatArray, w: Int, h: Int): FloatArray {
        val s = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var top = 0f
            var n = 0
            for (dy in -1..1) for (dx in -1..1) {
                val xx = x + dx
                val yy = y + dy
                if (xx in 0 until w && yy in 0 until h) { top += a[yy * w + xx]; n++ }
            }
            s[y * w + x] = top / n
        }
        return s
    }
}

/**
 * Kıyafeti Lab renk uzayında boyar (Python'daki boyama.py ile aynı yöntem):
 * renk kanalları (a, b) hedef renge eşitlenir, parlaklık (L) hedefe kaydırılır ama
 * kumaşın kırışık ve gölgeleri yarı kontrastla korunur.
 */
class KiyafetBoyama(foto: Bitmap, private val alfa: FloatArray) {
    private val w = foto.width
    private val h = foto.height
    private val pikseller = IntArray(w * h).also { foto.getPixels(it, 0, w, 0, 0, w, h) }
    private val parlaklik = FloatArray(w * h)
    private val ortalamaL: Float

    init {
        var top = 0.0
        var agirlik = 0.0
        for (i in pikseller.indices) {
            if (alfa[i] > 0.01f) {
                val p = pikseller[i]
                val lab = rgbLab((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF)
                parlaklik[i] = lab[0]
                top += lab[0] * alfa[i]
                agirlik += alfa[i]
            }
        }
        ortalamaL = if (agirlik > 0) (top / agirlik).toFloat() else 50f
    }

    fun orijinal(): Bitmap = Bitmap.createBitmap(pikseller, w, h, Bitmap.Config.ARGB_8888)

    fun boya(renk: Color, dokuKoruma: Float = 0.5f): Bitmap {
        val hedef = rgbLab((renk.red * 255).roundToInt(), (renk.green * 255).roundToInt(), (renk.blue * 255).roundToInt())
        val cikti = pikseller.copyOf()
        for (i in cikti.indices) {
            val m = alfa[i]
            if (m <= 0.01f) continue
            val yeniL = (hedef[0] + (parlaklik[i] - ortalamaL) * dokuKoruma).coerceIn(0f, 100f)
            val rgb = labRgb(yeniL, hedef[1], hedef[2])
            val p = pikseller[i]
            val r = (((p shr 16) and 0xFF) * (1 - m) + rgb[0] * m).roundToInt()
            val g = (((p shr 8) and 0xFF) * (1 - m) + rgb[1] * m).roundToInt()
            val b = ((p and 0xFF) * (1 - m) + rgb[2] * m).roundToInt()
            cikti[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return Bitmap.createBitmap(cikti, w, h, Bitmap.Config.ARGB_8888)
    }

    companion object {
        // sRGB -> doğrusal ışık tablosu (her piksel için üs almamak için)
        private val DOGRUSAL = FloatArray(256) {
            val c = it / 255f
            if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
        }

        private fun f(t: Float) = if (t > 0.008856f) cbrt(t) else 7.787f * t + 16f / 116f
        private fun fTers(t: Float): Float { val k = t * t * t; return if (k > 0.008856f) k else (t - 16f / 116f) / 7.787f }
        private fun gama(c: Float): Int {
            val v = if (c <= 0.0031308f) 12.92f * c else 1.055f * c.coerceAtLeast(0f).pow(1f / 2.4f) - 0.055f
            return (v * 255f).roundToInt().coerceIn(0, 255)
        }

        fun rgbLab(r: Int, g: Int, b: Int): FloatArray {
            val rl = DOGRUSAL[r]; val gl = DOGRUSAL[g]; val bl = DOGRUSAL[b]
            val x = (0.4124564f * rl + 0.3575761f * gl + 0.1804375f * bl) / 0.95047f
            val y = 0.2126729f * rl + 0.7151522f * gl + 0.0721750f * bl
            val z = (0.0193339f * rl + 0.1191920f * gl + 0.9503041f * bl) / 1.08883f
            val fx = f(x); val fy = f(y); val fz = f(z)
            return floatArrayOf(116f * fy - 16f, 500f * (fx - fy), 200f * (fy - fz))
        }

        fun labRgb(l: Float, a: Float, b: Float): IntArray {
            val fy = (l + 16f) / 116f
            val x = 0.95047f * fTers(fy + a / 500f)
            val y = fTers(fy)
            val z = 1.08883f * fTers(fy - b / 200f)
            return intArrayOf(
                gama(3.2404542f * x - 1.5371385f * y - 0.4985314f * z),
                gama(-0.9692660f * x + 1.8760108f * y + 0.0415560f * z),
                gama(0.0556434f * x - 0.2040259f * y + 1.0572252f * z)
            )
        }
    }
}

/** Fotoğrafı doğru yöne çevirir, ön kamerada aynalar ve işlem hızı için küçültür. */
fun fotoHazirla(ham: Bitmap, donme: Int, onKamera: Boolean, enUzun: Int = 720): Bitmap {
    val olcek = enUzun.toFloat() / max(ham.width, ham.height)
    val m = Matrix().apply {
        postRotate(donme.toFloat())
        if (onKamera) postScale(-1f, 1f)
        if (olcek < 1f) postScale(olcek, olcek)
    }
    return Bitmap.createBitmap(ham, 0, 0, ham.width, ham.height, m, true).copy(Bitmap.Config.ARGB_8888, false)
}

fun uyumYorumu(skor: Int): Pair<Color, String> = when {
    skor >= 70 -> Color(0xFF248A3D) to "Bu renk sana çok yakışıyor."
    skor >= 40 -> Color(0xFFC93400) to "İdare eder, ama daha iyileri var."
    else -> HataKirmizi to "Bu renk sana pek yakışmıyor."
}

// ================================================================ ekran
@Composable
fun DenemeEkrani(aktivite: ComponentActivity, sonuc: Sonuc, geri: () -> Unit) {
    val context = LocalContext.current
    val kapsam = rememberCoroutineScope()
    val palet = remember(sonuc) { kisiselPalet(sonuc) }
    val yakalayici = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
    }

    var onKamera by remember { mutableStateOf(true) }
    var boyama by remember { mutableStateOf<KiyafetBoyama?>(null) }
    var gosterilen by remember { mutableStateOf<Bitmap?>(null) }
    var secili by remember { mutableStateOf<RenkOgesi?>(null) }
    var isleniyor by remember { mutableStateOf(false) }
    var mesaj by remember { mutableStateOf<String?>(null) }

    fun renkSec(oge: RenkOgesi) {
        val b = boyama ?: return
        secili = oge
        kapsam.launch {
            isleniyor = true
            gosterilen = withContext(Dispatchers.Default) { b.boya(oge.renk) }
            isleniyor = false
        }
    }

    fun fotoCek() {
        if (isleniyor) return
        isleniyor = true
        mesaj = null
        yakalayici.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val ham = image.toBitmap()
                val donme = image.imageInfo.rotationDegrees
                image.close()
                kapsam.launch {
                    var hata: String? = null
                    val yeni = withContext(Dispatchers.Default) {
                        val foto = fotoHazirla(ham, donme, onKamera)
                        val alfa = try {
                            Segmentor.kiyafetMaskesi(context, foto)
                        } catch (e: Throwable) {
                            android.util.Log.e("RenkAnalizi", "Segmentasyon hatası", e)
                            hata = e.toString()
                            null
                        }
                        foto to alfa?.let { KiyafetBoyama(foto, it) }
                    }
                    isleniyor = false
                    if (yeni.second == null) {
                        mesaj = hata?.let { "Segmentasyon çalışmadı: $it" }
                            ?: ("Kıyafet bulunamadı. Işığı artırıp üst bedenin görünecek şekilde tekrar dene.\n" +
                                "Model şunları gördü: ${Segmentor.sonDagilim}")
                        gosterilen = null
                    } else {
                        boyama = yeni.second
                        gosterilen = yeni.first
                        renkSec(palet.renkler.first())
                    }
                }
            }

            override fun onError(exception: ImageCaptureException) {
                isleniyor = false
                mesaj = "Fotoğraf çekilemedi: ${exception.message}"
            }
        })
    }

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("‹  Geri", fontSize = 14.sp, color = Gri, modifier = Modifier.clickable { geri() })
        Spacer(Modifier.height(10.dp))
        UstBaslik("Sanal deneme", "Kıyafetini dene",
            if (boyama == null) "Üst bedenin görünecek şekilde fotoğraf çek." else "Bir renge dokun, üzerinde gör.")
        Spacer(Modifier.height(14.dp))

        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(AcikGri)) {
            val resim = gosterilen
            if (resim != null && boyama != null) {
                Image(resim.asImageBitmap(), contentDescription = "Deneme", contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize())
            } else {
                FotoKamera(aktivite, onKamera, yakalayici, Modifier.fillMaxSize())
                Surface(
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                        .clip(RoundedCornerShape(16.dp)).clickable { onKamera = !onKamera },
                    shape = RoundedCornerShape(16.dp), color = Color.White.copy(alpha = 0.9f)
                ) {
                    Text("↻  Çevir", fontSize = 13.sp, color = Siyah,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                }
            }
            if (isleniyor) {
                Surface(Modifier.align(Alignment.Center), shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.92f)) {
                    Text(if (boyama == null) "Kıyafet bulunuyor…" else "Boyanıyor…", fontSize = 14.sp,
                        color = Siyah, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                }
            }
        }
        mesaj?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, fontSize = 13.sp, color = HataKirmizi)
        }
        Spacer(Modifier.height(12.dp))

        val b = boyama
        if (b == null) {
            BirincilButon(if (isleniyor) "İşleniyor…" else "📷  Fotoğraf çek") { fotoCek() }
        } else {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                (palet.renkler + palet.kacin).forEach { oge ->
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(oge.renk)
                            .border(if (secili == oge) 3.dp else 1.dp,
                                if (secili == oge) Siyah else Cizgi, RoundedCornerShape(12.dp))
                            .clickable { if (!isleniyor) renkSec(oge) }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            secili?.let { oge ->
                val skor = uyumSkoru(oge.renk, palet)
                val (renk, yorum) = uyumYorumu(skor)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("%$skor", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = renk)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(oge.ad, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Siyah)
                        Text(yorum, fontSize = 12.sp, color = Gri)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Text("Orijinal", fontSize = 14.sp, color = Siyah, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { secili = null; gosterilen = b.orijinal() })
                Text("Yeniden çek", fontSize = 14.sp, color = Gri,
                    modifier = Modifier.clickable { boyama = null; gosterilen = null; secili = null })
            }
        }
    }
}

/** Önizleme + fotoğraf çekme (CameraX). Ekrandan çıkınca kamera kapatılır. */
@Composable
fun FotoKamera(aktivite: ComponentActivity, onKamera: Boolean, yakalayici: ImageCapture, modifier: Modifier) {
    val context = LocalContext.current
    val onizlemeView = remember { PreviewView(context) }

    LaunchedEffect(onKamera) {
        val gelecek = ProcessCameraProvider.getInstance(context)
        gelecek.addListener({
            val saglayici = gelecek.get()
            val onizleme = Preview.Builder().build().also { it.setSurfaceProvider(onizlemeView.surfaceProvider) }
            val secici = if (onKamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            saglayici.unbindAll()
            saglayici.bindToLifecycle(aktivite, secici, onizleme, yakalayici)
        }, ContextCompat.getMainExecutor(context))
    }
    DisposableEffect(Unit) {
        onDispose { ProcessCameraProvider.getInstance(context).get().unbindAll() }
    }
    AndroidView(factory = { onizlemeView }, modifier = modifier)
}
