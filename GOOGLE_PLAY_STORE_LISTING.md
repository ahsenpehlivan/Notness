# Notness — Google Play Console Mağaza Sayfası & Test Süreci Rehberi

Bu belge, **Notness** uygulamasını Google Play Console üzerinde oluştururken, **Ana Mağaza Girişi (Main Store Listing)**, **Uygulama İçeriği (App Content / Veri Güvenliği)** ve **Kapalı / Açık / Dahili Test (Testing)** adımlarında sorulan tüm alanları kopyala-yapıştır yaparak doldurabilmeniz için hazırlanmıştır.

---

## 1. Temel Uygulama ve Paket Bilgileri

| Alan | Değer |
|---|---|
| **Uygulama Adı (App Name)** | `Notness: PDF & Ders Notu` *(veya sadece `Notness` — maks. 30 karakter)* |
| **Paket Adı (`applicationId`)** | `com.notness` |
| **Mevcut Sürüm Kodu (`versionCode`)** | `1` |
| **Mevcut Sürüm Adı (`versionName`)** | `1.0.0` |
| **Minimum Android Sürümü (`minSdk`)** | Android 8.0 (API 26) |
| **Hedef Android Sürümü (`targetSdk`)** | Android 16 (API 36) |
| **Varsayılan Dil** | Türkçe (`tr-TR`) *(İkinci dil olarak İngilizce `en-US` aşağıda eklidir)* |
| **Uygulama mı, Oyun mu?** | Uygulama (App) |
| **Ücretsiz mi, Ücretli mi?** | Ücretsiz (Free) |
| **Kategori (Category)** | **Üretkenlik (Productivity)** veya **Eğitim (Education)** |
| **Etiketler (Tags)** | Not Alma (Note-taking), PDF Okuyucu ve Düzenleyici (PDF), Eğitim (Education), Üretkenlik (Productivity), Çizim (Drawing) |

---

## 2. Ana Mağaza Girişi Metinleri (Türkçe — `tr-TR`)

### Uygulama Adı *(Maksimum 30 Karakter)*
```text
Notness: PDF & Ders Notu
```
*(Alternatif: `Notness - PDF & Not Alma` [24 krk] veya `Notness` [7 krk])*

### Kısa Açıklama (Short Description) *(Maksimum 80 Karakter)*
```text
PDF, Word, sunum ve defterler üzerine kalemle not alın, çizin ve buluta yedekleyin
```
*(79 karakter — alternatif kısa: `PDF, sunum ve defterler üzerine kalemle ders notu alın, çizin ve klasörleyin.` [77 krk])*

