package es.uclm.esi.iso2.client.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.client.controller.ClientNotificationController;
import es.uclm.esi.iso2.client.controller.ClientOrderController;
import es.uclm.esi.iso2.client.controller.ClientSessionContext;
import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.access.dto.AuthSessionDto;
import es.uclm.esi.iso2.common.notifications.ClinicalHistoryRecordDto;
import es.uclm.esi.iso2.common.notifications.INotificationService;
import es.uclm.esi.iso2.common.notifications.NotificationDto;
import es.uclm.esi.iso2.common.notifications.NotificationType;
import es.uclm.esi.iso2.common.notifications.PreparationGuidelineDto;
import es.uclm.esi.iso2.common.notifications.SatisfactionSurveyDto;
import es.uclm.esi.iso2.common.reports.DiagnosticReportDto;
import es.uclm.esi.iso2.common.reports.ReportStatus;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("Multi-role navigation, clinical history, and PDF viewer UI")
class MultiRoleNavigationAndHistoryUiTest {
    private ClientOrderController orderController;
    private ClientNotificationController notificationController;

    @BeforeEach
    void setUp() {
        ClientSessionContext.getInstance().clearSession();
        orderController = new ClientOrderController(new NoOpOrderService());
        notificationController = new ClientNotificationController(new FakeNotificationService());
    }

    @Test
    void multiRoleContainerAdaptsToGuestNonPhysicianAndPhysicianSessions() {
        MultiRoleNavigationContainer container = new MultiRoleNavigationContainer(orderController, notificationController);
        assertEquals(MultiRoleNavigationContainer.CARD_HISTORY, container.getActiveCardKey());
        assertFalse(container.getPhysicianNavButton().isEnabled());
        assertTrue(container.getSessionHeaderLabel().getText().contains("Guest"));

        container.navigateTo(MultiRoleNavigationContainer.CARD_PHYSICIAN);
        assertEquals(MultiRoleNavigationContainer.CARD_HISTORY, container.getActiveCardKey());
        assertTrue(container.getStatusLabel().getText().contains("Access denied"));

        ClientSessionContext.getInstance().setSession(new AuthSessionDto(
                "tok-1", "patient01", List.of(), LocalDateTime.now().plusHours(1)));
        container.refreshForCurrentSession();
        assertEquals(MultiRoleNavigationContainer.CARD_HISTORY, container.getActiveCardKey());
        assertFalse(container.getPhysicianNavButton().isEnabled());

        ClientSessionContext.getInstance().setSession(new AuthSessionDto(
                "tok-2", "dr.garcia", List.of(Role.PHYSICIAN), LocalDateTime.now().plusHours(1)));
        container.refreshForCurrentSession();
        assertEquals(MultiRoleNavigationContainer.CARD_PHYSICIAN, container.getActiveCardKey());
        assertTrue(container.getPhysicianNavButton().isEnabled());
        assertTrue(container.getSessionHeaderLabel().getText().contains("dr.garcia"));

        container.navigateTo(MultiRoleNavigationContainer.CARD_PDF);
        assertEquals(MultiRoleNavigationContainer.CARD_PDF, container.getActiveCardKey());
        container.showStatus(null);
        assertEquals(" ", container.getStatusLabel().getText());
        assertNotNull(container.getHistoryNavButton());
        assertNotNull(container.getPdfNavButton());
        assertNotNull(container.getPhysicianWorkspace());
        assertThrows(IllegalArgumentException.class, () -> container.navigateTo("UNKNOWN_CARD"));
    }

