package com.plagiarismchecker.service;

import com.plagiarismchecker.core.match.MatchType;
import com.plagiarismchecker.domain.DocumentStatus;
import com.plagiarismchecker.domain.SourceType;
import com.plagiarismchecker.web.Dtos.Highlight;
import com.plagiarismchecker.web.Dtos.Report;
import com.plagiarismchecker.web.Dtos.ReportFilters;
import com.plagiarismchecker.web.Dtos.SourceSummary;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReportPdfWriterTest {

    @Test
    void writesAReadablePdfWithSummarySourcesAndText() throws Exception {
        String text = "Public transport reduces congestion in large cities. Trường học là nơi học tập. "
                + "Buses carry more people per lane than private cars.";
        Report report = new Report(42L, "Essay on transport", DocumentStatus.DONE,
                new ReportFilters(true, true, true, 0), 22, 20, 45.0, 20.0, 10.0, 30.0, 15.0, true,
                "Web search was not available.", text,
                List.of(new SourceSummary(1, 7L, "Transport article", SourceType.WEB, "https://example.org/a", 30.0, 6),
                        new SourceSummary(2, 9L, "Student essay #9", SourceType.SUBMISSION, null, 15.0, 3)),
                List.of(new Highlight(0, 51, 1, MatchType.VERBATIM),
                        new Highlight(80, 130, 2, MatchType.PARAPHRASE)),
                List.of());

        byte[] pdf = new ReportPdfWriter().write(report);

        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            String out = new PDFTextStripper().getText(doc).replaceAll("\\s+", " ");
            assertThat(out).contains("Essay on transport").contains("45")
                    .contains("Verbatim").contains("Paraphrase")
                    .contains("Transport article").contains("https://example.org/a")
                    .contains("Web search was not available")
                    .contains("Public transport reduces congestion")
                    .contains("Trường học"); // Vietnamese letters survive when DejaVu is installed
        }
    }

    @Test
    void percentFormattingAndRankColours() {
        assertThat(ReportPdfWriter.pct(12.345)).isEqualTo("12.3%");
        assertThat(ReportPdfWriter.color(1)).isNotEqualTo(ReportPdfWriter.color(2));
    }
}
