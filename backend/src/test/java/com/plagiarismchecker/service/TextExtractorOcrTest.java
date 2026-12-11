package com.plagiarismchecker.service;

import com.plagiarismchecker.config.AppProperties;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Scanned pages: text drawn into an image, then read back with Tesseract. Skipped if tesseract is missing. */
class TextExtractorOcrTest {

    private static final String LINE_1 = "Public transport reduces traffic";
    private static final String LINE_2 = "in large modern cities";

    private static boolean tesseractInstalled() {
        for (String dir : System.getenv().getOrDefault("PATH", "").split(":")) {
            if (Files.isExecutable(Path.of(dir, "tesseract"))) {
                return true;
            }
        }
        return false;
    }

    private static BufferedImage scan() {
        BufferedImage img = new BufferedImage(1700, 400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        g.setColor(Color.BLACK);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(new Font(Font.SERIF, Font.PLAIN, 64));
        g.drawString(LINE_1, 60, 150);
        g.drawString(LINE_2, 60, 280);
        g.dispose();
        return img;
    }

    private static AppProperties props(boolean ocr) {
        return new AppProperties(null, 0, null, null, null, null, null, null, new AppProperties.Ocr(ocr, "eng"));
    }

    @Test
    void readsTextFromAScannedPdf() throws Exception {
        assumeTrue(tesseractInstalled(), "tesseract not installed");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            PDImageXObject image = LosslessFactory.createFromImage(doc, scan());
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.drawImage(image, 20, 600, 555, 130);
            }
            doc.save(out);
        }
        byte[] pdf = out.toByteArray();

        String text = new TextExtractor(props(true)).extract(pdf, "scan.pdf").toLowerCase();
        assertThat(text).contains("public transport").contains("cities");

        String withoutOcr = new TextExtractor(props(false)).extract(pdf, "scan.pdf");
        assertThat(withoutOcr.strip()).isEmpty();
    }

    @Test
    void readsTextFromAnImage() throws Exception {
        assumeTrue(tesseractInstalled(), "tesseract not installed");
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(scan(), "png", png);
        String text = new TextExtractor(props(true)).extract(png.toByteArray(), "photo.png").toLowerCase();
        assertThat(text).contains("modern cities");
    }
}