### Tam Açıklama (Full Description) *(Maksimum 4000 Karakter)*
```text
Notness, öğrenciler, akademisyenler ve profesyoneller için özel olarak tasarlanmış; PDF belgeleri, ders sunumları, Word dokümanları, fotoğraflar ve dijital defterler üzerinde pürüzsüz kalem deneyimiyle not almanızı sağlayan modern bir not alma ve belge işaretleme uygulamasıdır.

Hem tabletlerde (S-Pen ve aktif stylus kalem desteğiyle) hem de telefonlarda yüksek performansla çalışır.

🌟 ÖNE ÇIKAN ÖZELLİKLER

🖊️ Gelişmiş Vektörel Çizim ve Kalem Motoru
• Tükenmez Kalem: Doğal Bézier eğrileriyle gecikmesiz, pürüzsüz el yazısı deneyimi.
• Dolma Kalem & Fırça: Kalem basıncına duyarlı, estetik ve doğal çizgi kalınlığı geçişleri.
• Fosforlu Kalem (Highlighter): PDF metinlerinin üstünü kapatmayan, altındaki yazıyı net gösteren özel harmanlama (Multiply) teknolojisi.
• Geometrik Şekil Araçları: Tek hamlede kusursuz düz çizgi, ok, dikdörtgen, daire ve üçgen çizimi.
• Akıllı Silgi: Kısmi (piksel/bölge) silgi, tam çizgi silgisi ve tek dokunuşla sayfayı temizleme.
• 24 Hazır Renk Paleti + Özel RGB Renk Seçici ve ayarlanabilir uç kalınlığı (1px – 30px).
• Vektörel Yakınlaştırma: Sayfayı %500'e kadar yakınlaştırsanız bile yazılarınız asla piksellenmez.

📄 PDF, PowerPoint (.pptx/.ppt) ve Word (.docx/.doc) Desteği
• Cihazınızdaki PDF dosyalarını anında açın ve üzerine doğrudan not alın.
• Çevrimdışı Office Dönüştürücü: İnternet bağlantısı gerekmeden PowerPoint sunumlarını (.pptx, .ppt) ve Word belgelerini (.docx, .doc) uygulama içinde otomatik olarak PDF'e dönüştürüp üzerinde çizim yapın.
• WhatsApp, Dosyalar veya eğitim platformlarından (LMS) "Birlikte Aç" ya da "Paylaş" diyerek belgelerinizi tek dokunuşla Notness'a aktarın.
• Şifreli veya hasarlı PDF'leri onararak açabilen gelişmiş PDF motoru.

📓 Kişiselleştirilebilir Dijital Defterler ve Sayfa Yönetimi
• Kareli (Matematik & Mühendislik), Çizgili (Sözel Notlar), Noktalı (Bullet Journal) ve Düz Beyaz kağıt şablonlarıyla sınırsız defter oluşturun.
• Dikey Sürekli Akış veya Tek Sayfa görünümü arasında tek dokunuşla geçiş yapın.
• Sayfa Yöneticisi ile sayfaları küçük resim (grid) halinde görün, araya yeni sayfa ekleyin, sayfaları çoğaltın, sıralamasını değiştirin veya silin.

✋ Avuç İçi Engelleme (Palm Rejection / Stylus Modu)
• Stylus Modu aktifken yalnızca kaleminiz yazı yazar; parmak dokunuşlarınız ise sayfayı kaydırır ve yakınlaştırır. Elinizi ekrana rahatça yaslayarak gerçek kağıt hissiyle not tutun.

📤 Çizimli PDF Dışa Aktarma ve Paylaşım
• Aldığınız tüm el yazısı notlar, vurgulamalar ve çizimlerle birlikte belgenizi tek tıkla yeni bir PDF dosyası olarak dışa aktarın ve arkadaşlarınızla paylaşın.

📁 Klasörleme ve Kişisel Çalışma Alanı
• Derslerinize ve projelerinize özel renkli klasörler oluşturun.
• Hızlı arama ve belge türüne göre filtreleme (PDF, Görsel, Defter) ile aradığınız nota saniyeler içinde ulaşın.
• Göz yormayan 4 özel tasarım teması: Charcoal, Midnight, Cream ve Nordic.

☁️ Sıfır Veri Kaybı ve Güvenli Bulut Senkronizasyonu
• Çevrimdışı Öncelikli (Offline-First) Mimari: İnternetiniz olmasa bile her kalem darbesi anında cihazınıza atomik olarak kaydedilir.
• İsteğe Bağlı Bulut Yedekleme: Google, GitHub veya E-posta hesabınızla giriş yaparak klasörlerinizi, PDF'lerinizi ve el yazısı notlarınızı buluta yedekleyin; cihaz değiştirdiğinizde kaldığınız yerden devam edin.
• Misafir Modu: Hesap açmadan da tüm çizim ve belge özelliklerini cihaz içinde tam kapasiteyle kullanabilirsiniz.
```

---

## 3. Ana Mağaza Girişi Metinleri (İngilizce — `en-US` İsteğe Bağlı)

### App Name *(Max 30 Characters)*
```text
Notness: PDF & Note Taking
```

### Short Description *(Max 80 Characters)*
```text
Handwrite notes on PDFs, slides & notebooks with stylus support and cloud sync.
```

