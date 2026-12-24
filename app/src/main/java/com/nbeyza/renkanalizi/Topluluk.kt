package com.nbeyza.renkanalizi

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * Topluluk: kullanıcılar kombin fotoğrafı paylaşır, diğerleri yorum yapar.
 * Firestore yapısı:
 *   paylasimlar/{id}          -> { uid, ad, tip, s, d, aciklama, resim (base64 JPEG), renk, yorumSayisi, begenenler, tarih }
 *   paylasimlar/{id}/yorumlar -> { uid, ad, metin, tarih }
 * Fotoğraf küçültülüp doğrudan belgeye yazılır (Firebase Storage ücretli plan istediği için).
 */
data class Paylasim(
    val id: String, val uid: String, val ad: String, val tip: String,
    val s: Double, val d: Double, val aciklama: String, val resim: String,
    val renk: Int, val yorumSayisi: Long, val begenenler: List<String> = emptyList()
) {
    val benBegendim: Boolean get() = ToplulukDeposu.benimUid in begenenler
}

data class Yorum(val id: String, val uid: String, val ad: String, val metin: String)

object ToplulukDeposu {
    private val db get() = FirebaseFirestore.getInstance()
    val benimUid: String? get() = FirebaseAuth.getInstance().currentUser?.uid
    private val paylasimlar get() = db.collection("paylasimlar")

    fun resimKodla(resim: Bitmap): String {
        val olcek = 480f / max(resim.width, resim.height)
        val kucuk = if (olcek < 1f)
            Bitmap.createScaledBitmap(resim, (resim.width * olcek).roundToInt(), (resim.height * olcek).roundToInt(), true)
        else resim
        val akis = ByteArrayOutputStream()
        kucuk.compress(Bitmap.CompressFormat.JPEG, 70, akis)
        return Base64.encodeToString(akis.toByteArray(), Base64.NO_WRAP)
    }

    fun resimCoz(kod: String): Bitmap? = try {
        val b = Base64.decode(kod, Base64.NO_WRAP)
        BitmapFactory.decodeByteArray(b, 0, b.size)
    } catch (e: Exception) { null }

    suspend fun paylas(ad: String, sonuc: Sonuc, aciklama: String, resim: Bitmap, renk: Int): String? = try {
        paylasimlar.add(
            mapOf(
                "uid" to benimUid, "ad" to ad, "tip" to sonuc.tip,
                "s" to sonuc.sicaklik, "d" to sonuc.derinlik,
                "aciklama" to aciklama.trim(), "resim" to resimKodla(resim), "renk" to renk,
                "yorumSayisi" to 0, "begenenler" to emptyList<String>(), "tarih" to FieldValue.serverTimestamp()
            )
        ).await()
        null
    } catch (e: Exception) { e.localizedMessage ?: "Paylaşılamadı." }

