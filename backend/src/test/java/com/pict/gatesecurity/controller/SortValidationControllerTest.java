package com.pict.gatesecurity.controller;

import com.pict.gatesecurity.dto.report.ReportFilterRequest;
import com.pict.gatesecurity.entity.enums.OutpassStatus;
import com.pict.gatesecurity.exception.BadRequestException;
import com.pict.gatesecurity.service.AnalyticsService;
import com.pict.gatesecurity.service.ExportService;
import com.pict.gatesecurity.service.HostelOutpassService;
import com.pict.gatesecurity.service.NotificationService;
import com.pict.gatesecurity.service.ReportService;
import com.pict.gatesecurity.service.StudentGatePassService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SortValidationControllerTest {

    @Mock private ReportService reportService;
    @Mock private ExportService exportService;
    @Mock private AnalyticsService analyticsService;
    @Mock private HostelOutpassService hostelOutpassService;
    @Mock private StudentGatePassService studentGatePassService;
    @Mock private NotificationService notificationService;

    private ReportController reportController;
    private HostelOutpassController hostelOutpassController;
    private StudentGatePassController studentGatePassController;
    private NotificationController notificationController;
    private UserDetails testUser;

    @BeforeEach
    void setUp() {
        reportController = new ReportController(reportService, exportService, analyticsService);
        hostelOutpassController = new HostelOutpassController(hostelOutpassService);
        studentGatePassController = new StudentGatePassController(studentGatePassService);
        notificationController = new NotificationController(notificationService);
        testUser = User.withUsername("admin").password("pass").roles("ADMIN").build();
    }

    @Test
    void reportController_allowsValidSortFields() {
        ReportFilterRequest filter = new ReportFilterRequest();
        when(reportService.getVisitorReport(any(), any())).thenReturn(Page.empty());
        when(reportService.getVehicleReport(any(), any())).thenReturn(Page.empty());
        when(reportService.getStudentGatePassReport(any(), any())).thenReturn(Page.empty());
        when(reportService.getHostelOutpassReport(any(), any())).thenReturn(Page.empty());
        when(reportService.getVendorReport(any(), any())).thenReturn(Page.empty());
        when(reportService.getGuardAttendanceReport(any(), any())).thenReturn(Page.empty());
        when(reportService.getGuardShiftReport(any(), any())).thenReturn(Page.empty());
        when(reportService.getAuditLogReport(any(), any())).thenReturn(Page.empty());
        when(reportService.getNotificationReport(any(), any())).thenReturn(Page.empty());

        assertDoesNotThrow(() -> reportController.getVisitorReport(filter, 0, 20, "timeIn", "DESC"));
        assertDoesNotThrow(() -> reportController.getVisitorReport(filter, 0, 20, "gate.name", "ASC"));
        assertDoesNotThrow(() -> reportController.getVehicleReport(filter, 0, 20, "vehicle.registrationNumber", "DESC"));
        assertDoesNotThrow(() -> reportController.getStudentGatePassReport(filter, 0, 20, "createdAt", "DESC"));
        assertDoesNotThrow(() -> reportController.getHostelOutpassReport(filter, 0, 20, "expectedReturnTime", "ASC"));
        assertDoesNotThrow(() -> reportController.getVendorReport(filter, 0, 20, "vendor.companyName", "DESC"));
        assertDoesNotThrow(() -> reportController.getGuardAttendanceReport(filter, 0, 20, "guard.employeeCode", "ASC"));
        assertDoesNotThrow(() -> reportController.getGuardShiftReport(filter, 0, 20, "date", "DESC"));
        assertDoesNotThrow(() -> reportController.getAuditLogReport(filter, 0, 20, "timestamp", "DESC"));
        assertDoesNotThrow(() -> reportController.getNotificationReport(filter, 0, 20, "createdAt", "DESC"));
    }

    @Test
    void reportController_rejectsInvalidSortFieldsAndDirection() {
        ReportFilterRequest filter = new ReportFilterRequest();

        assertThrows(BadRequestException.class, () -> reportController.getVisitorReport(filter, 0, 20, "invalidField", "DESC"));
        assertThrows(BadRequestException.class, () -> reportController.getVehicleReport(filter, 0, 20, "createdBy.passwordHash", "DESC"));
        assertThrows(BadRequestException.class, () -> reportController.getStudentGatePassReport(filter, 0, 20, "foo;DROP", "DESC"));
        assertThrows(BadRequestException.class, () -> reportController.getHostelOutpassReport(filter, 0, 20, "nonExistent", "DESC"));
        assertThrows(BadRequestException.class, () -> reportController.getVendorReport(filter, 0, 20, "badSort", "DESC"));
        assertThrows(BadRequestException.class, () -> reportController.getGuardAttendanceReport(filter, 0, 20, "badSort", "DESC"));
        assertThrows(BadRequestException.class, () -> reportController.getGuardShiftReport(filter, 0, 20, "badSort", "DESC"));
        assertThrows(BadRequestException.class, () -> reportController.getAuditLogReport(filter, 0, 20, "user.passwordHash", "DESC"));
        assertThrows(BadRequestException.class, () -> reportController.getNotificationReport(filter, 0, 20, "badSort", "DESC"));
        assertThrows(BadRequestException.class, () -> reportController.getVisitorReport(filter, 0, 20, "timeIn", "INVALID"));
    }

    @Test
    void hostelOutpassController_validatesSortBy() {
        when(hostelOutpassService.getOutpasses(any(), any(), any(), any(), any(), any())).thenReturn(Page.empty());

        assertDoesNotThrow(() -> hostelOutpassController.getOutpasses(
                null, null, OutpassStatus.PENDING, null, 0, 10, "createdAt", "DESC", testUser));
        assertDoesNotThrow(() -> hostelOutpassController.getOutpasses(
                null, null, null, null, 0, 10, "warden.fullName", "ASC", testUser));

        assertThrows(BadRequestException.class, () -> hostelOutpassController.getOutpasses(
                null, null, null, null, 0, 10, "unknownColumn", "DESC", testUser));
        assertThrows(BadRequestException.class, () -> hostelOutpassController.getOutpasses(
                null, null, null, null, 0, 10, "", "DESC", testUser));
    }

    @Test
    void studentGatePassAndNotificationControllers_validateSortBy() {
        when(studentGatePassService.getPasses(any(), any(), any(), any(), any())).thenReturn(Page.empty());
        when(notificationService.getNotifications(any(), any(), any(), any(), any(), any())).thenReturn(Page.empty());

        assertDoesNotThrow(() -> studentGatePassController.getPasses(
                null, null, null, 0, 10, "studentPrn", "ASC", testUser));
        assertThrows(BadRequestException.class, () -> studentGatePassController.getPasses(
                null, null, null, 0, 10, "badColumn", "DESC", testUser));

        assertDoesNotThrow(() -> notificationController.getNotifications(
                null, null, null, null, null, 0, 10, "createdAt", "DESC"));
        assertThrows(BadRequestException.class, () -> notificationController.getNotifications(
                null, null, null, null, null, 0, 10, "message;DROP", "DESC"));
    }
}
