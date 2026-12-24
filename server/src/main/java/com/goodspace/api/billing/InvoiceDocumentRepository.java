package com.goodspace.api.billing;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvoiceDocumentRepository extends JpaRepository<InvoiceDocument, Long> {
    Optional<InvoiceDocument> findByIdAndInvoiceId(Long id, Long invoiceId);
}
