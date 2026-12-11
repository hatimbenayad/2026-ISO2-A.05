package es.uclm.esi.iso2.server.notifications.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.reports.DiagnosticReportDto;
import es.uclm.esi.iso2.common.reports.ReportStatus;
import es.uclm.esi.iso2.common.reports.domain.DiagnosticReport;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class ReportPdfGeneratorTest {
    private final ReportPdfGenerator generator = new ReportPdfGenerator();

    @Test
    void generatesValidPdfForFinalizedReportAndEscapesSpecialCharacters() {
        DiagnosticReport report = new DiagnosticReport(
                "REP-1",
                "ORD-10",
                "CIP-100",
                "DR-7",
                "Normal lungs (clear)\\no effusion\nLine2 \u00f6",
                "Healthy scan",
                LocalDateTime.of(2026, 12, 1, 9, 0));
        report.finalizeReport(LocalDateTime.of(2026, 12, 1, 10, 30));

        byte[] pdf = generator.generatePdf(report);
        String content = new String(pdf, StandardCharsets.ISO_8859_1);

        assertTrue(content.startsWith("%PDF-1.4\n"));
        assertTrue(content.endsWith("%%EOF\n"));
        assertTrue(content.contains("Report ID: REP-1"));
        assertTrue(content.contains("Normal lungs \\(clear\\)\\\\no effusion Line2 ?"));
    }

    @Test
    void handlesNullableFieldsInFinalizedDtoSafely() {
        DiagnosticReportDto dto = new DiagnosticReportDto(
                "REP-2", "ORD-20", "CIP-200", null, null, null, ReportStatus.FINALIZED, null);

        byte[] pdf = generator.generatePdf(dto);
        String content = new String(pdf, StandardCharsets.ISO_8859_1);

        assertTrue(content.contains("Radiologist: N/A"));
        assertTrue(content.contains("Signed At: N/A"));
        assertEquals("a\\(b\\)\\\\c ? ", ReportPdfGenerator.escapePdfText("a(b)\\c \u00f6\n"));
    }

    @Test
    void rejectsNullDraftAndArchivedReports() {
        assertThrows(IllegalArgumentException.class, () -> generator.generatePdf((DiagnosticReport) null));
        assertThrows(IllegalArgumentException.class, () -> generator.generatePdf((DiagnosticReportDto) null));

        DiagnosticReport draft = new DiagnosticReport(
                "REP-3", "ORD-30", "CIP-300", "DR-1", "Pending", "Pending", LocalDateTime.now());
        assertThrows(IllegalStateException.class, () -> generator.generatePdf(draft));

        draft.finalizeReport(LocalDateTime.now());
        draft.archive();
        assertThrows(IllegalStateException.class, () -> generator.generatePdf(draft));
    }
}