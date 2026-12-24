package com.goodspace.api.ticket;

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
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "request_tickets")
public class ServiceTicket {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requester_id", nullable = false, foreignKey = @ForeignKey(name = "request_tickets_requester_id_fkey"))
    private User requester;

    @Column(name = "property_name", nullable = false, length = 120)
    private String propertyName;

    @Column(name = "property_address", nullable = false, length = 500)
    private String propertyAddress;

    @Column(name = "requester_name", nullable = false, length = 80)
    private String requesterName;

    @Column(name = "requester_email", nullable = false, length = 254)
    private String requesterEmail;

    @Column(name = "requester_phone", nullable = false, length = 30)
    private String requesterPhone;

    @Column(name = "service_name", nullable = false, length = 120)
    private String serviceName;

    @Column(name = "request_details", nullable = false, columnDefinition = "text")
    private String requestDetails;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private TicketStatus status = TicketStatus.OPEN;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_employee_id", foreignKey = @ForeignKey(name = "request_tickets_assigned_employee_id_fkey"))
    private User assignedEmployee;

    @Column(name = "external_resource_name", length = 120)
    private String externalResourceName;

    @Column(name = "external_resource_email", length = 254)
    private String externalResourceEmail;

    @Column(name = "external_resource_phone", length = 30)
    private String externalResourcePhone;

    @Column(name = "external_resource_company", length = 120)
    private String externalResourceCompany;

    @Column(name = "external_resource_address", length = 500)
    private String externalResourceAddress;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "customer_rating")
    private Integer customerRating;

    @Column(name = "customer_confirmed_at")
    private Instant customerConfirmedAt;

    @Column(name = "customer_message", columnDefinition = "text")
    private String customerMessage;

    protected ServiceTicket() {
    }

    public ServiceTicket(User requester, String requesterPhone, String serviceName, String requestDetails) {
        this.requester = requester;
        this.propertyName = requester.getPropertyName();
        this.propertyAddress = requester.getPropertyAddress();
        this.requesterName = requester.getName();
        this.requesterEmail = requester.getEmail();
        this.requesterPhone = requesterPhone;
        this.serviceName = serviceName;
        this.requestDetails = requestDetails;
    }

    public Long getId() { return id; }
    public User getRequester() { return requester; }
    public String getPropertyName() { return propertyName; }
    public String getPropertyAddress() { return propertyAddress; }
    public String getRequesterName() { return requesterName; }
    public String getRequesterEmail() { return requesterEmail; }
    public String getRequesterPhone() { return requesterPhone; }
    public String getServiceName() { return serviceName; }
    public String getRequestDetails() { return requestDetails; }
    public TicketStatus getStatus() { return status; }
    public User getAssignedEmployee() { return assignedEmployee; }
    public String getExternalResourceName() { return externalResourceName; }
    public String getExternalResourceEmail() { return externalResourceEmail; }
    public String getExternalResourcePhone() { return externalResourcePhone; }
    public String getExternalResourceCompany() { return externalResourceCompany; }
    public String getExternalResourceAddress() { return externalResourceAddress; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public Integer getCustomerRating() { return customerRating; }
    public Instant getCustomerConfirmedAt() { return customerConfirmedAt; }
    public String getCustomerMessage() { return customerMessage; }

    public void setStatus(TicketStatus status) {
        this.status = status;
        this.completedAt = status == TicketStatus.COMPLETED ? Instant.now() : null;
        this.customerRating = null;
        this.customerConfirmedAt = null;
    }

    public void confirmCompletion(int rating) {
        this.customerRating = rating;
        this.customerConfirmedAt = Instant.now();
    }

    public void setCustomerMessage(String customerMessage) {
        this.customerMessage = customerMessage;
    }

    public void assignTo(User employee) {
        this.assignedEmployee = employee;
    }

    public void assignExternal(
            User employee,
            String name,
            String phone,
            String company,
            String address) {
        this.assignedEmployee = employee;
        this.externalResourceName = name;
        this.externalResourcePhone = phone;
        this.externalResourceEmail = null;
        this.externalResourceCompany = company;
        this.externalResourceAddress = address;
    }
}
