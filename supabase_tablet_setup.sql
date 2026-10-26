-- Notsen Tablet Not Alma Uygulaması - Supabase Tablo Kurulumu
-- Bu tablolar mevcut projenizdeki diğer tabloları (görevler, panolar vb.) kesinlikle etkilemez.
-- Güvenli yeniden çalıştırma (Idempotent) için hazırlanmıştır.

CREATE TABLE IF NOT EXISTS notsen_tablet_folders (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    color_hex BIGINT NOT NULL DEFAULT 4280656875,
    icon TEXT DEFAULT 'folder',
    updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)
);

CREATE TABLE IF NOT EXISTS notsen_tablet_docs (
    id TEXT PRIMARY KEY,
    folder_id TEXT REFERENCES notsen_tablet_folders(id) ON DELETE SET NULL,
    title TEXT NOT NULL,
    doc_type TEXT NOT NULL,
    page_count INTEGER NOT NULL DEFAULT 1,
    updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)
);

-- Sayfa çizimlerini (kalem çizgileri, şekiller, silgi) saklayan tablo
CREATE TABLE IF NOT EXISTS notsen_tablet_annotations (
    id TEXT PRIMARY KEY, -- doc_id + "_p" + page_index
    doc_id TEXT REFERENCES notsen_tablet_docs(id) ON DELETE CASCADE,
    page_index INTEGER NOT NULL,
    strokes_json TEXT NOT NULL DEFAULT '[]',
    updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)
);

-- RLS (Row Level Security)
ALTER TABLE notsen_tablet_folders ENABLE ROW LEVEL SECURITY;
ALTER TABLE notsen_tablet_docs ENABLE ROW LEVEL SECURITY;
ALTER TABLE notsen_tablet_annotations ENABLE ROW LEVEL SECURITY;

-- Eski policy varsa önce kaldırıp yeniden ekler (hata vermez)
DROP POLICY IF EXISTS "Allow public all on notsen_tablet_folders" ON notsen_tablet_folders;
CREATE POLICY "Allow public all on notsen_tablet_folders" ON notsen_tablet_folders
    FOR ALL USING (true) WITH CHECK (true);

DROP POLICY IF EXISTS "Allow public all on notsen_tablet_docs" ON notsen_tablet_docs;
CREATE POLICY "Allow public all on notsen_tablet_docs" ON notsen_tablet_docs
    FOR ALL USING (true) WITH CHECK (true);

DROP POLICY IF EXISTS "Allow public all on notsen_tablet_annotations" ON notsen_tablet_annotations;
CREATE POLICY "Allow public all on notsen_tablet_annotations" ON notsen_tablet_annotations
    FOR ALL USING (true) WITH CHECK (true);
