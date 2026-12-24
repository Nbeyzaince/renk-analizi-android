package com.nbeyza.renkanalizi

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.nbeyza.renkanalizi.ui.theme.RenkAnaliziTheme
import kotlinx.coroutines.launch

// Minimal tema (Python uygulamasıyla aynı)
val Siyah = Color(0xFF111111)
val Gri = Color(0xFF6E6E73)
val Silik = Color(0xFFAEAEB2)
val AcikGri = Color(0xFFF5F5F7)
val Ray = Color(0xFFE8E8ED)
val Cizgi = Color(0xFFE5E5EA)

val CINSIYETLER = listOf("Kadın", "Erkek", "Belirtmek istemiyorum")

enum class Ekran { ANA, TEST, SONUC, DENEME }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RenkAnaliziTheme {
                Uygulama(aktivite = this@MainActivity)
            }
        }
    }
}

// ================================================================ uygulama iskeleti
@Composable
fun Uygulama(aktivite: ComponentActivity) {
    val context = LocalContext.current
    var girisli by remember { mutableStateOf(Hesap.girisYapti) }       // Firebase oturumu açık mı?
    var premium by remember { mutableStateOf(false) }
    var profil by remember { mutableStateOf<Hesap.Profil?>(null) }
    var premiumEkrani by remember { mutableStateOf(false) }
    var sekme by remember { mutableStateOf(0) }                   // 0: Analiz, 1: Keşfet, 2: Topluluk, 3: Profilim
    var ekran by remember { mutableStateOf(Ekran.ANA) }
    var sonuc by remember { mutableStateOf(ProfilDeposu.sonucYukle(context)) }
    var cinsiyet by remember { mutableStateOf(ProfilDeposu.cinsiyetYukle(context)) }

    // Giriş yapılınca kullanıcının bilgileri (ad, yaş, cinsiyet, premium) sunucudan okunur
    LaunchedEffect(girisli) {
        if (girisli) {
            val p = Hesap.profilOku()
            profil = p
            premium = p.premium
            p.cinsiyet?.let { cinsiyet = it }     // kayıtta seçilen cinsiyet analizde hazır gelir
        } else {
            profil = null
            premium = false
        }
    }

    if (!girisli) {
        Surface(color = Color.White, modifier = Modifier.fillMaxSize()) {
            GirisEkrani(girisBasarili = { girisli = true; sekme = 0; ekran = Ekran.ANA })
        }
        return
    }
    if (premiumEkrani) {
        PremiumEkrani(
            kapat = { premiumEkrani = false },
            premiumOldu = { premium = true; premiumEkrani = false }
        )
        return
    }

    Scaffold(
        containerColor = Color.White,
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                val renkler = NavigationBarItemDefaults.colors(
                    selectedIconColor = Siyah, selectedTextColor = Siyah, indicatorColor = AcikGri,
                    unselectedIconColor = Gri, unselectedTextColor = Gri
                )
                NavigationBarItem(
                    selected = sekme == 0, onClick = { sekme = 0 }, colors = renkler,
                    icon = { Text("◎", fontSize = 20.sp) }, label = { Text("Analiz") }
                )
                NavigationBarItem(
                    selected = sekme == 1, onClick = { sekme = 1 }, colors = renkler,
                    icon = { Text("✦", fontSize = 20.sp) }, label = { Text("Keşfet") }
                )
                NavigationBarItem(
                    selected = sekme == 2, onClick = { sekme = 2 }, colors = renkler,
                    icon = { Text("❖", fontSize = 20.sp) }, label = { Text("Topluluk") }
                )
                NavigationBarItem(
                    selected = sekme == 3, onClick = { sekme = 3 }, colors = renkler,
                    icon = { Text("◐", fontSize = 20.sp) }, label = { Text("Profilim") }
                )
            }
        }
    ) { ic ->
        Box(Modifier.fillMaxSize().padding(ic)) {
            when (sekme) {
                0 -> when (ekran) {
                    Ekran.ANA -> AnaEkran(
                        aktivite = aktivite,
                        cinsiyet = cinsiyet,
                        cinsiyetSec = { cinsiyet = it },
                        testeBasla = { ekran = Ekran.TEST }
                    )
                    Ekran.TEST -> TestEkrani(
                        geri = { ekran = Ekran.ANA },
                        bitir = { cevaplar ->
                            val yeni = sonucHesapla(cevaplar)
                            ProfilDeposu.kaydet(context, yeni, cinsiyet)
                            sonuc = yeni
                            ekran = Ekran.SONUC
                        }
                    )
                    Ekran.SONUC -> sonuc?.let {
                        SonucEkrani(it, yenidenBasla = { ekran = Ekran.ANA }, dene = { ekran = Ekran.DENEME })
                    }
                    Ekran.DENEME -> sonuc?.let {
                        DenemeEkrani(aktivite, it, geri = { ekran = Ekran.SONUC })
                    }
                }
                1 -> KesfetEkrani(
                    aktivite = aktivite,
                    sonuc = sonuc,
                    cinsiyet = cinsiyet,
                    premium = premium,
                    premiumaGec = { premiumEkrani = true },
                    analizeGit = { sekme = 0; ekran = Ekran.ANA },
                    ad = profil?.ad ?: ""
                )
                2 -> ToplulukEkrani(
                    sonuc = sonuc,
                    ad = profil?.ad ?: "",
                    analizeGit = { sekme = 0; ekran = Ekran.ANA }
                )
                else -> ProfilEkrani(
                    sonuc = sonuc,
                    profil = profil,
                    premium = premium,
                    analizeGit = { sekme = 0; ekran = Ekran.ANA },
                    premiumaGec = { premiumEkrani = true },
                    premiumIptal = { premium = false },
                    cikisYap = { Hesap.cikisYap(); girisli = false }
                )
            }
        }
    }
}

