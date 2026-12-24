package com.goodspace.api.user;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Erases what the app no longer collects but may still store from before: a customer's payment references, payment
 * screenshots and admins' notes about them. The invoices themselves stay as business records. This uses plain SQL
 * because the invoice code no longer maps those columns.
 */
@Component
class PaymentProofEraser {
    private static final Logger log = LoggerFactory.getLogger(PaymentProofEraser.class);

    private final JdbcTemplate jdbc;
    private final Path storageRoot;

    PaymentProofEraser(
            JdbcTemplate jdbc, @Value("${centrix.invoice-storage-dir:./uploads/invoices}") String storageDirectory) {
        this.jdbc = jdbc;
        this.storageRoot = Path.of(storageDirectory).toAbsolutePath().normalize();
    }

    /** Must run inside a transaction. Files are removed only once it commits, so a failure loses nothing. */
    void erase(long customerId) {
        List<String> storageKeys = jdbc.queryForList("""
                DELETE FROM invoice_documents document USING invoices invoice
                WHERE document.invoice_id = invoice.id
                  AND invoice.customer_id = ?
                  AND document.document_type = 'CUSTOMER_PAYMENT_PROOF'
                RETURNING document.storage_key""", String.class, customerId);
        jdbc.update("UPDATE invoices SET payment_reference = NULL, admin_note = NULL WHERE customer_id = ?", customerId);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                storageKeys.forEach(PaymentProofEraser.this::deleteFile);
            }
        });
    }

    private void deleteFile(String storageKey) {
        Path file = storageRoot.resolve(storageKey).normalize();
        if (!file.startsWith(storageRoot)) {
            log.error("Skipped a payment proof stored outside the upload folder: {}", storageKey);
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException exception) {
            log.error("Could not delete payment proof {}. Remove it by hand.", storageKey, exception);
        }
    }
}