### Full Description *(Max 4000 Characters)*
```text
Notness is a modern handwriting, PDF annotation, and digital note-taking app crafted for students, educators, and professionals. Whether you are annotating lecture slides on a tablet with a stylus or organizing study notes on your phone, Notness delivers a zero-latency, paper-like writing experience.

🌟 KEY FEATURES

🖊️ Precision Vector Ink Engine
• Ballpoint Pen: Smooth Bézier curve rendering for natural handwriting.
• Fountain Pen & Brush: Pressure-sensitive strokes for expressive notes and sketches.
• Realistic Highlighter: Uses Multiply blend mode so underlying PDF text always stays crisp and readable.
• Shape Tools: Draw clean lines, arrows, rectangles, circles, and triangles effortlessly.
• Smart Eraser: Switch between partial pixel erasing and whole-stroke erasing, plus 50-step Undo/Redo.
• Vector Zoom: Pinch-to-zoom up to 500% with razor-sharp vector strokes.

📄 Native PDF, PowerPoint & Word Import
• Open and annotate PDF documents of any size with hardware-accelerated rendering.
• Built-in Offline Office Converter: Convert PowerPoint (.pptx, .ppt) and Word (.docx, .doc) files directly into annotatable PDFs completely offline on your device.
• "Open With" & Share Integration: Send files directly from WhatsApp, Files, or your school LMS into Notness.

📓 Custom Digital Notebooks & Page Manager
• Create unlimited notebooks with Grid, Lined, Dotted, or Blank paper templates.
• Switch seamlessly between Continuous Vertical Scroll and Single-Page modes.
• Visual Page Manager: Reorder, insert, duplicate, or delete pages with thumbnail previews.

✋ Stylus Mode & Palm Rejection
• Enable Stylus-Only Mode so your pen writes while single-finger touch pans the page—rest your palm naturally on the screen while writing.

📤 Export Annotated PDFs
• Export your notebooks and annotated slides as standard PDF files with all your handwriting embedded, ready to share or print.

📁 Organized Folders & Custom Themes
• Color-coded folders, instant search, and document type filters (PDFs, Images, Notebooks).
• Four carefully calibrated visual themes: Charcoal, Midnight, Cream, and Nordic.

☁️ Zero-Data-Loss & Cloud Sync
• Offline-First Atomic Storage: Every stroke is saved instantaneously to local storage—even without internet.
• Optional Cloud Backup: Sign in with Google, GitHub, or Email to back up and sync your folders, documents, and vector annotations across devices, or use Guest Mode offline.
```

---

## 4. Test Süreci İçin Sürüm Notları (Release Notes / What's New)

Google Play Console'da **Dahili Test / Kapalı Test (Internal / Closed Testing)** sürümü oluştururken `<tr-TR>` etiketleri arasına yapıştıracağınız metin:

```text
<tr-TR>
Notness v1.0.0 — İlk Test Sürümü!
• PDF, fotoğraf ve boş defterler (Kareli, Çizgili, Noktalı, Düz) üzerine vektörel kalemle not alma.
• Çevrimdışı PowerPoint (.pptx/.ppt) ve Word (.docx/.doc) belgelerini PDF'e dönüştürüp açma.
• Tükenmez kalem, dolma kalem, fırça, fosforlu kalem, geometrik şekil araçları ve kısmi/tam silgi.
• Stylus (S-Pen) avuç içi engelleme modu ve %500 yakınlaştırma.
• Çizimli PDF dışa aktarma (Export) ve paylaşma.
• Google, GitHub ve E-posta ile bulut yedekleme + çevrimdışı Misafir Modu.
</tr-TR>
```

---

## 5. Google Play Console "Uygulama İçeriği" (App Content) Beyanları

Google Play'de testi başlatabilmek için **Politika ve Programlar > Uygulama İçeriği** altındaki anketleri şu şekilde doldurmalısınız:

### A. Uygulama Erişimi (App Access)
Google inceleme ekibinin uygulamayı test edebilmesi için sorulur:
- **Seçim:** *"Uygulamamın bazı işlevleri kısıtlı (giriş gerektiriyor)"* VEYA *"Tüm işlevler özel bir erişim olmadan kullanılabilir"*
- **Önerilen Açıklama (Kısıtlı seçerseniz Google İnceleme Ekibi için Not):**
  > Uygulama açılışında **"Misafir Olarak Devam Et" (Continue as Guest)** butonu bulunmaktadır. Hesap oluşturmadan tüm not alma, PDF/Office açma, klasörleme ve dışa aktarma özellikleri tam kapasiteyle kullanılabilir. Bulut senkronizasyonunu test etmek isterseniz test hesabı: E-posta: `[test@ornek.com]` / Şifre: `[TestSifresi123]` (veya Google ile Giriş).