// ================================================================ ortak parçalar
@Composable
fun UstBaslik(ustYazi: String, baslik: String, aciklama: String = "") {
    Text(ustYazi.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Gri)
    Text(baslik, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Siyah)
    if (aciklama.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        Text(aciklama, fontSize = 14.sp, color = Gri)
    }
}

/** Apple tarzı seçim düğmesi: gri ray üzerinde seçili seçenek beyaz bir hap. */
@Composable
fun SecimDugmesi(secenekler: List<String>, secili: Int?, sec: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ray).padding(3.dp)
    ) {
        secenekler.forEachIndexed { i, ad ->
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(17.dp))
                    .background(if (secili == i) Color.White else Color.Transparent)
                    .clickable { sec(i) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(ad, fontSize = 12.sp, color = Siyah, maxLines = 1,
                    fontWeight = if (secili == i) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@Composable
fun BirincilButon(metin: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(26.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Siyah, contentColor = Color.White)
    ) { Text(metin, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
}

/** Soğuk ↔ Sıcak gibi iki uçlu eksen ve kişinin konumu. */
@Composable
fun Eksen(baslik: String, sol: String, sag: String, deger: Double) {
    Row(Modifier.fillMaxWidth()) {
        Text(baslik, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Siyah)
        Spacer(Modifier.weight(1f))
        Text("$sol  ←→  $sag", fontSize = 11.sp, color = Silik)
    }
    Canvas(Modifier.fillMaxWidth().height(20.dp)) {
        val y = size.height / 2
        drawLine(Cizgi, Offset(8f, y), Offset(size.width - 8f, y), strokeWidth = 10f, cap = StrokeCap.Round)
        drawLine(Color(0xFFC7C7CC), Offset(size.width / 2, y - 14f), Offset(size.width / 2, y + 14f), strokeWidth = 2f)
        val x = 8f + ((deger + 1) / 2).toFloat() * (size.width - 16f)
        drawCircle(Color.White, radius = 22f, center = Offset(x, y))
        drawCircle(Siyah, radius = 17f, center = Offset(x, y))
    }
}

@Composable
fun RenkKarosu(oge: RenkOgesi, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(oge.renk)
                .border(1.dp, Cizgi, RoundedCornerShape(14.dp))
        )
        Spacer(Modifier.height(4.dp))
        Text(oge.ad, fontSize = 11.sp, color = Gri, maxLines = 1)
    }
}

@Composable
fun PaletIzgarasi(palet: Palet) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        palet.renkler.chunked(3).forEach { satir ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                satir.forEach { RenkKarosu(it, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun KacinSatiri(palet: Palet) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        palet.kacin.forEach { oge ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(oge.renk))
                Spacer(Modifier.width(6.dp))
                Text(oge.ad, fontSize = 13.sp, color = Gri)
            }
        }
    }
}

// ================================================================ 1. ana ekran (kamera)
@Composable
fun AnaEkran(
    aktivite: ComponentActivity,
    cinsiyet: Int,
    cinsiyetSec: (Int) -> Unit,
    testeBasla: () -> Unit
) {
    var izinVar by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(aktivite, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }
    val izinIsteyici = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { verildi -> izinVar = verildi }
    LaunchedEffect(Unit) { if (!izinVar) izinIsteyici.launch(Manifest.permission.CAMERA) }

    var onKamera by remember { mutableStateOf(true) }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Logo()
            Spacer(Modifier.width(10.dp))
            Text("Renk Analizi", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Siyah)
        }
        Text("Sana en çok yakışan renkleri keşfet", fontSize = 14.sp, color = Gri)
        Spacer(Modifier.height(14.dp))

        Box(
            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(AcikGri)
        ) {
            if (izinVar) {
                KameraOnizleme(aktivite, onKamera, Modifier.fillMaxSize())
                Surface(
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                        .clip(RoundedCornerShape(16.dp)).clickable { onKamera = !onKamera },
                    shape = RoundedCornerShape(16.dp), color = Color.White.copy(alpha = 0.9f)
                ) {
                    Text("↻  Çevir", fontSize = 13.sp, color = Siyah,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                }
            } else {
                Column(
                    Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Kamera izni gerekiyor", color = Gri, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { izinIsteyici.launch(Manifest.permission.CAMERA) },
                        colors = ButtonDefaults.buttonColors(containerColor = Siyah)
                    ) { Text("İzin ver") }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Text("Öneriler kimin için?", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Siyah)
        Spacer(Modifier.height(6.dp))
        SecimDugmesi(listOf("Kadın", "Erkek", "Belirtmiyorum"), cinsiyet, cinsiyetSec)
        Spacer(Modifier.height(14.dp))
        BirincilButon("Analize başla  →", testeBasla)
    }
}

@Composable
fun Logo() {
    val renkler = listOf(Color(0xFFF08A6E), Color(0xFFB8C7E0), Color(0xFFC1693C), Color(0xFF0F52BA))
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        renkler.chunked(2).forEach { satir ->
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                satir.forEach { Box(Modifier.size(11.dp).clip(CircleShape).background(it)) }
            }
        }
    }
}

