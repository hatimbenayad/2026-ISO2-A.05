package es.uclm.esi.iso2.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.app.RadiodiagnosticsDesktopApp.ApplicationBundle;
import es.uclm.esi.iso2.client.controller.ClientSessionContext;
import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.access.dto.AuthSessionDto;
import es.uclm.esi.iso2.common.admin.AuditEntryDto;
import es.uclm.esi.iso2.common.admin.MaintenanceWindowDto;
import es.uclm.esi.iso2.common.admin.UserAccountDto;
import es.uclm.esi.iso2.common.admissions.AdmissionDto;
import es.uclm.esi.iso2.common.admissions.AdmissionStatus;
import es.uclm.esi.iso2.common.admissions.RoomScheduleDto;
import es.uclm.esi.iso2.common.admissions.RoomType;
import es.uclm.esi.iso2.common.admissions.WorklistDto;
import es.uclm.esi.iso2.common.appointments.AppointmentDto;
import es.uclm.esi.iso2.common.appointments.AppointmentRequestDto;
import es.uclm.esi.iso2.common.appointments.AppointmentStatus;
import es.uclm.esi.iso2.common.billing.AdmissionIncidentDto;
import es.uclm.esi.iso2.common.billing.InsuranceAuthorizationDto;
import es.uclm.esi.iso2.common.billing.InvoiceDto;
import es.uclm.esi.iso2.common.notifications.ClinicalHistoryRecordDto;
import es.uclm.esi.iso2.common.notifications.PreparationGuidelineDto;
import es.uclm.esi.iso2.common.notifications.SatisfactionSurveyDto;
import es.uclm.esi.iso2.common.orders.domain.OrderStatus;
import es.uclm.esi.iso2.common.orders.domain.Priority;
import es.uclm.esi.iso2.common.orders.dto.ExaminationOrderDto;
import es.uclm.esi.iso2.common.patients.contracts.PatientRegistryException;
import es.uclm.esi.iso2.common.patients.domain.Gender;
import es.uclm.esi.iso2.common.patients.dto.PatientDto;
import es.uclm.esi.iso2.common.patients.dto.PatientRegistrationRequest;
import es.uclm.esi.iso2.common.reports.DiagnosticReportDto;
import es.uclm.esi.iso2.common.reports.ReportStatus;
import es.uclm.esi.iso2.server.appointments.service.UnauthorizedAppointmentAccessException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * End-to-end integration test executing live client controllers against live server services without Swing mocks:
 * patient registration (CU19), order prescription (CU10), admissions scheduling and worklists (CU20-CU23), execution
 * and signed reporting (CU16, CU14), patient self-service and PDF export (CU01-CU08), billing (CU24-CU26), and
 * system administration/audit (CU27-CU32), plus D-015 non-destructive cancellation and D-018 own-care RBAC.
 */
