package com.plagiarismchecker.repo;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Array;
import java.util.ArrayList;
import java.util.List;

/** LSH band keys of corpus documents (see {@link com.plagiarismchecker.core.minhash.MinHasher}). */
@Repository
public class MinHashIndex {

    private final JdbcTemplate jdbc;

    public MinHashIndex(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void add(long documentId, long[] bandKeys) {
        List<Integer> bands = new ArrayList<>();
        for (int b = 0; b < bandKeys.length; b++) {
            bands.add(b);
        }
        jdbc.batchUpdate("INSERT INTO minhash_band (document_id, band, hash) VALUES (?, ?, ?)", bands, 100,
                (ps, b) -> {
                    ps.setLong(1, documentId);
                    ps.setShort(2, b.shortValue());
                    ps.setLong(3, bandKeys[b]);
                });
    }

    public void remove(long documentId) {
        jdbc.update("DELETE FROM minhash_band WHERE document_id = ?", documentId);
    }

    /** Documents sharing at least one band key, most shared bands first. */
    public List<Long> candidates(long[] bandKeys, long excludeDocumentId, int limit) {
        Short[] bands = new Short[bandKeys.length];
        Long[] hashes = new Long[bandKeys.length];
        for (int b = 0; b < bandKeys.length; b++) {
            bands[b] = (short) b;
            hashes[b] = bandKeys[b];
        }
        return jdbc.execute((java.sql.Connection con) -> {
            Array bandArray = con.createArrayOf("smallint", bands);
            Array hashArray = con.createArrayOf("bigint", hashes);
            try (var ps = con.prepareStatement("SELECT m.document_id FROM minhash_band m "
                    + "JOIN unnest(?::smallint[], ?::bigint[]) AS q(band, hash) ON m.band = q.band AND m.hash = q.hash "
                    + "WHERE m.document_id <> ? GROUP BY m.document_id ORDER BY count(*) DESC, m.document_id LIMIT ?")) {
                ps.setArray(1, bandArray);
                ps.setArray(2, hashArray);
                ps.setLong(3, excludeDocumentId);
                ps.setInt(4, limit);
                List<Long> ids = new ArrayList<>();
                try (var rs = ps.executeQuery()) {
                    while (rs.next()) {
                        ids.add(rs.getLong(1));
                    }
                }
                return ids;
            }
        });
    }
}
