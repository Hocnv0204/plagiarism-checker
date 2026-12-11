package com.plagiarismchecker.repo;

import com.plagiarismchecker.core.fingerprint.Fingerprint;
import com.plagiarismchecker.core.match.CandidateSelector.IndexHit;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Array;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Inverted index of fingerprints in PostgreSQL: hash → (document, word position).
 * Plain JDBC because the table is large and only needs batch insert and lookup by hash.
 * Phase 3+ can move this to OpenSearch behind the same methods.
 */
@Repository
public class FingerprintIndex {

    private static final int LOOKUP_CHUNK = 5_000;

    private final JdbcTemplate jdbc;

    public FingerprintIndex(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void add(long documentId, List<Fingerprint> fingerprints) {
        jdbc.batchUpdate("INSERT INTO fingerprint (hash, document_id, position) VALUES (?, ?, ?)",
                fingerprints, 1_000, (ps, f) -> {
                    ps.setLong(1, f.hash());
                    ps.setLong(2, documentId);
                    ps.setInt(3, f.position());
                });
    }

    /** @return number of postings removed (0 if the document was not indexed) */
    public int remove(long documentId) {
        return jdbc.update("DELETE FROM fingerprint WHERE document_id = ?", documentId);
    }

    /** All postings of the given hashes, except those of {@code excludeDocumentId}. */
    public List<IndexHit> lookup(List<Fingerprint> fingerprints, long excludeDocumentId) {
        Set<Long> unique = new LinkedHashSet<>();
        fingerprints.forEach(f -> unique.add(f.hash()));
        List<Long> hashes = new ArrayList<>(unique);
        List<IndexHit> hits = new ArrayList<>();
        for (int from = 0; from < hashes.size(); from += LOOKUP_CHUNK) {
            List<Long> chunk = hashes.subList(from, Math.min(hashes.size(), from + LOOKUP_CHUNK));
            hits.addAll(jdbc.execute((java.sql.Connection con) -> {
                Array array = con.createArrayOf("bigint", chunk.toArray());
                try (var ps = con.prepareStatement(
                        "SELECT hash, document_id, position FROM fingerprint WHERE hash = ANY(?) AND document_id <> ?")) {
                    ps.setArray(1, array);
                    ps.setLong(2, excludeDocumentId);
                    List<IndexHit> rows = new ArrayList<>();
                    try (var rs = ps.executeQuery()) {
                        while (rs.next()) {
                            rows.add(new IndexHit(rs.getLong(1), rs.getLong(2), rs.getInt(3)));
                        }
                    }
                    return rows;
                }
            }));
        }
        return hits;
    }
}
