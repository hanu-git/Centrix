package com.goodspace.api.attendance;

import com.goodspace.api.user.User;
import com.goodspace.api.user.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AttendanceService {
    private final AttendanceRecordRepository attendance;
    private final UserRepository users;

    public AttendanceService(AttendanceRecordRepository attendance, UserRepository users) {
        this.attendance = attendance;
        this.users = users;
    }

    @Transactional
    public AttendanceView clockIn(String email) {
        User employee = findEmployee(email);
        if (attendance.findFirstByEmployeeIdAndClockOutAtIsNullOrderByClockInAtDesc(employee.getId()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You are already clocked in.");
        }
        return view(attendance.saveAndFlush(new AttendanceRecord(employee)));
    }

    @Transactional
    public AttendanceView clockOut(String email) {
        User employee = findEmployee(email);
        AttendanceRecord record = attendance.findFirstByEmployeeIdAndClockOutAtIsNullOrderByClockInAtDesc(employee.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "You are not currently clocked in."));
        record.clockOut();
        return view(attendance.saveAndFlush(record));
    }

    @Transactional(readOnly = true)
    public List<AttendanceView> mine(String email) {
        User employee = findEmployee(email);
        return attendance.findByEmployeeIdOrderByClockInAtDesc(employee.getId()).stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public List<AttendanceSummary> teamSummary() {
        Map<Long, SummaryAccumulator> summaries = new LinkedHashMap<>();
        Instant now = Instant.now();
        for (AttendanceRecord record : attendance.findAllByOrderByClockInAtDesc()) {
            User employee = record.getEmployee();
            SummaryAccumulator summary = summaries.computeIfAbsent(employee.getId(),
                    ignored -> new SummaryAccumulator(employee.getId(), employee.getName(), employee.getEmail()));
            Instant clockOut = record.getClockOutAt() == null ? now : record.getClockOutAt();
            double hours = Math.max(0, Duration.between(record.getClockInAt(), clockOut).toMinutes() / 60.0);
            summary.totalHours += hours;
            if (record.getClockInAt().atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                    .equals(java.time.LocalDate.now())) {
                summary.todayHours += hours;
            }
            if (record.getClockOutAt() == null) {
                summary.clockedIn = true;
            }
        }
        List<AttendanceSummary> result = new ArrayList<>();
        summaries.values().forEach(summary -> result.add(new AttendanceSummary(
                summary.employeeId, summary.name, summary.email,
                Math.round(summary.todayHours * 100.0) / 100.0,
                Math.round(summary.totalHours * 100.0) / 100.0,
                summary.clockedIn)));
        return result;
    }

    private User findEmployee(String email) {
        return users.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account not found."));
    }

    private AttendanceView view(AttendanceRecord record) {
        return new AttendanceView(
                record.getId(),
                record.getClockInAt(),
                record.getClockOutAt(),
                Math.round(Duration.between(record.getClockInAt(),
                        record.getClockOutAt() == null ? Instant.now() : record.getClockOutAt()).toMinutes()
                        / 60.0 * 100.0) / 100.0);
    }

    private static class SummaryAccumulator {
        private final Long employeeId;
        private final String name;
        private final String email;
        private double todayHours;
        private double totalHours;
        private boolean clockedIn;

        private SummaryAccumulator(Long employeeId, String name, String email) {
            this.employeeId = employeeId;
            this.name = name;
            this.email = email;
        }
    }

    public record AttendanceView(Long id, Instant clockInAt, Instant clockOutAt, double hours) {
    }

    public record AttendanceSummary(
            Long employeeId, String name, String email, double todayHours, double totalHours, boolean clockedIn) {
    }
}