// ================================================================ 2. test ekranı
@Composable
fun TestEkrani(geri: () -> Unit, bitir: (List<Int?>) -> Unit) {
    val cevaplar = remember { mutableStateListOf<Int?>().apply { repeat(SORULAR.size) { add(null) } } }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)
    ) {
        Text("‹  Geri", fontSize = 14.sp, color = Gri, modifier = Modifier.clickable { geri() })
        Spacer(Modifier.height(12.dp))
        UstBaslik("Adım 1 / 2", "Birkaç kısa soru", "Aynaya bak; emin değilsen ortadakini seç.")
        SORULAR.forEachIndexed { i, soru ->
            Spacer(Modifier.height(18.dp))
            Text(soru.metin, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Siyah)
            Spacer(Modifier.height(8.dp))
            SecimDugmesi(soru.secenekler.map { it.ad }, cevaplar[i]) { cevaplar[i] = it }
        }
        Spacer(Modifier.height(24.dp))
        BirincilButon("Sonucu göster  →") { bitir(cevaplar.toList()) }
        Spacer(Modifier.height(12.dp))
    }
}

// ================================================================ 3. sonuç ekranı
@Composable
fun SonucEkrani(sonuc: Sonuc, yenidenBasla: () -> Unit, dene: () -> Unit) {
    val palet = kisiselPalet(sonuc)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)
    ) {
        UstBaslik("Adım 2 / 2 · Senin paletin", sonuc.tip,
            "${palet.aciklama}  ·  ${sonuc.altTon} alt ton")
        Spacer(Modifier.height(16.dp))
        BirincilButon("👕  Kıyafetini dene", dene)
        Spacer(Modifier.height(20.dp))
        Eksen("Sıcaklık", "Soğuk", "Sıcak", sonuc.sicaklik)
        Spacer(Modifier.height(10.dp))
        Eksen("Derinlik", "Açık", "Derin", sonuc.derinlik)

        Spacer(Modifier.height(20.dp))
        Text("Sana yakışan renkler", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Siyah)
        Spacer(Modifier.height(10.dp))
        PaletIzgarasi(palet)

        Spacer(Modifier.height(18.dp))
        Text("Kaçın", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Siyah)
        Spacer(Modifier.height(8.dp))
        KacinSatiri(palet)

        Spacer(Modifier.height(18.dp))
        Surface(shape = RoundedCornerShape(16.dp), color = AcikGri, modifier = Modifier.fillMaxWidth()) {
            Text("Sonucun telefona kaydedildi. Profilim sekmesinden istediğin zaman bakabilirsin.",
                fontSize = 13.sp, color = Gri, modifier = Modifier.padding(14.dp))
        }
        Spacer(Modifier.height(16.dp))
        BirincilButon("Yeniden analiz et", yenidenBasla)
    }
}

