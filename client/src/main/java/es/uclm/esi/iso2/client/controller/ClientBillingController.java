package es.uclm.esi.iso2.client.controller;

import es.uclm.esi.iso2.client.presentation.BillingWorkspacePanel;
import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.billing.AdmissionIncidentDto;
import es.uclm.esi.iso2.common.billing.IBillingService;
import es.uclm.esi.iso2.common.billing.InsuranceAuthorizationDto;
import es.uclm.esi.iso2.common.billing.InvoiceDto;
import java.math.BigDecimal;
import java.util.Objects;

/** Client controller mediating Billing desktop Swing views and {@link IBillingService}. */
public class ClientBillingController {
    private final IBillingService billingService;
    private final ClientSessionContext sessionContext;
    private BillingWorkspacePanel view;

    public ClientBillingController(IBillingService billingService) {
        this(billingService, ClientSessionContext.getInstance());
    }

    public ClientBillingController(IBillingService billingService, ClientSessionContext sessionContext) {
        this.billingService = Objects.requireNonNull(billingService, "billingService must not be null");
        this.sessionContext = sessionContext == null ? ClientSessionContext.getInstance() : sessionContext;
    }

    public void bind(BillingWorkspacePanel view) {
        this.view = view;
    }

    public IBillingService getBillingService() {
        return billingService;
    }

    public ClientSessionContext getSessionContext() {
        return sessionContext;
    }

    public BigDecimal calculateTariff(String procedureCode, boolean urgent) {
        requireAdministrativeStaffRole();
        String code = requireText(procedureCode, "Procedure code");
        BigDecimal amount = billingService.calculateTariff(code, urgent);
        if (view != null) {
            view.showFeedback("Tariff for " + code + " (" + (urgent ? "urgent" : "routine") + "): "
                    + amount.toPlainString() + " EUR");
        }
        return amount;
    }

    public InsuranceAuthorizationDto verifyInsurance(String policyNumber, String procedureCode) {
        requireAdministrativeStaffRole();
        String policy = requireText(policyNumber, "Policy number");
        String procedure = requireText(procedureCode, "Procedure code");
        InsuranceAuthorizationDto authorization = billingService.verifyInsurance(policy, procedure);
        if (view != null) {
            view.showFeedback(authorization.isApproved()
                    ? "Policy " + policy + " approved by " + authorization.insurerName() + ": coverage "
                            + authorization.coveragePercentage().toPlainString() + "% ("
                            + authorization.approvalCode() + ")"
                    : "Policy " + policy + " not approved (" + authorization.insurerName() + ")");
        }
        return authorization;
    }

    public InvoiceDto generateInvoice(String patientCip, String orderNumber, String policyNumber) {
        requireAdministrativeStaffRole();
        String cip = requireText(patientCip, "Patient CIP");
        String order = requireText(orderNumber, "Order number");
        String policy = policyNumber == null || policyNumber.isBlank() ? null : policyNumber.trim();
        InvoiceDto invoice = billingService.generateInvoice(cip, order, policy);
        if (view != null) {
            view.showFeedback("Invoice " + invoice.invoiceId() + " issued for order " + order + ": "
                    + invoice.totalAmount().toPlainString() + " EUR");
        }
        return invoice;
    }

    public AdmissionIncidentDto recordAdmissionIncident(String admissionId, String description, String reportedBy) {
        requireAdministrativeStaffRole();
        String id = requireText(admissionId, "Admission ID");
        String incidentDescription = requireText(description, "Description");
        String reporter = requireText(reportedBy, "Reported by");
        AdmissionIncidentDto incident =
                billingService.recordAdmissionIncident(id, incidentDescription, reporter);
        if (view != null) {
            view.showFeedback("Incident " + incident.incidentId() + " recorded for admission " + id);
        }
        return incident;
    }

    private void requireAdministrativeStaffRole() {
        if (!sessionContext.isAuthenticated() || !sessionContext.hasRole(Role.ADMINISTRATIVE_STAFF)) {
            throw new IllegalStateException("An authenticated ADMINISTRATIVE_STAFF session is required");
        }
    }

    private static String requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " is required");
        }
        return value.trim();
    }
}
