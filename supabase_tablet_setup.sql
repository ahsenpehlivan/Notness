-- Notness (Tablet) — Supabase Tablo & Çoklu Kullanıcı (Multi-User) Kurulumu
-- Notness Web ve Mobil ile aynı auth.users kimlik katmanını paylaşır,
-- ancak verileri yalnızca notsen_tablet_* tablolarında ve sıkı RLS izolasyonuyla tutar.
-- Idempotent (tekrar çalıştırıldığında hata vermez).

-- 1. KLASÖRLER TABLOSU
CREATE TABLE IF NOT EXISTS notsen_tablet_folders (
    id TEXT PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE DEFAULT auth.uid(),
    name TEXT NOT NULL,
    color_hex BIGINT NOT NULL DEFAULT 4280656875,
    icon TEXT DEFAULT 'folder',
    updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)
);

ALTER TABLE notsen_tablet_folders
    ADD COLUMN IF NOT EXISTS user_id UUID REFERENCES auth.users(id) ON DELETE CASCADE DEFAULT auth.uid();

CREATE INDEX IF NOT EXISTS idx_notsen_tablet_folders_user_id ON notsen_tablet_folders(user_id);

-- 2. BELGELER TABLOSU
CREATE TABLE IF NOT EXISTS notsen_tablet_docs (
    id TEXT PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE DEFAULT auth.uid(),
    folder_id TEXT REFERENCES notsen_tablet_folders(id) ON DELETE SET NULL,
    title TEXT NOT NULL,
    doc_type TEXT NOT NULL,
    page_count INTEGER NOT NULL DEFAULT 1,
    updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)
);

ALTER TABLE notsen_tablet_docs
    ADD COLUMN IF NOT EXISTS user_id UUID REFERENCES auth.users(id) ON DELETE CASCADE DEFAULT auth.uid();

CREATE INDEX IF NOT EXISTS idx_notsen_tablet_docs_user_id ON notsen_tablet_docs(user_id);

-- 3. ÇİZİMLER VE ANNOTATION TABLOSU
CREATE TABLE IF NOT EXISTS notsen_tablet_annotations (
    id TEXT PRIMARY KEY, -- doc_id + "_p" + page_index
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE DEFAULT auth.uid(),
    doc_id TEXT REFERENCES notsen_tablet_docs(id) ON DELETE CASCADE,
    page_index INTEGER NOT NULL,
    strokes_json TEXT NOT NULL DEFAULT '[]',
    updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)
);

ALTER TABLE notsen_tablet_annotations
    ADD COLUMN IF NOT EXISTS user_id UUID REFERENCES auth.users(id) ON DELETE CASCADE DEFAULT auth.uid();

CREATE INDEX IF NOT EXISTS idx_notsen_tablet_annotations_user_id ON notsen_tablet_annotations(user_id);
CREATE INDEX IF NOT EXISTS idx_notsen_tablet_annotations_doc_id ON notsen_tablet_annotations(doc_id);

-- 4. ROW LEVEL SECURITY (RLS) ETKİNLEŞTİRME
ALTER TABLE notsen_tablet_folders ENABLE ROW LEVEL SECURITY;
ALTER TABLE notsen_tablet_docs ENABLE ROW LEVEL SECURITY;
ALTER TABLE notsen_tablet_annotations ENABLE ROW LEVEL SECURITY;

-- 5. KULLANICI İZOLASYON POLİTİKALARI (Yalnızca ilgili kullanıcı kendi verisine erişebilir)
DROP POLICY IF EXISTS "Allow public all on notsen_tablet_folders" ON notsen_tablet_folders;
DROP POLICY IF EXISTS "Allow public all on notsen_tablet_docs" ON notsen_tablet_docs;
DROP POLICY IF EXISTS "Allow public all on notsen_tablet_annotations" ON notsen_tablet_annotations;

DROP POLICY IF EXISTS "Users can only access own folders" ON notsen_tablet_folders;
CREATE POLICY "Users can only access own folders" ON notsen_tablet_folders
    FOR ALL
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "Users can only access own docs" ON notsen_tablet_docs;
CREATE POLICY "Users can only access own docs" ON notsen_tablet_docs
    FOR ALL
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "Users can only access own annotations" ON notsen_tablet_annotations;
CREATE POLICY "Users can only access own annotations" ON notsen_tablet_annotations
    FOR ALL
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

-- 6. PDF VE GÖRSEL DOSYALARI İÇİN İZOLE SUPABASE STORAGE BUCKET & RLS POLİTİKALARI
-- Her kullanıcının PDF ve görselleri yalnızca kendi {user_id}/{doc_id}.pdf|.jpg klasöründe saklanır.
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES (
    'notsen_tablet_files',
    'notsen_tablet_files',
    false,
    52428800, -- 50 MB maksimum dosya boyutu
    ARRAY['application/pdf', 'image/jpeg', 'image/png', 'image/webp']
)
ON CONFLICT (id) DO UPDATE SET
    public = EXCLUDED.public,
    file_size_limit = EXCLUDED.file_size_limit,
    allowed_mime_types = EXCLUDED.allowed_mime_types;

DROP POLICY IF EXISTS "Tablet users can read own files" ON storage.objects;
CREATE POLICY "Tablet users can read own files" ON storage.objects
    FOR SELECT TO authenticated
    USING (
        bucket_id = 'notsen_tablet_files'
        AND (storage.foldername(name))[1] = auth.uid()::text
    );

DROP POLICY IF EXISTS "Tablet users can upload own files" ON storage.objects;
CREATE POLICY "Tablet users can upload own files" ON storage.objects
    FOR INSERT TO authenticated
    WITH CHECK (
        bucket_id = 'notsen_tablet_files'
        AND (storage.foldername(name))[1] = auth.uid()::text
    );

DROP POLICY IF EXISTS "Tablet users can update own files" ON storage.objects;
CREATE POLICY "Tablet users can update own files" ON storage.objects
    FOR UPDATE TO authenticated
    USING (
        bucket_id = 'notsen_tablet_files'
        AND (storage.foldername(name))[1] = auth.uid()::text
    )
    WITH CHECK (
        bucket_id = 'notsen_tablet_files'
        AND (storage.foldername(name))[1] = auth.uid()::text
    );

DROP POLICY IF EXISTS "Tablet users can delete own files" ON storage.objects;
CREATE POLICY "Tablet users can delete own files" ON storage.objects
    FOR DELETE TO authenticated
    USING (
        bucket_id = 'notsen_tablet_files'
        AND (storage.foldername(name))[1] = auth.uid()::text
    );

-- 7. KULLANICI HESABINI VE VERİLERİNİ KALICI SİLME FONKSİYONU (Mağaza Politikası Uyumu)
CREATE OR REPLACE FUNCTION public.delete_user_account()
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF auth.uid() IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;
    DELETE FROM public.notsen_tablet_annotations WHERE user_id = auth.uid();
    DELETE FROM public.notsen_tablet_docs WHERE user_id = auth.uid();
    DELETE FROM public.notsen_tablet_folders WHERE user_id = auth.uid();
    DELETE FROM auth.users WHERE id = auth.uid();
END;
$$;

REVOKE ALL ON FUNCTION public.delete_user_account() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.delete_user_account() TO authenticated;