// ================================================================ profil ekranı
@Composable
fun ProfilEkrani(
    sonuc: Sonuc?,
    profil: Hesap.Profil?,
    premium: Boolean,
    analizeGit: () -> Unit,
    premiumaGec: () -> Unit,
    premiumIptal: () -> Unit,
    cikisYap: () -> Unit
) {
    val kapsam = rememberCoroutineScope()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)
    ) {
        val selam = profil?.ad?.takeIf { it.isNotBlank() }?.let { "Merhaba, $it" } ?: "Renk profilin"
        UstBaslik("Profilim", selam)
        Spacer(Modifier.height(16.dp))

        // Hesap kartı: Firebase'deki kullanıcı ve üyelik durumu
        Surface(shape = RoundedCornerShape(20.dp), color = AcikGri, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("HESAP", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Gri)
                Text(Hesap.eposta, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Siyah)
                profil?.let { p ->
                    val bilgiler = listOfNotNull(
                        p.yas?.let { "$it yaş" },
                        p.cinsiyet?.let { listOf("Kadın", "Erkek", "Belirtmiyor").getOrNull(it) }
                    )
                    if (bilgiler.isNotEmpty())
                        Text(bilgiler.joinToString("  ·  "), fontSize = 13.sp, color = Gri)
                }
                Spacer(Modifier.height(4.dp))
                Text(if (premium) "👑  Premium üye" else "Ücretsiz üyelik", fontSize = 13.sp,
                    color = if (premium) Altin else Gri, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (premium) {
                        Text("Premium'u iptal et (demo)", fontSize = 13.sp, color = Gri,
                            modifier = Modifier.clickable {
                                kapsam.launch { if (Hesap.premiumAyarla(false) == null) premiumIptal() }
                            })
                    } else {
                        Text("Premium'a geç", fontSize = 13.sp, color = Siyah, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { premiumaGec() })
                    }
                    Text("Çıkış yap", fontSize = 13.sp, color = HataKirmizi,
                        modifier = Modifier.clickable { cikisYap() })
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        if (sonuc == null) {
            Surface(shape = RoundedCornerShape(16.dp), color = AcikGri, modifier = Modifier.fillMaxWidth()) {
                Text("Henüz bir analiz yapmadın. Analiz sekmesinden başlayabilirsin.",
                    fontSize = 14.sp, color = Gri, modifier = Modifier.padding(16.dp))
            }
            Spacer(Modifier.height(16.dp))
            BirincilButon("Analize başla  →", analizeGit)
        } else {
            val palet = kisiselPalet(sonuc)
            Surface(shape = RoundedCornerShape(20.dp), color = AcikGri, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(sonuc.tip, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Siyah)
                    Text("${sonuc.altTon} alt ton  ·  ${palet.aciklama}", fontSize = 13.sp, color = Gri)
                    Spacer(Modifier.height(14.dp))
                    PaletIzgarasi(palet)
                }
            }
            Spacer(Modifier.height(16.dp))
            Eksen("Sıcaklık", "Soğuk", "Sıcak", sonuc.sicaklik)
            Spacer(Modifier.height(10.dp))
            Eksen("Derinlik", "Açık", "Derin", sonuc.derinlik)
        }
    }
}

// ================================================================ kamera
@Composable
fun KameraOnizleme(aktivite: ComponentActivity, onKamera: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val onizlemeView = remember { PreviewView(context) }

    LaunchedEffect(onKamera) {
        val saglayiciFuture = ProcessCameraProvider.getInstance(context)
        saglayiciFuture.addListener({
            val saglayici = saglayiciFuture.get()
            val onizleme = Preview.Builder().build()
            onizleme.setSurfaceProvider(onizlemeView.surfaceProvider)
            val secici = if (onKamera) CameraSelector.DEFAULT_FRONT_CAMERA
                         else CameraSelector.DEFAULT_BACK_CAMERA
            saglayici.unbindAll()
            saglayici.bindToLifecycle(aktivite, secici, onizleme)
        }, ContextCompat.getMainExecutor(context))
    }

    // Ekrandan çıkınca kamerayı kapat (arka planda çalışıp telefonu yavaşlatmasın)
    DisposableEffect(Unit) {
        onDispose { ProcessCameraProvider.getInstance(context).get().unbindAll() }
    }
    AndroidView(factory = { onizlemeView }, modifier = modifier)
}
