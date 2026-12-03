package es.uclm.esi.iso2.client.presentation;

import es.uclm.esi.iso2.client.controller.ClientNotificationController;
import es.uclm.esi.iso2.common.notifications.ClinicalHistoryRecordDto;
import es.uclm.esi.iso2.common.reports.DiagnosticReportDto;
import es.uclm.esi.iso2.common.reports.ReportStatus;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.nio.file.Path;
import java.util.Objects;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

/** Swing panel displaying a diagnostic report preview and exporting FINALIZED reports to PDF (CU06). */
public class PdfExportViewerPanel extends JPanel {
    private final ClientNotificationController controller;
    private final JTextArea previewArea = new JTextArea(14, 52);
    private final JButton exportButton = new JButton("Export Signed PDF");
    private final JLabel statusLabel = new JLabel("No diagnostic report loaded");
    private DiagnosticReportDto currentReport;

    public PdfExportViewerPanel(ClientNotificationController controller) {
        super(new BorderLayout(8, 8));
        this.controller = Objects.requireNonNull(controller, "controller must not be null");
        buildUi();
    }

    private void buildUi() {
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        previewArea.setEditable(false);
        previewArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        previewArea.setText("No diagnostic report loaded.");
        exportButton.setEnabled(false);

        JPanel topBar = new JPanel(new FlowLayout(FlowLayout.LEFT));
        topBar.add(new JLabel("Diagnostic Report PDF Export Viewer"));
        topBar.add(exportButton);
        add(topBar, BorderLayout.NORTH);

        add(new JScrollPane(previewArea), BorderLayout.CENTER);
        add(statusLabel, BorderLayout.SOUTH);
    }

    public void loadReport(DiagnosticReportDto report) {
        this.currentReport = report;
        if (report == null) {
            previewArea.setText("No diagnostic report loaded.");
            exportButton.setEnabled(false);
            statusLabel.setText("No diagnostic report loaded");
            return;
        }
        previewArea.setText(controller.formatReportPreview(report));
        boolean finalized = report.status() == ReportStatus.FINALIZED;
        exportButton.setEnabled(finalized);
        statusLabel.setText(finalized
                ? "Signed report ready for PDF export: " + report.reportId()
                : "PDF export locked: report status is " + report.status());
    }

    public void loadFromHistoryRecord(ClinicalHistoryRecordDto record) {
        if (record == null) {
            loadReport(null);
            return;
        }
        DiagnosticReportDto dto = new DiagnosticReportDto(
                record.recordId(),
                record.orderNumber(),
                record.patientCip(),
                record.radiologistName(),
                record.diagnosticSummary(),
                record.diagnosticSummary(),
                ReportStatus.FINALIZED,
                record.procedureDate());
        loadReport(dto);
    }

    public boolean exportToPath(Path destination) {
        if (currentReport == null) {
            statusLabel.setText("Error: No diagnostic report loaded");
            return false;
        }
        try {
            byte[] pdfBytes = controller.exportSignedReportToPdf(currentReport, destination);
            statusLabel.setText("Exported signed PDF (" + pdfBytes.length + " bytes) to " + destination.getFileName());
            return true;
        } catch (Exception ex) {
            statusLabel.setText("Error: " + ex.getMessage());
            return false;
        }
    }

    public JTextArea getPreviewArea() {
        return previewArea;
    }

    public JButton getExportButton() {
        return exportButton;
    }

    public JLabel getStatusLabel() {
        return statusLabel;
    }

    public DiagnosticReportDto getCurrentReport() {
        return currentReport;
    }
}