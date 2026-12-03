package es.uclm.esi.iso2.server.notifications;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.notifications.ClinicalHistoryRecordDto;
import es.uclm.esi.iso2.common.notifications.NotificationDto;
import es.uclm.esi.iso2.common.notifications.NotificationType;
import es.uclm.esi.iso2.common.notifications.PreparationGuidelineDto;
import es.uclm.esi.iso2.common.notifications.SatisfactionSurveyDto;
import es.uclm.esi.iso2.common.reports.ClinicalIncidentDto;
import es.uclm.esi.iso2.common.reports.domain.DiagnosticReport;
import es.uclm.esi.iso2.server.notifications.channels.MockEmailNotificationChannel;
import es.uclm.esi.iso2.server.notifications.channels.MockSmsNotificationChannel;
import es.uclm.esi.iso2.server.notifications.channels.NotificationDispatcher;
import es.uclm.esi.iso2.server.notifications.pdf.ReportPdfGenerator;
import es.uclm.esi.iso2.server.notifications.persistence.InMemoryNotificationRepository;
import es.uclm.esi.iso2.server.notifications.service.NotificationHistoryService;
import es.uclm.esi.iso2.server.reports.persistence.IReportRepository;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("IT3 Black-Box EP/BVA Suite: Notifications, Clinical History & PDF Export (CU05-CU09)")
class NotificationsAndPdfBlackBoxTest {
    private MockEmailNotificationChannel emailChannel;
    private MockSmsNotificationChannel smsChannel;
    private NotificationDispatcher dispatcher;
    private InMemoryReportStub reportRepository;
    private NotificationHistoryService service;

    @BeforeEach
    void setUp() {
        emailChannel = new MockEmailNotificationChannel();
        smsChannel = new MockSmsNotificationChannel();
        dispatcher = new NotificationDispatcher(List.of(emailChannel, smsChannel));
        reportRepository = new InMemoryReportStub();
        service = new NotificationHistoryService(
                new InMemoryNotificationRepository(),
                dispatcher,
                reportRepository,
                new ReportPdfGenerator());
    }

    @Nested
    @DisplayName("CU05 - Automated Notifications (EP & BVA)")
    class NotificationPartitions {

        @ParameterizedTest
        @EnumSource(value = NotificationType.class, names = {"REMINDER", "APPOINTMENT_RESCHEDULED", "PREPARATION_ALERT"})
        @DisplayName("EP-NOTIF-01: Multi-channel alert types dispatch to both Email and SMS")
        void multiChannelAlertsDeliverToBothChannels(NotificationType type) {
            NotificationDto dto = new NotificationDto(
                    "N-" + type.name(), "CIP-10", type, "Important update", LocalDateTime.now(), false);

            service.sendNotification(dto);

            assertEquals(1, emailChannel.getDeliveredNotifications().size());
            assertEquals(1, smsChannel.getDeliveredNotifications().size());
            assertEquals(1, service.getUnreadNotifications("CIP-10").size());
        }

        @Test
        @DisplayName("EP-NOTIF-02: REPORT_PUBLISHED dispatches exclusively to Email")
        void reportPublishedDispatchesOnlyToEmail() {
            NotificationDto dto = new NotificationDto(
                    "N-PUB", "CIP-10", NotificationType.REPORT_PUBLISHED, "Signed report available", LocalDateTime.now(), false);

            service.sendNotification(dto);

            assertEquals(1, emailChannel.getDeliveredNotifications().size());
            assertTrue(smsChannel.getDeliveredNotifications().isEmpty());
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "   "})
        @DisplayName("EP-NOTIF-03: Blank notification message or CIP is rejected")
        void blankFieldsAreRejected(String blank) {
            NotificationDto badMsg = new NotificationDto(
                    "N-ERR", "CIP-10", NotificationType.REMINDER, blank, LocalDateTime.now(), false);
            assertThrows(IllegalArgumentException.class, () -> service.sendNotification(badMsg));
            assertThrows(IllegalArgumentException.class, () -> service.getUnreadNotifications(blank));
        }

