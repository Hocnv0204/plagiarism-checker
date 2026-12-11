package com.plagiarismchecker.repo;

import com.plagiarismchecker.domain.MatchPassageEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface MatchPassageRepository extends JpaRepository<MatchPassageEntity, Long> {

    List<MatchPassageEntity> findByDocumentIdOrderByQueryStart(Long documentId);

    @Transactional
    void deleteByDocumentId(Long documentId);
}
