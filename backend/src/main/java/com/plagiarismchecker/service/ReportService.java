package com.plagiarismchecker.service;

import com.plagiarismchecker.core.match.PromptExclusion;
import com.plagiarismchecker.core.match.MatchType;
import com.plagiarismchecker.core.report.SimilarityCalculator;
import com.plagiarismchecker.core.report.SimilarityCalculator.Coverage;
import com.plagiarismchecker.core.report.SourcePassage;
import com.plagiarismchecker.core.text.ExclusionZones;
import com.plagiarismchecker.core.text.Token;
import com.plagiarismchecker.domain.Document;
import com.plagiarismchecker.domain.DocumentStatus;
import com.plagiarismchecker.domain.MatchPassageEntity;
import com.plagiarismchecker.repo.DocumentRepository;
import com.plagiarismchecker.repo.MatchPassageRepository;
import com.plagiarismchecker.web.Dtos.Highlight;
import com.plagiarismchecker.web.Dtos.PassageView;
import com.plagiarismchecker.web.Dtos.Report;
import com.plagiarismchecker.web.Dtos.ReportFilters;
import com.plagiarismchecker.web.Dtos.SourceSummary;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Builds the similarity report. Percentages are recomputed on every request from the stored
 * passages, so changing a filter (quotes, references, minimum words) updates the report instantly.
 */
@Service
public class ReportService {

    private static final int MAX_EXCERPT_CHARS = 4_000;

    private final DocumentRepository documents;
    private final MatchPassageRepository passages;
    private final CheckService checkService;

    public ReportService(DocumentRepository documents, MatchPassageRepository passages, CheckService checkService) {
        this.documents = documents;
        this.passages = passages;
        this.checkService = checkService;
    }

    public Report build(Document doc, ReportFilters filters) {
        if (doc.getStatus() != DocumentStatus.DONE || doc.getText() == null) {
            return new Report(doc.getId(), doc.getTitle(), doc.getStatus(), filters, 0, 0, 0, 0, 0, 0, 0,
                    doc.getPromptText() != null, doc.getErrorMessage(), doc.getText(), List.of(), List.of(), List.of());
        }
        String text = doc.getText();
        List<Token> tokens = checkService.tokenizer().tokenize(text);
        boolean[] excluded = ExclusionZones.excludedTokens(text, tokens, filters.excludeQuotes(),
                filters.excludeReferences());
        if (filters.excludePrompt() && doc.getPromptText() != null) {
            boolean[] prompt = PromptExclusion.tokens(tokens, checkService.winnower().fingerprints(tokens),
                    doc.getPromptText(), checkService.tokenizer(), checkService.winnower(), checkService.settings());
            if (excluded == null) {
                excluded = prompt;
            } else {
                for (int i = 0; i < excluded.length; i++) {
                    excluded[i] |= prompt[i];
                }
            }
        }
        List<MatchPassageEntity> stored = passages.findByDocumentIdOrderByQueryStart(doc.getId());
        List<SourcePassage> sourcePassages = stored.stream().map(p -> new SourcePassage(
                p.getSourceDocumentId(), p.getQueryStart(), p.getQueryEnd(), p.getMatchType())).toList();
        Coverage coverage = SimilarityCalculator.compute(tokens.size(), excluded, sourcePassages, filters.minWords());

        // Rank sources by credited words.
        List<Map.Entry<Long, Integer>> ranked = new ArrayList<>(coverage.wordsBySource().entrySet());
        ranked.sort((a, b) -> !Objects.equals(a.getValue(), b.getValue())
                ? Integer.compare(b.getValue(), a.getValue()) : Long.compare(a.getKey(), b.getKey()));
        Map<Long, Integer> rankOf = new HashMap<>();
        Map<Long, Document> sourceDocs = new HashMap<>();
        documents.findAllById(coverage.wordsBySource().keySet()).forEach(d -> sourceDocs.put(d.getId(), d));
        List<SourceSummary> sources = new ArrayList<>();
        for (Map.Entry<Long, Integer> e : ranked) {
            int rank = sources.size() + 1;
            rankOf.put(e.getKey(), rank);
            Document source = sourceDocs.get(e.getKey());
            String title = source == null ? "Deleted document" : source.getTitle();
            sources.add(new SourceSummary(rank, e.getKey(), title, source == null ? null : source.getSourceType(),
                    source == null ? null : source.getUrl(), coverage.sourcePercent(e.getKey()), e.getValue()));
        }

        return new Report(doc.getId(), doc.getTitle(), doc.getStatus(), filters, tokens.size(),
                coverage.countedWords(), coverage.similarityPercent(), coverage.verbatimPercent(),
                coverage.minorEditPercent(), coverage.copyPercent(), coverage.paraphrasePercent(),
                doc.getPromptText() != null, doc.getErrorMessage(), text, sources, highlights(tokens, coverage, rankOf),
                passageViews(stored, tokens, filters, rankOf, sourceDocs));
    }

    private static List<Highlight> highlights(List<Token> tokens, Coverage coverage, Map<Long, Integer> rankOf) {
        List<Highlight> result = new ArrayList<>();
        long[] owner = coverage.owner();
        MatchType[] type = coverage.ownerType();
        int i = 0;
        while (i < tokens.size()) {
            if (owner[i] == -1) {
                i++;
                continue;
            }
            int j = i;
            while (j + 1 < tokens.size() && owner[j + 1] == owner[i] && type[j + 1] == type[i]) {
                j++;
            }
            result.add(new Highlight(tokens.get(i).start(), tokens.get(j).end(), rankOf.get(owner[i]), type[i]));
            i = j + 1;
        }
        return result;
    }

    private List<PassageView> passageViews(List<MatchPassageEntity> stored, List<Token> tokens, ReportFilters filters,
                                           Map<Long, Integer> rankOf, Map<Long, Document> sourceDocs) {
        Map<Long, List<Token>> sourceTokens = new HashMap<>();
        List<PassageView> views = new ArrayList<>();
        for (MatchPassageEntity p : stored) {
            Integer rank = rankOf.get(p.getSourceDocumentId());
            int length = p.getQueryEnd() - p.getQueryStart();
            if (rank == null || length < filters.minWords() || p.getQueryEnd() > tokens.size()) {
                continue;
            }
            String excerpt = "";
            Document source = sourceDocs.get(p.getSourceDocumentId());
            if (source != null && source.getText() != null && p.getSourceEnd() > p.getSourceStart()) {
                List<Token> st = sourceTokens.computeIfAbsent(source.getId(),
                        id -> checkService.tokenizer().tokenize(source.getText()));
                if (p.getSourceEnd() <= st.size()) {
                    excerpt = source.getText().substring(st.get(p.getSourceStart()).start(),
                            st.get(p.getSourceEnd() - 1).end());
                    if (excerpt.length() > MAX_EXCERPT_CHARS) {
                        excerpt = excerpt.substring(0, MAX_EXCERPT_CHARS) + "…";
                    }
                }
            }
            views.add(new PassageView(rank, p.getMatchType(), tokens.get(p.getQueryStart()).start(),
                    tokens.get(p.getQueryEnd() - 1).end(), length,
                    length == 0 ? 0 : (double) p.getMatchedWords() / length, excerpt));
        }
        return views;
    }
}
