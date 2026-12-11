package com.plagiarismchecker.service;

import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.plagiarismchecker.domain.SourceType;
import com.plagiarismchecker.web.Dtos.Highlight;
import com.plagiarismchecker.web.Dtos.Report;
import com.plagiarismchecker.web.Dtos.SourceSummary;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Renders a report as PDF (OpenPDF): the percentages by type, the ranked sources and the checked text
 * with each matched passage tinted in its source's colour. Verbatim passages are tinted, minor edits
 * are also underlined, paraphrase is also in italics. Uses DejaVu Sans when installed (wide Unicode
 * coverage), otherwise the built-in Helvetica.
 */
@Component
public class ReportPdfWriter {

    /** Same palette as the web UI (frontend/src/colors.js): solid for swatches, tint for highlights. */
    private static final Color[][] PALETTE = {
            {new Color(0xd1495b), new Color(0xf8d3d8)},
            {new Color(0x2e86ab), new Color(0xcfe6f1)},
            {new Color(0xe09f3e), new Color(0xf7e3c2)},
            {new Color(0x3b8b5a), new Color(0xd2eadb)},
            {new Color(0x7b5ea7), new Color(0xe2d9ef)},
            {new Color(0xc0603b), new Color(0xf2d9cd)},
            {new Color(0x1f9e93), new Color(0xcbece9)},
            {new Color(0x8a7d2b), new Color(0xebe6c6)},
    };
    private static final String[] FONT_CANDIDATES = {
            "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
            "/usr/share/fonts/dejavu/DejaVuSans.ttf",
            "/usr/share/fonts/TTF/DejaVuSans.ttf",
    };

    private final BaseFont baseFont;

    public ReportPdfWriter() {
        this.baseFont = loadFont();
    }

