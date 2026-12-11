-- Phase 2 and 3: sentence vectors for paraphrase, web and Wikipedia sources, MinHash bands,
-- term statistics for picking search queries, and the assignment prompt to exclude.
CREATE EXTENSION IF NOT EXISTS vector;

ALTER TABLE document
    ADD COLUMN prompt_text TEXT,
    ADD COLUMN source_type VARCHAR(20) NOT NULL DEFAULT 'SUBMISSION',
    ADD COLUMN url         VARCHAR(2000),
    ADD COLUMN web_search  BOOLEAN     NOT NULL DEFAULT FALSE;
-- A fetched web page or Wikipedia article is stored once and reused (the fetch cache).
CREATE UNIQUE INDEX ux_document_url ON document (url) WHERE url IS NOT NULL;

-- One row per sentence of a corpus document. Dimension 768 = bge-base-en-v1.5; change
-- spring.flyway.placeholders.embeddingDim (EMBEDDING_DIM) before the first start for another model.
CREATE TABLE sentence_embedding (
    id          BIGSERIAL PRIMARY KEY,
    document_id BIGINT NOT NULL REFERENCES document (id) ON DELETE CASCADE,
    token_start INT    NOT NULL,
    token_end   INT    NOT NULL,
    embedding   vector(${embeddingDim}) NOT NULL
);
CREATE INDEX idx_sentence_embedding_document ON sentence_embedding (document_id);
CREATE INDEX idx_sentence_embedding_hnsw ON sentence_embedding USING hnsw (embedding vector_cosine_ops);

-- LSH band keys of each corpus document's MinHash signature (32 bands x 4 rows).
CREATE TABLE minhash_band (
    document_id BIGINT   NOT NULL REFERENCES document (id) ON DELETE CASCADE,
    band        SMALLINT NOT NULL,
    hash        BIGINT   NOT NULL
);
CREATE INDEX idx_minhash_band ON minhash_band (band, hash);
CREATE INDEX idx_minhash_band_document ON minhash_band (document_id);

-- Document frequency of each word in the corpus, for choosing rare sentences as web queries.
CREATE TABLE term_stats (
    term      VARCHAR(200) PRIMARY KEY,
    doc_count INT          NOT NULL
);
