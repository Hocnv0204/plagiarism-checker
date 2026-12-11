package com.plagiarismchecker.repo;

import com.plagiarismchecker.domain.Document;
import com.plagiarismchecker.domain.DocumentStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface DocumentRepository extends JpaRepository<Document, Long> {

    List<Document> findAllByOrderByIdDesc(Pageable pageable);

    List<Document> findByStatusIn(Collection<DocumentStatus> statuses);

    long countByInCorpusTrueAndStatus(DocumentStatus status);
}
