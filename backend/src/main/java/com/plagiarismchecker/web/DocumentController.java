package com.plagiarismchecker.web;

import com.plagiarismchecker.domain.DocumentStatus;
import com.plagiarismchecker.service.ReportPdfWriter;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import com.plagiarismchecker.domain.Document;
import com.plagiarismchecker.service.DocumentService;
import com.plagiarismchecker.service.ReportService;
import com.plagiarismchecker.web.Dtos.ApiError;
import com.plagiarismchecker.web.Dtos.DocumentSummary;
import com.plagiarismchecker.web.Dtos.Report;
import com.plagiarismchecker.web.Dtos.ReportFilters;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final DocumentService documentService;
    private final ReportService reportService;
    private final ReportPdfWriter pdfWriter;

    public DocumentController(DocumentService documentService, ReportService reportService,
                              ReportPdfWriter pdfWriter) {
        this.documentService = documentService;
        this.reportService = reportService;
        this.pdfWriter = pdfWriter;
    }

    /**
     * Upload a file or paste text. {@code check}: compare it against the corpus.
     * {@code addToCorpus}: let later documents be compared against it. {@code prompt}: the assignment
     * prompt or template, whose wording the report can leave out. {@code webSearch}: also look for
     * sources on the web (only if a provider is configured on the server).
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> create(@RequestParam(value = "file", required = false) MultipartFile file,
                                    @RequestParam(value = "text", required = false) String text,
                                    @RequestParam(value = "title", required = false) String title,
                                    @RequestParam(value = "check", defaultValue = "true") boolean check,
                                    @RequestParam(value = "addToCorpus", defaultValue = "true") boolean addToCorpus,
                                    @RequestParam(value = "prompt", required = false) String prompt,
                                    @RequestParam(value = "webSearch", defaultValue = "false") boolean webSearch)
            throws IOException {
        Document doc;
        DocumentService.Options options = new DocumentService.Options(check, addToCorpus, prompt, webSearch);
        if (file != null && !file.isEmpty()) {
            doc = documentService.createFromFile(title, file.getOriginalFilename(), file.getContentType(),
                    file.getBytes(), options);
        } else if (text != null && !text.isBlank()) {
            doc = documentService.createFromText(title, text, options);
        } else {
            return ResponseEntity.badRequest().body(new ApiError("Send a file or some text."));
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(DocumentSummary.of(doc));
    }

    @GetMapping
    public List<DocumentSummary> list(@RequestParam(value = "limit", defaultValue = "50") int limit) {
        return documentService.recent(limit).stream().map(DocumentSummary::of).toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<DocumentSummary> get(@PathVariable long id) {
        return documentService.find(id).map(DocumentSummary::of).map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/{id}/report")
    public ResponseEntity<Report> report(@PathVariable long id,
                                         @RequestParam(value = "excludeQuotes", defaultValue = "false") boolean excludeQuotes,
                                         @RequestParam(value = "excludeReferences", defaultValue = "false") boolean excludeReferences,
                                         @RequestParam(value = "excludePrompt", defaultValue = "true") boolean excludePrompt,
                                         @RequestParam(value = "minWords", defaultValue = "12") int minWords) {
        ReportFilters filters = new ReportFilters(excludeQuotes, excludeReferences, excludePrompt, Math.max(0, minWords));
        return documentService.find(id).map(doc -> reportService.build(doc, filters)).map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /** The same report as a PDF file, with the same filters. */
    @GetMapping(value = "/{id}/report.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> reportPdf(@PathVariable long id,
                                            @RequestParam(value = "excludeQuotes", defaultValue = "false") boolean excludeQuotes,
                                            @RequestParam(value = "excludeReferences", defaultValue = "false") boolean excludeReferences,
                                            @RequestParam(value = "excludePrompt", defaultValue = "true") boolean excludePrompt,
                                            @RequestParam(value = "minWords", defaultValue = "12") int minWords) {
        ReportFilters filters = new ReportFilters(excludeQuotes, excludeReferences, excludePrompt, Math.max(0, minWords));
        return documentService.find(id).<ResponseEntity<byte[]>>map(doc -> {
            if (doc.getStatus() != DocumentStatus.DONE) {
                return ResponseEntity.status(HttpStatus.CONFLICT).build();
            }
            byte[] pdf = pdfWriter.write(reportService.build(doc, filters));
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename("similarity-report-" + id + ".pdf").build().toString())
                    .contentType(MediaType.APPLICATION_PDF).body(pdf);
        }).orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        return documentService.delete(id) ? ResponseEntity.noContent().build() : ResponseEntity.notFound().build();
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> tooLarge() {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(new ApiError("The file is larger than 20 MB."));
    }
}
