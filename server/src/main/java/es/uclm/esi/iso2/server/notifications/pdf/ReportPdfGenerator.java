package es.uclm.esi.iso2.server.notifications.pdf;

import es.uclm.esi.iso2.common.reports.DiagnosticReportDto;
import es.uclm.esi.iso2.common.reports.ReportStatus;
import es.uclm.esi.iso2.common.reports.domain.DiagnosticReport;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ReportPdfGenerator {

    public byte[] generatePdf(DiagnosticReport report) {
        if (report == null) {
            throw new IllegalArgumentException("Report cannot be null");
        }
        return generatePdf(DiagnosticReportDto.from(report));
    }

    public byte[] generatePdf(DiagnosticReportDto report) {
        if (report == null) {
            throw new IllegalArgumentException("Report cannot be null");
        }
        if (report.status() != ReportStatus.FINALIZED) {
            throw new IllegalStateException("Only FINALIZED diagnostic reports can be exported to PDF");
        }

        List<String> lines = List.of(
                "RADIODIAGNOSTICS SIGNED REPORT",
                "Report ID: " + safeText(report.reportId()),
                "Order ID: " + safeText(report.orderId()),
                "Patient CIP: " + safeText(report.patientId()),
                "Radiologist: " + safeText(report.physicianId()),
                "Signed At: " + (report.signedAt() != null ? report.signedAt().toString() : "N/A"),
                "Findings: " + safeText(report.findings()),
                "Impression: " + safeText(report.impression()));

        StringBuilder stream = new StringBuilder();
        stream.append("BT\n/F1 12 Tf\n50 760 Td\n18 TL\n");
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                stream.append("T*\n");
            }
            stream.append("(").append(escapePdfText(lines.get(i))).append(") Tj\n");
        }
        stream.append("ET\n");
        String contentStream = stream.toString();
        byte[] contentBytes = contentStream.getBytes(StandardCharsets.ISO_8859_1);

        List<String> objects = List.of(
                "<< /Type /Catalog /Pages 2 0 R >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] "
                        + "/Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>",
                "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
                "<< /Length " + contentBytes.length + " >>\nstream\n" + contentStream + "endstream");

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes("%PDF-1.4\n".getBytes(StandardCharsets.ISO_8859_1));
        List<Integer> offsets = new ArrayList<>();
        for (int i = 0; i < objects.size(); i++) {
            offsets.add(out.size());
            String obj = (i + 1) + " 0 obj\n" + objects.get(i) + "\nendobj\n";
            out.writeBytes(obj.getBytes(StandardCharsets.ISO_8859_1));
        }

        int xrefOffset = out.size();
        StringBuilder xref = new StringBuilder();
        xref.append("xref\n0 ").append(objects.size() + 1).append("\n");
        xref.append("0000000000 65535 f \n");
        for (int offset : offsets) {
            xref.append(String.format(Locale.ROOT, "%010d 00000 n ", offset)).append('\n');
        }
        xref.append("trailer\n<< /Size ").append(objects.size() + 1).append(" /Root 1 0 R >>\n");
        xref.append("startxref\n").append(xrefOffset).append("\n%%EOF\n");
        out.writeBytes(xref.toString().getBytes(StandardCharsets.ISO_8859_1));
        return out.toByteArray();
    }

    private static String safeText(String value) {
        return value == null ? "N/A" : value;
    }

    static String escapePdfText(String text) {
        StringBuilder escaped = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\' || c == '(' || c == ')') {
                escaped.append('\\').append(c);
            } else if (c < 32) {
                escaped.append(' ');
            } else if (c > 126) {
                escaped.append('?');
            } else {
                escaped.append(c);
            }
        }
        return escaped.toString();
    }
}