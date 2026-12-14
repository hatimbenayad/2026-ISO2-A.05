package es.uclm.esi.iso2.server.notifications.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.notifications.ClinicalHistoryRecordDto;
import es.uclm.esi.iso2.common.notifications.NotificationDto;
import es.uclm.esi.iso2.common.notifications.NotificationType;
import es.uclm.esi.iso2.common.notifications.PreparationGuidelineDto;
import es.uclm.esi.iso2.common.notifications.SatisfactionSurveyDto;
import es.uclm.esi.iso2.common.patients.domain.Gender;
import es.uclm.esi.iso2.common.patients.domain.Patient;
import es.uclm.esi.iso2.common.reports.ClinicalIncidentDto;
import es.uclm.esi.iso2.common.reports.domain.DiagnosticReport;
import es.uclm.esi.iso2.server.notifications.channels.MockEmailNotificationChannel;
import es.uclm.esi.iso2.server.notifications.channels.MockSmsNotificationChannel;
import es.uclm.esi.iso2.server.notifications.channels.NotificationDispatcher;
import es.uclm.esi.iso2.server.notifications.pdf.ReportPdfGenerator;
import es.uclm.esi.iso2.server.notifications.persistence.InMemoryNotificationRepository;
import es.uclm.esi.iso2.server.patients.persistence.InMemoryPatientRepository;
import es.uclm.esi.iso2.server.reports.persistence.IReportRepository;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class NotificationHistoryServiceTest {
    private InMemoryNotificationRepository repository;
    private MockEmailNotificationChannel emailChannel;
    private MockSmsNotificationChannel smsChannel;
    private FakeReportRepository reportRepository;
    private NotificationHistoryService service;

    @BeforeEach
    void setUp() {
        repository = new InMemoryNotificationRepository();
        emailChannel = new MockEmailNotificationChannel();
        smsChannel = new MockSmsNotificationChannel();
        reportRepository = new FakeReportRepository();
        service = new NotificationHistoryService(
                repository,
                new NotificationDispatcher(List.of(emailChannel, smsChannel)),
                reportRepository,
                new ReportPdfGenerator());
    }

    @Test
    void sendsFiltersAndMarksNotificationsAsRead() {
        NotificationDto unread = new NotificationDto(
                "NOTIF-1", "CIP-1", NotificationType.REMINDER, "Fast 6h", LocalDateTime.now(), false);
        NotificationDto alreadyRead = new NotificationDto(
                "NOTIF-2", "CIP-1", NotificationType.REPORT_PUBLISHED, "Report ready", LocalDateTime.now(), true);

        service.sendNotification(unread);
        service.sendNotification(alreadyRead);

        assertEquals(1, service.getUnreadNotifications("CIP-1").size());
        assertEquals(2, emailChannel.getDeliveredNotifications().size());
        assertEquals(1, smsChannel.getDeliveredNotifications().size());

        assertTrue(service.markNotificationAsRead("NOTIF-1"));
        assertFalse(service.markNotificationAsRead("UNKNOWN"));
        assertTrue(service.getUnreadNotifications("CIP-1").isEmpty());
        assertThrows(IllegalArgumentException.class, () -> service.sendNotification(null));
        assertThrows(IllegalArgumentException.class, () -> service.getUnreadNotifications(" "));
    }

    @Test
    void returnsOnlyFinalizedReportsInHistoryAndExportsAuthorizedPdf() {
        DiagnosticReport draft = new DiagnosticReport(
                "REP-DRAFT", "ORD-1", "CIP-1", "DR-1", "Draft findings", "Draft impression", LocalDateTime.now());
        DiagnosticReport signed = new DiagnosticReport(
                "REP-SIGNED", "ORD-2", "CIP-1", "DR-2", "Clear chest", "Normal", LocalDateTime.now());
        signed.finalizeReport(LocalDateTime.of(2026, 12, 2, 12, 0));
        DiagnosticReport signedBlankImpression = new DiagnosticReport(
                "REP-SIGNED-2", "ORD-3", "CIP-1", "DR-2", "Findings fallback", "   ", LocalDateTime.now());
        signedBlankImpression.finalizeReport(null);

        reportRepository.save(draft);
        reportRepository.save(signed);
        reportRepository.save(signedBlankImpression);

        List<ClinicalHistoryRecordDto> history = service.getPatientHistory("CIP-1");
        assertEquals(2, history.size());
        assertEquals("Normal", history.get(0).diagnosticSummary());
        assertEquals("Findings fallback", history.get(1).diagnosticSummary());

        byte[] pdf = service.exportSignedReportPdf("REP-SIGNED", "CIP-1");
        assertTrue(new String(pdf, StandardCharsets.ISO_8859_1).startsWith("%PDF-1.4\n"));

        assertThrows(NoSuchElementException.class, () -> service.exportSignedReportPdf("MISSING", "CIP-1"));
        assertThrows(SecurityException.class, () -> service.exportSignedReportPdf("REP-SIGNED", "CIP-OTHER"));
        assertThrows(IllegalStateException.class, () -> service.exportSignedReportPdf("REP-DRAFT", "CIP-1"));
    }

    @Test
    void handlesIncidentsSurveysAndPreparationGuidelines() {
        ClinicalIncidentDto incident = new ClinicalIncidentDto("INC-1", "CIP-1", "Mild rash after contrast", false);
        service.submitIncidentReport(incident);
        assertEquals(1, service.getPatientIncidents("CIP-1").size());
        assertThrows(IllegalArgumentException.class, () -> service.submitIncidentReport(null));

        SatisfactionSurveyDto survey = new SatisfactionSurveyDto(
                "SRV-1", "CIP-1", "ORD-2", 5, "Quick and professional", LocalDateTime.now());
        SatisfactionSurveyDto generalSurvey = new SatisfactionSurveyDto(
                "SRV-2", "CIP-1", null, 4, "Good portal", LocalDateTime.now());
        service.submitSurvey(survey);
        service.submitSurvey(generalSurvey);
        assertEquals(2, service.getPatientSurveys("CIP-1").size());
        assertThrows(IllegalStateException.class, () -> service.submitSurvey(survey));
        assertThrows(IllegalArgumentException.class, () -> service.submitSurvey(null));

        PreparationGuidelineDto ct = service.getPreparationGuideline("ct-contrast");
        assertTrue(ct.requiresFasting());
        assertEquals(6, ct.fastingHours());

        PreparationGuidelineDto custom = new PreparationGuidelineDto(
                "PET-CT", "PET-CT Protocol", List.of("Avoid exercise 24h prior"), true, 6);
        service.registerPreparationGuideline(custom);
        assertEquals("PET-CT Protocol", service.getPreparationGuideline("PET-CT").title());
        assertThrows(NoSuchElementException.class, () -> service.getPreparationGuideline("UNKNOWN"));
        assertThrows(IllegalArgumentException.class, () -> service.registerPreparationGuideline(null));
        assertThrows(IllegalArgumentException.class, () -> service.getPreparationGuideline(null));
    }

    @Test
    void resolvesHistoryNotificationsAndPdfAcrossPatientIdAndCip() {
        InMemoryPatientRepository patientRepository = new InMemoryPatientRepository();
        Patient patient = new Patient(
                "PAT-100", "12345678Z", "CIP-100", "Ana", "Perez",
                LocalDate.of(1990, 5, 10), Gender.FEMALE, null, null, null, LocalDateTime.now());
        patientRepository.save(patient);

        DiagnosticReport report = new DiagnosticReport(
                "REP-100", "ORD-100", "PAT-100", "DR-100", "Normal brain", "Normal", LocalDateTime.now());
        report.finalizeReport(LocalDateTime.now());
        reportRepository.save(report);

        NotificationHistoryService linkedService = new NotificationHistoryService(
                repository,
                new NotificationDispatcher(List.of(emailChannel, smsChannel)),
                reportRepository,
                new ReportPdfGenerator(),
                patientRepository);
        linkedService.sendNotification(new NotificationDto(
                "N-100", "CIP-100", NotificationType.REPORT_PUBLISHED, "Ready", LocalDateTime.now(), false));

        assertEquals(1, linkedService.getPatientHistory("CIP-100").size());
        assertEquals(1, linkedService.getUnreadNotifications("PAT-100").size());
        assertEquals(1, linkedService.getUnreadNotifications("CIP-100").size());
        assertEquals(0, linkedService.getUnreadNotifications("UNKNOWN-CIP").size());
        assertTrue(linkedService.exportSignedReportPdf("REP-100", "CIP-100").length > 0);
    }

    private static final class FakeReportRepository implements IReportRepository {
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