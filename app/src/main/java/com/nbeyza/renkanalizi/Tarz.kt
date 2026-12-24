package com.nbeyza.renkanalizi

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Tarzını keşfet: 5 soruluk test. Her seçenek bir ya da birkaç tarza puan verir,
 * en yüksek puanlı tarz sonuçtur. Renk analizinde beğeni sorulmaz (sonucu kendisi belirler),
 * ama tarz zaten kişinin tercihi olduğu için burada beğeni sormak doğru yöntem.
 */
data class Tarz(
    val ad: String, val tanim: String, val temelParcalar: List<String>,
    val ustler: List<String>, val altlar: List<String>, val vurgular: List<String>
)

val TARZLAR = mapOf(
    "Minimal" to Tarz(
        "Minimal", "Sade, temiz çizgiler ve az ama kaliteli parça.",
        listOf("Düz basic tişört", "Düz kesim pantolon", "Sade triko", "Yapılandırılmış ceket", "Beyaz sneaker"),
        listOf("düz tişört", "ince triko", "sade gömlek"), listOf("düz kesim pantolon", "midi etek", "kumaş pantolon"),
        listOf("sade çanta", "ince kemer", "minimal saat")
    ),
    "Klasik" to Tarz(
        "Klasik", "Zamansız, şık ve düzenli; her ortama uyan parçalar.",
        listOf("Beyaz gömlek", "Blazer ceket", "Kumaş pantolon", "Trençkot", "Loafer"),
        listOf("gömlek", "blazer", "ince kazak"), listOf("kumaş pantolon", "kalem etek", "chino pantolon"),
        listOf("deri çanta", "loafer", "ipek fular")
    ),
    "Bohem" to Tarz(
        "Bohem", "Özgür, doğal ve katmanlı; el yapımı detaylar.",
        listOf("Dökümlü maxi etek", "Brodeli bluz", "Süet yelek", "Hasır çanta", "Kovboy çizme"),
        listOf("brodeli bluz", "dökümlü gömlek", "örgü hırka"), listOf("maxi etek", "bol paça pantolon", "katmanlı etek"),
        listOf("hasır çanta", "püsküllü şal", "doğal taş kolye")
    ),
    "Sportif" to Tarz(
        "Sportif", "Rahat, hareketli ve pratik; konfor her şeyden önce.",
        listOf("Sweatshirt", "Jogger pantolon", "Teknik ceket", "Koşu ayakkabısı", "Şapka"),
        listOf("sweatshirt", "polo tişört", "teknik ceket"), listOf("jogger", "tayt", "şort"),
        listOf("spor ayakkabı", "şapka", "sırt çantası")
    ),
    "Romantik" to Tarz(
        "Romantik", "Yumuşak, zarif ve feminen; akışkan kumaşlar ve detaylar.",
        listOf("Çiçekli elbise", "Fırfırlı bluz", "Pliseli etek", "Babet", "İnci küpe"),
        listOf("fırfırlı bluz", "dantel detaylı üst", "ince hırka"), listOf("pliseli etek", "dökümlü pantolon", "midi elbise"),
        listOf("babet", "inci küpe", "saten toka")
    ),
    "Sokak" to Tarz(
        "Sokak", "Cesur, şehirli ve trend odaklı; oversize ve grafik parçalar.",
        listOf("Oversize hoodie", "Kargo pantolon", "Grafik tişört", "Bomber ceket", "Kalın tabanlı sneaker"),
        listOf("oversize hoodie", "grafik tişört", "bomber ceket"), listOf("kargo pantolon", "bol jean", "parasüt pantolon"),
        listOf("kalın tabanlı sneaker", "bere", "çapraz çanta")
    )
)

data class TarzSecenegi(val metin: String, val puanlar: Map<String, Int>)
data class TarzSorusu(val metin: String, val secenekler: List<TarzSecenegi>)

