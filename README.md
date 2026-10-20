# Notsen Not - Android Tablet Not Alma & PDF/Fotoğraf Çizim Uygulaması

Derslerde tablet ile not tutmak, cihazdaki PDF ve ders tahtası fotoğraflarını açarak üzerlerine farklı kalemlerle çizim yapmak ve klasörleyerek arşivlemek için sıfırdan geliştirilmiş modern Jetpack Compose uygulaması.

---

## 🚀 Öne Çıkan Özellikler

### 1. 🖊️ Gelişmiş Tablet Çizim Motoru (Canvas Engine)
- **Kalem Çeşitleri**:
  - **Tükenmez Kalem (Pen)**: Doğal Bézier eğrileriyle pürüzsüz ders notu yazımı.
  - **Dolma Kalem (Fountain)**: Estetik el yazısı ve kaligrafi için basınca duyarlı çizgi.
  - **Fosforlu Kalem (Highlighter)**: PDF veya fotoğraf metinlerinin okunurluğunu bozmayan yarı saydam (`Multiply` blend mode) işaretleyici.
  - **Silgi (Eraser)**: Dokunulan çizgiyi tek hamlede silen akıllı vektör silgisi ve "Sayfayı Temizle" seçeneği.
- **Kalınlık ve Renk Ayarı**:
  - Kolay erişilebilir kalınlık kaydırıcısı (1px - 30px).
  - Hızlı renk paleti (Siyah, Lacivert, Kırmızı, Yeşil, Mor, Fosforlu Sarı/Yeşil/Pembe).
- **Vektörel Çizim**: Yakınlaştırma (zoom) yapıldığında çizgiler piksellenmez; her ölçekte jilet gibi net kalır.
- **Geri Al / İleri Al (Undo / Redo)**: 50 adıma kadar geçmiş desteği.

### 2. 🔍 Çift Parmakla Zoom ve Kaydırma (Pinch-to-Zoom & Pan)
- Sayfayı %50'den %500'e kadar sorunsuz çift parmakla yakınlaştırıp serbestçe kaydırabilme.
- Tek dokunuşla %100 orijinal boyutuna getiren "Yakınlaştırmayı Sıfırla" butonu.

### 3. ✍️ Stylus ve Avuç İçi Engelleme (Palm Rejection)
- **Stylus Modu**: Açıldığında parmak dokunuşları yalnızca sayfayı kaydırır ve zoom yapar; sadece S-Pen / Stylus kalemin ucu not yazar. Böylece derste elinizi ekrana rahatça yaslayabilirsiniz.
- **Parmak Modu**: Stylus kaleminiz yanınızda olmadığında parmakla da çizim yapabilirsiniz.

### 4. 📄 PDF ve Fotoğraf Açma
- Cihazdaki tüm PDF belgelerini ve ders tahtası fotoğraflarını açabilme.
- Dahili donanım hızlandırmalı `android.graphics.pdf.PdfRenderer` ile yüksek çözünürlükte sayfa render etme.
- Çok sayfalı PDF'lerde sayfa sayfa gezinebilme (Önceki/Sonraki, sayfa indikatörü).
- PDF sayfalarının üzerine doğrudan not alma, çizim yapma, soru çözme.

### 5. 📓 Boş Ders Defteri Şablonları
- PDF veya fotoğraf olmadan da yeni defter oluşturabilme:
  - 📐 **Kareli (Grid)**: Matematik, geometri, fen ve mühendislik dersleri için.
  - 📝 **Çizgili (Lined)**: Sözel ve klasik ders notları için.
  - ⚪ **Noktalı (Dotted)**: Bullet journal formatı.
  - 📄 **Düz (Blank)**: Serbest karalama ve çizim kağıdı.
- Defterlere dilediğiniz zaman alttaki "+ Yeni Sayfa" butonuyla yeni sayfalar ekleyebilme.

### 6. 📁 Klasörleme ve Düzenleme Sistemi
- Sol tarafta tabletlere özel klasör paneli:
  - Dilediğiniz kadar klasör açma (örn. "Fizik 101", "Matematik", "Tıp", "Dönem 1").
  - Her klasöre özel renk atama.
  - Notları ve PDF'leri klasörler arasında taşıyabilme.
  - Arama çubuğu ve dosya türüne göre filtreleme (Tümü, PDF'ler, Fotoğraflar, Defterler).

### 7. ☁️ Supabase Entegrasyonu (İsteğe Bağlı Bulut Yedekleme)
- Mevcut `notsen` projenizin URL ve Anon Key'i yapılandırılmıştır.
- Mevcut web panonuz veya tablolarınızla kesinlikle çakışmaz; `notsen_tablet_folders` ve `notsen_tablet_docs` adında bağımsız tablolar kullanır.
- İleride iki uygulamayı birleştirmek veya aynı çatı altında yayınlamak için hazır mimaridedir.

---

## 📦 APK Dosyası ve Kurulum

Derlenmiş hazır test APK'sı projenin şu dizinindedir:
`app/build/outputs/apk/debug/app-debug.apk`

### Tablete Yükleme Adımları:
1. **USB ile**: Tableti bilgisayara bağlayıp `app-debug.apk` dosyasını tabletinizin "İndirilenler" (Downloads) klasörüne kopyalayıp üzerine tıklayarak yükleyin.
2. **ADB ile**:
   ```bash
   adb install app/build/outputs/apk/debug/app-debug.apk
   ```
