package com.goodspace.api.billing;

import com.goodspace.api.ticket.ServiceTicket;
import com.goodspace.api.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "invoices")
public class Invoice {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "invoice_number", nullable = false, unique = true, length = 40)
    private String invoiceNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "invoice_type", nullable = false, length = 20)
    private InvoiceType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private InvoiceStatus status = InvoiceStatus.AWAITING_PAYMENT;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", foreignKey = @ForeignKey(name = "invoices_customer_id_fkey"))
    private User customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ticket_id", foreignKey = @ForeignKey(name = "invoices_ticket_id_fkey"))
    private ServiceTicket ticket;

    @Column(nullable = false, length = 1000)
    private String description;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency = "INR";

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(name = "vendor_name", length = 120)
    private String vendorName;

    @Column(name = "vendor_phone", length = 30)
    private String vendorPhone;

    @Column(name = "vendor_company", length = 120)
    private String vendorCompany;

    @Column(name = "vendor_address", length = 500)
    private String vendorAddress;

    @Column(name = "payment_reference", length = 100)
    private String paymentReference;

    @Column(name = "admin_note", length = 1000)
    private String adminNote;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false, foreignKey = @ForeignKey(name = "invoices_created_by_fkey"))
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by", foreignKey = @ForeignKey(name = "invoices_updated_by_fkey"))
    private User updatedBy;

    @Column(name = "paid_at")
    private Instant paidAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "invoice", fetch = FetchType.LAZY)
    private List<InvoiceDocument> documents = new ArrayList<>();

    protected Invoice() {
    }

    public Invoice(
            String invoiceNumber,
            InvoiceType type,
            User customer,
            ServiceTicket ticket,
            String description,
            BigDecimal amount,
            LocalDate dueDate,
            String vendorName,
            String vendorPhone,
            String vendorCompany,
            String vendorAddress,
            User createdBy) {
        this.invoiceNumber = invoiceNumber;
        this.type = type;
        this.customer = customer;
        this.ticket = ticket;
        this.description = description;
        this.amount = amount;
        this.dueDate = dueDate;
        this.vendorName = vendorName;
        this.vendorPhone = vendorPhone;
        this.vendorCompany = vendorCompany;
        this.vendorAddress = vendorAddress;
        this.createdBy = createdBy;
        this.updatedBy = createdBy;
    }

    public Long getId() { return id; }
    public String getInvoiceNumber() { return invoiceNumber; }
    public InvoiceType getType() { return type; }
    public InvoiceStatus getStatus() { return status; }
    public User getCustomer() { return customer; }
    public ServiceTicket getTicket() { return ticket; }
    public String getDescription() { return description; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public LocalDate getDueDate() { return dueDate; }
    public String getVendorName() { return vendorName; }
    public String getVendorPhone() { return vendorPhone; }
    public String getVendorCompany() { return vendorCompany; }
    public String getVendorAddress() { return vendorAddress; }
    public String getPaymentReference() { return paymentReference; }
    public String getAdminNote() { return adminNote; }
    public User getCreatedBy() { return createdBy; }
    public User getUpdatedBy() { return updatedBy; }
    public Instant getPaidAt() { return paidAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public List<InvoiceDocument> getDocuments() { return documents; }

    public void addDocument(InvoiceDocument document) {
        documents.add(document);
        document.setInvoice(this);
    }

    public void submitPayment(String paymentReference, User updatedBy) {
        this.paymentReference = paymentReference;
        this.adminNote = null;
        this.status = InvoiceStatus.PAYMENT_REVIEW;
        this.updatedBy = updatedBy;
    }

    public void reviewPayment(boolean approved, String note, User updatedBy) {
        this.adminNote = note;
        this.status = approved ? InvoiceStatus.PAID : InvoiceStatus.AWAITING_PAYMENT;
        this.paidAt = approved ? Instant.now() : null;
        this.updatedBy = updatedBy;
    }

    public void markVendorPaid(User updatedBy) {
        this.status = InvoiceStatus.PAID;
        this.paidAt = Instant.now();
        this.updatedBy = updatedBy;
    }
}
