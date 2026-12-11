package com.plagiarismchecker.repo;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Array;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/** How many corpus documents contain each word (used to pick rare sentences as web queries). */
@Repository
public class TermStats {

    private static final int MAX_TERM_LENGTH = 200;

    private final JdbcTemplate jdbc;

    public TermStats(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Counts a document's distinct terms once (+1) or takes them away again (-1). */
    public void add(Collection<String> distinctTerms, int delta) {
        String[] terms = distinctTerms.stream().filter(t -> t.length() <= MAX_TERM_LENGTH).toArray(String[]::new);
        if (terms.length == 0) {
            return;
        }
        jdbc.execute((java.sql.Connection con) -> {
            Array array = con.createArrayOf("varchar", terms);
            String sql = delta > 0
                    ? "INSERT INTO term_stats (term, doc_count) SELECT t, ? FROM unnest(?::varchar[]) AS t "
                    + "ON CONFLICT (term) DO UPDATE SET doc_count = term_stats.doc_count + EXCLUDED.doc_count"
                    : "UPDATE term_stats SET doc_count = GREATEST(0, doc_count + ?) WHERE term = ANY(?::varchar[])";
            try (var ps = con.prepareStatement(sql)) {
                ps.setInt(1, delta);
                ps.setArray(2, array);
                return ps.executeUpdate();
            }
        });
    }

    public Map<String, Integer> documentFrequencies(Collection<String> terms) {
        String[] array = terms.stream().filter(t -> t.length() <= MAX_TERM_LENGTH).distinct().toArray(String[]::new);
        Map<String, Integer> result = new HashMap<>();
        if (array.length == 0) {
            return result;
        }
        jdbc.execute((java.sql.Connection con) -> {
            try (var ps = con.prepareStatement("SELECT term, doc_count FROM term_stats WHERE term = ANY(?)")) {
                ps.setArray(1, con.createArrayOf("varchar", array));
                try (var rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.put(rs.getString(1), rs.getInt(2));
                    }
                }
            }
            return null;
        });
        return result;
    }
}
