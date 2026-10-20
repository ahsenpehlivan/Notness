# 🤖 NOTSEN NOT — TAM AI AGENT DEVİR KILAVUZU

> **Bu Belgenin Amacı:**
> Bu belge, projeyi devralacak **yeni kullanıcının yapay zeka kodlama asistanı (AI Agent)** için hazırlanmış eksiksiz bir teknik el kitabıdır. Proje sahibi yazılımı bilmemektedir; tüm derleme, hata ayıklama ve yeni özellik ekleme adımlarını **sen (yeni Agent)** yürüteceksin. Kullanıcı senden APK ister, sen üretirsin. Kod sorusu sormaz. Bu belgede mimari, çözülmüş kritik bug'lar, hassas API anahtarları, her dosyanın tam işlevi ve yol haritası yer almaktadır.

---

## 📌 1. Proje Özeti

| Alan | Değer |
|---|---|
| **Uygulama Adı** | Notsen Not |
| **Paket Adı** | `com.notsen.agust` |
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
```

> **Önemli:** `local.properties` dosyasını okuyan `app/build.gradle.kts` bu değerleri `BuildConfig.SUPABASE_URL` ve `BuildConfig.SUPABASE_ANON_KEY` olarak APK'ya gömer. Bu dosya mevcut projedeyse dokunmana gerek yok.

### Supabase Tablo İzolasyonu
Bu Supabase projesinde başka web uygulamaları da var. Bu uygulama **yalnızca şu iki izole tabloyu** kullanır:
- `notsen_tablet_folders`
- `notsen_tablet_docs`

SQL kurulum betiği: `supabase_tablet_setup.sql` (proje kökünde).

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
        └── java/com/notsen/agust/
            ├── MainActivity.kt           ← enableEdgeToEdge + statusBarsPadding + navBarsPadding
            ├── NotsenApplication.kt      ← Singleton DI (StorageManager, NotesRepository, SupabaseSyncManager)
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
            │   │   ├── CanvasState.kt          ← Aksiyon tabanlı Undo/Redo, araç durumu, zoom/pan
            │   │   ├── TabletDrawingCanvas.kt  ← Pinch-to-zoom, pan, stylus modu, vektörel çizim
            │   │   └── PaperBackgroundDrawer.kt ← GRID/LINED/DOTTED/BLANK kağıt şablonları
            │   └── pdf/
            │       └── PdfRendererHelper.kt    ← Thread-safe PdfRenderer, thumbnail üretimi
            └── ui/
                ├── components/
                │   ├── ColorPickerDialog.kt    ← 24 renk paleti + RGB kaydırıcı
                │   └── Dialogs.kt              ← Yeni Klasör, Yeni Defter, Klasöre Taşı diyalogları
                ├── editor/
                │   └── NoteEditorScreen.kt     ← 2-katmanlı toolbar, sayfa önbelleği, tuval koordinasyonu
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

# APK üret (uzun sürer, ~2-5 dk)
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

Tüm tuval durumunu yöneten sınıf:

```kotlin
class CanvasState {
    val strokes = mutableStateListOf<DrawingStroke>()   // Ekrandaki tüm çizgiler
    var activeTool: ToolType                             // Aktif araç
    var activeColor: Color                               // Aktif renk
    var strokeWidth: Float                               // Kalem kalınlığı (1-30px)
    var highlighterWidth: Float                          // Fosforlu kalınlık (24px varsayılan)
    var eraserWidth: Float                               // Silgi çapı (20px varsayılan)
    var stylusOnlyMode: Boolean                          // Palm rejection modu
    var zoom: Float                                      // 0.5x - 5.0x arası
    var panOffset: Offset                                // Pan konumu

    // Undo/Redo: action-based (AddStroke, RemoveStrokes, ClearAll)
    // Maksimum 100 aksiyon saklanır
    fun undo()      // Son aksiyonu geri alır, redoStack'e atar
    fun redo()      // redoStack'ten son aksiyonu yeniden uygular
    fun clearPage() // Sayfayı temizler, ClearAll aksiyonu olarak undoStack'e yazar

