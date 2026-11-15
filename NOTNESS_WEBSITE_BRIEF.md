# Notness — Web Sitesi Geliştirme & Tasarım El Kitabı (Website Brief)

> **Bu belge ne için?**  
> Bu dosya, **Notness** uygulamasının resmi tanıtım/landing web sitesini sıfırdan geliştirecek, revize edecek veya iyileştirecek diğer yapay zeka ajanları (veya frontend geliştiricileri) için hazırlanmış **kapsamlı ürün, marka, özellik, metin (copywriting) ve tasarım rehberidir**.

---

## 1. Marka Kimliği & Ürün Özeti (Brand & Overview)

- **Uygulama Adı:** Notness
- **Slogan (TR):** *"Derslerin, belgelerin ve fikirlerin için pürüzsüz tablet not alma deneyimi."*
- **Slogan (EN):** *"The seamless handwriting, PDF & slide annotation app for Android tablets."*
- **Kısa Tanım:** Öğrenciler, araştırmacılar ve profesyoneller için geliştirilmiş; PDF, PowerPoint (.pptx), Word (.docx) ve dijital defterler üzerinde sıfır gecikmeli el yazısı, vektörel çizim ve avuç içi engelleme sunan, gizlilik ve çevrimdışı odaklı modern Android not alma uygulaması.
- **GitHub Deposu:** [https://github.com/ahsenpehlivan/Notness.git](https://github.com/ahsenpehlivan/Notness.git)
- **Paket Adı:** `com.notness`
- **Lisans / Fiyat:** Tamamen **Ücretsiz**, aboneliksiz, gizli kısıtlama veya reklam içermez.
- **Geliştirme Teknolojisi:** %100 Native Android (Kotlin, Jetpack Compose, Android Canvas Engine, Supabase).

---

## 2. Renk Paleti & Tasarım Dili (Design System)

Web sitesinde Notness'ın kendi uygulama temalarıyla birebir uyumlu modern, temiz, yüksek kontrastlı ve karanlık/aydınlık mod destekli bir stil kullanılmalıdır.

### Ana Marka Renkleri
| Renk Rolü | Hex Kodu | Açıklama / Kullanım |
|---|---|---|
| **Primary Accent (Mercan)** | `#E63946` | Notness ikonik aksan rengi. Butonlar, CTA'ler, parlayan vurgular. |
| **Accent Hover** | `#FF5260` | Butonların üzerine gelindiğindeki durum (Hover/Active). |
| **Accent Muted / Glow** | `rgba(230, 57, 70, 0.15)` | Arka plan ışıkları, rozet (badge) arka planları. |

### Charcoal Teması (Önerilen Ana Web Sitesi Arka Planı - Koyu Mod)
| Alan | Hex Kodu | Açıklama |
|---|---|---|
| **Background Dark** | `#141111` | Derin, sıcak kömür rengi ana gövde arka planı. |
| **Card / Surface** | `#1E1818` | Özellik kartları, navbar, modal arka planları. |
| **Card Inner / Input** | `#282020` | Kart içi küçük bölmeler, arama kutuları, kod blokları. |
| **Border / Glass** | `rgba(255, 255, 255, 0.12)` | İnce cam kenarlık efekti (`border-border/10`). |
| **Text Primary** | `#F9F6F6` | Başlıklar ve ana metinler (Maksimum kontrast). |
| **Text Secondary** | `#D6C7C7` | Açıklama paragrafları ve alt metinler. |
| **Text Muted** | `#9E8A8A` | Küçük etiketler, dipnotlar ve pasif linkler. |

### Cream Teması (Açık Mod Desteği İçin)
- **Bg Primary:** `#F6F4EE`
- **Surface / Card:** `#FFFFFF`
- **Text Primary:** `#0F172A`
- **Accent:** `#E63946`

### Tipografi
- **Başlık Fontu:** `Inter`, `Plus Jakarta Sans` veya `Outfit` (Modern, geometrik, net)
- **Gövde Fontu:** `Inter` veya `system-ui`
- **El Yazısı / Vurgu:** `Caveat` veya `Kalam` (Çizim hissiyatını web sitesinde hissettirmek için dekoratif kelimelerde kullanılabilir).

---

## 3. Temel Değer Önerisi & Çözülen Problemler (Why Notness?)

### Kullanıcıların Yaşadığı Acı Noktaları (Pain Points):
1. **Pahalı Abonelikler:** GoodNotes, Notability gibi uygulamaların yıllık yüksek abonelik ücretleri istemesi veya Android sürümlerinin çok hantal/web-view tabanlı olması.
2. **Android'de Kalem Gecikmesi & Avuç İçi Hataları:** Standart PDF okuyucularda elinizi ekrana yaslayamama ve kalemin gecikmeli gelmesi.
3. **Office Dosyaları İçin İnternet/Sunucu Zorunluluğu:** PowerPoint slaytlarını (.pptx) ve Word dosyalarını açmak için dosyaları üçüncü parti şüpheli sunuculara yüklemek zorunda kalınması.
4. **Veri Kaybı Korkusu:** Uygulama çöktüğünde yarım kalan ders notunun uçup gitmesi.

### Notness'ın Yanıtı:
- **%100 Native Performans:** Android Jetpack Compose ile sıfır gecikmeli Bézier eğrili çizim motoru.
- **Cihaz İçi Çevrimdışı Office Dönüştürücü:** İnternetsiz, hiçbir sunucuya yüklemeden .pptx, .ppt, .docx dosyalarını saniyeler içinde çizilebilir PDF'e dönüştürür.
- **Donanımsal Palm Rejection:** Stylus modu açıkken parmak sadece kaydırır, yalnızca kalem çizer. Elinizi kağıda koyar gibi ekrana koyabilirsiniz.
- **Sıfır Veri Kaybı (Atomic Writes):** Her kalem darbesi disk üzerinde atomik olarak güvenceye alınır.
- **Aboneliksiz, Reklamsız & Tamamen Ücretsiz:** Öğrencilerin bütçesini zorlamayan bağımsız açık ekosistem.

---

## 4. Öne Çıkan Özellikler (Feature Matrix & Showcase)

Web sitesinde "Özellikler" (Features / Bento Grid) bölümüne yerleştirilecek ana başlıklar:

### 1. 🖊️ Gelişmiş Vektörel Çizim & Kalem Motoru
- **Tükenmez Kalem (Ballpoint):** Doğal Bézier eğrileriyle gecikmesiz, jilet gibi pürüzsüz el yazısı.
- **Dolma Kalem & Fırça:** Kalem basıncına ve hızına duyarlı estetik kaligrafi çizgileri.
- **Akıllı Fosforlu Kalem (Multiply Highlighter):** PDF metninin veya arkadaki yazının üstünü kapatmaz; gerçek fosforlu kalem gibi altını saydam vurgular.
- **Geometrik Şekil Araçları:** Düz çizgi, yön oku, dikdörtgen, kusursuz çember/daire ve üçgen araçları.
- **Çift Modlu Akıllı Silgi:** İster piksel bazlı kısmi silgi ile hata düzeltin, ister tek dokunuşta tüm çizgiyi silin.
- **50 Adım Geri/İleri Al (Undo/Redo)** ve **%500 Vektörel Zoom** (Yazılar ne kadar büyütülürse büyütülsün piksellenmez).

### 2. 📄 Çevrimdışı Office & PDF Motoru (Game-Changer Özellik)
- **İnternetsiz PPTX, PPT, DOCX, DOC Desteği:** Sunucuya ihtiyaç duymadan slaytları ve Word belgelerini cihaz içinde PDF'e dönüştürür.
- **Tek Tıkla İçe Aktarma:** WhatsApp, Telegram, Google Drive, Moodle veya Okul LMS portalından "Notness ile Aç" diyerek doğrudan derse başlayabilme.
- **Hasarlı / Şifreli PDF Kurtarma:** Bozuk başlıkları onaran dahili PDF çözümleyici.

### 3. ✋ Gerçekçi Avuç İçi Engelleme (Palm Rejection & S-Pen)
- **Stylus Modu:** Parmak dokunuşları yalnızca sayfayı kaydırır ve zoom yapar; sadece S-Pen / aktif kalem ucu not yazar.
- **Parmak Modu:** Kalem yanınızda yoksa parmakla serbest karalama ve not alma imkanı.

### 4. 📓 Defter Şablonları & Görsel Sayfa Yöneticisi
- **4 Kağıt Şablonu:** 
  - 📐 **Kareli (Grid):** Sayısal dersler, formüller, grafik ve geometri için.
  - 📝 **Çizgili (Lined):** Sözel dersler, özet çıkarma ve kompozisyon için.
  - ⚪ **Noktalı (Dotted):** Bullet journal ve planlama için.
  - 📄 **Düz (Blank):** Serbest çizim, zihin haritaları ve karalamalar için.
- **Görsel Sayfa Düzenleyici (Grid View):** Sayfaları küçük resimler halinde görüntüleme, sayfaları sürükleyip yer değiştirme, çoğaltma, araya sayfa ekleme ve silme.
- **Görünüm Seçenekleri:** Dikey sürekli akış (Continuous Scroll) veya tek tek sayfa çevirme.

### 5. 📤 Çizimli PDF Dışa Aktarma (Export)
- Alınan tüm el yazısı notlar, renkler ve şekiller orijinal belgenin üzerine işlenerek tek tıkla standart PDF olarak dışa aktarılır.
- Arkadaşlarla paylaşma, yazdırma veya hocaya ödev gönderme için hazır.

### 6. 📁 Renkli Klasörleme & Hızlı Arama
- Her derse, döneme veya projeye özel renk kodlu klasörler ("Tıp 101", "Fizik II", "Hukuk Notları").
- Dosya türü filtreleri (Tümü, PDF'ler, Görseller, Boş Defterler).
- İsme göre anında canlı arama.

### 7. ☁️ Sıfır Veri Kaybı & İsteğe Bağlı Bulut Yedekleme
- **Misafir Modu:** Hesap açmadan %100 çevrimdışı kullanım.
- **Bulut Senkronizasyonu (Supabase):** Google, GitHub veya E-posta ile giriş yaparak tüm kütüphaneyi bulutta güvenle yedekleme.
- **Veri Güvenliği:** Notlarınız üçüncü şahıslara satılmaz; sadece sizin kontrolünüzdedir.

---

## 5. Rakiplerle Karşılaştırma Tablosu (Comparison Section)

Web sitesine eklenecek karşılaştırma tablosu için içerik:

| Özellik | Notness | Samsung Notes | GoodNotes (Android) | OneNote |
|---|:---:|:---:|:---:|:---:|
| **Fiyat / Model** | **%100 Ücretsiz & Reklamsız** | Cihaza Bağlı (Yalnızca Samsung) | Ücretli / Abonelik | Ücretsiz / Karmaşık |
| **Cihaz Bağımsızlığı** | **Tüm Android Tablet & Telefonlar** | Sadece Samsung | Tüm Cihazlar (Webview) | Tüm Cihazlar |
| **Çevrimdışı Office (.pptx, .docx)** | **Var (Cihaz İçi)** | Yok (Yalnızca PDF/Görsel) | Yok (Önce çevrilmeli) | Kısmi |
| **Vektörel Çizim & Kalem Hızı** | **Ultra Düşük Gecikme (Native)** | Hızlı | Yavaş (Web tabanlı hissi) | Orta |
| **Multiply Fosforlu Kalem** | **Var (Metni Kapatmaz)** | Var | Var | Kısmi |
| **Palm Rejection (Stylus Modu)** | **Var** | Var | Kısmi | Var |
| **Zorunlu Hesap Açma** | **Yok (Misafir Modu Açık)** | Samsung Hesabı Şart | Hesap Şart | Microsoft Hesabı Şart |
| **Çizimli PDF Export** | **Var (Tek Tıkla)** | Var | Var | Zor |

---

## 6. Önerilen Web Sitesi Sayfa Mimarisi (Page Structure)

Modern bir SaaS / App Landing Page mimarisi:

```
[1. Sticky Navbar]
├── Logo (Notness İkonu + İsmi)
├── Menü Linkleri: Özellikler, Çevrimdışı Office, Karşılaştırma, SSS
└── CTA Butonu: "Hemen İndir (APK)" + GitHub İkonu

[2. Hero Section]
├── Badge: "🚀 Android İçin Yeni Nesil Not Alma Uygulaması — v1.0 Çıktı"
├── H1: "Dersler, Slaytlar ve Notların İçin Pürüzsüz Kalem Deneyimi."
├── Paragraf: PDF, PowerPoint, Word ve dijital defterlerin üzerine elinizle not alın. Sıfır gecikme, akıllı avuç içi engelleme ve çevrimdışı özgürlük.
├── CTA Grubu: 
│   ├── Birincil: "Ücretsiz İndir (APK v1.0)" [İndirme ikonuyla]
│   ├── İkincil: "Google Play Store (Yakında)" [Mağaza rozeti/gri]
│   └── Üçüncül: "GitHub Deposu" [Yıldız sayısı / Fork]
└── Hero Görseli / Tablet Mockup (Notness açık tablet ekranı, renkli kalemler, PDF üzerinde çizim)

[3. Quick Highlight Strip / Social Proof]
├── "⚡ Sıfır Kalem Gecikmesi"
├── "🔒 %100 Gizlilik & Çevrimdışı Çalışma"
├── "📂 PPTX & DOCX Dahili Çevirici"
└── "💎 %100 Ücretsiz & Açık Ekosistem"

[4. Bento Grid / Özellik Vitrini]
├── Kutu 1 (Geniş): Gerçekçi Kalem & Vektör Motoru (Bézier eğrileri, Multiply fosfor, şekiller)
├── Kutu 2: Cihaz İçi Office Dönüştürücü (.pptx ve .docx dosyalarını anında aç)
├── Kutu 3: Avuç İçi Engelleme (Stylus Modu ile elini ekrana rahatça yasla)
├── Kutu 4: Dijital Defter Şablonları (Kareli, Çizgili, Noktalı, Düz kağıt)
└── Kutu 5: Çizimli PDF Olarak Dışa Aktar ve Paylaş

[5. Derinlemesine İnceleme: Çevrimdışı Office Özelliği]
├── "Slaytları açmak için bilgisayara veya internete ihtiyacınız yok."
└── Görsel illüstrasyon: .pptx dosyası -> Notness -> Kalemle çizim

[6. Karşılaştırma Tablosu (Notness vs Diğerleri)]
└── Yukarıdaki Madde 5'teki karşılaştırma tablosunun şık görsel hali.

[7. Kullanım Senaryoları (Kimler İçin?)]
├── 🎓 Üniversite & Lise Öğrencileri (Ders slaytları, soru çözümleri, formül defterleri)
├── 🔬 Akademisyenler & Öğretmenler (Ödev inceleme, sunum üzerinde canlı ders anlatımı)
└── 💼 Mühendis & Profesyoneller (Teknik çizimler, toplantı tutanakları, şablonlar)

[8. Sıkça Sorulan Sorular (FAQ - Accordion)]
├── Uygulama gerçekten ücretsiz mi?
├── Hangi Android cihazlarda çalışır?
├── Stylus veya S-Pen olmadan parmakla kullanabilir miyim?
├── PowerPoint ve Word dosyalarını açarken internet gerekiyor mu?
└── Notlarım nereye kaydediliyor?

[9. Final CTA (Call to Action Banner)]
├── "Ders çalışırken kağıt israfına ve gecikmeli uygulamalara son verin."
└── "Notness'ı Bugün Ücretsiz Deneyin" -> [APK İndir Butonu]

[10. Footer]
├── Notness Logosu & Telif Hakkı (© 2026 Notness)
├── Linkler: GitHub, Sürüm Notları, Gizlilik Politikası, İletişim
└── "Öğrenciler ve üretken beyinler için tutkuyla geliştirildi."
```

---

## 7. Web Sitesi İçin Hazır Metinler (Ready Copywriting)

### Hero Bölümü
- **Başlık (TR):**  
  `Tabletinizi Gerçek Bir Ders Defterine ve PDF İşaretleyiciye Dönüştürün.`
- **Alt Başlık (TR):**  
  `Notness; PDF, PowerPoint ve Word belgeleri üzerine sıfır gecikmeli kalemle not almanızı sağlayan, gelişmiş avuç içi engelleme ve dijital defter şablonlarıyla donatılmış modern Android uygulamasıdır.`
- **Hero (EN):**  
  `Turn Your Tablet Into The Ultimate Digital Notebook & PDF Annotator.`  
  `Zero-latency vector inking, native offline PowerPoint/Word import, and smart palm rejection — built specifically for students and professionals.`

### Buton Metinleri (CTAs)
- `Ücretsiz APK İndir (v1.0.0)`
- `Doğrudan İndir (.apk)`
- `Google Play'den İndir (Çok Yakında)`
- `GitHub'da Yıldızla ⭐`
- `Özellikleri Keşfet ↓`

### Sıkça Sorulan Sorular (FAQ) İçeriği

1. **S: Notness tamamen ücretsiz mi? Abonelik var mı?**  
   *C: Evet, Notness tamamen ücretsizdir. Aylık veya yıllık abonelik, reklam veya özellik kısıtlaması yoktur.*

2. **S: Hangi Android sürümlerini destekler?**  
   *C: Android 8.0 (Oreo) ve üzerindeki tüm Android tablet ve telefonlarda çalışır. Android 13, 14, 15 ve 16 için tam optimize edilmiştir.*

3. **S: Stylus kalemim (S-Pen vb.) yoksa parmakla kullanabilir miyim?**  
   *C: Evet! Notness'ta hem "Stylus Modu" hem de "Parmak Modu" bulunur. Kaleminiz olmadığında parmağınızla da özgürce not alabilir ve çizebilirsiniz.*

4. **S: PowerPoint (.pptx) ve Word (.docx) dosyalarını açarken internet bağlantısı gerekir mi?**  
   *C: Hayır! Notness, cihaz içi özel çevrimdışı dönüştürücüye sahiptir. Belgeleriniz hiçbir harici sunucuya gitmez, internet bağlantısı olmadan doğrudan tabletinizde açılır ve çizime hazır hale gelir.*

5. **S: Notlarımı ve çizimlerimi arkadaşlarımla nasıl paylaşabilirim?**  
   *C: Çizim ekranındaki "Dışa Aktar (PDF)" butonuna basarak, aldığınız tüm el yazısı notlar ve şekillerle birlikte tek bir PDF dosyası olarak WhatsApp, e-posta veya Drive üzerinden paylaşabilirsiniz.*

6. **S: Notlarım güvende mi? Cihazımı değiştirirsem notlarım kaybolur mu?**  
   *C: Notness atomik yazma teknolojisi kullanır; çizim yaparken şarjınız bitse bile veriniz kaybolmaz. Ayrıca Google, GitHub veya E-posta hesabınızla oturum açarak tüm kütüphanenizi güvenli buluta yedekleyebilirsiniz.*

---

## 8. Teknik Bilgiler, Dosya Yolları & Varlıklar (Assets)

Web sitesini yapacak ajan veya geliştirici için projede bulunan hazır varlıklar:

- **Uygulama İkonu (1024x1024):** `google_play_icon_1024x1024.png`
- **Uygulama İkonu (512x512):** `google_play_icon_512x512.png`
- **Hazır İndirilebilir APK Dosyası:** `Notness-debug.apk` (veya `app/build/outputs/apk/debug/app-debug.apk`)
- **Doğrudan GitHub İndirme / Release URL Örneği:** `https://github.com/ahsenpehlivan/Notness/releases`
- **Destek & İletişim E-posta Örneği:** `support@notness.app` veya GitHub Issues

---

## 9. Web Ajanına Özel Talimatlar (Direct Instructions for the Website Agent)

Eğer bu dokümanı okuyan ajan Notness web sitesini yazıyorsa (React, Next.js, Vite, Tailwind CSS, Astro veya HTML/CSS/JS ile):

1. **Karanlık Mod Varsayılan Olsun:** Uygulamanın Charcoal (`#141111`) teması teknolojik ve estetik bir hava katar. Ana arka planı koyu kömür, vurguları Mercan (`#E63946`) yap.
2. **Cam Efekti (Glassmorphism):** Navbar ve özellik kartlarında `backdrop-blur-md` ile yarı saydam koyu arka plan ve ince `rgba(255,255,255,0.1)` kenarlıklar kullan.
3. **İnteraktif Önizleme / Çizim Alanı Ekle:** Mümkünse web sitesinin Hero veya Demo alanında kullanıcının fareyle/parmakla çizebileceği küçük bir HTML5 Canvas interaktif tahtası koy (bu, web sitesini olağanüstü çekici kılar!).
4. **Mobil & Tablet Uyumlu Responsive Tasarım:** Web sitesini ziyaret edenlerin büyük kısmı tablet veya telefondan geleceğinden `%100 responsive` yap.
5. **SEO & Meta Etiketleri:** 
   - Title: `Notness — Android Tablet İçin Yeni Nesil PDF & Not Alma Uygulaması`
   - Description: `PDF, PowerPoint, Word ve dijital defterler üzerinde sıfır gecikmeli kalem deneyimiyle ders notu alın. Avuç içi engelleme, çevrimdışı Office dönüştürücü ve tamamen ücretsiz.`
   - Keywords: `not alma uygulaması, android tablet not alma, pdf üzerine not alma, s-pen ders notu, goodnotes android alternatifi, pptx pdf dönüştürücü, el yazısı not, notness`
