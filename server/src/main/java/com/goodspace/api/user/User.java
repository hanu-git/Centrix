package com.goodspace.api.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Convert;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.UpdateTimestamp;

/** Updates write only the changed columns, so that a login during a password reset cannot restore the old password. */
@Entity
@DynamicUpdate
@Table(name = "users")
public class User {
    private static final String DELETED_DOMAIN = "@deleted.invalid";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Convert(converter = AccountTypeConverter.class)
    @Column(name = "account_type", length = 1)
    private AccountType accountType;

    @Column(name = "property_name", length = 120)
    private String propertyName;

    @Column(name = "property_address", length = 500)
    private String propertyAddress;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "phone_number", length = 30)
    private String phoneNumber;

    @Enumerated(jakarta.persistence.EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private UserRole role = UserRole.CUSTOMER;

    @Enumerated(jakarta.persistence.EnumType.STRING)
    @Column(name = "account_status", nullable = false, length = 20)
    private AccountStatus accountStatus = AccountStatus.APPROVED;

    /** Login tokens carry this number and stop working when it changes. */
    @Column(name = "session_version", nullable = false)
    private int sessionVersion;

    protected User() {
    }

    public User(
            String name,
            String email,
            String passwordHash,
            AccountType accountType,
            String propertyName,
            String propertyAddress) {
        this.name = name;
        this.email = email;
        this.passwordHash = passwordHash;
        this.accountType = accountType;
        this.propertyName = propertyName;
        this.propertyAddress = propertyAddress;
    }

    public static User employee(String name, String email, String passwordHash, String phoneNumber) {
        User user = new User(name, email, passwordHash, null, null, null);
        user.role = UserRole.EMPLOYEE;
        user.accountStatus = AccountStatus.PENDING;
        user.phoneNumber = phoneNumber;
        return user;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    /** Also signs the user out everywhere. */
    public void changePassword(String newPasswordHash) {
        passwordHash = newPasswordHash;
        sessionVersion++;
    }

    public int getSessionVersion() {
        return sessionVersion;
    }

    public AccountType getAccountType() {
        return accountType;
    }

    public void setAccountType(AccountType accountType) {
        this.accountType = accountType;
    }

    public String getPropertyName() {
        return propertyName;
    }

    public void setPropertyName(String propertyName) {
        this.propertyName = propertyName;
    }

    public String getPropertyAddress() {
        return propertyAddress;
    }

    public void setPropertyAddress(String propertyAddress) {
        this.propertyAddress = propertyAddress;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }

    public void setLastLoginAt(Instant lastLoginAt) {
        this.lastLoginAt = lastLoginAt;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public UserRole getRole() {
        return role;
    }

    public AccountStatus getAccountStatus() {
        return accountStatus;
    }

    public void setAccountStatus(AccountStatus accountStatus) {
        this.accountStatus = accountStatus;
    }

    /**
     * Erases everything that identifies this person. The row stays because tickets, notes and attendance refer to it.
     * It becomes a blocked customer, so it can't sign in or appear in staff lists.
     */
    public void erasePersonalDetails(String unusablePasswordHash) {
        name = "Deleted user";
        email = "deleted-" + id + DELETED_DOMAIN;
        passwordHash = unusablePasswordHash;
        accountType = null;
        propertyName = null;
        propertyAddress = null;
        phoneNumber = null;
        lastLoginAt = null;
        role = UserRole.CUSTOMER;
        accountStatus = AccountStatus.REJECTED;
    }

    public boolean isDeleted() {
        return email.endsWith(DELETED_DOMAIN);
    }

    public void setRole(UserRole role) {
        this.role = role;
    }
}
