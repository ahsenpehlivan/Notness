# Notness — Otomatik Proje Hafızası & AI Agent Kuralları (`AGENTS.md`)

Bu dosya Antigravity tarafından proje açıldığında **otomatik olarak** hafızaya yüklenir. Kullanıcı yeni bir pencere veya sohbet açtığında önceki konuşmaları tekrar anlatmasına gerek yoktur.

---

## 1. Önceki Konuşma Kaydı (Tam Transkript Bağlantısı)
- **Önceki Konuşma ID:** `d09b3831-f629-4b2e-80e7-856d2836dd2a`
- **Tam Konuşma Transkripti Yolu:** `C:\Users\Ahsen\.gemini\antigravity\brain\d09b3831-f629-4b2e-80e7-856d2836dd2a\.system_generated\logs\transcript.jsonl`
- **Detaylı Teknik El Kitabı:** Projenin kök dizinindeki `AGENT_HANDOFF.md` dosyasını oku.

---

## 2. Proje Kimliği & Son Durum Özeti
- **Uygulama Adı:** `Notness` (Eski adı: *Notsen Not / NotsenAgust* — tüm dosya yapısında, kodlarda, temalarda ve GitHub'da **Notness** olarak değiştirildi).
- **Paket Adı (`namespace` / `applicationId`):** `com.notness`
- **Proje Dizini:** `c:\Users\Ahsen\Desktop\projects\Notness`
- **GitHub Deposu:** `https://github.com/ahsenpehlivan/Notness.git` (`main` dalı)
- **APK Çıktı Yolu:** `app/build/outputs/apk/debug/app-debug.apk`
- **Ana Giriş Sınıfları:**
  - `com.notness.NotnessApplication` (`NotnessApplication.kt`)
  - `com.notness.MainActivity` (`MainActivity.kt`)
  - Tema: `NotnessTheme` (`Theme.kt`), `NotnessThemeId` (`Color.kt`), `@style/Theme.Notness` (`themes.xml`)

---

## 3. Tamamlanan Özellikler ve Mimari Kurallar (Asla Bozma!)
1. **Tam İsim ve Paket Dönüşümü (`Notness`):**
   - Tüm kaynak dosyalar `app/src/main/java/com/notness/` altındadır.
   - Kullanıcıya görünen tüm metinler, başlıklar, ayarlar ve uygulama adı `Notness` olarak ayarlanmıştır.
2. **Supabase Bulut Senkronizasyonu & OAuth Giriş Sistemi (`SupabaseSyncManager.kt`):**
   - Google, GitHub ve E-posta/Şifre ile giriş desteklenir.
   - OAuth geri dönüşleri için hem `notness://auth`, `com.notness://auth` hem de mevcut Supabase GoTrue yapılandırmasıyla uyumlu `notsen://auth` şemaları `AndroidManifest.xml` ve `SupabaseSyncManager.kt` içinde desteklenir (`AUTH_REDIRECT_URL = "notsen://auth"`).
   - Veritabanı tabloları (`notsen_tablet_folders`, `notsen_tablet_docs`, `notsen_tablet_annotations`) ve Storage bucket (`notsen_tablet_files`) uzak Supabase sunucusunda canlı olduğu için tablo isimleri **değiştirilmemelidir**.
3. **Sıfır Veri Kaybı (Zero-Data-Loss) & Çoklu Kullanıcı İzolasyonu (`StorageManager.kt`, `NotesRepository.kt`):**
   - Her kullanıcı kendi `library_metadata_user_{userId}.json` alanında, misafir ise `library_metadata_guest.json` alanında izole çalışır.
   - Tüm disk yazmaları `.tmp` + `fd.sync()` + `.bak` + `ATOMIC_MOVE` ile yapılır.
   - Yalnızca değişen sayfalar (`dirtyPages`) diske yazılır.
4. **Cihaz İçi Çevrimdışı PDF & Office Dönüştürücü (`OfficeToPdfConverter.kt`, `LegacyOfficePdfConverter.kt`):**
   - PDF'lerin yanı sıra `.pptx`, `.ppt`, `.docx`, `.doc` dosyaları cihaz içinde çevrimdışı olarak PDF'e dönüştürülüp çizim tuvalinde açılır.
   - Harici uygulamalardan (WhatsApp, Dosyalar vb.) "Birlikte Aç" / "Paylaş" ile gelen belgeler `MainActivity` tarafından otomatik içe aktarılıp açılır.
5. **Gelişmiş Çizim Tuvali (`TabletDrawingCanvas.kt`, `CanvasState.kt`, `NoteEditorScreen.kt`):**
   - Tükenmez kalem, dolma kalem, fırça, fosforlu kalem (`BlendMode.Multiply`), şekil araçları (çizgi, ok, dikdörtgen, daire, üçgen), kısmi/tam silgi, sayfa yönetimi (`PageManagerBottomSheet.kt`) ve çizimli PDF dışa aktarma (`PdfExportHelper.kt` + `com.notness.fileprovider`) mevcuttur.

---

## 4. Derleme Kuralı
- Kullanıcı kod detaylarıyla uğraşmaz; değişiklik yaptığında her zaman `.\gradlew.bat assembleDebug` çalıştırarak güncel APK'yı (`app/build/outputs/apk/debug/app-debug.apk`) üret ve kullanıcıya sun.
- `gradle.properties` içindeki `-Xmx3072m` ayarını asla düşürme.