    // Sayfa değiştirildiğinde çağrılır — undo/redo geçmişini sıfırlar:
    fun restorePage(newStrokes: List<DrawingStroke>)

    // Silgi:
    fun startEraserGesture()  // erasedInCurrentGesture listesini sıfırlar
    fun eraseAt(point)         // Yakın çizgileri siler, geçici listeye ekler
    fun endEraserGesture()     // Tek bir RemoveStrokes aksiyonu olarak commit eder
}
```

### `engine/canvas/TabletDrawingCanvas.kt`

`pointerInteropFilter` ile ham `MotionEvent` yakalar:
- **2+ parmak** → pinch-to-zoom (0.5x–5.0x) + pan
- **Stylus modu aktif + parmak** → sadece pan, çizim yok
- **Tek parmak / stylus** → çizim/silme

Koordinat dönüşümü:
```
docX = (screenX - panOffset.x) / zoom
docY = (screenY - panOffset.y) / zoom
```

Her çizim işleminde bu dönüşüm yapılır. `scale()` ve `translate()` compose canvas transform'larıyla render anında tersine uygulanır.

**Highlighter** özel render: `BlendMode.Multiply` + `StrokeCap.Square` (yarı saydam, kağıt dokusunu gösterir).

### `ui/editor/NoteEditorScreen.kt`

**Kritik: Sayfa başına çizim izolasyonu nasıl çalışır?**

```kotlin
val pageStrokesMap = remember { mutableMapOf<Int, List<DrawingStroke>>() }
```

1. `LaunchedEffect(currentPageIndex)` → Sayfa değişince önce `pageStrokesMap`'ten önbelleği kontrol eder, yoksa diskten yükler, `canvasState.restorePage()` ile kanvası günceller.
2. `goToPage(targetIndex)`:
   - `saveCurrentPage()` → mevcut sayfanın çizimlerini belleğe + diske yazar
   - `currentPageIndex = targetIndex` → yeni sayfaya geçer
3. `DisposableEffect(Unit)` → sadece ekrandan çıkışta son sayfayı kaydeder

**Toolbar katmanları:**
- Tier 1 (üst satır): Geri butonu, belge başlığı, sayfa numarası, Undo/Redo, Zoom Sıfırla, Sayfayı Temizle
- Tier 2 (alt satır, yatay scroll): Kalemler, Şekiller (dropdown), Silgi, Renk paleti, Kalınlık slider, Stylus modu

`zIndex(10f)` toolbar üzerinde → çizimler araç çubuğunun üzerine taşmaz.
`.clipToBounds()` canvas alanında → zoom sırasında çizimler toolbar'a sızmaz.

---

## ⚠️ 7. KRİTİK BUGLAR VE ÇÖZÜMLERİ (Bunları tekrar yapma!)

### Bug 1: Renk Her Zaman Siyah Çıkıyor
- **Sebep:** `color.value.toLong()` Compose'un 64-bit dahili renk uzayını döndürür, Android `Canvas.drawPath()` bunu `int`'e dönüştürürken bozulur.
- **Çözüm:** Her zaman `color.toArgb().toLong()` ile kaydet, `Color(stroke.colorHex.toInt())` ile oku.
- **Dosya:** `CanvasState.kt` → `startStroke()` fonksiyonu

### Bug 2: Tüm Sayfalarda Aynı Çizim Görünüyor
- **Sebep:** `DisposableEffect(currentPageIndex).onDispose` çalışırken `currentPageIndex` zaten yeni değere sahiptir; eski sayfanın çizimleri yeni sayfanın dosyasına yazılır.
- **Çözüm:** `goToPage(targetIndex)` içinde `currentPageIndex` değişmeden önce `saveCurrentPage()` çağır. Ekrandan çıkış kaydı için `DisposableEffect(Unit)` kullan.
- **Dosya:** `NoteEditorScreen.kt`

### Bug 3: Çizimler Toolbar'ın Üzerine Taşıyor
- **Sebep:** Compose Canvas zoom transformu sırasında parent sınırlarını kırpmaz.
- **Çözüm:** Canvas ve üst Box'a `.clipToBounds()` ekle. Toolbar Surface'e `.zIndex(10f)` ver.
- **Dosya:** `NoteEditorScreen.kt` ve `TabletDrawingCanvas.kt`

### Bug 4: Kamera Çentiği Üst Bar'ı Kesiyor
- **Sebep:** `enableEdgeToEdge()` sistem çubuklarını şeffaf yapar ama içerik arkasına gömülür.
- **Çözüm:** `MainActivity.kt`'deki kök `Surface`'e `.statusBarsPadding().navigationBarsPadding()` uygula. **KALDIRMA!**

### Bug 5: Undo Çalışmıyor (Snapshot-based yaklaşım)
- **Sebep:** Eskiden undo, tüm stroke listesinin kopyalarını (snapshot) tutuyordu. Büyük çizimlerde bellek sorunu + yanlış implementasyon.
- **Çözüm:** Aksiyon tabanlı (`CanvasAction.AddStroke / RemoveStrokes / ClearAll`) sealed class sistemi. Silgi gesturü boyunca silinen tüm çizgiler toplanır, parmak kalktığında tek `RemoveStrokes` aksiyonu olarak commit edilir.
- **Dosya:** `CanvasState.kt`

### Bug 6: Build Ortasında GC Çökmesi
- **Sebep:** Gradle daemon'un JVM heap'i yetersiz.
- **Çözüm:** `gradle.properties` içinde `org.gradle.jvmargs=-Xmx3072m -XX:+UseG1GC`

### Bug 7: Kotlin Horizontal Scroll Import Hatası
- **Sebep:** `androidx.compose.foundation.horizontalScroll` fully-qualified inline kullanım.
- **Çözüm:** En üste proper import: `import androidx.compose.foundation.horizontalScroll`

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

### Yerel Depolama (Offline-first)
```
context.filesDir/
├── library_metadata.json          ← Tüm klasör ve belge listesi (NotesRepository)
├── documents/
│   ├── {docId}.pdf                ← PDF dosyası
│   └── {docId}.jpg                ← Görsel dosyası
├── annotations/
│   ├── {docId}_p0.json            ← 0. sayfa çizimleri (CanvasPageData JSON)
│   ├── {docId}_p1.json            ← 1. sayfa çizimleri
│   └── ...
└── thumbnails/
    └── {docId}_thumb.jpg          ← Küçük resim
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

