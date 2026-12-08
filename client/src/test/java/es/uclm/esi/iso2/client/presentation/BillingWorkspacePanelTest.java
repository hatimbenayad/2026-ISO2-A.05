package es.uclm.esi.iso2.client.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.client.controller.ClientBillingController;
import es.uclm.esi.iso2.client.controller.ClientSessionContext;
import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.access.dto.AuthSessionDto;
import es.uclm.esi.iso2.common.billing.AdmissionIncidentDto;
import es.uclm.esi.iso2.common.billing.IBillingService;
import es.uclm.esi.iso2.common.billing.InsuranceAuthorizationDto;
import es.uclm.esi.iso2.common.billing.InvoiceDto;
import es.uclm.esi.iso2.common.billing.InvoiceStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("BillingWorkspacePanel Swing actions")
class BillingWorkspacePanelTest {
    private FakeBillingService fakeService;
    private BillingWorkspacePanel panel;

    @BeforeEach
    void setUp() {
        ClientSessionContext.getInstance().clearSession();
        fakeService = new FakeBillingService();
        panel = new BillingWorkspacePanel(new ClientBillingController(fakeService));
    }

    @AfterEach
    void tearDown() {
        ClientSessionContext.getInstance().clearSession();
    }

    @Test
    void unauthenticatedTriggersShowErrors() {
        fillRequiredFields();

        panel.triggerCalculateTariff();
        assertTrue(panel.getFeedbackLabel().getText().startsWith("Error:"));
        panel.triggerVerifyInsurance();
        assertTrue(panel.getFeedbackLabel().getText().startsWith("Error:"));
        panel.triggerGenerateInvoice();
        assertTrue(panel.getFeedbackLabel().getText().startsWith("Error:"));
        panel.triggerRecordIncident();
        assertTrue(panel.getFeedbackLabel().getText().startsWith("Error:"));
        assertEquals(0, fakeService.calls);
    }

    @Test
    void authenticatedTriggersShowSuccessAndPassUrgentFlag() {
        loginAsAdministrativeStaff();
        fillRequiredFields();
        panel.getUrgentCheckBox().setSelected(true);

        panel.triggerCalculateTariff();
        assertEquals("Tariff for XR-1 (urgent): 125.50 EUR", panel.getFeedbackLabel().getText());
        assertTrue(fakeService.lastUrgent);

        panel.triggerVerifyInsurance();
        assertEquals("Policy POL-1 approved by Acme Health: coverage 80% (APR-1)",
                panel.getFeedbackLabel().getText());

        panel.triggerGenerateInvoice();
        assertEquals("Invoice INV-1 issued for order ORD-1: 245.75 EUR", panel.getFeedbackLabel().getText());

        panel.triggerRecordIncident();
        assertEquals("Incident INC-1 recorded for admission ADM-1", panel.getFeedbackLabel().getText());
    }

    @Test
    void requiredFieldAndServiceErrorsAreDisplayed() {
        loginAsAdministrativeStaff();
        panel.getTariffProcedureCodeField().setText(" ");
        panel.triggerCalculateTariff();
        assertEquals("Error: Procedure code is required", panel.getFeedbackLabel().getText());

        panel.getTariffProcedureCodeField().setText("XX");
        fakeService.exceptionToThrow = new NoSuchElementException("Tariff not found: XX");
        panel.triggerCalculateTariff();
        assertEquals("Error: Tariff not found: XX", panel.getFeedbackLabel().getText());
    }

    @Test
    void clickingEachButtonRunsItsAction() {
        loginAsAdministrativeStaff();
        fillRequiredFields();
        panel.getUrgentCheckBox().setSelected(true);

        panel.getCalculateTariffButton().doClick();
        assertEquals("Tariff for XR-1 (urgent): 125.50 EUR", panel.getFeedbackLabel().getText());
        assertTrue(fakeService.lastUrgent);

        panel.getVerifyInsuranceButton().doClick();
        assertEquals("Policy POL-1 approved by Acme Health: coverage 80% (APR-1)",
                panel.getFeedbackLabel().getText());

        panel.getGenerateInvoiceButton().doClick();
        assertEquals("Invoice INV-1 issued for order ORD-1: 245.75 EUR", panel.getFeedbackLabel().getText());

        panel.getRecordIncidentButton().doClick();
        assertEquals("Incident INC-1 recorded for admission ADM-1", panel.getFeedbackLabel().getText());
        assertEquals(4, fakeService.calls);
    }

