package es.uclm.esi.iso2.client.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.client.presentation.NoOpNotificationService;
import es.uclm.esi.iso2.common.notifications.ClinicalHistoryRecordDto;
import es.uclm.esi.iso2.common.notifications.INotificationService;
import es.uclm.esi.iso2.common.notifications.NotificationDto;
import es.uclm.esi.iso2.common.notifications.NotificationType;
import es.uclm.esi.iso2.common.notifications.PreparationGuidelineDto;
import es.uclm.esi.iso2.common.notifications.SatisfactionSurveyDto;
import es.uclm.esi.iso2.common.reports.DiagnosticReportDto;
import es.uclm.esi.iso2.common.reports.ReportStatus;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ClientNotificationControllerTest {
    private StubNotificationService stubService;
    private ClientNotificationController controller;

    @BeforeEach
    void setUp() {
        stubService = new StubNotificationService();
        controller = new ClientNotificationController(stubService);
    }

    @Test
    void loadsNotificationsHistoryGuidelinesAndSubmitsSurvey() {
        assertNotNull(controller.getSessionContext());
        assertEquals(1, controller.loadUnreadNotifications(" CIP-1 ").size());
        assertEquals(1, controller.loadClinicalHistory("CIP-1").size());
        assertEquals("CT-CONTRAST", controller.loadPreparationGuideline("CT-CONTRAST").procedureCode());

        SatisfactionSurveyDto submitted = controller.submitSatisfactionSurvey("CIP-1", "ORD-1", 5, "Great service");
        assertEquals("CIP-1", submitted.patientCip());
        assertEquals(5, submitted.ratingScore());
        assertEquals(1, stubService.surveys.size());

        SatisfactionSurveyDto nullableFields = controller.submitSatisfactionSurvey("CIP-1", null, 4, null);
        assertEquals("", nullableFields.orderNumber());
        assertEquals("", nullableFields.comments());

        assertThrows(IllegalArgumentException.class, () -> controller.loadUnreadNotifications(" "));
        assertThrows(IllegalArgumentException.class, () -> controller.loadClinicalHistory(null));
        assertThrows(IllegalArgumentException.class, () -> controller.loadPreparationGuideline(""));
        assertThrows(IllegalArgumentException.class, () -> controller.submitSatisfactionSurvey(" ", "ORD-1", 5, "ok"));
    }

    @Test
    void formatsPreviewAndExportsSignedPdfToDisk(@TempDir Path tempDir) throws IOException {
        DiagnosticReportDto signed = new DiagnosticReportDto(
                "REP-100",
                "ORD-10",
                "CIP-1",
                "DR-4",
                "Normal (clear)\\scan\nLine2 \u00f6",
                "Healthy",
                ReportStatus.FINALIZED,
                LocalDateTime.of(2026, 12, 3, 10, 0));

        String preview = controller.formatReportPreview(signed);
        assertTrue(preview.contains("Report ID   : REP-100"));
        assertTrue(preview.contains("Status      : FINALIZED"));

        Path outputPdf = tempDir.resolve("report-100.pdf");
        byte[] bytes = controller.exportSignedReportToPdf(signed, outputPdf);
        assertTrue(Files.exists(outputPdf));
        String content = new String(bytes, StandardCharsets.ISO_8859_1);
        assertTrue(content.startsWith("%PDF-1.4\n"));
        assertTrue(content.endsWith("%%EOF\n"));
        assertTrue(content.contains("Normal \\(clear\\)\\\\scan Line2 ?"));

        DiagnosticReportDto nullableStatusDto = new DiagnosticReportDto(
                null, null, null, null, null, null, null, null);
        assertTrue(controller.formatReportPreview(nullableStatusDto).contains("Status      : UNKNOWN"));

        DiagnosticReportDto nullableDto = new DiagnosticReportDto(
                null, null, null, null, null, null, ReportStatus.FINALIZED, null);
        assertTrue(controller.formatReportPreview(nullableDto).contains("Signed At   : N/A"));
        assertTrue(new String(controller.buildSignedReportPdf(nullableDto), StandardCharsets.ISO_8859_1)
                .contains("Radiologist: N/A"));
    }

    @Test
    void rejectsNullOrNonFinalizedReportsAndCoversNoOpService() {
        assertThrows(IllegalArgumentException.class, () -> controller.formatReportPreview(null));
        assertThrows(IllegalArgumentException.class, () -> controller.buildSignedReportPdf(null));

        DiagnosticReportDto draft = new DiagnosticReportDto(
                "REP-200", "ORD-20", "CIP-1", "DR-4", "Draft", "Draft", ReportStatus.DRAFT, null);
        assertThrows(IllegalStateException.class, () -> controller.buildSignedReportPdf(draft));
        assertThrows(IllegalArgumentException.class, () -> controller.exportSignedReportToPdf(draft, null));

        NoOpNotificationService noOp = new NoOpNotificationService();
        noOp.sendNotification(new NotificationDto(
                "N-0", "CIP-1", NotificationType.REMINDER, "msg", LocalDateTime.now(), false));
        assertTrue(noOp.getUnreadNotifications("CIP-1").isEmpty());
        assertTrue(noOp.getPatientHistory("CIP-1").isEmpty());
        noOp.submitSurvey(new SatisfactionSurveyDto("S-0", "CIP-1", "ORD-0", 5, "ok", LocalDateTime.now()));
        assertEquals("XRAY", noOp.getPreparationGuideline("XRAY").procedureCode());
    }

    private static final class StubNotificationService implements INotificationService {
        private final List<SatisfactionSurveyDto> surveys = new ArrayList<>();

        @Override
        public void sendNotification(NotificationDto notification) {
        }

        @Override
        public List<NotificationDto> getUnreadNotifications(String patientCip) {
            return List.of(new NotificationDto(
                    "N-1", patientCip, NotificationType.REMINDER, "Fast 6h", LocalDateTime.now(), false));
        }

        @Override
        public List<ClinicalHistoryRecordDto> getPatientHistory(String patientCip) {
            return List.of(new ClinicalHistoryRecordDto(
                    "REP-1", patientCip, "ORD-1", "Chest X-Ray", LocalDateTime.now(), "Normal", "DR-1"));
        }

        @Override
        public void submitSurvey(SatisfactionSurveyDto survey) {
            surveys.add(survey);
        }

        @Override
        public PreparationGuidelineDto getPreparationGuideline(String procedureCode) {
            return new PreparationGuidelineDto(
                    procedureCode, "CT Prep", List.of("Fast 6 hours"), true, 6);
        }
    }
}