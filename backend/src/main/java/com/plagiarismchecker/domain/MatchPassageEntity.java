package com.plagiarismchecker.domain;

import com.plagiarismchecker.core.match.MatchType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A passage of a checked document that matches a corpus document. Token ranges are [start, end). */
@Entity
@Table(name = "match_passage")
public class MatchPassageEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long documentId;

    @Column(nullable = false)
    private Long sourceDocumentId;

    private int queryStart;
    private int queryEnd;
    private int sourceStart;
    private int sourceEnd;
    private int matchedWords;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MatchType matchType;

    protected MatchPassageEntity() {
    }

    public MatchPassageEntity(Long documentId, Long sourceDocumentId, int queryStart, int queryEnd,
                              int sourceStart, int sourceEnd, int matchedWords, MatchType matchType) {
        this.documentId = documentId;
        this.sourceDocumentId = sourceDocumentId;
        this.queryStart = queryStart;
        this.queryEnd = queryEnd;
        this.sourceStart = sourceStart;
        this.sourceEnd = sourceEnd;
        this.matchedWords = matchedWords;
        this.matchType = matchType;
    }

    public Long getId() { return id; }
    public Long getDocumentId() { return documentId; }
    public Long getSourceDocumentId() { return sourceDocumentId; }
    public int getQueryStart() { return queryStart; }
    public int getQueryEnd() { return queryEnd; }
    public int getSourceStart() { return sourceStart; }
    public int getSourceEnd() { return sourceEnd; }
    public int getMatchedWords() { return matchedWords; }
    public MatchType getMatchType() { return matchType; }
}