    @Test
    void nullFeedbackAndErrorsUseExpectedLabels() {
        panel.showError(null);
        assertEquals("Error: Unexpected error", panel.getFeedbackLabel().getText());
        panel.showFeedback(null);
        assertEquals(" ", panel.getFeedbackLabel().getText());
    }

    @Test
    void allGettersReturnNonNullComponents() {
        assertNotNull(panel.getTariffProcedureCodeField());
        assertNotNull(panel.getUrgentCheckBox());
        assertNotNull(panel.getCalculateTariffButton());
        assertNotNull(panel.getInsurancePolicyNumberField());
        assertNotNull(panel.getInsuranceProcedureCodeField());
        assertNotNull(panel.getVerifyInsuranceButton());
        assertNotNull(panel.getInvoicePatientCipField());
        assertNotNull(panel.getInvoiceOrderNumberField());
        assertNotNull(panel.getInvoicePolicyNumberField());
        assertNotNull(panel.getGenerateInvoiceButton());
        assertNotNull(panel.getIncidentAdmissionIdField());
        assertNotNull(panel.getIncidentDescriptionField());
        assertNotNull(panel.getIncidentReportedByField());
        assertNotNull(panel.getRecordIncidentButton());
        assertNotNull(panel.getFeedbackLabel());
    }

    private static void loginAsAdministrativeStaff() {
        ClientSessionContext.getInstance().setSession(new AuthSessionDto(
                "tok-adm", "adm.user", List.of(Role.ADMINISTRATIVE_STAFF), LocalDateTime.now().plusHours(1)));
    }

    private void fillRequiredFields() {
        panel.getTariffProcedureCodeField().setText("XR-1");
        panel.getInsurancePolicyNumberField().setText("POL-1");
        panel.getInsuranceProcedureCodeField().setText("CT-1");
        panel.getInvoicePatientCipField().setText("CIP-1");
        panel.getInvoiceOrderNumberField().setText("ORD-1");
        panel.getInvoicePolicyNumberField().setText("");
        panel.getIncidentAdmissionIdField().setText("ADM-1");
        panel.getIncidentDescriptionField().setText("Description");
        panel.getIncidentReportedByField().setText("Reporter");
    }

    private static final class FakeBillingService implements IBillingService {
        private final BigDecimal tariffResult = new BigDecimal("125.50");
        private final InsuranceAuthorizationDto authorizationResult =
                new InsuranceAuthorizationDto("AUTH-1", "POL-1", "Acme Health", true, new BigDecimal("80"), "APR-1");
        private final InvoiceDto invoiceResult = new InvoiceDto(
                "INV-1", "CIP-1", "ORD-1", new BigDecimal("245.75"),
                InvoiceStatus.ISSUED, LocalDateTime.of(2026, 12, 1, 10, 0), null);
        private final AdmissionIncidentDto incidentResult =
                new AdmissionIncidentDto("INC-1", "ADM-1", "Description",
                        LocalDateTime.of(2026, 12, 1, 10, 0), "Reporter");

        private int calls;
        private String lastProcedureCode;
        private boolean lastUrgent;
        private String lastPolicyNumber;
        private String lastPatientCip;
        private String lastOrderNumber;
        private String lastAdmissionId;
        private String lastDescription;
        private String lastReportedBy;
        private RuntimeException exceptionToThrow;

        @Override
        public BigDecimal calculateTariff(String procedureCode, boolean isUrgent) {
            calls++;
            lastProcedureCode = procedureCode;
            lastUrgent = isUrgent;
            throwIfConfigured();
            return tariffResult;
        }

        @Override
        public InvoiceDto generateInvoice(String patientCip, String orderNumber, String policyNumber) {
            calls++;
            lastPatientCip = patientCip;
            lastOrderNumber = orderNumber;
            lastPolicyNumber = policyNumber;
            throwIfConfigured();
            return invoiceResult;
        }

        @Override
        public InsuranceAuthorizationDto verifyInsurance(String policyNumber, String procedureCode) {
            calls++;
            lastPolicyNumber = policyNumber;
            lastProcedureCode = procedureCode;
            throwIfConfigured();
            return authorizationResult;
        }

        @Override
        public AdmissionIncidentDto recordAdmissionIncident(
                String admissionId, String description, String reportedBy) {
            calls++;
            lastAdmissionId = admissionId;
            lastDescription = description;
            lastReportedBy = reportedBy;
            throwIfConfigured();
            return incidentResult;
        }

        private void throwIfConfigured() {
            if (exceptionToThrow != null) {
                throw exceptionToThrow;
            }
        }
    }
}