        @Test
        @DisplayName("BVA-NOTIF-01: Read-state transition updates unread list and rejects unknown IDs")
        void readTransitionBoundary() {
            service.sendNotification(new NotificationDto(
                    "N-READ", "CIP-20", NotificationType.REMINDER, "Check in 15m early", LocalDateTime.now(), false));

            assertEquals(1, service.getUnreadNotifications("CIP-20").size());
            assertTrue(service.markNotificationAsRead("N-READ"));
            assertTrue(service.getUnreadNotifications("CIP-20").isEmpty());
            assertFalse(service.markNotificationAsRead("N-DOES-NOT-EXIST"));
        }
    }

    @Nested
    @DisplayName("CU06 - Clinical History & Signed PDF Export (EP & BVA)")
    class ClinicalHistoryAndPdfPartitions {

        @Test
        @DisplayName("EP-HIST-01 & BVA-PDF-01: Only FINALIZED reports appear in history and export to PDF")
        void reportLifecycleBoundaryControlsHistoryAndPdfExport() {
            DiagnosticReport draft = new DiagnosticReport(
                    "REP-DRAFT", "ORD-1", "CIP-30", "DR-1", "Draft text", "Draft imp", LocalDateTime.of(2026, 12, 1, 9, 0));
            DiagnosticReport finalized = new DiagnosticReport(
                    "REP-FINAL", "ORD-2", "CIP-30", "DR-1", "Normal chest", "No acute disease", LocalDateTime.of(2026, 12, 1, 10, 0));
            finalized.finalizeReport(LocalDateTime.of(2026, 12, 1, 11, 0));
            DiagnosticReport archived = new DiagnosticReport(
                    "REP-ARCH", "ORD-3", "CIP-30", "DR-1", "Old findings", "Old imp", LocalDateTime.of(2026, 11, 1, 10, 0));
            archived.finalizeReport(LocalDateTime.of(2026, 11, 1, 11, 0));
            archived.archive();

            reportRepository.save(draft);
            reportRepository.save(finalized);
            reportRepository.save(archived);

            List<ClinicalHistoryRecordDto> history = service.getPatientHistory("  CIP-30  ");
            assertEquals(1, history.size());
            assertEquals("REP-FINAL", history.get(0).recordId());

            byte[] pdf = service.exportSignedReportPdf("REP-FINAL", "CIP-30");
            String text = new String(pdf, StandardCharsets.ISO_8859_1);
            assertTrue(text.startsWith("%PDF-1.4\n"));
            assertTrue(text.endsWith("%%EOF\n"));

            assertThrows(IllegalStateException.class, () -> service.exportSignedReportPdf("REP-DRAFT", "CIP-30"));
            assertThrows(IllegalStateException.class, () -> service.exportSignedReportPdf("REP-ARCH", "CIP-30"));
        }

        @Test
        @DisplayName("EP-PDF-02 & EP-PDF-03: Unauthorized patient and unknown report are blocked")
        void exportAuthorizationAndExistenceChecks() {
            DiagnosticReport finalized = new DiagnosticReport(
                    "REP-AUTH", "ORD-9", "CIP-OWNER", "DR-2", "Clear", "Normal", LocalDateTime.now());
            finalized.finalizeReport(LocalDateTime.now());
            reportRepository.save(finalized);

            assertThrows(SecurityException.class, () -> service.exportSignedReportPdf("REP-AUTH", "CIP-INTRUDER"));
            assertThrows(NoSuchElementException.class, () -> service.exportSignedReportPdf("REP-UNKNOWN", "CIP-OWNER"));
        }

        @Test
        @DisplayName("BVA-PDF-02: ASCII control/non-ASCII boundaries and PDF metacharacters are safely escaped")
        void pdfEscapingBoundaryCharacters() {
            DiagnosticReport boundaryReport = new DiagnosticReport(
                    "REP-BVA",
                    "ORD-BVA",
                    "CIP-40",
                    "DR-3",
                    "\u001f ~ \u007f (ok)\\x",
                    "Boundary check",
                    LocalDateTime.of(2026, 12, 2, 8, 0));
            boundaryReport.finalizeReport(LocalDateTime.of(2026, 12, 2, 9, 0));
            reportRepository.save(boundaryReport);

            String pdfText = new String(
                    service.exportSignedReportPdf("REP-BVA", "CIP-40"),
                    StandardCharsets.ISO_8859_1);

            assertTrue(pdfText.contains("Findings:   ~ ? \\(ok\\)\\\\x"));
        }
    }

    @Nested
    @DisplayName("CU07, CU08 & CU09 - Incidents, Surveys & Preparation Guidelines (EP & BVA)")
    class IncidentsSurveysAndGuidelinesPartitions {

        @ParameterizedTest
        @ValueSource(ints = {-1, 0, 6, 100})
        @DisplayName("BVA-SRV-01 & BVA-SRV-03: Out-of-range survey ratings fail validation")
        void outOfRangeRatingsAreRejected(int invalidRating) {
            assertThrows(IllegalArgumentException.class, () -> new SatisfactionSurveyDto(
                    "SRV-BAD", "CIP-50", "ORD-50", invalidRating, "Invalid score", LocalDateTime.now()));
        }

        @ParameterizedTest
        @ValueSource(ints = {1, 5})
        @DisplayName("BVA-SRV-02 & EP-SRV-02: Boundary valid ratings (1 and 5) succeed and duplicate order is blocked")
        void validBoundaryRatingsAndDuplicateOrderCheck(int boundaryRating) {
            String orderNumber = "ORD-BOUND-" + boundaryRating;
            SatisfactionSurveyDto survey = new SatisfactionSurveyDto(
                    "SRV-" + boundaryRating, "CIP-50", orderNumber, boundaryRating, "Feedback", LocalDateTime.now());

            service.submitSurvey(survey);
            assertEquals(1, service.getPatientSurveys("CIP-50").size());
            assertThrows(IllegalStateException.class, () -> service.submitSurvey(survey));
        }

        @Test
        @DisplayName("EP-INC-01: Clinical incident report is stored and isolated by patient CIP")
        void clinicalIncidentRecording() {
            service.submitIncidentReport(new ClinicalIncidentDto("INC-99", "CIP-60", "Mild dizziness", false));

            assertEquals(1, service.getPatientIncidents("CIP-60").size());
            assertTrue(service.getPatientIncidents("CIP-OTHER").isEmpty());
        }

        @ParameterizedTest
        @ValueSource(strings = {"ct-contrast", "MRI-BRAIN", "us-abdomen", "XRAY-CHEST"})
        @DisplayName("EP-PREP-01 & EP-PREP-02: Known procedures resolve case-insensitively; unknown throws")
        void preparationGuidelineLookupPartitions(String procedureCode) {
            PreparationGuidelineDto guideline = service.getPreparationGuideline(procedureCode);
            assertFalse(guideline.instructions().isEmpty());
            assertThrows(NoSuchElementException.class, () -> service.getPreparationGuideline("UNKNOWN-PROC"));
        }
    }

    private static final class InMemoryReportStub implements IReportRepository {
        private final Map<String, DiagnosticReport> store = new LinkedHashMap<>();

        @Override
        public DiagnosticReport findById(String reportId) {
            return store.get(reportId);
        }

        @Override
        public DiagnosticReport findByOrderId(String orderId) {
            return store.values().stream()
                    .filter(r -> r.getOrderId().equals(orderId))
                    .findFirst()
                    .orElse(null);
        }

        @Override
        public List<DiagnosticReport> findByPatientId(String patientId) {
            return store.values().stream()
                    .filter(r -> r.getPatientId().equals(patientId))
                    .toList();
        }

        @Override
        public void save(DiagnosticReport report) {
            store.put(report.getReportId(), report);
        }

        @Override
        public void update(DiagnosticReport report) {
            store.put(report.getReportId(), report);
        }
    }
}