    /** Beğen / beğeniyi geri al: kullanıcının kimliği listeye eklenir ya da çıkarılır (bir kişi bir kez). */
    suspend fun begen(p: Paylasim) {
        val uid = benimUid ?: return
        try {
            paylasimlar.document(p.id).update(
                "begenenler", if (p.benBegendim) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid)
            ).await()
        } catch (e: Exception) { }
    }

    suspend fun sil(p: Paylasim) {
        try { paylasimlar.document(p.id).delete().await() } catch (e: Exception) { }
    }

    suspend fun yorumYap(p: Paylasim, ad: String, metin: String): String? = try {
        val ref = paylasimlar.document(p.id)
        ref.collection("yorumlar").add(
            mapOf("uid" to benimUid, "ad" to ad, "metin" to metin.trim(), "tarih" to FieldValue.serverTimestamp())
        ).await()
        ref.update("yorumSayisi", FieldValue.increment(1)).await()
        null
    } catch (e: Exception) { e.localizedMessage ?: "Yorum gönderilemedi." }

    suspend fun yorumSil(p: Paylasim, y: Yorum) {
        try {
            val ref = paylasimlar.document(p.id)
            ref.collection("yorumlar").document(y.id).delete().await()
            ref.update("yorumSayisi", FieldValue.increment(-1)).await()
        } catch (e: Exception) { }
    }

    /** Akışı canlı dinler (yeni paylaşımlar anında gelir). Dinlemeyi durduran fonksiyonu döndürür. */
    fun akisiDinle(guncelle: (List<Paylasim>) -> Unit): () -> Unit {
        val kayit = paylasimlar.orderBy("tarih", Query.Direction.DESCENDING).limit(30)
            .addSnapshotListener { anlik, _ ->
                guncelle(anlik?.documents?.map { b ->
                    Paylasim(
                        b.id, b.getString("uid") ?: "", b.getString("ad") ?: "", b.getString("tip") ?: "",
                        b.getDouble("s") ?: 0.0, b.getDouble("d") ?: 0.0, b.getString("aciklama") ?: "",
                        b.getString("resim") ?: "", (b.getLong("renk") ?: 0L).toInt(), b.getLong("yorumSayisi") ?: 0L,
                        (b.get("begenenler") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
                    )
                } ?: emptyList())
            }
        return { kayit.remove() }
    }

    fun yorumlariDinle(p: Paylasim, guncelle: (List<Yorum>) -> Unit): () -> Unit {
        val kayit = paylasimlar.document(p.id).collection("yorumlar")
            .orderBy("tarih", Query.Direction.ASCENDING)
            .addSnapshotListener { anlik, _ ->
                guncelle(anlik?.documents?.map { b ->
                    Yorum(b.id, b.getString("uid") ?: "", b.getString("ad") ?: "", b.getString("metin") ?: "")
                } ?: emptyList())
            }
        return { kayit.remove() }
    }
}

@Composable
private fun alanRenkleri() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Siyah, focusedLabelColor = Siyah, cursorColor = Siyah, unfocusedBorderColor = Cizgi
)

// ================================================================ ekranlar
@Composable
fun ToplulukEkrani(sonuc: Sonuc?, ad: String, analizeGit: () -> Unit) {
    var liste by remember { mutableStateOf<List<Paylasim>>(emptyList()) }
    var acik by remember { mutableStateOf<Paylasim?>(null) }
    var paylasiyor by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val durdur = ToplulukDeposu.akisiDinle { liste = it }
        onDispose { durdur() }
    }

    val secili = acik?.let { a -> liste.find { it.id == a.id } ?: a }
    when {
        paylasiyor && sonuc != null -> PaylasEkrani(sonuc, ad) { paylasiyor = false }
        secili != null -> PaylasimDetayi(secili, sonuc, ad) { acik = null }
        else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
            UstBaslik("Topluluk", "Kombinler", "Kombinini paylaş, başkalarının kombinlerine yorum yap.")
            Spacer(Modifier.height(14.dp))
            if (sonuc == null) {
                Text("Paylaşım yapmak için önce analiz yap; kombinin paletine göre puanlanacak.",
                    fontSize = 13.sp, color = Gri)
                Spacer(Modifier.height(8.dp))
                BirincilButon("Analize başla  →", analizeGit)
            } else {
                BirincilButon("＋  Kombinimi paylaş") { paylasiyor = true }
            }
            Spacer(Modifier.height(18.dp))
            if (liste.isEmpty()) Text("Henüz paylaşım yok. İlk kombini sen paylaş!", fontSize = 13.sp, color = Silik)
            liste.forEach { p ->
                PaylasimKarti(p, sonuc) { acik = p }
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable
fun PaylasimKarti(p: Paylasim, benimSonuc: Sonuc?, tikla: () -> Unit) {
    val resim = remember(p.id) { ToplulukDeposu.resimCoz(p.resim) }
    Surface(shape = RoundedCornerShape(20.dp), color = AcikGri,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable { tikla() }) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(Siyah), contentAlignment = Alignment.Center) {
                    Text(p.ad.take(1).uppercase(), fontSize = 13.sp, color = androidx.compose.ui.graphics.Color.White,
                        fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(p.ad, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Siyah)
                    Text(p.tip, fontSize = 11.sp, color = Gri)
                }
            }
            Spacer(Modifier.height(10.dp))
            if (resim != null) {
                Image(resim.asImageBitmap(), contentDescription = "Kombin", contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(14.dp)))
            }
            if (p.aciklama.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(p.aciklama, fontSize = 14.sp, color = Siyah)
            }
            Spacer(Modifier.height(8.dp))
            UyumSatiri(p, benimSonuc)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                BegeniButonu(p)
                Spacer(Modifier.width(16.dp))
                Text("💬  ${p.yorumSayisi} yorum", fontSize = 13.sp, color = Gri)
            }
        }
    }
}

