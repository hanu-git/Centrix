package com.goodspace.api.billing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Component
public class InvoiceFileStorage {
    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;
    private final Path storageRoot;

    public InvoiceFileStorage(@Value("${centrix.invoice-storage-dir:./uploads/invoices}") String storageDirectory) {
        this.storageRoot = Path.of(storageDirectory).toAbsolutePath().normalize();
    }

    public StoredFile store(MultipartFile upload) {
        if (upload == null || upload.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose an invoice or payment proof file.");
        }
        if (upload.getSize() > MAX_FILE_SIZE) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Files must be 10 MB or smaller.");
        }

        byte[] content;
        try {
            content = upload.getBytes();
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "The uploaded file could not be read.", exception);
        }
        if (content.length > MAX_FILE_SIZE) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Files must be 10 MB or smaller.");
        }
        DetectedFile detected = detect(content);
        String storageKey = UUID.randomUUID() + detected.extension();
        Path target = storageRoot.resolve(storageKey).normalize();
        if (!target.startsWith(storageRoot)) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "The document path is invalid.");
        }
        try {
            Files.createDirectories(storageRoot);
            Files.write(target, content, StandardOpenOption.CREATE_NEW);
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "The uploaded file could not be stored.", exception);
        }
        return new StoredFile(storageKey, safeFilename(upload.getOriginalFilename()), detected.contentType(), content.length);
    }

    public Path resolve(String storageKey) {
        Path target = storageRoot.resolve(storageKey).normalize();
        if (!target.startsWith(storageRoot) || !Files.isRegularFile(target)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "The requested document was not found.");
        }
        return target;
    }

    private DetectedFile detect(byte[] content) {
        if (matches(content, new int[] {0x25, 0x50, 0x44, 0x46, 0x2D})) {
            return new DetectedFile("application/pdf", ".pdf");
        }
        if (matches(content, new int[] {0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A})) {
            return new DetectedFile("image/png", ".png");
        }
        if (matches(content, new int[] {0xFF, 0xD8, 0xFF})) {
            return new DetectedFile("image/jpeg", ".jpg");
        }
        if (content.length >= 12
                && matchesAt(content, 0, new int[] {0x52, 0x49, 0x46, 0x46})
                && matchesAt(content, 8, new int[] {0x57, 0x45, 0x42, 0x50})) {
            return new DetectedFile("image/webp", ".webp");
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only PDF, PNG, JPG, and WebP files are supported.");
    }

    private boolean matches(byte[] content, int[] signature) {
        return matchesAt(content, 0, signature);
    }

    private boolean matchesAt(byte[] content, int offset, int[] signature) {
        if (content.length < offset + signature.length) {
            return false;
        }
        for (int index = 0; index < signature.length; index++) {
            if ((content[offset + index] & 0xFF) != signature[index]) {
                return false;
            }
        }
        return true;
    }

    private String safeFilename(String originalFilename) {
        String normalized = originalFilename == null ? "" : originalFilename.replace('\\', '/');
        int separator = normalized.lastIndexOf('/');
        String filename = normalized.substring(separator + 1).replaceAll("[\\r\\n\\p{Cntrl}]", "").trim();
        if (filename.isEmpty()) {
            filename = "document";
        }
        return filename.length() > 255 ? filename.substring(filename.length() - 255) : filename;
    }

    public record StoredFile(String storageKey, String originalFilename, String contentType, long fileSize) {
    }

    private record DetectedFile(String contentType, String extension) {
    }
}