### B. Reklamlar (Ads)
- **Uygulamanız reklam içeriyor mu?** → **Hayır, uygulamam reklam içermiyor.**

### C. İçerik Derecelendirmesi (Content Rating - IARC)
- **Kategori:** Referans, Haber veya Eğitim / Üretkenlik (Utility, Productivity, Communication, or Other)
- **Şiddet, Cinsellik, Kumar, Kötü Dil, Uyuşturucu vb. tüm sorular:** **Hayır (No)**
- **Kullanıcıların birbirleriyle etkileşime girmesine (açık sosyal ağ/sohbet) izin veriyor mu?** **Hayır (No)** *(Yalnızca kullanıcının kendi özel bulut yedeklemesi vardır).*
- **Sonuç:** PEGI 3 / Tüm Yaşlar (Everyone).

### D. Hedef Kitle ve İçerik (Target Audience and Content)
- **Hedef Yaş Grubu:** **13-15, 16-17, 18 ve üzeri** *(Önemli İpucu: "9 yaş altı / 12 yaş altı" seçerseniz Google Play "Aile Politikası / Families Policy" devreye girer ve Google/GitHub OAuth girişlerinde ek yasal onaylar istenir. Bu nedenle **13 yaş ve üzeri** seçmeniz süreci çok hızlandırır).*
- **Mağaza girişiniz istemeden çocukların ilgisini çekebilir mi?** → **Hayır.**

### E. Haber Uygulaması / COVID-19 / Finans / Sağlık Beyanları
- **Tümü:** **Hayır / Uygulamam bu kategorilerden hiçbirine girmiyor.**

---

## 6. Veri Güvenliği (Data Safety) Formu Yanıtları

Uygulamada **Supabase Auth & Cloud Sync** (E-posta, Google, GitHub girişi ve belge yedekleme) bulunduğu için Google Play **Veri Güvenliği** formunu aşağıdaki gibi doldurun:

1. **Uygulamanız gerekli kullanıcı veri türlerinden herhangi birini topluyor veya paylaşıyor mu?**
   - **Evet** (Bulut yedekleme ve kullanıcı girişi için toplanıyor, üçüncü taraflarla reklam amaçlı paylaşılmıyor).
2. **Uygulamanız tarafından toplanan tüm kullanıcı verileri aktarım sırasında şifreleniyor mu (HTTPS/TLS)?**
   - **Evet** (Supabase HTTPS/TLS üzerinden şifrelenir).
3. **Kullanıcıların verilerinin silinmesini talep etmesi için bir yol sunuyor musunuz?**
   - **Evet** (Kullanıcı uygulama içinden belgelerini/klasörlerini silebilir veya destek e-postası üzerinden hesap/veri silme talebinde bulunabilir).

### İşaretlenecek Veri Türleri:

| Kategori | Veri Türü | Toplanıyor mu? | Paylaşılıyor mu? | Zorunlu mu? | Kullanım Amacı |
|---|---|---|---|---|---|
| **Kişisel Bilgiler** | **Ad (Name)** ve **E-posta Adresi (Email address)** | Evet | Hayır | **İsteğe Bağlı** (Misafir modu var) | Uygulama İşlevselliği (App functionality), Hesap Yönetimi (Account management) |
| **Kişisel Bilgiler** | **Kullanıcı Kimlikleri (User IDs)** | Evet | Hayır | **İsteğe Bağlı** | Uygulama İşlevselliği, Hesap Yönetimi |
| **Dosyalar ve Belgeler** | **Dosyalar ve Belgeler (Files and docs)** | Evet | Hayır | **İsteğe Bağlı** (Bulut senkronizasyonu açıldığında) | Uygulama İşlevselliği (Kullanıcının PDF ve notlarını kendi bulut hesabına yedeklemesi) |
| **Fotoğraflar ve Videolar** | **Fotoğraflar (Photos)** | Evet | Hayır | **İsteğe Bağlı** (Görsel üzerine not alıp buluta yedeklediğinde) | Uygulama İşlevselliği |