    @Test
    void clinicalHistoryPanelLoadsDataSubmitsSurveyAndOpensPdfViewer(@TempDir Path tempDir) {
        MultiRoleNavigationContainer container = new MultiRoleNavigationContainer(orderController, notificationController);
        ClinicalHistoryPanel historyPanel = container.getClinicalHistoryPanel();
        PdfExportViewerPanel pdfPanel = container.getPdfExportViewerPanel();

        historyPanel.openSelectedInPdfViewer();
        assertTrue(historyPanel.getFeedbackLabel().getText().contains("Select a clinical history record first"));

        historyPanel.getPatientCipField().setText(" ");
        historyPanel.loadPatientData();
        assertTrue(historyPanel.getFeedbackLabel().getText().startsWith("Error:"));
        historyPanel.submitSurvey();
        assertTrue(historyPanel.getFeedbackLabel().getText().startsWith("Error:"));

        historyPanel.getPatientCipField().setText("CIP-500");
        historyPanel.loadPatientData();
        assertEquals(1, historyPanel.getHistoryTableModel().getRowCount());
        assertEquals(1, historyPanel.getNotificationsModel().getSize());
        assertFalse(historyPanel.getHistoryTableModel().isCellEditable(0, 0));

        historyPanel.getProcedureCodeField().setText("CT-CONTRAST");
        historyPanel.loadGuideline();
        assertTrue(historyPanel.getGuidelineArea().getText().contains("Fasting required: 6h"));
        historyPanel.getProcedureCodeField().setText("XRAY");
        historyPanel.loadGuideline();
        assertTrue(historyPanel.getGuidelineArea().getText().contains("No fasting required"));
        historyPanel.getProcedureCodeField().setText(" ");
        historyPanel.loadGuideline();
        assertTrue(historyPanel.getFeedbackLabel().getText().startsWith("Error:"));

        historyPanel.getHistoryTable().setRowSelectionInterval(0, 0);
        historyPanel.getRatingComboBox().setSelectedItem(5);
        historyPanel.getSurveyCommentsField().setText("Very clear instructions");
        historyPanel.submitSurvey();
        assertEquals("Satisfaction survey submitted", historyPanel.getFeedbackLabel().getText());

        historyPanel.openSelectedInPdfViewer();
        assertEquals(MultiRoleNavigationContainer.CARD_PDF, container.getActiveCardKey());
        assertNotNull(pdfPanel.getCurrentReport());
        assertTrue(pdfPanel.getExportButton().isEnabled());

        Path exported = tempDir.resolve("patient-report.pdf");
        assertTrue(pdfPanel.exportToPath(exported));
        assertTrue(Files.exists(exported));
        assertTrue(pdfPanel.getStatusLabel().getText().contains("Exported signed PDF"));

        historyPanel.setHistoryRecords(null);
        historyPanel.setUnreadNotifications(null);
        historyPanel.showFeedback(null);
        historyPanel.showError(null);
        assertNotNull(historyPanel.getLoadHistoryButton());
        assertNotNull(historyPanel.getOpenPdfButton());
        assertNotNull(historyPanel.getLoadGuidelineButton());
        assertNotNull(historyPanel.getSubmitSurveyButton());
    }

    @Test
    void pdfViewerBlocksDraftReportsAndHandlesMissingReport(@TempDir Path tempDir) {
        PdfExportViewerPanel pdfPanel = new PdfExportViewerPanel(notificationController);
        assertFalse(pdfPanel.exportToPath(tempDir.resolve("none.pdf")));
        assertTrue(pdfPanel.getStatusLabel().getText().contains("No diagnostic report loaded"));

        DiagnosticReportDto draft = new DiagnosticReportDto(
                "REP-DRAFT", "ORD-9", "CIP-9", "DR-9", "Pending", "Pending", ReportStatus.DRAFT, null);
        pdfPanel.loadReport(draft);
        assertFalse(pdfPanel.getExportButton().isEnabled());
        assertTrue(pdfPanel.getPreviewArea().getText().contains("REP-DRAFT"));
        assertFalse(pdfPanel.exportToPath(tempDir.resolve("draft.pdf")));
        assertTrue(pdfPanel.getStatusLabel().getText().startsWith("Error:"));

        pdfPanel.loadFromHistoryRecord(null);
        assertNull(pdfPanel.getCurrentReport());
        assertFalse(pdfPanel.getExportButton().isEnabled());
    }

    private static final class FakeNotificationService implements INotificationService {
        @Override
        public void sendNotification(NotificationDto notification) {
        }

        @Override
        public List<NotificationDto> getUnreadNotifications(String patientCip) {
            return List.of(new NotificationDto(
                    "N-1", patientCip, NotificationType.REPORT_PUBLISHED, "Report ready", LocalDateTime.now(), false));
        }

        @Override
        public List<ClinicalHistoryRecordDto> getPatientHistory(String patientCip) {
            return List.of(new ClinicalHistoryRecordDto(
                    "REP-500", patientCip, "ORD-500", "Chest CT", LocalDateTime.now(), "No acute findings", "DR-5"));
        }

        @Override
        public void submitSurvey(SatisfactionSurveyDto survey) {
        }

        @Override
        public PreparationGuidelineDto getPreparationGuideline(String procedureCode) {
            if ("CT-CONTRAST".equalsIgnoreCase(procedureCode)) {
                return new PreparationGuidelineDto(procedureCode, "CT Contrast", List.of("Fast 6h"), true, 6);
            }
            return new PreparationGuidelineDto(procedureCode, "X-Ray Prep", List.of("Remove metal"), false, 0);
        }
    }
}