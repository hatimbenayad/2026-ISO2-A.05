package es.uclm.esi.iso2.client.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.billing.AdmissionIncidentDto;
import es.uclm.esi.iso2.common.billing.InsuranceAuthorizationDto;
import es.uclm.esi.iso2.common.billing.InvoiceDto;
import es.uclm.esi.iso2.common.billing.InvoiceStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("NoOpBillingService placeholder results")
class NoOpBillingServiceTest {
    private final NoOpBillingService service = new NoOpBillingService();

    @Test
    void calculateTariffReturnsZeroAmount() {
        assertEquals(new BigDecimal("0.00"), service.calculateTariff("XR-1", true));
    }

    @Test
    void generateInvoiceReturnsPlaceholderAndCopiesArguments() {
        LocalDateTime beforeCall = LocalDateTime.now();
        InvoiceDto invoice = service.generateInvoice("CIP-1", "ORD-1", "POL-1");

        assertEquals("INV-NOOP", invoice.invoiceId());
        assertEquals("CIP-1", invoice.patientCip());
        assertEquals("ORD-1", invoice.orderNumber());
        assertEquals(new BigDecimal("0.00"), invoice.totalAmount());
        assertEquals(InvoiceStatus.ISSUED, invoice.status());
        assertTrue(!invoice.issueDate().isBefore(beforeCall));
        assertTrue(!invoice.issueDate().isAfter(LocalDateTime.now()));
        assertEquals("POL-1", invoice.insurancePolicyNumber());
    }

    @Test
    void verifyInsuranceReturnsNotApprovedPlaceholderAndCopiesPolicy() {
        InsuranceAuthorizationDto authorization = service.verifyInsurance("POL-2", "CT-2");

        assertEquals("AUTH-NOOP", authorization.authId());
        assertEquals("POL-2", authorization.policyNumber());
        assertEquals("NOOP", authorization.insurerName());
        assertFalse(authorization.isApproved());
        assertEquals(new BigDecimal("0.00"), authorization.coveragePercentage());
        assertNull(authorization.approvalCode());
    }

    @Test
    void recordAdmissionIncidentReturnsPlaceholderAndCopiesArguments() {
        LocalDateTime beforeCall = LocalDateTime.now();
        AdmissionIncidentDto incident =
                service.recordAdmissionIncident("ADM-3", "Description", "Reporter");

        assertEquals("ADM-INC-NOOP", incident.incidentId());
        assertEquals("ADM-3", incident.admissionId());
        assertEquals("Description", incident.description());
        assertTrue(!incident.recordedAt().isBefore(beforeCall));
        assertTrue(!incident.recordedAt().isAfter(LocalDateTime.now()));
        assertEquals("Reporter", incident.reportedBy());
    }
}
