package com.plagiarismchecker.service;

import com.plagiarismchecker.config.AppProperties;
import org.apache.tika.Tika;
import org.apache.tika.exception.TikaException;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.parser.Parser;
import org.apache.tika.parser.ocr.TesseractOCRConfig;
import org.apache.tika.parser.pdf.PDFParserConfig;
import org.apache.tika.sax.BodyContentHandler;
import org.springframework.stereotype.Service;
import org.xml.sax.SAXException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Step 1: text extraction with Apache Tika (PDF, DOCX, ODT, HTML, TXT, ...).
 *
 * <p>Scanned PDFs and images are read with Tesseract OCR when the {@code tesseract} command and its
 * language pack (default "eng") are installed; the backend Docker image includes both. For PDFs the
 * AUTO strategy is used: a page is OCR'd only when it has little or no text layer.</p>
 */
@Service
public class TextExtractor {

    private final Tika tika = new Tika();
    private final Parser parser = new AutoDetectParser();
    private final boolean ocr;
    private final String ocrLanguage;

    public TextExtractor(AppProperties properties) {
        this.ocr = properties.ocr().enabled();
        this.ocrLanguage = properties.ocr().language();
    }

    public String extract(byte[] content, String filename) {
        Metadata metadata = new Metadata();
        if (filename != null) {
            metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, filename);
        }
        ParseContext context = new ParseContext();
        context.set(Parser.class, parser);
        PDFParserConfig pdf = new PDFParserConfig();
        TesseractOCRConfig tesseract = new TesseractOCRConfig();
        if (ocr) {
            pdf.setOcrStrategy(PDFParserConfig.OCR_STRATEGY.AUTO);
            tesseract.setLanguage(ocrLanguage);
        } else {
            pdf.setOcrStrategy(PDFParserConfig.OCR_STRATEGY.NO_OCR);
            tesseract.setSkipOcr(true);
        }
        context.set(PDFParserConfig.class, pdf);
        context.set(TesseractOCRConfig.class, tesseract);
        BodyContentHandler handler = new BodyContentHandler(-1);
        try (InputStream in = new ByteArrayInputStream(content)) {
            parser.parse(in, handler, metadata, context);
            return handler.toString().strip();
        } catch (IOException | SAXException | TikaException e) {
            throw new IllegalStateException("Could not read text from " + filename + ": " + e.getMessage(), e);
        }
    }

    public String detectType(byte[] content, String filename) {
        return tika.detect(content, filename);
    }
}