    private static BaseFont loadFont() {
        try {
            for (String path : FONT_CANDIDATES) {
                if (Files.isReadable(Path.of(path))) {
                    return BaseFont.createFont(path, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
                }
            }
            return BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
        } catch (IOException | DocumentException e) {
            throw new IllegalStateException("No font for PDF export", e);
        }
    }

    static Color[] color(int rank) {
        return PALETTE[(rank - 1) % PALETTE.length];
    }

    public byte[] write(Report report) {
        Font title = new Font(baseFont, 16, Font.BOLD);
        Font heading = new Font(baseFont, 12, Font.BOLD);
        Font body = new Font(baseFont, 10);
        Font small = new Font(baseFont, 8, Font.NORMAL, Color.DARK_GRAY);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document pdf = new Document(PageSize.A4, 48, 48, 48, 48);
        try {
            PdfWriter.getInstance(pdf, out);
            pdf.addTitle("Similarity report: " + report.title());
            pdf.open();
            pdf.add(new Paragraph("Similarity report", title));
            pdf.add(new Paragraph(report.title(), heading));
            pdf.add(new Paragraph("Generated " + ZonedDateTime.now().format(DateTimeFormatter.RFC_1123_DATE_TIME)
                    + " · " + report.countedWords() + " of " + report.totalWords() + " words counted", small));
            pdf.add(Chunk.NEWLINE);

            PdfPTable summary = new PdfPTable(4);
            summary.setWidthPercentage(100);
            addCell(summary, "Overall similarity", pct(report.similarityPercent()), heading, body);
            addCell(summary, "Verbatim", pct(report.verbatimPercent()), heading, body);
            addCell(summary, "Lightly edited", pct(report.minorEditPercent()), heading, body);
            addCell(summary, "Paraphrase", pct(report.paraphrasePercent()), heading, body);
            pdf.add(summary);
            pdf.add(new Paragraph(filtersLine(report), small));
            if (report.notes() != null && !report.notes().isBlank()) {
                pdf.add(new Paragraph("Note: " + report.notes(), small));
            }
            pdf.add(Chunk.NEWLINE);

            pdf.add(new Paragraph("Sources", heading));
            if (report.sources().isEmpty()) {
                pdf.add(new Paragraph("No matching sources.", body));
            }
            for (SourceSummary s : report.sources()) {
                Paragraph line = new Paragraph();
                Chunk swatch = new Chunk(" " + s.rank() + " ", new Font(baseFont, 9, Font.BOLD, Color.WHITE));
                swatch.setBackground(color(s.rank())[0]);
                line.add(swatch);
                line.add(new Chunk("  " + pct(s.percent()) + "  " + s.title(), body));
                String origin = origin(s);
                if (origin != null) {
                    line.add(new Chunk("  (" + origin + ")", small));
                }
                pdf.add(line);
            }
            pdf.add(Chunk.NEWLINE);

            pdf.add(new Paragraph("Checked text", heading));
            pdf.add(new Paragraph("Tinted: verbatim. Tinted and underlined: lightly edited. "
                    + "Tinted and italic: paraphrase. The number is the source's rank.", small));
            pdf.add(highlightedText(report, body));
            pdf.add(Chunk.NEWLINE);
            pdf.add(new Paragraph("A similarity percentage is not proof of plagiarism. Matches may be properly "
                    + "cited quotations, common phrases or the assignment's own wording; a person should "
                    + "read each passage before drawing any conclusion.", small));
            pdf.close();
        } catch (DocumentException e) {
            throw new IllegalStateException("Could not build the PDF report", e);
        }
        return out.toByteArray();
    }

    private Paragraph highlightedText(Report report, Font body) {
        String text = report.text() == null ? "" : report.text();
        Paragraph p = new Paragraph();
        p.setLeading(14);
        p.setAlignment(Element.ALIGN_LEFT);
        List<Highlight> highlights = report.highlights();
        int pos = 0;
        for (Highlight h : highlights) {
            if (h.start() < pos || h.end() > text.length()) {
                continue;
            }
            if (h.start() > pos) {
                p.add(new Chunk(text.substring(pos, h.start()), body));
            }
            Chunk mark = new Chunk(String.valueOf(h.sourceRank()),
                    new Font(baseFont, 6, Font.BOLD, color(h.sourceRank())[0]));
            mark.setTextRise(4);
            p.add(mark);
            int style = switch (h.type()) {
                case VERBATIM -> Font.NORMAL;
                case MINOR_EDIT -> Font.UNDERLINE;
                case PARAPHRASE -> Font.ITALIC;
            };
            Chunk chunk = new Chunk(text.substring(h.start(), h.end()), new Font(baseFont, 10, style));
            chunk.setBackground(color(h.sourceRank())[1]);
            p.add(chunk);
            pos = h.end();
        }
        if (pos < text.length()) {
            p.add(new Chunk(text.substring(pos), body));
        }
        return p;
    }

    private static void addCell(PdfPTable table, String label, String value, Font valueFont, Font labelFont) {
        Phrase phrase = new Phrase();
        phrase.add(new Chunk(value + "\n", valueFont));
        phrase.add(new Chunk(label, labelFont));
        PdfPCell cell = new PdfPCell(phrase);
        cell.setPadding(6);
        table.addCell(cell);
    }

    private static String filtersLine(Report r) {
        StringBuilder sb = new StringBuilder("Filters: passages of at least ").append(r.filters().minWords())
                .append(" words");
        if (r.filters().excludeQuotes()) {
            sb.append(", quotations excluded");
        }
        if (r.filters().excludeReferences()) {
            sb.append(", reference list excluded");
        }
        if (r.filters().excludePrompt() && r.hasPrompt()) {
            sb.append(", assignment prompt excluded");
        }
        return sb.append('.').toString();
    }

    private static String origin(SourceSummary s) {
        if (s.sourceType() == SourceType.WEB) {
            return "web: " + s.url();
        }
        if (s.sourceType() == SourceType.WIKIPEDIA) {
            return "Wikipedia: " + s.url();
        }
        return s.sourceType() == SourceType.SUBMISSION ? "submitted document #" + s.documentId() : null;
    }

    static String pct(double value) {
        return String.format(Locale.ROOT, "%.1f%%", value);
    }

}
