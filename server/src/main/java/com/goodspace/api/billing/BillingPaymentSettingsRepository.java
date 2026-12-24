package com.goodspace.api.billing;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BillingPaymentSettingsRepository extends JpaRepository<BillingPaymentSettings, Short> {
}
