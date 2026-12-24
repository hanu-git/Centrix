package com.goodspace.api.billing;

import com.goodspace.api.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "billing_payment_settings")
public class BillingPaymentSettings {
    @Id
    private Short id;

    @Column(name = "upi_id", length = 120)
    private String upiId;

    @Column(name = "gpay_phone", length = 30)
    private String gpayPhone;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by", foreignKey = @ForeignKey(name = "billing_payment_settings_updated_by_fkey"))
    private User updatedBy;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected BillingPaymentSettings() {
    }

    public void update(String upiId, String gpayPhone, User updatedBy) {
        this.upiId = upiId;
        this.gpayPhone = gpayPhone;
        this.updatedBy = updatedBy;
    }

    public String getUpiId() { return upiId; }
    public String getGpayPhone() { return gpayPhone; }
    public Instant getUpdatedAt() { return updatedAt; }
}
