package com.plagiarismchecker.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * An uploaded or pasted document. It can be checked against the corpus, added to the corpus so
 * later documents are compared with it, or both.
 */
@Entity
@Table(name = "document")
public class Document {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    private String originalFilename;
    private String contentType;
    private String storagePath;

    @Column(columnDefinition = "text")
    private String text;

    private int wordCount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DocumentStatus status = DocumentStatus.PENDING;

    @Column(columnDefinition = "text")
    private String errorMessage;

    /** Whether later documents are compared against this one. */
    private boolean inCorpus;

    /** Whether this document itself is checked against the corpus. */
    private boolean checkRequested;

    private Double similarityPercent;

    /** The assignment prompt or template given to students; its text can be excluded from the report. */
    @Column(columnDefinition = "text")
    private String promptText;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SourceType sourceType = SourceType.SUBMISSION;

    /** Address of a fetched web page or Wikipedia article. */
    private String url;

    /** Whether to search the web for sources when this document is checked. */
    private boolean webSearch;

    private Instant createdAt = Instant.now();
    private Instant completedAt;

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getOriginalFilename() { return originalFilename; }
    public void setOriginalFilename(String originalFilename) { this.originalFilename = originalFilename; }
    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }
    public String getStoragePath() { return storagePath; }
    public void setStoragePath(String storagePath) { this.storagePath = storagePath; }
    public String getText() { return text; }
    public void setText(String text) { this.text = text; }
    public int getWordCount() { return wordCount; }
    public void setWordCount(int wordCount) { this.wordCount = wordCount; }
    public DocumentStatus getStatus() { return status; }
    public void setStatus(DocumentStatus status) { this.status = status; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public boolean isInCorpus() { return inCorpus; }
    public void setInCorpus(boolean inCorpus) { this.inCorpus = inCorpus; }
    public boolean isCheckRequested() { return checkRequested; }
    public void setCheckRequested(boolean checkRequested) { this.checkRequested = checkRequested; }
    public Double getSimilarityPercent() { return similarityPercent; }
    public void setSimilarityPercent(Double similarityPercent) { this.similarityPercent = similarityPercent; }
    public String getPromptText() { return promptText; }
    public void setPromptText(String promptText) { this.promptText = promptText; }
    public SourceType getSourceType() { return sourceType; }
    public void setSourceType(SourceType sourceType) { this.sourceType = sourceType; }
    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }
    public boolean isWebSearch() { return webSearch; }
    public void setWebSearch(boolean webSearch) { this.webSearch = webSearch; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
}
