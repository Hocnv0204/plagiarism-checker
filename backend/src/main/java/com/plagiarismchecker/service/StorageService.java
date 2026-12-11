package com.plagiarismchecker.service;

import com.plagiarismchecker.config.AppProperties;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Keeps original uploads on disk (a mounted folder in Docker). Phase 2 can swap this for MinIO/S3.
 */
@Service
public class StorageService {

    private final Path root;

    public StorageService(AppProperties properties) {
        this.root = Path.of(properties.storageDir()).toAbsolutePath().normalize();
    }

    public String save(byte[] content, String originalFilename) {
        String safeName = originalFilename == null ? "document"
                : originalFilename.replaceAll("[^A-Za-z0-9._-]", "_");
        LocalDate today = LocalDate.now();
        Path dir = root.resolve(String.valueOf(today.getYear())).resolve(String.format("%02d", today.getMonthValue()));
        Path file = dir.resolve(UUID.randomUUID() + "-" + safeName);
        try {
            Files.createDirectories(dir);
            Files.write(file, content);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not store upload", e);
        }
        return root.relativize(file).toString();
    }

    public byte[] read(String relativePath) {
        try {
            return Files.readAllBytes(root.resolve(relativePath).normalize());
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read upload " + relativePath, e);
        }
    }

    public void delete(String relativePath) {
        if (relativePath == null) {
            return;
        }
        try {
            Files.deleteIfExists(root.resolve(relativePath).normalize());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
