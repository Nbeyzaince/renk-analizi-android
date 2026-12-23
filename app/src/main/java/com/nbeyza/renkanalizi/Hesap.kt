package com.nbeyza.renkanalizi

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

/**
 * Sunucu tarafı: Firebase Authentication (giriş) ve Firestore (premium bilgisi).
 * Veritabanında her kullanıcının kaydı:
 *   kullanicilar/{uid} -> { ad, eposta, yas, cinsiyet, premium, kayitTarihi }
 * Hata olursa fonksiyonlar Türkçe bir mesaj döndürür, başarılıysa null.
 */
object Hesap {
    private val auth get() = FirebaseAuth.getInstance()
    private val db get() = FirebaseFirestore.getInstance()

    val girisYapti: Boolean get() = auth.currentUser != null
    val eposta: String get() = auth.currentUser?.email ?: ""

    private fun kayitBelgesi() = auth.currentUser?.let { db.collection("kullanicilar").document(it.uid) }

    suspend fun kayitOl(eposta: String, sifre: String, ad: String, yas: Int, cinsiyet: Int): String? = try {
        auth.createUserWithEmailAndPassword(eposta.trim(), sifre).await()
        kayitBelgesi()?.set(
            mapOf(
                "ad" to ad.trim(), "eposta" to eposta.trim(), "yas" to yas, "cinsiyet" to cinsiyet,
                "premium" to false, "kayitTarihi" to FieldValue.serverTimestamp()
            )
        )?.await()
        null
    } catch (e: Exception) {
        hataMesaji(e)
    }

    suspend fun girisYap(eposta: String, sifre: String): String? = try {
        auth.signInWithEmailAndPassword(eposta.trim(), sifre).await()
        null
    } catch (e: Exception) {
        hataMesaji(e)
    }

    fun cikisYap() = auth.signOut()

    /** Kullanıcının sunucudaki bilgileri (giriş yapılınca bir kez okunur). */
    data class Profil(val ad: String, val yas: Int?, val cinsiyet: Int?, val premium: Boolean)

    suspend fun profilOku(): Profil = try {
        val belge = kayitBelgesi()?.get()?.await()
        Profil(
            ad = belge?.getString("ad") ?: "",
            yas = belge?.getLong("yas")?.toInt(),
            cinsiyet = belge?.getLong("cinsiyet")?.toInt(),
            premium = belge?.getBoolean("premium") ?: false
        )
    } catch (e: Exception) {
        Profil("", null, null, false)
    }

    /** Demo: gerçek ödeme yerine premium bilgisini sunucuda değiştirir. */
    suspend fun premiumAyarla(deger: Boolean): String? = try {
        kayitBelgesi()?.set(mapOf("premium" to deger), SetOptions.merge())?.await()
        null
    } catch (e: Exception) {
        hataMesaji(e)
    }

    private fun hataMesaji(e: Exception): String {
        if (e is FirebaseNetworkException) return "İnternet bağlantısı yok."
        return when ((e as? FirebaseAuthException)?.errorCode) {
            "ERROR_INVALID_EMAIL" -> "E-posta adresi geçersiz."
            "ERROR_WEAK_PASSWORD" -> "Şifre en az 6 karakter olmalı."
            "ERROR_EMAIL_ALREADY_IN_USE" -> "Bu e-postayla zaten bir hesap var."
            "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND" ->
                "E-posta ya da şifre hatalı."
            "ERROR_TOO_MANY_REQUESTS" -> "Çok fazla deneme yapıldı, biraz bekle."
            else -> e.localizedMessage ?: "Bir hata oluştu."
        }
    }
}