Bunlar derleme uyarısıdır, APK'yı bozmaz:
- `Icons.Filled.ShowChart` → `Icons.AutoMirrored.Filled.ShowChart` kullanılmalı
- `Icons.Filled.ArrowForward` → `Icons.AutoMirrored.Filled.ArrowForward`
- `Icons.Filled.DriveFileMove` → `Icons.AutoMirrored.Filled.DriveFileMove`

Bunları düzeltmek istersen ilgili dosyalarda arama yap ve import'ları güncelle.

---

## 🔄 14. Kullanıcıya APK Nasıl İletilir?

1. `.\gradlew.bat assembleDebug` komutu başarıyla tamamlandıktan sonra
2. APK şuradadır: `app/build/outputs/apk/debug/app-debug.apk`
3. Kullanıcıya bunu yüklemesini söyle:
   - Telefon/tableti USB ile bağla
   - `app-debug.apk` dosyasını cihazın Downloads klasörüne kopyala
   - Dosyaya dokunarak yükle (Bilinmeyen Kaynaklar izni gerekebilir)

---

*Bu belge Notsen Not projesinin tüm AI Agent'ları için birincil başvuru kaynağıdır. Kod değiştirdiğinde mimari kuralları koru, yeni özellik eklediğinde bu belgeyi güncelle.*
