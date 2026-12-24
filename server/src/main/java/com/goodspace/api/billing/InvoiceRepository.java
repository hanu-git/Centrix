package com.goodspace.api.billing;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {
    List<Invoice> findAllByOrderByCreatedAtDesc();
    List<Invoice> findByCustomerIdOrderByCreatedAtDesc(Long customerId);
    Optional<Invoice> findByIdAndCustomerId(Long id, Long customerId);
}
