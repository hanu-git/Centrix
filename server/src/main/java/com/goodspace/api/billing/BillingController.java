package com.goodspace.api.billing;

import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.List;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@Validated
public class BillingController {
    private final InvoiceService billing;

    public BillingController(InvoiceService billing) {
        this.billing = billing;
    }

    @GetMapping("/api/admin/invoices")
    public List<InvoiceService.InvoiceView> adminInvoices() {
        return billing.allInvoices();
    }

    @GetMapping("/api/admin/invoices/customers")
    public List<InvoiceService.CustomerView> customers() {
        return billing.customers();
    }

    @GetMapping("/api/admin/invoices/customers/{customerId}/tickets")
    public List<InvoiceService.TicketOption> customerTickets(@PathVariable long customerId) {
        return billing.customerTickets(customerId);
    }

    @PostMapping(path = "/api/admin/invoices", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public InvoiceService.InvoiceView createInvoice(
            Principal principal,
            @Valid @RequestPart("invoice") InvoiceService.CreateInvoiceRequest request,
            @RequestPart(value = "document", required = false) MultipartFile document) {
        return billing.create(request, document, principal.getName());
    }

    @PutMapping(path = "/api/admin/invoices/{id}/paid", consumes = MediaType.APPLICATION_JSON_VALUE)
    public InvoiceService.InvoiceView markPaid(
            Principal principal,
            @PathVariable long id,
            @Valid @RequestBody InvoiceService.PaidRequest request) {
        return billing.markPaid(id, request.paid(), principal.getName());
    }

    @GetMapping("/api/admin/invoices/{invoiceId}/documents/{documentId}")
    public ResponseEntity<Resource> adminDocument(@PathVariable long invoiceId, @PathVariable long documentId) {
        return download(billing.adminDocument(invoiceId, documentId));
    }

    @GetMapping("/api/customer/invoices")
    public List<InvoiceService.InvoiceView> customerInvoices(Principal principal) {
        return billing.customerInvoices(principal.getName());
    }

    @GetMapping("/api/customer/invoices/{invoiceId}/documents/{documentId}")
    public ResponseEntity<Resource> customerDocument(
            Principal principal, @PathVariable long invoiceId, @PathVariable long documentId) {
        return download(billing.customerDocument(invoiceId, documentId, principal.getName()));
    }

    private ResponseEntity<Resource> download(InvoiceService.DownloadedDocument document) {
        Resource resource = new FileSystemResource(document.path());
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(document.filename(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(document.contentType()))
                .contentLength(document.size())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(resource);
    }
}
