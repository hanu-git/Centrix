package com.goodspace.api.attendance;

import java.security.Principal;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/employee/attendance")
public class EmployeeAttendanceController {
    private final AttendanceService attendanceService;

    public EmployeeAttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    @PostMapping("/clock-in")
    public AttendanceService.AttendanceView clockIn(Principal principal) {
        return attendanceService.clockIn(principal.getName());
    }

    @PostMapping("/clock-out")
    public AttendanceService.AttendanceView clockOut(Principal principal) {
        return attendanceService.clockOut(principal.getName());
    }

    @GetMapping("/mine")
    public List<AttendanceService.AttendanceView> mine(Principal principal) {
        return attendanceService.mine(principal.getName());
    }
}
