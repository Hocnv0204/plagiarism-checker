package com.plagiarismchecker.service;

import org.springframework.stereotype.Service;

import java.util.List;

/** Phase 1 default: only the local corpus is searched. */
@Service
public class NoOpSourceSearch implements SourceSearch {

    @Override
    public List<WebSource> search(List<String> queries) {
        return List.of();
    }
}
