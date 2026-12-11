package com.plagiarismchecker.web;

import com.plagiarismchecker.core.match.MatchType;
import com.plagiarismchecker.domain.Document;
import com.plagiarismchecker.domain.DocumentStatus;

import java.time.Instant;
import java.util.List;

/** JSON shapes of the REST API. */
public final class Dtos {

    private Dtos() {
    }

    public record DocumentSummary(Long id, String title, String originalFilename, DocumentStatus status,
                                  String errorMessage, int wordCount, boolean inCorpus, boolean checkRequested,
                                  Double similarityPercent, Instant createdAt, Instant completedAt) {

        public static DocumentSummary of(Document d) {
            return new DocumentSummary(d.getId(), d.getTitle(), d.getOriginalFilename(), d.getStatus(),
                    d.getErrorMessage(), d.getWordCount(), d.isInCorpus(), d.isCheckRequested(),
                    d.getSimilarityPercent(), d.getCreatedAt(), d.getCompletedAt());
        }
    }

    public record ReportFilters(boolean excludeQuotes, boolean excludeReferences, int minWords) {
    }

    /** A source and its share of the checked document. {@code rank} 1 is the largest; the UI colours by rank. */
    public record SourceSummary(int rank, Long documentId, String title, double percent, int words) {
    }

    /** A highlighted range [start, end) of the checked text, credited to the source with this rank. */
    public record Highlight(int start, int end, int sourceRank, MatchType type) {
    }

    /** One matched passage, with the matching text from the source for side-by-side view. */
    public record PassageView(int sourceRank, MatchType type, int start, int end, int words, double matchRatio,
                              String sourceExcerpt) {
    }

    public record Report(Long documentId, String title, DocumentStatus status, ReportFilters filters,
                         int totalWords, int countedWords, double similarityPercent, double copyPercent,
                         double paraphrasePercent, String text, List<SourceSummary> sources,
                         List<Highlight> highlights, List<PassageView> passages) {
    }

    public record ApiError(String message) {
    }
}
