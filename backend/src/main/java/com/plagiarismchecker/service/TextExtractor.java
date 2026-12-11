package com.plagiarismchecker.service;

import org.apache.tika.Tika;
import org.apache.tika.exception.TikaException;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.IOException;

/**
 * Step 1: text extraction with Apache Tika (PDF, DOCX, ODT, TXT, ...). Scanned PDFs need Tesseract
 * installed with the "eng" language pack; Tika uses it automatically when it is on the PATH.
 */
@Service
public class TextExtractor {

    private final Tika tika = new Tika();

    public TextExtractor() {
        tika.setMaxStringLength(-1);
    }

    public String extract(byte[] content, String filename) {
        try {
            String text = tika.parseToString(new ByteArrayInputStream(content),
                    new org.apache.tika.metadata.Metadata() {{
                        if (filename != null) {
                            set("resourceName", filename);
                        }
                    }});
            return text == null ? "" : text.strip();
        } catch (IOException | TikaException e) {
            throw new IllegalStateException("Could not read text from " + filename + ": " + e.getMessage(), e);
        }
    }

    public String detectType(byte[] content, String filename) {
        return tika.detect(content, filename);
    }
}
