package com.goodspace.api.ticket;

import com.goodspace.api.user.User;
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
@Table(name = "ticket_customer_feedback")
public class CustomerTicketFeedback {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false)
    private ServiceTicket ticket;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false)
    private User author;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FeedbackAction action;

    @Column
    private Integer rating;

    @Column(columnDefinition = "text")
    private String feedback;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected CustomerTicketFeedback() {
    }

    public CustomerTicketFeedback(
            ServiceTicket ticket, User author, FeedbackAction action, Integer rating, String feedback) {
        this.ticket = ticket;
        this.author = author;
        this.action = action;
        this.rating = rating;
        this.feedback = feedback;
    }

    public Long getId() { return id; }
    public ServiceTicket getTicket() { return ticket; }
    public User getAuthor() { return author; }
    public FeedbackAction getAction() { return action; }
    public Integer getRating() { return rating; }
    public String getFeedback() { return feedback; }
    public Instant getCreatedAt() { return createdAt; }
}
