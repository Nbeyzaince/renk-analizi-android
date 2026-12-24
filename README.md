# Renk Analizi – Android

Kişinin ten alt tonuna göre **mevsim renk tipini** belirleyen, ona özel bir renk paleti çıkaran ve
bu paleti kıyafet denemesi, mağaza alışverişi, gardırop ve kombin önerilerinde kullanan bir Android uygulaması.

Kotlin + Jetpack Compose ile yazıldı. Görüntü işleme kısmı (segmentasyon, Lab renk uzayında boyama,
baskın renk bulma) cihazın üzerinde, internete görüntü göndermeden çalışır.

## Özellikler

### Ücretsiz
- **Hesap:** Firebase Authentication ile e-posta/şifre kaydı ve girişi. Kayıtta ad, yaş ve cinsiyet alınır.
- **Renk analizi:** 6 soruluk fiziksel özellik testi (damar rengi, saç yansıması, yanak rengi, güneşe tepki,
  saç ve göz rengi) ile sıcaklık ve derinlik eksenleri hesaplanır; 12 renk tipinden biri bulunur
  (ör. *Sıcak Sonbahar*). Palet kişinin değerlerine göre Lab uzayında ayarlanır.
- **Kıyafetini dene:** Kamerayla fotoğraf çekilir, segmentasyon modeli kıyafeti bulur, paletteki bir renge
  dokununca kıyafet o renge boyanır. Altında uyum yüzdesi gösterilir.
- **Topluluk:** Kullanıcılar kombin fotoğrafı paylaşır, diğerleri beğenir ve yorum yapar. Her paylaşımda kombinin
  baskın rengi ve hem paylaşanın hem de bakan kişinin paletine uyum yüzdesi görünür.
- **Profil:** Renk tipi, palet ve hesap bilgileri.

### Premium (demo)
Premium bilgisi Firestore'da tutulur. Gerçek ödeme için uygulamanın Google Play'de yayınlanması gerektiğinden
"Premium'a geç" butonu ödeme yerine bu bilgiyi günceller.
- **Mağaza modu:** Arka kamerayla kıyafete bakılır; görüntünün ortasındaki rengin uyum yüzdesi canlı ölçülür.
- **Gardırop:** Galeriden kıyafet fotoğrafı eklenir; kıyafetin baskın rengi bulunur, uyum yüzdesiyle kaydedilir.
- **Stil ve kombin:**
  - *Tarzını keşfet:* 5 soruluk test ile 6 tarzdan biri (Minimal, Klasik, Bohem, Sportif, Romantik, Sokak).
  - Mevsim tipine göre desen, kumaş, kesim ve kontrast önerileri.
  - Renk uyumuna göre 3 kombin; her kombin **gerçek bir manken fotoğrafında** kombinin renkleriyle gösterilir.
  - Toplulukta renk olarak benzeyen kombinler.
  - Makyaj ve aksesuar önerileri.

## Görüntü işleme

| İşlem | Yöntem |
|---|---|
| Kıyafet segmentasyonu | `selfie_multiclass_256x256` modeli (6 sınıf: arka plan, saç, vücut derisi, yüz derisi, kıyafet, diğer), TensorFlow Lite ile CPU'da |
| Maske iyileştirme | Morfolojik kapama (genişletme + aşındırma), 3x3 kutu bulanıklaştırma ile yumuşak kenar |
| Kıyafet boyama | Lab renk uzayında: a ve b kanalları hedef renge eşitlenir, parlaklık (L) hedefe kaydırılır; kumaşın kırışık ve gölgeleri korunur |
| Gerçekçi manken boyama | Parlaklık iki katmana ayrılır: büyük gölgeler (kutu bulanıklaştırma) ve ince doku (fark). İkisi de hedef renge eklenir; gölgede renk doygunluğu artırılır |
| Baskın renk | Kıyafet pikselleri (yoksa görüntünün ortası) Lab uzayında k-means (k=3), en kalabalık küme |
| Uyum skoru | Rengin kişisel paletteki en yakın renge Lab uzaklığı (CIE76): `100 - 1,5 x ΔE` |
| Mağaza modu | CameraX ImageAnalysis, görüntü merkezindeki karenin ortalama rengi (saniyede 4 kez) |

> Not: İlk sürümde segmentasyon için MediaPipe kullanıldı; MediaPipe sonuç adımında OpenGL ES 3.1 istediği
> için Android emülatöründe çalışmadı. Aynı model doğrudan TensorFlow Lite ile çalıştırılarak sorun çözüldü.

## Kullanılan teknolojiler
- Kotlin, Jetpack Compose, Material 3
- CameraX 1.4 (önizleme, fotoğraf çekme, görüntü analizi)
- TensorFlow Lite 2.16
- Firebase Authentication, Cloud Firestore
- SharedPreferences (renk profili, tarz, gardırop)

## Dosyalar

| Dosya | İçerik |
|---|---|
| `MainActivity.kt` | Uygulama iskeleti, sekmeler, analiz akışı, profil |
| `Renk.kt` | Paletler, sorular, renk tipi hesabı, Lab dönüşümleri, uyum skoru |
| `Hesap.kt` | Firebase giriş, kayıt, kullanıcı profili, premium |
| `GirisEkrani.kt` | Giriş ve kayıt ekranı |
| `Deneme.kt` | Segmentasyon (TensorFlow Lite) ve kıyafet deneme ekranı |
| `Premium.kt` | Keşfet sekmesi ve premium satın alma ekranı |
| `PremiumOzellikler.kt` | Mağaza modu, gardırop, stil ve kombin |
| `Tarz.kt` | Tarzını keşfet testi |
| `Manken.kt` | Kombinlerin manken fotoğrafında boyanması |
| `Topluluk.kt` | Kombin paylaşma, akış ve yorumlar |
| `assets/` | Segmentasyon modeli ve manken fotoğrafları ile maskeleri |

## Firestore yapısı ve güvenlik
```
kullanicilar/{uid}           -> ad, eposta, yas, cinsiyet, premium, kayitTarihi
paylasimlar/{id}             -> uid, ad, tip, s, d, aciklama, resim, renk, yorumSayisi, begenenler, tarih
paylasimlar/{id}/yorumlar    -> uid, ad, metin, tarih
```
Kurallar: herkes sadece kendi kullanıcı kaydını okuyup yazabilir; paylaşımları giriş yapan herkes görür,
ama herkes sadece kendi paylaşımını ve yorumunu silebilir; başkaları bir paylaşımda sadece yorum sayısını ve beğeni listesini değiştirebilir.

## Çalıştırma
1. Projeyi Android Studio ile açın.
2. Kendi Firebase projenizi kullanacaksanız `app/google-services.json` dosyasını kendi dosyanızla değiştirin
   ve Firebase konsolunda Email/Password girişini ve Firestore'u açın.
3. Emülatörde ya da gerçek cihazda çalıştırın (Android 7.0 ve üzeri).

## Kaynaklar
- Segmentasyon modeli: Google MediaPipe `selfie_multiclass_256x256` (Apache 2.0)
- Manken fotoğrafları: Pexels (ücretsiz lisans) — Andrea Musto, Vazhnik