val TARZ_SORULARI = listOf(
    TarzSorusu("Hafta içi en çok ne giymeyi seversin?", listOf(
        TarzSecenegi("Düz tişört ve iyi kesim pantolon", mapOf("Minimal" to 2)),
        TarzSecenegi("Gömlek ve blazer", mapOf("Klasik" to 2)),
        TarzSecenegi("Dökümlü elbise ya da etek", mapOf("Romantik" to 2, "Bohem" to 1)),
        TarzSecenegi("Eşofman ve spor ayakkabı", mapOf("Sportif" to 2)),
        TarzSecenegi("Oversize hoodie ve kargo", mapOf("Sokak" to 2))
    )),
    TarzSorusu("Desen mi, düz mü?", listOf(
        TarzSecenegi("Hep düz renkler", mapOf("Minimal" to 2, "Klasik" to 1)),
        TarzSecenegi("Çizgi, ekose gibi klasik desenler", mapOf("Klasik" to 2)),
        TarzSecenegi("Çiçek, dantel", mapOf("Romantik" to 2)),
        TarzSecenegi("Etnik, el yapımı motifler", mapOf("Bohem" to 2)),
        TarzSecenegi("Grafik baskı, logo", mapOf("Sokak" to 2, "Sportif" to 1))
    )),
    TarzSorusu("Giyinirken senin için önce ne gelir?", listOf(
        TarzSecenegi("Rahatlık", mapOf("Sportif" to 2, "Sokak" to 1)),
        TarzSecenegi("Sadelik", mapOf("Minimal" to 2)),
        TarzSecenegi("Şıklık", mapOf("Klasik" to 2)),
        TarzSecenegi("Özgünlük", mapOf("Bohem" to 2, "Sokak" to 1)),
        TarzSecenegi("Zarafet", mapOf("Romantik" to 2))
    )),
    TarzSorusu("Hangi ayakkabıyı seçersin?", listOf(
        TarzSecenegi("Sade loafer ya da beyaz sneaker", mapOf("Klasik" to 1, "Minimal" to 2)),
        TarzSecenegi("Koşu ayakkabısı", mapOf("Sportif" to 2)),
        TarzSecenegi("Babet ya da ince topuk", mapOf("Romantik" to 2, "Klasik" to 1)),
        TarzSecenegi("Süet çizme ya da sandalet", mapOf("Bohem" to 2)),
        TarzSecenegi("Kalın tabanlı sneaker", mapOf("Sokak" to 2))
    )),
    TarzSorusu("Bir hafta sonu seni nerede buluruz?", listOf(
        TarzSecenegi("Sakin bir kafe ya da sergide", mapOf("Minimal" to 2)),
        TarzSecenegi("Şık bir restoranda", mapOf("Klasik" to 2)),
        TarzSecenegi("Festivalde ya da doğada", mapOf("Bohem" to 2)),
        TarzSecenegi("Spor salonunda ya da yürüyüşte", mapOf("Sportif" to 2)),
        TarzSecenegi("Konserde ya da şehirde gezerken", mapOf("Sokak" to 2)),
        TarzSecenegi("Piknikte ya da çiçek pazarında", mapOf("Romantik" to 2))
    ))
)

fun tarzHesapla(cevaplar: List<Int?>): String {
    val puan = mutableMapOf<String, Int>()
    TARZ_SORULARI.forEachIndexed { i, soru ->
        val secim = cevaplar.getOrNull(i) ?: return@forEachIndexed
        soru.secenekler[secim].puanlar.forEach { (tarz, p) -> puan[tarz] = (puan[tarz] ?: 0) + p }
    }
    return puan.maxByOrNull { it.value }?.key ?: "Minimal"
}

object TarzDeposu {
    private const val DOSYA = "tarz"
    fun yukle(context: Context): String? =
        context.getSharedPreferences(DOSYA, Context.MODE_PRIVATE).getString("tarz", null)
    fun kaydet(context: Context, tarz: String) =
        context.getSharedPreferences(DOSYA, Context.MODE_PRIVATE).edit().putString("tarz", tarz).apply()
}

/** 5 soruluk tarz testi; bitince sonucu (tarz adı) döndürür. */
@Composable
fun TarzTesti(geri: () -> Unit, bitti: (String) -> Unit) {
    val cevaplar = remember { mutableStateListOf<Int?>().apply { repeat(TARZ_SORULARI.size) { add(null) } } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        GeriBaslik("Premium · Tarzını keşfet", "Senin tarzın ne?", "5 kısa soru; içinden geleni seç.", geri)
        TARZ_SORULARI.forEachIndexed { i, soru ->
            Text(soru.metin, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Siyah)
            Spacer(Modifier.height(8.dp))
            soru.secenekler.forEachIndexed { j, secenek ->
                val secili = cevaplar[i] == j
                Text(
                    secenek.metin, fontSize = 14.sp,
                    color = if (secili) Color.White else Siyah,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (secili) Siyah else AcikGri)
                        .border(1.dp, if (secili) Siyah else Cizgi, RoundedCornerShape(12.dp))
                        .clickable { cevaplar[i] = j }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
            Spacer(Modifier.height(16.dp))
        }
        val hepsi = cevaplar.all { it != null }
        BirincilButon(if (hepsi) "Tarzımı göster  →" else "Bütün soruları cevapla") {
            if (hepsi) bitti(tarzHesapla(cevaplar))
        }
    }
}
