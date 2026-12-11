CREATE TABLE document (
    id                 BIGSERIAL PRIMARY KEY,
    title              VARCHAR(500)  NOT NULL,
    original_filename  VARCHAR(500),
    content_type       VARCHAR(200),
    storage_path       VARCHAR(1000),
    text               TEXT,
    word_count         INT           NOT NULL DEFAULT 0,
    status             VARCHAR(20)   NOT NULL,
    error_message      TEXT,
    in_corpus          BOOLEAN       NOT NULL DEFAULT TRUE,
    check_requested    BOOLEAN       NOT NULL DEFAULT TRUE,
    similarity_percent DOUBLE PRECISION,
    created_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    completed_at       TIMESTAMPTZ
);

-- Inverted index of winnowed fingerprints. Later: partition by hash range so it can be split
-- across machines or moved to OpenSearch without a redesign.
CREATE TABLE fingerprint (
    hash        BIGINT NOT NULL,
    document_id BIGINT NOT NULL REFERENCES document (id) ON DELETE CASCADE,
    position    INT    NOT NULL
);
CREATE INDEX idx_fingerprint_hash ON fingerprint (hash);
CREATE INDEX idx_fingerprint_document ON fingerprint (document_id);

CREATE TABLE match_passage (
    id                 BIGSERIAL PRIMARY KEY,
    document_id        BIGINT      NOT NULL REFERENCES document (id) ON DELETE CASCADE,
    source_document_id BIGINT      NOT NULL REFERENCES document (id) ON DELETE CASCADE,
    query_start        INT         NOT NULL,
    query_end          INT         NOT NULL,
    source_start       INT         NOT NULL,
    source_end         INT         NOT NULL,
    matched_words      INT         NOT NULL,
    match_type         VARCHAR(20) NOT NULL
);
CREATE INDEX idx_match_passage_document ON match_passage (document_id);
