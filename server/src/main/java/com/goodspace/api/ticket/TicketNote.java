package com.goodspace.api.ticket;

import com.goodspace.api.user.User;
import com.goodspace.api.user.UserRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "ticket_notes")
public class TicketNote {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false)
    private ServiceTicket ticket;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false)
    private User author;

    @Column(nullable = false, columnDefinition = "text")
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(name = "author_role", nullable = false, length = 20)
    private UserRole authorRole;

    @Column(name = "customer_visible", nullable = false)
    private boolean customerVisible;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_at_creation", nullable = false, length = 40)
    private TicketStatus statusAtCreation;

    @Column(name = "requires_customer_response", nullable = false)
    private boolean requiresCustomerResponse;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reply_to_note_id")
    private TicketNote replyToNote;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected TicketNote() {
    }

    public TicketNote(
            ServiceTicket ticket,
            User author,
            String note,
            boolean customerVisible,
            TicketStatus statusAtCreation,
            boolean requiresCustomerResponse,
            TicketNote replyToNote) {
        this.ticket = ticket;
        this.author = author;
        this.note = note;
        this.authorRole = author.getRole();
        this.customerVisible = customerVisible;
        this.statusAtCreation = statusAtCreation;
        this.requiresCustomerResponse = requiresCustomerResponse;
        this.replyToNote = replyToNote;
    }

    public Long getId() { return id; }
    public ServiceTicket getTicket() { return ticket; }
    public User getAuthor() { return author; }
    public String getNote() { return note; }
    public Instant getCreatedAt() { return createdAt; }
    public UserRole getAuthorRole() { return authorRole; }
    public boolean isCustomerVisible() { return customerVisible; }
    public TicketStatus getStatusAtCreation() { return statusAtCreation; }
    public boolean isRequiresCustomerResponse() { return requiresCustomerResponse; }
    public TicketNote getReplyToNote() { return replyToNote; }
}