class EndToEndWorkflowTest {
    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC);

    @AfterEach
    void clearSession() {
        ClientSessionContext.getInstance().clearSession();
    }

    @Test
    void fullClinicalAndAdministrativeLifecycleAcrossAllModules() throws PatientRegistryException {
        ApplicationBundle bundle = RadiodiagnosticsDesktopApp.createApplicationBundle(FIXED_CLOCK);

        // 1. CU19: Register patient
        PatientDto patient = bundle.patientRegistryService().register(new PatientRegistrationRequest(
                "44556677C", "CIP-E2E-100", "Elena", "Vega", LocalDate.of(1992, 6, 18), Gender.FEMALE,
                "+34 611 222 333", "elena.vega@sescam.demo", "Albacete"));
        assertNotNull(patient.id());

        // 2. CU10: Physician prescribes an urgent MRI order
        setSession("dr.e2e", Role.PHYSICIAN);
        ExaminationOrderDto primaryOrder = bundle.orderController().submitOrder(
                patient.id(), "MRI", Priority.URGENT, "Suspected optic neuritis");
        assertEquals(OrderStatus.ORDERED, primaryOrder.orderStatus());

        // 3. D-015 Soft-Cancel check: separate order stays visible as CANCELLED
        ExaminationOrderDto cancelledOrder = bundle.orderController().submitOrder(
                patient.id(), "CT", Priority.ROUTINE, "Duplicate study");
        ExaminationOrderDto afterCancel = bundle.orderController().cancelOrder(cancelledOrder.orderId());
        assertEquals(OrderStatus.CANCELLED, afterCancel.orderStatus());
        assertTrue(bundle.orderController().listOrders(null).stream()
                .anyMatch(o -> o.orderId().equals(cancelledOrder.orderId()) && o.orderStatus() == OrderStatus.CANCELLED));

        // 4. CU19-CU23: Admissions staff admits patient, books MRI slot, generates priority worklist
        setSession("admissions.e2e", Role.ADMINISTRATIVE_STAFF);
        AdmissionDto admission = bundle.admissionsController().admitPatient(patient.healthCardNumber(), "RAD-104");
        assertEquals(AdmissionStatus.ADMITTED, admission.status());
        AppointmentDto bookedApt = bundle.admissionsService().bookAppointment(
                patient.healthCardNumber(),
                primaryOrder.orderId(),
                "MRI-ROOM-1",
                RoomType.MRI,
                LocalDateTime.of(2026, 12, 11, 11, 0),
                LocalDateTime.of(2026, 12, 11, 11, 30));
        assertEquals(primaryOrder.orderId(), bookedApt.orderNumber());
        List<RoomScheduleDto> schedules = bundle.admissionsController().loadRoomSchedules("MRI-ROOM-1", "2026-12-11");
        assertTrue(schedules.stream().anyMatch(s -> primaryOrder.orderId().equals(s.assignedOrderNumber())));
        WorklistDto worklist = bundle.admissionsController().generateWorklist("tech.01", "2026-12-11");
        assertTrue(worklist.assignedOrderNumbers().contains(primaryOrder.orderId()));

        // 5. CU16 + CU14: Execute scheduled study and finalize signed diagnostic report
        ExaminationOrderDto performed = bundle.orderService().registerExecution(
                primaryOrder.orderId(), 0.0, null, "MRI-SIEMENS-02");
        assertEquals(OrderStatus.PERFORMED, performed.orderStatus());
        DiagnosticReportDto draft = bundle.reportService().createReport(
                primaryOrder.orderId(), "Normal optic nerve signal.", "Unremarkable brain MRI.");
        DiagnosticReportDto signed = bundle.reportService().finalizeReport(draft.reportId(), "SIG-DR-E2E");
        assertEquals(ReportStatus.FINALIZED, signed.status());

        // 6. CU05-CU08: Patient accesses finalized history, exports PDF, views preparation guidelines and survey
        setSession(patient.healthCardNumber(), Role.PATIENT);
        List<ClinicalHistoryRecordDto> history = bundle.notificationController().loadClinicalHistory(patient.id());
        assertEquals(1, history.size());
        byte[] pdfBytes = bundle.notificationController().buildSignedReportPdf(signed);
        assertTrue(new String(pdfBytes, StandardCharsets.ISO_8859_1).startsWith("%PDF-1.4"));
        PreparationGuidelineDto guideline = bundle.notificationController().loadPreparationGuideline("MRI-BRAIN");
        assertEquals("MRI-BRAIN", guideline.procedureCode());
        SatisfactionSurveyDto survey = bundle.notificationController().submitSatisfactionSurvey(
                patient.healthCardNumber(), primaryOrder.orderId(), 5, "Prompt care");
        assertEquals(5, survey.ratingScore());

        // 7. CU24-CU26: Admissions/Billing staff authorizes insurance, issues invoice, logs incident
        setSession("admissions.e2e", Role.ADMINISTRATIVE_STAFF);
        BigDecimal urgentTariff = bundle.billingController().calculateTariff("MRI-01", true);
        assertEquals(new BigDecimal("360.00"), urgentTariff);
        InsuranceAuthorizationDto auth = bundle.billingController().verifyInsurance("POL-SESCAM-100", "MRI-01");
        assertTrue(auth.isApproved());
        InvoiceDto invoice = bundle.billingController().generateInvoice(
                patient.healthCardNumber(), primaryOrder.orderId(), "POL-SESCAM-100");
        assertEquals(primaryOrder.orderId(), invoice.orderNumber());
        AdmissionIncidentDto incident = bundle.billingController().recordAdmissionIncident(
                admission.admissionId(), "Mild anxiety before scan", "admissions.e2e");
        assertEquals(admission.admissionId(), incident.admissionId());

        // 8. CU27-CU32: System Administrator manages users, maintenance windows, adapters, and queries audit log
        setSession("admin.e2e", Role.SYSTEM_ADMINISTRATOR);
        UserAccountDto newUser = bundle.adminFacade().createUser("tech.e2e", "tech.e2e@sescam.demo", Role.PHYSICIAN);
        assertNotNull(newUser);
        bundle.adminFacade().registerMaintenanceWindow(new MaintenanceWindowDto(
                "MAINT-1", "MRI-ROOM-1",
                LocalDateTime.of(2026, 12, 15, 2, 0),
                LocalDateTime.of(2026, 12, 15, 4, 0),
                "Coil calibration"));
        bundle.auditController().configureAdapterEndpoint("EHR", "https://ehr.sescam.demo/fhir", 20, 2, true);
        List<AuditEntryDto> auditEntries = bundle.auditController().loadAuditLog(
                LocalDateTime.of(2026, 12, 10, 0, 0),
                LocalDateTime.of(2026, 12, 10, 23, 59),
                null);
        assertTrue(auditEntries.stream().anyMatch(e -> "CREATE_USER".equals(e.action())));
        assertTrue(auditEntries.stream().anyMatch(e -> "REGISTER_MAINTENANCE_WINDOW".equals(e.action())));
        assertTrue(auditEntries.stream().anyMatch(e -> "CONFIGURE_ADAPTER".equals(e.action())));
    }

    @Test
    void enforcesOwnCareRbacBoundaryD018() throws PatientRegistryException {
        ApplicationBundle bundle = RadiodiagnosticsDesktopApp.createApplicationBundle(FIXED_CLOCK);
        PatientDto drPatient = bundle.patientRegistryService().register(new PatientRegistrationRequest(
                "11223344D", "CIP-DR-SELF", "Mateo", "Gomez", LocalDate.of(1980, 1, 10), Gender.MALE,
                null, null, null));

        AppointmentDto drOwnApt = bundle.appointmentService().requestAppointment(
                new AppointmentRequestDto(drPatient.healthCardNumber(), "MRI", null, null, null));
        AppointmentDto otherPatientApt = bundle.appointmentService().requestAppointment(
                new AppointmentRequestDto("CIP-DEMO-001", "MRI", null, null, null));

        // D-018: PHYSICIAN role includes PATIENT read access for own care, but not patient-only confirmations
        setSession("dr.self", Role.PHYSICIAN);
        bundle.appointmentController().setSessionPatientCip(drPatient.healthCardNumber());
        List<AppointmentDto> ownAgenda = bundle.appointmentController().consultAppointments();
        assertFalse(ownAgenda.isEmpty());
        assertEquals(AppointmentStatus.REQUESTED, drOwnApt.status());
        assertThrows(IllegalStateException.class,
                () -> bundle.appointmentController().confirmAppointment(drOwnApt.appointmentId()));

        // Cross-patient server guard throws UnauthorizedAppointmentAccessException
        assertThrows(UnauthorizedAppointmentAccessException.class,
                () -> bundle.appointmentService().confirmAppointment(
                        otherPatientApt.appointmentId(), drPatient.healthCardNumber()));
    }

    private static void setSession(String username, Role role) {
        ClientSessionContext.getInstance().setSession(new AuthSessionDto(
                "e2e-token-" + username,
                username,
                List.of(role),
                LocalDateTime.now().plusHours(4)));
    }
}
