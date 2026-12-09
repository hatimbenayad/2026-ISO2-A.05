package es.uclm.esi.iso2.client.presentation;

import es.uclm.esi.iso2.common.billing.AdmissionIncidentDto;
import es.uclm.esi.iso2.common.billing.IBillingService;
import es.uclm.esi.iso2.common.billing.InsuranceAuthorizationDto;
import es.uclm.esi.iso2.common.billing.InvoiceDto;
import es.uclm.esi.iso2.common.billing.InvoiceStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Default no-op billing service used when launching the standalone desktop shell. */
public class NoOpBillingService implements IBillingService {
    @Override
    public BigDecimal calculateTariff(String procedureCode, boolean isUrgent) {
        return new BigDecimal("0.00");
    }

    @Override
    public InvoiceDto generateInvoice(String patientCip, String orderNumber, String policyNumber) {
        return new InvoiceDto(
                "INV-NOOP", patientCip, orderNumber, new BigDecimal("0.00"),
                InvoiceStatus.ISSUED, LocalDateTime.now(), policyNumber);
    }

    @Override
    public InsuranceAuthorizationDto verifyInsurance(String policyNumber, String procedureCode) {
        return new InsuranceAuthorizationDto(
                "AUTH-NOOP", policyNumber, "NOOP", false, new BigDecimal("0.00"), null);
    }

    @Override
    public AdmissionIncidentDto recordAdmissionIncident(String admissionId, String description, String reportedBy) {
        return new AdmissionIncidentDto(
                "ADM-INC-NOOP", admissionId, description, LocalDateTime.now(), reportedBy);
    }
}
