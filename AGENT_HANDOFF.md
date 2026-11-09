# 🤖 NOTNESS — TAM AI AGENT DEVİR KILAVUZU

> **Bu Belgenin Amacı:**
> Bu belge, projeyi devralacak **yeni kullanıcının yapay zeka kodlama asistanı (AI Agent)** için hazırlanmış eksiksiz bir teknik el kitabıdır. Proje sahibi yazılımı bilmemektedir; tüm derleme, hata ayıklama ve yeni özellik ekleme adımlarını **sen (yeni Agent)** yürüteceksin. Kullanıcı senden APK ister, sen üretirsin. Kod sorusu sormaz. Bu belgede mimari, çözülmüş kritik bug'lar, hassas API anahtarları, her dosyanın tam işlevi ve yol haritası yer almaktadır.

---

## 📌 1. Proje Özeti

| Alan | Değer |
|---|---|
| **Uygulama Adı** | Notness |
| **Paket Adı** | `com.notness` |
| **Proje Dizini** | `c:\Users\Ahsen\Desktop\projects\NotsenAgust` |
| **APK Çıktı Yolu** | `app/build/outputs/apk/debug/app-debug.apk` |
| **Hedef** | Ders PDF'leri ve fotoğrafları üzerine tablet/telefonda kalemle not alan öğrenci |
| **Android** | minSdk 26, targetSdk 36, compileSdk 36 |
| **Dil / Framework** | %100 Kotlin + Jetpack Compose (Material 3) |
| **Kotlin** | 2.4.0 |
| **Gradle** | 9.4.1 + AGP 9.2.1 |

---

## 🔑 2. Hassas Yapılandırma Bilgileri

Kullanıcı bu bilgilerin bu belgede açıkça yer almasına izin vermiştir.

### `local.properties` (Proje kök dizininde, git'e göndermeyeceksin)
```properties
sdk.dir=C\:\\Users\\Ahsen\\AppData\\Local\\Android\\Sdk
SUPABASE_URL=https\://lzjtnelvlqxjrtcubpba.supabase.co
SUPABASE_ANON_KEY=eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Imx6anRuZWx2bHF4anJ0Y3VicGJhIiwicm9sZSI6ImFub24iLCJpYXQiOjE3NzczODI1NjMsImV4cCI6MjA5Mjk1ODU2M30.McL_nmwwxKByN2wDbIA17vkq3dN1DAe4bi3Z5tmlIcY
GOOGLE_WEB_CLIENT_ID=848180642106-rmih4ruc7kb3veeeork5rg2m7hm160k5.apps.googleusercontent.com
```

> **Önemli:** `local.properties` dosyasını okuyan `app/build.gradle.kts` bu değerleri `BuildConfig.SUPABASE_URL`, `BuildConfig.SUPABASE_ANON_KEY` ve `BuildConfig.GOOGLE_WEB_CLIENT_ID` olarak APK'ya gömer. `GOOGLE_WEB_CLIENT_ID`, Notsen Supabase GoTrue üzerindeki Google OAuth Web Client ID ile birebir aynı olmalıdır (`624790572416-...` gibi farklı proje ID'si kullanılırsa yerel Credential Manager Google girişi reddedilir).