*(Not: Konum, Kişiler, Ses, Finansal Bilgiler, Cihaz Tanıtıcıları, Çökme Kayıtları vb. toplanmamaktadır — onları **işaretlemeyin**).*

---

## 7. Uygulama İzinleri (`AndroidManifest.xml` & Fotoğraf/Video İzin Politikası)

- `versionCode: 2` (`1.0.1`) itibarıyla `READ_MEDIA_IMAGES` ve `READ_EXTERNAL_STORAGE` izinleri `AndroidManifest.xml` dosyasından **kaldırılmıştır**; çünkü uygulama görsel ve PDF seçimi için Android'in kendi güvenli sistem seçicilerini (`ActivityResultContracts.GetContent` ve `OpenDocument`) kullanmaktadır ve geniş kapsamlı galeri iznine ihtiyaç duymamaktadır.
- Eğer Google Play Console'da eski `versionCode: 1` paketi yüklü olduğu için **"Medya görsellerini oku (`READ_MEDIA_IMAGES`)"** açıklama kutusu çıkarsa şu metni yapıştırabilirsiniz:
  ```text
  Notness bir ders notu ve belge işaretleme uygulamasıdır. Kullanıcıların kendi cihazlarındaki ders tahtası fotoğraflarını, taranmış ders notlarını ve görsel belgeleri uygulama içerisine aktararak üzerlerine stylus kalemle çizim yapabilmesi, bu görselleri çevrimdışı çalışma alanında düzenleyebilmesi ve harici uygulamalardan ("Birlikte Aç" / "Paylaş" ile) gönderilen görsel tabanlı ders materyallerini kesintisiz olarak açabilmesi için medya görsellerini okuma izni kullanılmaktadır.
  ```

---

## 8. Mağaza Görselleri Teknik Gereksinimleri (Graphic Assets)

Google Play Console mağaza sayfasını kaydetmek için şu görselleri yüklemeniz gerekir:

1. **Uygulama İkonu (App Icon):**
   - Boyut: **512 x 512 px**
   - Format: 32-bit PNG (Alfa kanallı), maksimum 1024 KB.
2. **Özellik Grafiği (Feature Graphic):**
   - Boyut: **1024 x 500 px**
   - Format: PNG veya JPEG, maksimum 15 MB.
   - *(Öneri: `#141111` Charcoal koyu arka plan üzerinde `#E63946` mercan kırmızısı vurguyla "Notness — PDF, Sunum ve Ders Notu Uygulaması" başlığı).*
3. **Telefon Ekran Görüntüleri (Phone Screenshots):**
   - Adet: **En az 2 adet** (Önerilen: 4–6 adet)
   - Oran: 16:9 veya 9:16 (Kenar uzunluğu 320 px ile 3840 px arasında, örn. `1080 x 1920 px`).
4. **Tablet Ekran Görüntüleri (7 inç ve 10 inç Tablet Screenshots):**
   - Uygulama tablet odaklı olduğu için **7 inç ve 10 inç tablet ekran görüntüleri** bölümüne de en az **2'şer adet** ekran görüntüsü (örn. `1920 x 1200 px` veya `2560 x 1600 px`) yüklemeniz önerilir.

---

## 9. Hazır Gizlilik Politikası Metni (Privacy Policy)

Google Play Console bir **Gizlilik Politikası URL'si** zorunlu tutar. Aşağıdaki metni bir GitHub Pages, Notion sayfası veya web sitenizde yayınlayıp linkini Google Play Console'a yapıştırabilirsiniz:

