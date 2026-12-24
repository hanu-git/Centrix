package com.goodspace.api.billing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

class InvoiceFileStorageTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void storesByDetectedContentTypeAndStripsClientPath() throws Exception {
        InvoiceFileStorage storage = new InvoiceFileStorage(temporaryDirectory.toString());
        byte[] png = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        MockMultipartFile upload = new MockMultipartFile(
                "document", "..\\private\\receipt.jpg", "image/jpeg", png);

        InvoiceFileStorage.StoredFile stored = storage.store(upload);

        assertEquals("image/png", stored.contentType());
        assertEquals("receipt.jpg", stored.originalFilename());
        assertTrue(Files.isRegularFile(storage.resolve(stored.storageKey())));
    }

    @Test
    void rejectsUnsupportedContentEvenWhenFilenameLooksLikePdf() {
        InvoiceFileStorage storage = new InvoiceFileStorage(temporaryDirectory.toString());
        MockMultipartFile upload = new MockMultipartFile(
                "document", "invoice.pdf", "application/pdf", "not a pdf".getBytes());

        assertThrows(ResponseStatusException.class, () -> storage.store(upload));
    }

    @Test
    void rejectsFilesOverTenMegabytes() {
        InvoiceFileStorage storage = new InvoiceFileStorage(temporaryDirectory.toString());
        MockMultipartFile upload = new MockMultipartFile(
                "document", "large.pdf", "application/pdf", new byte[10 * 1024 * 1024 + 1]);

        assertThrows(ResponseStatusException.class, () -> storage.store(upload));
    }
}
