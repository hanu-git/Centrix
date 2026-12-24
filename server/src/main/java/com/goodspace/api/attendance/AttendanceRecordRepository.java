package com.goodspace.api.attendance;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, Long> {
    Optional<AttendanceRecord> findFirstByEmployeeIdAndClockOutAtIsNullOrderByClockInAtDesc(Long employeeId);
    List<AttendanceRecord> findByEmployeeIdOrderByClockInAtDesc(Long employeeId);
    List<AttendanceRecord> findAllByOrderByClockInAtDesc();
}