```markdown
# Notness Gizlilik Politikası (Privacy Policy)

**Son Güncelleme:** 12 Kasım 2026

**Notness** ("Uygulama"), kullanıcıların PDF belgeleri, Office dosyaları, görseller ve dijital defterler üzerinde not almasını sağlayan bir üretkenlik ve eğitim uygulamasıdır. Gizliliğiniz bizim için önemlidir.

### 1. Toplanan Veriler ve Kullanım Amacı
- **Çevrimdışı (Misafir) Kullanım:** Uygulamayı hesap oluşturmadan "Misafir Modu"nda kullandığınızda, oluşturduğunuz tüm klasörler, belgeler ve çizimler yalnızca kendi cihazınızın yerel depolama alanında saklanır; hiçbir sunucuya gönderilmez.
- **Hesap ve Bulut Senkronizasyonu (İsteğe Bağlı):** Google, GitHub veya E-posta adresinizle giriş yapmayı tercih ederseniz; kimlik doğrulaması ve cihazlar arası yedekleme sağlamak amacıyla **e-posta adresiniz, kullanıcı kimliğiniz (User ID) ve buluta yedeklediğiniz belgeler/çizimler** güvenli Supabase bulut altyapısında yalnızca sizin erişiminize açık (Row-Level Security ile izole edilmiş) olarak saklanır.

### 2. Cihaz İzinleri
- **Medya ve Dosya Erişimi:** Yalnızca sizin seçtiğiniz PDF, Office (.pptx, .docx) ve görsel dosyalarını uygulama içine aktarmak ve çizimli PDF olarak dışa aktarmak için kullanılır.
- **İnternet Erişimi:** Yalnızca isteğe bağlı kullanıcı girişi ve bulut yedekleme/senkronizasyon işlemleri için kullanılır.

### 3. Veri Paylaşımı ve Güvenlik
- Kullanıcı verileriniz hiçbir koşulda üçüncü taraflara satılmaz, reklam ağlarıyla paylaşılmaz veya reklam hedeflemesi amacıyla kullanılmaz.
- Aktarım sırasındaki tüm veriler HTTPS/TLS şifrelemesi ile korunmaktadır.

### 4. Veri Saklama ve Silme Talebi
- Uygulama içinden sildiğiniz belgeler ve klasörler hem cihazınızdan hem de (giriş yaptıysanız) bulut hesabınızdan silinir.
- Hesabınızın ve ilişkili tüm bulut verilerinizin tamamen silinmesini talep etmek için bizimle e-posta üzerinden iletişime geçebilirsiniz.

### 5. İletişim
Gizlilik politikamız veya veri silme talepleriniz için iletişim:
- **E-posta:** [BURAYA_DESTEK_EPOSTANIZI_YAZIN]
```

---

## 10. Google Play İmzalı AAB (`Android App Bundle`) ve Keystore Bilgileri

Google Play Console test veya üretim sürümüne yükleyeceğiniz **imzalı `.aab`** paketi ve **Release Keystore (Yükleme Anahtarı)** oluşturulmuştur:

| Alan | Değer |
|---|---|
| **Google Play'e Yüklenecek AAB Dosyası** | `app/build/outputs/bundle/release/app-release.aab` |
| **İmzalı Release APK Dosyası** | `app/build/outputs/apk/release/app-release.apk` |
| **Keystore Dosyası (Yedekleyin!)** | `notness-release-key.jks` *(Proje kök dizininde)* |
| **Key Alias** | `notness` |
| **Store / Key Password** | *(local.properties içinde: RELEASE_STORE_PASSWORD / RELEASE_KEY_PASSWORD)* |
| **SHA-1 Parmak İzi** | `22:1A:37:73:EC:95:8D:7A:91:0D:A2:1B:EA:7F:84:D2:A2:53:4E:E6` |
| **SHA-256 Parmak İzi** | `F8:97:D6:F5:44:D6:C2:67:F3:6E:DE:54:DA:07:24:CF:40:7F:D5:8C:EC:7E:AC:84:C9:A2:7C:04:E3:7B:90:07` |

> ⚠️ **Çok Önemli:** `notness-release-key.jks` dosyasını güvenli bir yere (örneğin bulut sürücünüze veya harici diskinize) yedekleyin. Google Play Console'a ilk `.aab` dosyasını bu anahtarla yükledikten sonra, gelecekteki tüm uygulama güncellemeleri (`versionCode: 2, 3...`) aynı anahtarla imzalanmak zorundadır.

