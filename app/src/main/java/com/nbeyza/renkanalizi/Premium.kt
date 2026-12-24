package com.nbeyza.renkanalizi

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

val Altin = Color(0xFFC9A227)

data class Ozellik(val simge: String, val ad: String, val aciklama: String)

val PREMIUM_OZELLIKLER = listOf(
    Ozellik("◉", "Mağaza modu", "Kıyafete kamerayı tut, sana uyumunu yüzde olarak gör."),
    Ozellik("▦", "Gardırop", "Kıyafetlerinin fotoğrafından rengini bul, paletinle karşılaştır."),
    Ozellik("✦", "Stil ve kombin", "Renk uyumuna göre kombin ve makyaj/giyim önerileri.")
)

/** Keşfet sekmesi: premium özelliklerin listesi. Ücretsiz kullanıcıda kilitli görünür. */
@Composable
fun KesfetEkrani(
    aktivite: ComponentActivity,
    sonuc: Sonuc?,
    cinsiyet: Int,
    premium: Boolean,
    premiumaGec: () -> Unit,
    analizeGit: () -> Unit,
    ad: String = ""
) {
    var acik by remember { mutableStateOf<Ozellik?>(null) }

    acik?.let { oz ->
        val geri = { acik = null }
        if (sonuc == null) {
            Column(Modifier.fillMaxSize().padding(20.dp)) {
                Text("‹  Geri", fontSize = 14.sp, color = Gri, modifier = Modifier.clickable { geri() })
                Spacer(Modifier.height(12.dp))
                UstBaslik("Premium", oz.ad, "Bu özellik senin renk paletini kullanıyor. Önce analiz yap.")
                Spacer(Modifier.height(16.dp))
                BirincilButon("Analize başla  →", analizeGit)
            }
        } else when (oz.ad) {
            "Mağaza modu" -> MagazaModu(aktivite, sonuc, geri)
            "Gardırop" -> Gardirop(sonuc, geri)
            else -> StilEkrani(sonuc, cinsiyet, ad, geri)
        }
        return
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        UstBaslik("Keşfet", "Daha fazlası",
            if (premium) "Premium üyesin, bütün özellikler açık." else "Bu özellikler premium üyelere özel.")
        Spacer(Modifier.height(16.dp))
        PREMIUM_OZELLIKLER.forEach { oz ->
            OzellikKarti(oz, kilitli = !premium) { if (premium) acik = oz else premiumaGec() }
            Spacer(Modifier.height(10.dp))
        }
        if (!premium) {
            Spacer(Modifier.height(8.dp))
            BirincilButon("👑  Premium'a geç", premiumaGec)
        }
    }
}

@Composable
fun OzellikKarti(oz: Ozellik, kilitli: Boolean, tikla: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp), color = AcikGri,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable { tikla() }
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Color.White),
                contentAlignment = Alignment.Center
            ) { Text(oz.simge, fontSize = 20.sp, color = Siyah) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(oz.ad, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Siyah)
                Text(oz.aciklama, fontSize = 12.sp, color = Gri)
            }
            Spacer(Modifier.width(8.dp))
            Text(if (kilitli) "🔒" else "›", fontSize = 18.sp, color = Silik)
        }
    }
}

/** Premium satın alma ekranı (demo: gerçek ödeme yok, bilgi Firestore'da değişir). */
@Composable
fun PremiumEkrani(kapat: () -> Unit, premiumOldu: () -> Unit) {
    var bekliyor by remember { mutableStateOf(false) }
    var hata by remember { mutableStateOf<String?>(null) }
    val kapsam = rememberCoroutineScope()

    Column(
        Modifier.fillMaxSize().background(Color.White).verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            Text("✕", fontSize = 20.sp, color = Gri, modifier = Modifier.clickable { kapat() })
        }
        Spacer(Modifier.height(12.dp))
        Text("👑", fontSize = 52.sp)
        Spacer(Modifier.height(8.dp))
        Text("Renk Analizi Premium", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Siyah)
        Text("Renklerini mağazada, gardırobunda ve kombinlerinde kullan.",
            fontSize = 14.sp, color = Gri, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PREMIUM_OZELLIKLER.forEach { OzellikKarti(it, kilitli = false) {} }
        }
        Spacer(Modifier.height(24.dp))

        Surface(shape = RoundedCornerShape(18.dp), color = Color.White,
            modifier = Modifier.fillMaxWidth()) {
            Column(
                Modifier.background(AcikGri, RoundedCornerShape(18.dp)).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("₺49,99 / ay", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Siyah)
                Text("Demo sürüm: gerçek ödeme alınmaz.", fontSize = 12.sp, color = Altin)
            }
        }
        hata?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, fontSize = 13.sp, color = HataKirmizi)
        }
        Spacer(Modifier.height(16.dp))
        BirincilButon(if (bekliyor) "Bekleniyor…" else "Premium'a geç (demo)") {
            if (bekliyor) return@BirincilButon
            bekliyor = true
            kapsam.launch {
                val sonuc = Hesap.premiumAyarla(true)
                bekliyor = false
                if (sonuc == null) premiumOldu() else hata = sonuc
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("Şimdi değil", fontSize = 14.sp, color = Gri, modifier = Modifier.clickable { kapat() })
    }
}
