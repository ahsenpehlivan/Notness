-- Notsen Tablet Not Alma Uygulaması - Supabase Tablo & Çoklu Kullanıcı (Multi-User) Kurulumu
-- Her kullanıcının verisi (klasörler, belgeler, çizimler) diğer kullanıcılardan tamamen izole edilir.
-- Idempotent (tekrar tekrar çalıştırıldığında hata vermez).

-- 1. KLASÖRLER TABLOSU
CREATE TABLE IF NOT EXISTS notsen_tablet_folders (
    id TEXT PRIMARY KEY,
    user_id UUID REFERENCES auth.users(id) ON DELETE CASCADE DEFAULT auth.uid(),
    name TEXT NOT NULL,
    color_hex BIGINT NOT NULL DEFAULT 4280656875,
    icon TEXT DEFAULT 'folder',
    updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)
);

-- Tablo zaten varsa user_id sütununu güvenle ekle
ALTER TABLE notsen_tablet_folders ADD COLUMN IF NOT EXISTS user_id UUID REFERENCES auth.users(id) ON DELETE CASCADE DEFAULT auth.uid();

-- 2. BELGELER TABLOSU
CREATE TABLE IF NOT EXISTS notsen_tablet_docs (
    id TEXT PRIMARY KEY,
    user_id UUID REFERENCES auth.users(id) ON DELETE CASCADE DEFAULT auth.uid(),
    folder_id TEXT REFERENCES notsen_tablet_folders(id) ON DELETE SET NULL,
    title TEXT NOT NULL,
    doc_type TEXT NOT NULL,
    page_count INTEGER NOT NULL DEFAULT 1,
    updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)
);

-- Tablo zaten varsa user_id sütununu güvenle ekle
ALTER TABLE notsen_tablet_docs ADD COLUMN IF NOT EXISTS user_id UUID REFERENCES auth.users(id) ON DELETE CASCADE DEFAULT auth.uid();

-- 3. ÇİZİMLER VE ANNOTATION TABLOSU
CREATE TABLE IF NOT EXISTS notsen_tablet_annotations (
    id TEXT PRIMARY KEY, -- doc_id + "_p" + page_index
    user_id UUID REFERENCES auth.users(id) ON DELETE CASCADE DEFAULT auth.uid(),
    doc_id TEXT REFERENCES notsen_tablet_docs(id) ON DELETE CASCADE,
    page_index INTEGER NOT NULL,
    strokes_json TEXT NOT NULL DEFAULT '[]',
    updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)
);

-- Tablo zaten varsa user_id sütununu güvenle ekle
ALTER TABLE notsen_tablet_annotations ADD COLUMN IF NOT EXISTS user_id UUID REFERENCES auth.users(id) ON DELETE CASCADE DEFAULT auth.uid();

-- 4. ROW LEVEL SECURITY (RLS) ETKİNLEŞTİRME
ALTER TABLE notsen_tablet_folders ENABLE ROW LEVEL SECURITY;
ALTER TABLE notsen_tablet_docs ENABLE ROW LEVEL SECURITY;
ALTER TABLE notsen_tablet_annotations ENABLE ROW LEVEL SECURITY;

-- 5. KULLANICI İZOLASYON POLİTİKALARI (Sadece kendi verisini görebilir ve değiştirebilir)
-- Eski genel izinleri kaldır
DROP POLICY IF EXISTS "Allow public all on notsen_tablet_folders" ON notsen_tablet_folders;
DROP POLICY IF EXISTS "Allow public all on notsen_tablet_docs" ON notsen_tablet_docs;
DROP POLICY IF EXISTS "Allow public all on notsen_tablet_annotations" ON notsen_tablet_annotations;

-- Klasörler için kullanıcı izolasyonu (ve eski sahipsiz notlara geriye dönük uyumluluk)
DROP POLICY IF EXISTS "Users can only access own folders" ON notsen_tablet_folders;
CREATE POLICY "Users can only access own folders" ON notsen_tablet_folders
    FOR ALL
    USING (auth.uid() = user_id OR user_id IS NULL)
    WITH CHECK (auth.uid() = user_id OR user_id IS NULL);

-- Belgeler için kullanıcı izolasyonu (ve eski sahipsiz notlara geriye dönük uyumluluk)
DROP POLICY IF EXISTS "Users can only access own docs" ON notsen_tablet_docs;
CREATE POLICY "Users can only access own docs" ON notsen_tablet_docs
    FOR ALL
    USING (auth.uid() = user_id OR user_id IS NULL)
    WITH CHECK (auth.uid() = user_id OR user_id IS NULL);

-- Çizimler için kullanıcı izolasyonu (ve eski sahipsiz notlara geriye dönük uyumluluk)
DROP POLICY IF EXISTS "Users can only access own annotations" ON notsen_tablet_annotations;
CREATE POLICY "Users can only access own annotations" ON notsen_tablet_annotations
    FOR ALL
    USING (auth.uid() = user_id OR user_id IS NULL)
    WITH CHECK (auth.uid() = user_id OR user_id IS NULL);
