package com.goodspace.api.attendance;

import com.goodspace.api.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "employee_attendance")
public class AttendanceRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private User employee;

    @Column(name = "clock_in_at", nullable = false)
    private Instant clockInAt;

    @Column(name = "clock_out_at")
    private Instant clockOutAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AttendanceRecord() {
    }

    public AttendanceRecord(User employee) {
        this.employee = employee;
        this.clockInAt = Instant.now();
    }

    public Long getId() { return id; }
    public User getEmployee() { return employee; }
    public Instant getClockInAt() { return clockInAt; }
    public Instant getClockOutAt() { return clockOutAt; }
    public Instant getCreatedAt() { return createdAt; }

    public void clockOut() {
        this.clockOutAt = Instant.now();
    }
}
