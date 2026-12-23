package com.nbeyza.renkanalizi

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

val HataKirmizi = Color(0xFFD70015)

/** Firebase ile e-posta/şifre girişi ve kayıt ekranı. */
@Composable
fun GirisEkrani(girisBasarili: () -> Unit) {
    var kayitModu by remember { mutableStateOf(false) }
    var eposta by remember { mutableStateOf("") }
    var sifre by remember { mutableStateOf("") }
    var sifreTekrar by remember { mutableStateOf("") }
    var ad by remember { mutableStateOf("") }
    var yas by remember { mutableStateOf("") }
    var cinsiyet by remember { mutableStateOf<Int?>(null) }
    var hata by remember { mutableStateOf<String?>(null) }
    var bekliyor by remember { mutableStateOf(false) }
    val kapsam = rememberCoroutineScope()

    val alanRenkleri = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Siyah, focusedLabelColor = Siyah, cursorColor = Siyah,
        unfocusedBorderColor = Cizgi
    )

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Spacer(Modifier.height(48.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Logo()
            Spacer(Modifier.width(10.dp))
            Text("Renk Analizi", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Siyah)
        }
        Spacer(Modifier.height(28.dp))
        Text(if (kayitModu) "Hesap oluştur" else "Tekrar hoş geldin",
            fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Siyah)
        Text(if (kayitModu) "Seni biraz tanıyalım; öneriler buna göre hazırlanacak."
             else "Devam etmek için giriş yap.", fontSize = 14.sp, color = Gri)
        Spacer(Modifier.height(24.dp))

        SecimDugmesi(listOf("Giriş yap", "Kayıt ol"), if (kayitModu) 1 else 0) {
            kayitModu = it == 1
            hata = null
        }
        Spacer(Modifier.height(16.dp))

        if (kayitModu) {
            OutlinedTextField(
                value = ad, onValueChange = { ad = it },
                label = { Text("Adın") }, singleLine = true,
                shape = RoundedCornerShape(14.dp), colors = alanRenkleri,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
        }
        OutlinedTextField(
            value = eposta, onValueChange = { eposta = it },
            label = { Text("E-posta") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            shape = RoundedCornerShape(14.dp), colors = alanRenkleri,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = sifre, onValueChange = { sifre = it },
            label = { Text("Şifre") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            shape = RoundedCornerShape(14.dp), colors = alanRenkleri,
            modifier = Modifier.fillMaxWidth()
        )
        if (kayitModu) {
            Spacer(Modifier.height(4.dp))
            Text("En az 6 karakter", fontSize = 12.sp, color = Silik)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = sifreTekrar, onValueChange = { sifreTekrar = it },
                label = { Text("Şifre (tekrar)") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(14.dp), colors = alanRenkleri,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = yas, onValueChange = { yeni -> yas = yeni.filter { it.isDigit() }.take(3) },
                label = { Text("Yaşın") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(14.dp), colors = alanRenkleri,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(14.dp))
            Text("Öneriler kimin için?", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Siyah)
            Spacer(Modifier.height(6.dp))
            SecimDugmesi(listOf("Kadın", "Erkek", "Belirtmiyorum"), cinsiyet) { cinsiyet = it }
        }
        hata?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, fontSize = 13.sp, color = HataKirmizi)
        }
        Spacer(Modifier.height(20.dp))

        BirincilButon(
            when {
                bekliyor -> "Bekleniyor…"
                kayitModu -> "Hesabı oluştur"
                else -> "Giriş yap"
            }
        ) {
            if (bekliyor) return@BirincilButon
            if (eposta.isBlank() || sifre.isBlank()) {
                hata = "E-posta ve şifreyi doldur."
                return@BirincilButon
            }
            val yasSayi = yas.toIntOrNull()
            if (kayitModu) {
                hata = when {
                    ad.isBlank() -> "Adını yaz."
                    sifre != sifreTekrar -> "Şifreler aynı değil."
                    yasSayi == null || yasSayi !in 10..100 -> "Geçerli bir yaş yaz."
                    cinsiyet == null -> "Öneriler kimin için, seç."
                    else -> null
                }
                if (hata != null) return@BirincilButon
            }
            bekliyor = true
            hata = null
            kapsam.launch {
                val sonuc = if (kayitModu) Hesap.kayitOl(eposta, sifre, ad, yasSayi ?: 0, cinsiyet ?: 2)
                            else Hesap.girisYap(eposta, sifre)
                bekliyor = false
                if (sonuc == null) girisBasarili() else hata = sonuc
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("Hesabın Firebase sunucusunda güvenle tutulur.",
            fontSize = 12.sp, color = Silik, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth())
    }
}