### Notness Ortak Hesap Sistemi & Web Ayrımı
Notness Web, Notness Mobil ve Notness Tablet (`com.notness`) aynı Supabase projesindeki ortak `auth.users` tablosunu paylaşır (Google, GitHub ve E-posta/Şifre ile tek hesap). Ancak üç kritik kural uygulanır:
1. **Google & GitHub OAuth Akışı (`c.auth.signInWith(Google)` / `Github`):** Notsen Mobil (`com.notsen`) ile birebir aynı şekilde doğrudan Supabase OAuth Custom Tab akışı kullanılır (`install(Auth) { scheme = "notsen"; host = "auth" }`). Yerel Android `CredentialManager` (`GetGoogleIdOption`) **kullanılmaz**, çünkü Google Cloud Console'da her geliştirici/release SHA-1 sertifikası tanımlı olmadığında Play Services hesap seçildikten sonra `RESULT_CANCELED` (`GetCredentialCancellationException`) döndürerek girişi sessizce iptal eder.
2. **OAuth Deep Link (`notsen://auth`) & Anlık JWT Çözümleme:** Mobil `signUpWith(Email)` ve `resetPasswordForEmail` çağrılarına `redirectUrl = "notsen://auth"` verilir; Google/GitHub girişleri varsayılan `notsen://auth` şemasını kullanır. `FlowType.IMPLICIT` geri dönüşlerinde (`notsen://auth#access_token=...`) `session.user` başlangıçta `null` geldiği için `SupabaseSyncManager.applyAuthenticatedSession()` önce `access_token` JWT içinden `sub`, `email` ve `user_metadata` alanlarını 0ms'de çözerek ana ekranı anında açar, ardından arka planda `retrieveUserForCurrentSession(updateSession = true)` ile tam profil verisini günceller.
3. **Tablo, Storage ve Yerel Çalışma Alanı İzolasyonu:** Bu uygulama Supabase'de **yalnızca şu üç izole tabloyu ve özel Storage bucket'ını** kullanır (`user_id = auth.uid()` katı RLS ile):
   - `notsen_tablet_folders` (Klasörler — her zaman benzersiz UUID `id` kullanılır, statik klasör ID'si kullanılmaz)
   - `notsen_tablet_docs` (Belge metadata'sı — defter şablonu `NOTEBOOK:<TEMPLATE>` formatında saklanır)
   - `notsen_tablet_annotations` (Sayfa çizimleri ve vektör vuruşları - JSON formatında)
   - `notsen_tablet_files` (Özel Supabase Storage bucket — PDF ve görsel ikili dosyaları `{user_id}/{doc_id}.pdf` veya `.jpg` olarak yedekler; cihaz değişiminde otomatik indirir)

SQL kurulum betiği: `supabase_tablet_setup.sql` (proje kökünde). Bu SQL'in Supabase Dashboard > SQL Editor üzerinden çalıştırılmış olması gerekir.

### Sıfır Veri Kaybı (Zero-Data-Loss) Mimarisi
- **Atomik Disk Kaydı (`fd.sync()` + `.bak` Kurtarma):** `StorageManager` ve `NotesRepository`, her yazma işleminde benzersiz `.tmp` dosyasına yazar, `output.fd.sync()` ile donanım diskine flush eder, önceki sağlam dosyayı `.bak` olarak korur ve `ATOMIC_MOVE` ile hedefe taşır. Ani pil bitmesi veya çökme sonrası bozuk JSON algılanırsa otomatik olarak `.bak` yedeğinden kurtarılır.
- **Yalnızca Değişen Sayfaları Yazma (`dirtyPages`):** `CanvasState` yalnızca gerçekten çizim/silme/taşıma yapılan sayfaları `dirtyPages` kümesinde işaretler; yüklenmemiş sayfalar (ör. PDF açılıp hemen geri çıkıldığında Sayfa 0) asla boş listeyle ezilmez.
- **Uygulama Kapsamlı Kayıt & Yaşam Döngüsü Senkronizasyonu:** Çizgi bitimi kayıtları UI scope yerine iptal edilemeyen `NotnessApplication.applicationScope` üzerinde `Mutex` ile sıralı çalışır. Ayrıca çizim sırasında 4 saniyelik debounce ile ve ekran kilitlendiğinde / arka plana atıldığında (`Lifecycle.Event.ON_STOP`) otomatik yerel flush + bulut senkronizasyonu tetiklenir.

---

## 🏗️ 3. Mimari ve Dosya Haritası

```
c:\Users\Ahsen\Desktop\projects\NotsenAgust\
├── local.properties              ← Supabase keys + SDK path (ASLA git'e gönderme)
├── gradle.properties             ← -Xmx3072m (3GB heap — kaldırma, build çöker)
├── settings.gradle.kts
├── build.gradle.kts              ← Root build file
├── supabase_tablet_setup.sql     ← Supabase tablo kurulum SQL'i
├── AGENT_HANDOFF.md              ← (Bu belge)
├── README.md                     ← Kullanıcıya yönelik özellik açıklamaları
└── app/
    ├── build.gradle.kts          ← Tüm dependencies buraya
    └── src/main/
        ├── AndroidManifest.xml   ← READ_MEDIA_IMAGES, INTERNET, hardwareAccelerated=true
        └── java/com/notness/
            ├── MainActivity.kt           ← enableEdgeToEdge + statusBarsPadding + navBarsPadding
            ├── NotnessApplication.kt     ← Singleton DI (StorageManager, NotesRepository, SupabaseSyncManager)
            ├── data/
            │   ├── model/
            │   │   ├── Document.kt       ← Belge modeli (PDF/IMAGE/NOTEBOOK, pageCount, filePath, folderId...)
            │   │   ├── Folder.kt         ← Klasör modeli (id, name, colorHex, icon)
            │   │   └── DrawingStroke.kt  ← ToolType enum, StrokePoint, DrawingStroke, CanvasPageData
            │   └── repository/
            │       ├── StorageManager.kt       ← Dosya I/O (PDF/img import, page JSON save/load, thumbnail)
            │       ├── NotesRepository.kt      ← library_metadata.json ile CRUD, StateFlow
            │       └── SupabaseSyncManager.kt  ← Supabase bulut senkronizasyon (opsiyonel)
            ├── engine/
            │   ├── canvas/
            │   │   ├── CanvasState.kt          ← Aksiyon tabanlı Undo/Redo, çoklu sayfa yönetimi, dikey akış
            │   │   ├── TabletDrawingCanvas.kt  ← Dikey sürekli akış, culling, pinch-to-zoom, pan, stylus modu
            │   │   └── PaperBackgroundDrawer.kt ← GRID/LINED/DOTTED/BLANK kağıt şablonları
            │   └── pdf/
            │       ├── PdfRendererHelper.kt        ← Thread-safe PdfRenderer, sayfa oranları, thumbnail üretimi
            │       ├── PdfExportHelper.kt          ← Çizimli PDF dışa aktarma (Export)
            │       ├── OfficeToPdfConverter.kt     ← Cihaz içi çevrimdışı .pptx ve .docx -> PDF dönüştürücü motor
            │       └── LegacyOfficePdfConverter.kt ← Cihaz içi eski .ppt ve .doc (OLE2 97-2003) -> PDF dönüştürücü
            └── ui/
                ├── components/
                │   ├── ColorPickerDialog.kt    ← 24 renk paleti + RGB kaydırıcı
                │   └── Dialogs.kt              ← Yeni Klasör, Yeni Defter, Klasöre Taşı diyalogları
                ├── editor/
                │   └── NoteEditorScreen.kt     ← Dikey akış / tek sayfa geçişi, el aracı, 2-katmanlı toolbar
                ├── home/
                │   └── HomeScreen.kt           ← Telefon (Drawer) & Tablet (Split) uyarlanabilir ana ekran
                ├── settings/
                │   └── SettingsDialog.kt       ← Stylus tercihi, Supabase durumu, istatistikler
                └── theme/
                    ├── Color.kt
                    └── Theme.kt
```

---

## ⚙️ 4. Derleme Talimatları

PowerShell terminalinden:

```powershell
# Proje dizinine geç
cd "c:\Users\Ahsen\Desktop\projects\NotsenAgust"

# Hızlı derleme kontrolü (APK üretmez, sadece Kotlin kodu derler)
.\gradlew.bat compileDebugKotlin

# APK üret (uzun sürer, ~1-2 dk)
.\gradlew.bat assembleDebug
```

APK her zaman şurada çıkar: `app/build/outputs/apk/debug/app-debug.apk`

### Makine Gereksinimleri (Bu Bilgisayar İçin)
| Gereksinim | Değer |
|---|---|
| Java | JDK 21 (`C:\Program Files\Java\jdk-21`) |
| Android SDK | `C:\Users\Ahsen\AppData\Local\Android\Sdk` |
| Gradle JVM Heap | **3072 MB minimum** (`gradle.properties` içinde `-Xmx3072m`) |

> ⚠️ `gradle.properties` içindeki `-Xmx3072m`'yi küçültme! 3072MB altında build ortasında GC çökmesi yaşanıyor (yaşandı, düzeltildi).

---

## 🧩 5. Bağımlılık Versiyonları (`gradle/libs.versions.toml`)

```toml
[versions]
kotlin = "2.4.0"
agp = "9.2.1"
compose-bom = "2025.06.00"
supabase-bom = "3.6.0"
ktor = "3.1.3"
coil = "2.7.0"
kotlinx-serialization = "1.8.1"
kotlinx-coroutines = "1.10.2"
```

---

## 🔬 6. Her Dosyanın Tam İşlevi

### `data/model/DrawingStroke.kt`

```kotlin
enum class ToolType {
    PEN,            // Tükenmez kalem (Bézier, pürüzsüz)
    FOUNTAIN,       // Dolma kalem (basınca göre genişlik değişir ×1.25)
    BRUSH,          // Fırça (basınca göre genişlik değişir ×1.5)
    HIGHLIGHTER,    // Fosforlu (alpha=0.38, BlendMode.Multiply, StrokeCap.Square)
    SHAPE_LINE,     // Düz çizgi (2 nokta)
    SHAPE_ARROW,    // Ok (çizgi + arrowhead)
    SHAPE_RECTANGLE, // Dikdörtgen (2 köşe noktası)
    SHAPE_CIRCLE,   // Daire/Elips (bounding box 2 nokta)
    SHAPE_TRIANGLE, // Üçgen (bounding box 2 nokta)
    ERASER          // Silgi
}

data class DrawingStroke(
    val id: String,
    val points: List<StrokePoint>, // Shape araçları için sadece [başlangıç, bitiş] saklar
    val colorHex: Long,            // ARGB long (color.toArgb().toLong() ile kaydedilir)
    val strokeWidth: Float,
    val tool: ToolType,
    val alpha: Float               // Highlighter için 0.38f, diğerleri 1.0f
)
```

### `data/repository/StorageManager.kt`

Dosya sistemi I/O yöneticisi:
- **`filesDir/documents/`** → PDF ve görsel dosyalar (`{docId}.pdf`, `{docId}.jpg`)
- **`filesDir/annotations/`** → Sayfa başına JSON dosyaları (`{docId}_p{pageIndex}.json`)
- **`filesDir/thumbnails/`** → Küçük resimler (`{docId}_thumb.jpg`)
- `savePageAnnotations()` → Atomik yaz (önce `.tmp` yaz, sonra `.json`'a rename et)
- `deleteDocumentFiles()` → Belge silindiğinde tüm annotation JSON'larını da temizler

### `engine/canvas/CanvasState.kt`

Tüm tuval durumunu yöneten sınıf (Çoklu sayfa ve alt alta dikey sürekli akış destekli):

```kotlin
class CanvasState {
    val pageStrokesMap = mutableStateMapOf<Int, List<DrawingStroke>>() // Sayfa bazında çizgiler
    var isContinuousMode: Boolean                        // Alt alta dikey sürekli akış modu (varsayılan: true)
    var isHandToolActive: Boolean                        // Kaydırma / el aracı modu (tek parmakla kaydırır)
    var activeTool: ToolType                             // Aktif araç
    var activeColor: Color                               // Aktif renk
    var strokeWidth: Float                               // Kalem kalınlığı (1-30px)
    var highlighterWidth: Float                          // Fosforlu kalınlık (24px varsayılan)
    var eraserWidth: Float                               // Silgi çapı (20px varsayılan)
    var stylusOnlyMode: Boolean                          // Palm rejection modu
    var zoom: Float                                      // 0.4x - 5.0x arası
    var panOffset: Offset                                // Pan konumu

    // Undo/Redo: action-based (AddStroke, RemoveStrokes, ClearAll - sayfa indeksli)
    fun undo(): Int?      // Son aksiyonu geri alır, etkilenen sayfa indeksini döner
    fun redo(): Int?      // redoStack'ten son aksiyonu yeniden uygular
    fun clearPage(pageIndex: Int): Int? // İlgili sayfayı temizler
}
```

### `engine/canvas/TabletDrawingCanvas.kt`

`pointerInteropFilter` ile ham `MotionEvent` yakalar:
- **Dikey Akış (Alt alta)**: Tüm sayfalar `pageBoundsList` ile alt alta dizilir (aralarında 48px boşluk).
- **Culling (Performans)**: Yalnızca ekranda görünen (ve yakınındaki) sayfalar çizilir; GPU ve bellek optimize edilir.
- **2+ parmak** → pinch-to-zoom (0.4x–5.0x) + pan
- **Stylus modu aktif + parmak** VEYA **El Aracı (Hand tool)** → tek parmakla sayfaları kaydırır.
- **Tek parmak / stylus (kalem seçiliyken)** → dokunulan sayfanın yerel koordinatlarına çizim yapar.
- **Highlighter** özel render: `BlendMode.Multiply` + `StrokeCap.Square` (yarı saydam, kağıt dokusunu gösterir).

### `ui/editor/NoteEditorScreen.kt`

**Dikey Akış ve Çoklu Sayfa Mimarisi:**
- Kullanıcı tek tıkla **Dikey Akış (Alt alta)** ile **Tek Sayfa** modları arasında geçiş yapabilir (üst bardaki görünüm butonu).
- Sayfalar kaydırıldıkça üst bardaki sayfa sayacı ("Sayfa X / Y") anlık olarak güncellenir.
- PDF sayfalarının bitmap'leri görünür sayfa civarında dinamik olarak yüklenir, uzak sayfalar bellekten düşürülür (OOM engelleme).
- Her çizim hamlesi (`onStrokeFinished`) anında arka planda ilgili sayfanın JSON dosyasına otomatik kaydedilir.

---

## ⚠️ 7. KRİTİK BUGLAR VE ÇÖZÜMLERİ (Bunları tekrar yapma!)

### Bug 1: Renk Her Zaman Siyah Çıkıyor
- **Sebep:** `color.value.toLong()` Compose'un 64-bit dahili renk uzayını döndürür, Android `Canvas.drawPath()` bunu `int`'e dönüştürürken bozulur.
- **Çözüm:** Her zaman `color.toArgb().toLong()` ile kaydet, `Color(stroke.colorHex.toInt())` ile oku.
- **Dosya:** `CanvasState.kt` → `startStroke()` fonksiyonu

### Bug 2: Tüm Sayfalarda Aynı Çizim Görünüyor
- **Sebep:** `DisposableEffect(currentPageIndex).onDispose` çalışırken `currentPageIndex` zaten yeni değere sahiptir; eski sayfanın çizimleri yeni sayfanın dosyasına yazılır.
- **Çözüm:** Çizimler her sayfa için `pageStrokesMap[pageIndex]` içinde yerel koordinatlarla saklanır. Her çizim bitiminde `onStrokeFinished` ile sadece ilgili sayfa atomik kaydedilir.
- **Dosya:** `CanvasState.kt` ve `NoteEditorScreen.kt`

### Bug 3: Çizimler Toolbar'ın Üzerine Taşıyor
- **Sebep:** Compose Canvas zoom transformu sırasında parent sınırlarını kırpmaz.
- **Çözüm:** Canvas ve üst Box'a `.clipToBounds()` ekle. Toolbar Surface'e `.zIndex(10f)` ver.
- **Dosya:** `NoteEditorScreen.kt` ve `TabletDrawingCanvas.kt`

### Bug 4: Kamera Çentiği Üst Bar'ı Kesiyor
- **Sebep:** `enableEdgeToEdge()` sistem çubuklarını şeffaf yapar ama içerik arkasına gömülür.
- **Çözüm:** `MainActivity.kt`'deki kök `Surface`'e `.statusBarsPadding().navigationBarsPadding()` uygula. **KALDIRMA!**

### Bug 5: Undo Çalışmıyor (Snapshot-based yaklaşım)
- **Sebep:** Eskiden undo, tüm stroke listesinin kopyalarını (snapshot) tutuyordu. Büyük çizimlerde bellek sorunu + yanlış implementasyon.
- **Çözüm:** Aksiyon tabanlı (`CanvasAction.AddStroke / RemoveStrokes / ClearAll`) sealed class sistemi. Hangi sayfada yapıldığı kaydedilir. Silgi gesturü boyunca silinen tüm çizgiler toplanır, parmak kalktığında tek `RemoveStrokes` aksiyonu olarak commit edilir.
- **Dosya:** `CanvasState.kt`

### Bug 6: Build Ortasında GC Çökmesi
- **Sebep:** Gradle daemon'un JVM heap'i yetersiz.
- **Çözüm:** `gradle.properties` içinde `org.gradle.jvmargs=-Xmx3072m -XX:+UseG1GC`

### Bug 7: Kotlin Horizontal Scroll Import Hatası
- **Sebep:** `androidx.compose.foundation.horizontalScroll` fully-qualified inline kullanım.
- **Çözüm:** En üste proper import: `import androidx.compose.foundation.horizontalScroll`

### Bug 8: Google ile Girişte Hesap Seçince Giriş Ekranına Geri Dönme
- **Sebep 1:** Android `CredentialManager` (`GetGoogleIdOption`) Google Cloud'da paket adı + SHA-1 kaydı olmadığında hesap seçildikten sonra `GetCredentialCancellationException` fırlatarak OAuth fallback'e düşmeden işlemi iptal ediyordu.
- **Sebep 2:** `supabase-kt` varsayılan `FlowType.IMPLICIT` (`notsen://auth#access_token=...`) dönüşünde `session.user` başlangıçta `null` geldiği için `updateAuthenticatedUser(session.user)` `_currentUser`'ı boş bırakıyordu.
- **Çözüm:** Doğrudan `c.auth.signInWith(Google)` kullanılır ve `applyAuthenticatedSession()` içinde `access_token` JWT payload'ı anında çözülerek oturum 0ms'de aktif edilir (`SupabaseSyncManager.kt`).

---

## 🗺️ 8. Kullanıcı Yol Haritası (Gelecek Özellikler)

Kullanıcı şu özellikleri isteyebilir. Mimariyi bozmadan nasıl ekleyeceğine dair rehber:

### 1. Notları PDF Olarak Dışa Aktarma (Export Annotated PDF)
- `android.graphics.pdf.PdfDocument` API'sini kullan
- Her sayfa için: PDF sayfası oluştur → arka plan bitmap'ini çiz → `drawStroke()` mantığını Android Canvas'a port et → kaydet
- `Downloads` klasörüne yaz: `Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)`
- `WRITE_EXTERNAL_STORAGE` izni Android 10+ için gerekmez (scoped storage)

### 2. Metin Kutusu Aracı (Text Annotation)
- `DrawingStroke.kt`'ye benzer `TextAnnotation(id, text, x, y, fontSize, colorHex, pageIndex)` veri modeli ekle
- `StorageManager.kt`'ye text annotation JSON save/load ekle
- `NoteEditorScreen.kt`'ye metin modu: tuvale tıklanınca `TextField` popup aç
- `TabletDrawingCanvas.kt`'de text annotation'ları `drawIntoCanvas { canvas.nativeCanvas.drawText(...) }` ile render et

### 3. Ses Kaydı (Lecture Voice Recording)
- `MediaRecorder` kullan, `filesDir/recordings/{docId}_{pageIndex}.m4a` olarak kaydet
- `Document.kt`'ye `hasAudioRecording: Boolean` alanı ekle
- Kayıt butonu ve oynatma çubuğu `NoteEditorScreen.kt`'ye ekle

### 4. Cetvel / Açıölçer (Ruler / Protractor)
- Tuval üzerinde döndürülebilir `Canvas drawLine` ile cetvel çiz
- Stylus, cetvel kenarından geçince düz çizgi snap'i yap

### 5. Sayfa Küçük Resim Izgara Görünümü (Page Grid)
- `LazyVerticalGrid` ile tüm sayfalar için `PdfRendererHelper.renderPage()` thumbnail al
- Sürükle-bırak ile sayfa sırasını değiştir, `StorageManager`'da annotation dosyalarını yeniden adlandır

### 6. Otomatik Bulut Yedekleme (Supabase Sync)
- `SupabaseSyncManager.kt` zaten var, `syncAll()` metodu mevcut
- Ayarlar ekranına "Otomatik Sync" toggle'ı ekle
- `WorkManager` ile arka planda periyodik sync kur

---

## 📱 9. Responsive Tasarım Notları

### `HomeScreen.kt` Adaptive Layout:
```kotlin
BoxWithConstraints {
    val isWideScreen = maxWidth >= 720.dp  // Tablet / geniş ekran
    if (isWideScreen) {
        // Split layout: Sol tarafta sabit klasör paneli + sağda içerik
    } else {
        // Telefon: ModalNavigationDrawer + alt sağda FAB
    }
}
```

### `NoteEditorScreen.kt` Toolbar:
- Tier 2 toolbar `horizontalScroll` ile sarıldığı için her ekran boyutunda çalışır
- Araçlar hiçbir zaman kırpılmaz, kullanıcı yatay kaydırabilir

---

## 📦 10. Veri Depolama Yapısı

### Yerel Depolama (Çoklu Kullanıcı İzole & Offline-first)
```
context.filesDir/
├── library_metadata_guest.json          ← Misafir modu klasör ve belge listesi
├── library_metadata_user_{userId}.json  ← Her kullanıcı hesabına özel izole çalışma alanı
├── documents/
│   ├── {docId}.pdf                      ← PDF dosyası
│   └── {docId}.jpg                      ← Görsel dosyası
├── annotations/
│   ├── {docId}_p0.json                  ← 0. sayfa çizimleri (CanvasPageData JSON)
│   ├── {docId}_p1.json                  ← 1. sayfa çizimleri
│   └── ...
└── thumbnails/
    └── {docId}_thumb.jpg                ← Küçük resim
```

### Annotation JSON Formatı (`CanvasPageData`)
```json
{
  "pageIndex": 0,
  "strokes": [
    {
      "id": "uuid-string",
      "points": [{"x": 100.0, "y": 200.0, "pressure": 0.8}],
      "colorHex": -16777216,
      "strokeWidth": 3.5,
      "tool": "PEN",
      "alpha": 1.0
    }
  ]
}
```

> **Renk:** `colorHex` bir `Long` değeridir. `Color(0xFF0F172A).toArgb().toLong()` = `-15784410` gibi bir negatif sayı olabilir. Deserialize ederken `Color(stroke.colorHex.toInt())` kullan.

---

## 🔒 11. Manifest İzinleri

```xml
<!-- AndroidManifest.xml -->
<uses-permission android:name="android.permission.INTERNET"/>
<uses-permission android:name="android.permission.READ_MEDIA_IMAGES"/>
<!-- Android 12 ve altı için -->
<uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" android:maxSdkVersion="32"/>
```

`application` tag'inde: `android:hardwareAccelerated="true"` — PDF render için zorunlu.

---

## 🛡️ 12. Değiştirme Yasakları

Bunları değiştirirsen ciddi bug'lar çıkar:

| Ne | Neden |
|---|---|
| `gradle.properties`'deki `-Xmx3072m` | Build çöker |
| `MainActivity.kt`'deki `statusBarsPadding()` + `navigationBarsPadding()` | Çentik problemi geri döner |
| `clipToBounds()` tuval Box ve Canvas'ta | Çizimler toolbar üzerine taşar |
| `color.toArgb().toLong()` → `Color(hex.toInt())` dönüşümü | Renk kaybolur, her şey siyah olur |
| `goToPage()` içinde `saveCurrentPage()` önce çağrılır | Sayfa izolasyonu bozulur |
| `DisposableEffect(Unit)` (parametre tek olmalı) | Yanlış parametre = sayfa kaydetme hatası |
| `notsen_tablet_folders` / `notsen_tablet_docs` tablo yapısı | Sync bozulur |

---

## 🐛 13. Bilinen Küçük Uyarılar (Hata Değil)

AutoMirrored ikonları kullanıldı, tüm derleme uyarıları 0'a indirildi.

---

## 🔄 14. Kullanıcıya APK Nasıl İletilir?

1. `.\gradlew.bat assembleDebug` komutu başarıyla tamamlandıktan sonra
2. APK şuradadır: `app/build/outputs/apk/debug/app-debug.apk`
3. Kullanıcıya bunu yüklemesini söyle:
   - Telefon/tableti USB ile bağla
   - `app-debug.apk` dosyasını cihazın Downloads klasörüne kopyala
   - Dosyaya dokunarak yükle (Bilinmeyen Kaynaklar izni gerekebilir)

---

*Bu belge Notness projesinin tüm AI Agent'ları için birincil başvuru kaynağıdır. Kod değiştirdiğinde mimari kuralları koru, yeni özellik eklediğinde bu belgeyi güncelle.*
