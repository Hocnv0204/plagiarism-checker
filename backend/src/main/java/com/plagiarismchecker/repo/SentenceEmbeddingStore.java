package com.plagiarismchecker.repo;

import com.plagiarismchecker.core.paraphrase.ParaphraseMatcher.Neighbor;
import com.plagiarismchecker.core.text.SentenceSplitter.Sentence;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;

/** Sentence vectors in pgvector, searched with the HNSW cosine index. */
@Repository
public class SentenceEmbeddingStore {

    private final JdbcTemplate jdbc;

    public SentenceEmbeddingStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void add(long documentId, List<Sentence> sentences, float[][] vectors) {
        List<Integer> rows = new ArrayList<>();
        for (int i = 0; i < sentences.size(); i++) {
            rows.add(i);
        }
        jdbc.batchUpdate("INSERT INTO sentence_embedding (document_id, token_start, token_end, embedding) "
                + "VALUES (?, ?, ?, ?::vector)", rows, 500, (ps, i) -> {
            ps.setLong(1, documentId);
            ps.setInt(2, sentences.get(i).tokenStart());
            ps.setInt(3, sentences.get(i).tokenEnd());
            ps.setString(4, literal(vectors[i]));
        });
    }

    public void remove(long documentId) {
        jdbc.update("DELETE FROM sentence_embedding WHERE document_id = ?", documentId);
    }

    /** The {@code k} corpus sentences closest to {@code vector}, excluding one document's own sentences. */
    public List<Neighbor> nearest(float[] vector, int k, long excludeDocumentId) {
        String v = literal(vector);
        return jdbc.query("SELECT document_id, token_start, token_end, 1 - (embedding <=> ?::vector) AS similarity "
                        + "FROM sentence_embedding WHERE document_id <> ? ORDER BY embedding <=> ?::vector LIMIT ?",
                (rs, n) -> new Neighbor(rs.getLong(1), rs.getInt(2), rs.getInt(3), rs.getDouble(4)),
                v, excludeDocumentId, v, k);
    }

    static String literal(float[] vector) {
        StringBuilder sb = new StringBuilder(vector.length * 10).append('[');
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(vector[i]);
        }
        return sb.append(']').toString();
    }
}