/** Kombinin baskın rengi; paylaşanın paletine ve (analiz yaptıysa) bakan kişinin paletine uyumu. */
@Composable
fun UyumSatiri(p: Paylasim, benimSonuc: Sonuc?) {
    val renk = renkInt(p.renk)
    val onunSkoru = uyumSkoru(renk, kisiselPalet(sonucOlustur(p.s, p.d)))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(18.dp).clip(CircleShape).background(renk).border(1.dp, Cizgi, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text("Ona uyumu %$onunSkoru", fontSize = 12.sp, color = uyumYorumu(onunSkoru).first,
            fontWeight = FontWeight.SemiBold)
        if (benimSonuc != null && p.uid != ToplulukDeposu.benimUid) {
            val benim = uyumSkoru(renk, kisiselPalet(benimSonuc))
            Spacer(Modifier.width(12.dp))
            Text("Sana uyumu %$benim", fontSize = 12.sp, color = uyumYorumu(benim).first,
                fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun PaylasEkrani(sonuc: Sonuc, ad: String, kapat: () -> Unit) {
    val context = LocalContext.current
    val kapsam = rememberCoroutineScope()
    var foto by remember { mutableStateOf<Bitmap?>(null) }
    var renk by remember { mutableStateOf(0) }
    var aciklama by remember { mutableStateOf("") }
    var isleniyor by remember { mutableStateOf(false) }
    var hata by remember { mutableStateOf<String?>(null) }

    val secici = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isleniyor = true
        kapsam.launch {
            val sonucCifti = withContext(Dispatchers.Default) {
                resimYukle(context, uri)?.let { it to intRenk(baskinRenk(context, it)) }
            }
            sonucCifti?.let { foto = it.first; renk = it.second }
            isleniyor = false
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        GeriBaslik("Topluluk", "Kombinini paylaş", "Bir fotoğraf seç, kısa bir not ekle.", kapat)
        val f = foto
        if (f == null) {
            BirincilButon(if (isleniyor) "Renk bulunuyor…" else "📷  Fotoğraf seç") {
                if (!isleniyor) secici.launch("image/*")
            }
        } else {
            Image(f.asImageBitmap(), contentDescription = "Kombin", contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(18.dp)))
            Spacer(Modifier.height(10.dp))
            SkorKarti(renkInt(renk), kisiselPalet(sonuc), "Kombininin baskın rengi")
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = aciklama, onValueChange = { if (it.length <= 200) aciklama = it },
                label = { Text("Not (isteğe bağlı)") }, shape = RoundedCornerShape(14.dp),
                colors = alanRenkleri(), modifier = Modifier.fillMaxWidth()
            )
            hata?.let { Spacer(Modifier.height(8.dp)); Text(it, fontSize = 13.sp, color = HataKirmizi) }
            Spacer(Modifier.height(12.dp))
            BirincilButon(if (isleniyor) "Paylaşılıyor…" else "Paylaş") {
                if (isleniyor) return@BirincilButon
                isleniyor = true
                kapsam.launch {
                    val sonucMesaji = ToplulukDeposu.paylas(ad.ifBlank { "Kullanıcı" }, sonuc, aciklama, f, renk)
                    isleniyor = false
                    if (sonucMesaji == null) kapat() else hata = sonucMesaji
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Başka fotoğraf seç", fontSize = 14.sp, color = Gri, modifier = Modifier.clickable { foto = null })
        }
    }
}

@Composable
fun PaylasimDetayi(p: Paylasim, benimSonuc: Sonuc?, ad: String, geri: () -> Unit) {
    val kapsam = rememberCoroutineScope()
    var yorumlar by remember { mutableStateOf<List<Yorum>>(emptyList()) }
    var metin by remember { mutableStateOf("") }
    var hata by remember { mutableStateOf<String?>(null) }
    val resim = remember(p.id) { ToplulukDeposu.resimCoz(p.resim) }
    val benim = p.uid == ToplulukDeposu.benimUid

    DisposableEffect(p.id) {
        val durdur = ToplulukDeposu.yorumlariDinle(p) { yorumlar = it }
        onDispose { durdur() }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        GeriBaslik(p.tip, p.ad, p.aciklama.ifBlank { "Kombin" }, geri)
        if (resim != null) {
            Image(resim.asImageBitmap(), contentDescription = "Kombin", contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(18.dp)))
        }
        Spacer(Modifier.height(10.dp))
        UyumSatiri(p, benimSonuc)
        Spacer(Modifier.height(8.dp))
        BegeniButonu(p)
        if (benim) {
            Spacer(Modifier.height(8.dp))
            Text("Paylaşımı sil", fontSize = 13.sp, color = HataKirmizi,
                modifier = Modifier.clickable { kapsam.launch { ToplulukDeposu.sil(p); geri() } })
        }
        Spacer(Modifier.height(18.dp))
        Text("Yorumlar", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Siyah)
        Spacer(Modifier.height(8.dp))
        if (yorumlar.isEmpty()) Text("İlk yorumu sen yaz.", fontSize = 13.sp, color = Silik)
        yorumlar.forEach { y ->
            Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                Text(y.ad, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Siyah)
                Spacer(Modifier.width(8.dp))
                Text(y.metin, fontSize = 13.sp, color = Gri, modifier = Modifier.weight(1f))
                if (y.uid == ToplulukDeposu.benimUid) {
                    Text("Sil", fontSize = 12.sp, color = HataKirmizi,
                        modifier = Modifier.clickable { kapsam.launch { ToplulukDeposu.yorumSil(p, y) } })
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = metin, onValueChange = { if (it.length <= 300) metin = it },
            label = { Text("Yorum yaz") }, shape = RoundedCornerShape(14.dp),
            colors = alanRenkleri(), modifier = Modifier.fillMaxWidth()
        )
        hata?.let { Spacer(Modifier.height(6.dp)); Text(it, fontSize = 13.sp, color = HataKirmizi) }
        Spacer(Modifier.height(10.dp))
        BirincilButon("Gönder") {
            if (metin.isBlank()) return@BirincilButon
            val gonderilecek = metin
            metin = ""
            kapsam.launch { hata = ToplulukDeposu.yorumYap(p, ad.ifBlank { "Kullanıcı" }, gonderilecek) }
        }
    }
}

/** Kalp butonu: dokununca beğenir ya da beğeniyi geri alır; sayı herkeste canlı güncellenir. */
@Composable
fun BegeniButonu(p: Paylasim) {
    val kapsam = rememberCoroutineScope()
    Text(
        (if (p.benBegendim) "♥" else "♡") + "  ${p.begenenler.size}",
        fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
        color = if (p.benBegendim) HataKirmizi else Gri,
        modifier = Modifier.clip(RoundedCornerShape(10.dp))
            .clickable { kapsam.launch { ToplulukDeposu.begen(p) } }
            .padding(horizontal = 4.dp, vertical = 2.dp)
    )
}
