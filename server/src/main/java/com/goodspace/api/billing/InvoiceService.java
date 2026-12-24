package com.goodspace.api.billing;

import com.goodspace.api.ticket.ServiceTicket;
import com.goodspace.api.ticket.ServiceTicketRepository;
import com.goodspace.api.user.User;
import com.goodspace.api.user.UserRepository;
import com.goodspace.api.user.UserRole;
import jakarta.transaction.Transactional;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InvoiceService {
    private final InvoiceRepository invoices;
    private final InvoiceDocumentRepository documents;
    private final UserRepository users;
    private final ServiceTicketRepository tickets;
    private final InvoiceFileStorage fileStorage;

    public InvoiceService(
            InvoiceRepository invoices,
            InvoiceDocumentRepository documents,
            UserRepository users,
            ServiceTicketRepository tickets,
            InvoiceFileStorage fileStorage) {
        this.invoices = invoices;
        this.documents = documents;
        this.users = users;
        this.tickets = tickets;
        this.fileStorage = fileStorage;
    }

    @Transactional
    public InvoiceView create(CreateInvoiceRequest request, MultipartFile upload, String creatorEmail) {
        User creator = userByEmail(creatorEmail);
        User customer = null;
        ServiceTicket ticket = null;
        String vendorName = null;
        String vendorPhone = null;
        String vendorCompany = null;
        String vendorAddress = null;

        if (request.type() == InvoiceType.CUSTOMER) {
            if (request.customerId() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a customer.");
            }
            customer = users.findById(request.customerId())
                    .filter(user -> user.getRole() == UserRole.CUSTOMER)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a valid customer."));
            if (request.ticketId() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select a service ticket for the customer invoice.");
            }
            long customerId = customer.getId();
            ticket = tickets.findById(request.ticketId())
                    .filter(item -> item.getRequester().getId().equals(customerId))
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.BAD_REQUEST, "The selected ticket does not belong to this customer."));
        } else {
            vendorName = required(request.vendorName(), "Vendor name is required.");
            vendorPhone = required(request.vendorPhone(), "Vendor phone number is required.");
            vendorCompany = optional(request.vendorCompany());
            vendorAddress = optional(request.vendorAddress());
        }

        String invoiceNumber = "CX-" + LocalDate.now().getYear() + "-"
                + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        Invoice invoice = new Invoice(
                invoiceNumber,
                request.type(),
                customer,
                ticket,
                request.description().trim(),
                request.amount(),
                request.dueDate(),
                vendorName,
                vendorPhone,
                vendorCompany,
                vendorAddress,
                creator);
        invoices.saveAndFlush(invoice);
        if (upload != null && !upload.isEmpty()) {
            addDocument(invoice, upload, creator);
        }
        return adminView(invoice);
    }

    /** Admin bookkeeping only. No payment is taken, and customers are not shown the result. */
    @Transactional
    public InvoiceView markPaid(long invoiceId, boolean paid, String adminEmail) {
        Invoice invoice = invoices.findById(invoiceId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invoice not found."));
        invoice.markPaid(paid, userByEmail(adminEmail));
        invoices.saveAndFlush(invoice);
        return adminView(invoice);
    }

    @Transactional
    public List<InvoiceView> allInvoices() {
        return invoices.findAllByOrderByCreatedAtDesc().stream().map(this::adminView).toList();
    }

    @Transactional
    public List<InvoiceView> customerInvoices(String customerEmail) {
        User customer = userByEmail(customerEmail);
        return invoices.findByCustomerIdOrderByCreatedAtDesc(customer.getId()).stream().map(this::customerView).toList();
    }

    @Transactional
    public List<CustomerView> customers() {
        return users.findByRoleOrderByNameAsc(UserRole.CUSTOMER).stream()
                .filter(user -> !user.isDeleted())
                .map(user -> new CustomerView(
                        user.getId(),
                        user.getName(),
                        user.getEmail(),
                        user.getPhoneNumber(),
                        user.getPropertyName(),
                        user.getPropertyAddress()))
                .toList();
    }

    @Transactional
    public List<TicketOption> customerTickets(long customerId) {
        users.findById(customerId)
                .filter(user -> user.getRole() == UserRole.CUSTOMER)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found."));
        return tickets.findByRequesterIdOrderByCreatedAtDesc(customerId).stream()
                .map(ticket -> new TicketOption(
                        ticket.getId(),
                        ticket.getServiceName(),
                        ticket.getStatus().name(),
                        ticket.getCreatedAt()))
                .toList();
    }

    @Transactional
    public DownloadedDocument adminDocument(long invoiceId, long documentId) {
        return download(invoices.findById(invoiceId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invoice not found.")), documentId);
    }

    @Transactional
    public DownloadedDocument customerDocument(long invoiceId, long documentId, String customerEmail) {
        User customer = userByEmail(customerEmail);
        Invoice invoice = invoices.findByIdAndCustomerId(invoiceId, customer.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invoice not found."));
        return download(invoice, documentId);
    }

    private DownloadedDocument download(Invoice invoice, long documentId) {
        InvoiceDocument document = documents
                .findByIdAndInvoiceIdAndType(documentId, invoice.getId(), InvoiceDocumentType.INVOICE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found."));
        Path path = fileStorage.resolve(document.getStorageKey());
        return new DownloadedDocument(
                path,
                document.getOriginalFilename(),
                document.getContentType(),
                document.getFileSize());
    }

    private void addDocument(Invoice invoice, MultipartFile upload, User uploader) {
        InvoiceFileStorage.StoredFile stored = fileStorage.store(upload);
        InvoiceDocument document = new InvoiceDocument(
                InvoiceDocumentType.INVOICE,
                stored.storageKey(),
                stored.originalFilename(),
                stored.contentType(),
                stored.fileSize(),
                uploader);
        invoice.addDocument(document);
        documents.save(document);
    }

    private User userByEmail(String email) {
        return users.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account not found."));
    }

    private String required(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
        }
        return value.trim();
    }

    private String optional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private InvoiceView adminView(Invoice invoice) {
        return view(invoice, invoice.isPaid(), invoice.getPaidAt());
    }

    private InvoiceView customerView(Invoice invoice) {
        return view(invoice, null, null);
    }

    private InvoiceView view(Invoice invoice, Boolean paid, Instant paidAt) {
        User customer = invoice.getCustomer();
        ServiceTicket ticket = invoice.getTicket();
        return new InvoiceView(
                invoice.getId(),
                invoice.getInvoiceNumber(),
                invoice.getType(),
                customer == null ? null : customer.getId(),
                customer == null ? null : customer.getName(),
                customer == null ? null : customer.getEmail(),
                customer == null ? null : customer.getPropertyName(),
                customer == null ? null : customer.getPropertyAddress(),
                ticket == null ? null : ticket.getId(),
                ticket == null ? null : ticket.getServiceName(),
                invoice.getDescription(),
                invoice.getAmount(),
                invoice.getCurrency(),
                invoice.getDueDate(),
                invoice.getVendorName(),
                invoice.getVendorPhone(),
                invoice.getVendorCompany(),
                invoice.getVendorAddress(),
                invoice.getCreatedBy().getName(),
                invoice.getUpdatedBy() == null ? null : invoice.getUpdatedBy().getName(),
                invoice.getCreatedAt(),
                invoice.getUpdatedAt(),
                paid,
                paidAt,
                invoice.getDocuments().stream()
                        .filter(document -> document.getType() == InvoiceDocumentType.INVOICE)
                        .map(document -> new InvoiceDocumentView(
                        document.getId(),
                        document.getOriginalFilename(),
                        document.getContentType(),
                        document.getFileSize(),
                        document.getUploadedBy().getName(),
                        document.getUploadedAt())).toList());
    }

    public record CreateInvoiceRequest(
            @NotNull InvoiceType type,
            Long customerId,
            Long ticketId,
            @NotBlank @Size(max = 1000) String description,
            @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal amount,
            @NotNull LocalDate dueDate,
            @Size(max = 120) String vendorName,
            @Size(max = 30) String vendorPhone,
            @Size(max = 120) String vendorCompany,
            @Size(max = 500) String vendorAddress) {
    }

    public record PaidRequest(@NotNull Boolean paid) {
    }

    public record InvoiceView(
            long id,
            String invoiceNumber,
            InvoiceType type,
            Long customerId,
            String customerName,
            String customerEmail,
            String propertyName,
            String propertyAddress,
            Long ticketId,
            String ticketService,
            String description,
            BigDecimal amount,
            String currency,
            LocalDate dueDate,
            String vendorName,
            String vendorPhone,
            String vendorCompany,
            String vendorAddress,
            String createdByName,
            String updatedByName,
            Instant createdAt,
            Instant updatedAt,
            Boolean paid,
            Instant paidAt,
            List<InvoiceDocumentView> documents) {
    }

    public record InvoiceDocumentView(
            long id,
            String originalFilename,
            String contentType,
            long fileSize,
            String uploadedByName,
            Instant uploadedAt) {
    }

    public record CustomerView(
            long id,
            String name,
            String email,
            String phoneNumber,
            String propertyName,
            String propertyAddress) {
    }

    public record TicketOption(long id, String serviceName, String status, Instant createdAt) {
    }

    public record DownloadedDocument(Path path, String filename, String contentType, long size) {
    }
}
