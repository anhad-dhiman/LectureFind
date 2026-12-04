-- LectureFind storage schema (PostgreSQL).
-- PostgreSQL stores the extracted page text (the source of truth).
-- Searching happens in Elasticsearch, whose index is rebuilt from these tables
-- on startup and on POST /api/reindex.

CREATE TABLE IF NOT EXISTS lecture (
    id          BIGSERIAL PRIMARY KEY,
    file_name   TEXT        NOT NULL UNIQUE,
    title       TEXT        NOT NULL,
    sha256      CHAR(64)    NOT NULL,          -- detects when a PDF file changes
    page_count  INT         NOT NULL,
    ingested_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS page (
    id          BIGSERIAL PRIMARY KEY,
    lecture_id  BIGINT NOT NULL REFERENCES lecture (id) ON DELETE CASCADE,
    page_number INT    NOT NULL,               -- 1-based page number in the PDF
    text        TEXT   NOT NULL,               -- cleaned text, boilerplate removed
    UNIQUE (lecture_id, page_number)
);

-- Added for the improved search mode.
-- slide_title: first line of each slide (its heading), searched with a small boost in mode=improved.
-- ingest_version: lectures stored by an older version of the ingest code are re-extracted on the next sync,
-- so new fields such as slide_title get filled in without wiping the database.
ALTER TABLE page    ADD COLUMN IF NOT EXISTS slide_title    TEXT NOT NULL DEFAULT '';
ALTER TABLE lecture ADD COLUMN IF NOT EXISTS ingest_version INT  NOT NULL DEFAULT 1;
