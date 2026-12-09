package es.uclm.esi.iso2.client.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import es.uclm.esi.iso2.client.presentation.BillingWorkspacePanel;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("ClientBillingController RBAC and billing delegation")
class ClientBillingControllerTest {
    private ClientSessionContext sessionContext;
    private FakeBillingService fakeService;
    private ClientBillingController controller;

    @BeforeEach
    void setUp() {
        sessionContext = ClientSessionContext.getInstance();
        sessionContext.clearSession();
        fakeService = new FakeBillingService();
        controller = new ClientBillingController(fakeService, sessionContext);
    }

    @AfterEach
    void tearDown() {
        ClientSessionContext.getInstance().clearSession();
    }

    @Test
    void rejectsNullServiceAndUsesSingletonForNullSessionContext() {
        assertThrows(NullPointerException.class, () -> new ClientBillingController(null, sessionContext));

        ClientBillingController defaultContextController = new ClientBillingController(fakeService, null);
        assertSame(ClientSessionContext.getInstance(), defaultContextController.getSessionContext());
    }

    @Test
    void allActionsRequireAuthenticatedAdministrativeStaffAndDoNotCallServiceOtherwise() {
        assertActionsRejectedForCurrentSession();

        sessionContext.setSession(new AuthSessionDto(
                "tok-doc", "dr.user", List.of(Role.PHYSICIAN), LocalDateTime.now().plusHours(1)));
        assertActionsRejectedForCurrentSession();
        assertEquals(0, fakeService.calls);
    }

    @Test
    void delegatesTrimmedArgumentsAndReturnsServiceResults() {
        loginAsAdministrativeStaff();

        BigDecimal tariff = controller.calculateTariff(" XR-1 ", true);
        assertSame(fakeService.tariffResult, tariff);
        assertEquals("XR-1", fakeService.lastProcedureCode);
        assertEquals(true, fakeService.lastUrgent);

        InsuranceAuthorizationDto authorization = controller.verifyInsurance(" POLICY-1 ", " CT-2 ");
        assertSame(fakeService.authorizationResult, authorization);
        assertEquals("POLICY-1", fakeService.lastPolicyNumber);
        assertEquals("CT-2", fakeService.lastProcedureCode);

        InvoiceDto invoice = controller.generateInvoice(" CIP-3 ", " ORD-4 ", " POLICY-5 ");
        assertSame(fakeService.invoiceResult, invoice);
        assertEquals("CIP-3", fakeService.lastPatientCip);
        assertEquals("ORD-4", fakeService.lastOrderNumber);
        assertEquals("POLICY-5", fakeService.lastPolicyNumber);

        AdmissionIncidentDto incident =
                controller.recordAdmissionIncident(" ADM-6 ", " Contrast reaction ", " Dr. Lee ");
        assertSame(fakeService.incidentResult, incident);
        assertEquals("ADM-6", fakeService.lastAdmissionId);
        assertEquals("Contrast reaction", fakeService.lastDescription);
        assertEquals("Dr. Lee", fakeService.lastReportedBy);
    }

    @Test
    void passesNullOrBlankInvoicePolicyAsNull() {
        loginAsAdministrativeStaff();

        controller.generateInvoice("CIP-1", "ORD-1", null);
        assertNull(fakeService.lastPolicyNumber);
        controller.generateInvoice("CIP-1", "ORD-2", " \t ");
        assertNull(fakeService.lastPolicyNumber);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void requiresProcedureCodeForTariff(String value) {
        loginAsAdministrativeStaff();
        assertRequired("Procedure code is required", () -> controller.calculateTariff(value, false));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void requiresPolicyNumberForInsurance(String value) {
        loginAsAdministrativeStaff();
        assertRequired("Policy number is required", () -> controller.verifyInsurance(value, "PROC-1"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void requiresProcedureCodeForInsurance(String value) {
        loginAsAdministrativeStaff();
        assertRequired("Procedure code is required", () -> controller.verifyInsurance("POL-1", value));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void requiresPatientCipForInvoice(String value) {
        loginAsAdministrativeStaff();
        assertRequired("Patient CIP is required", () -> controller.generateInvoice(value, "ORD-1", null));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void requiresOrderNumberForInvoice(String value) {
        loginAsAdministrativeStaff();
        assertRequired("Order number is required", () -> controller.generateInvoice("CIP-1", value, null));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void requiresAdmissionIdForIncident(String value) {
        loginAsAdministrativeStaff();
        assertRequired("Admission ID is required",
                () -> controller.recordAdmissionIncident(value, "Description", "Reporter"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void requiresDescriptionForIncident(String value) {
        loginAsAdministrativeStaff();
        assertRequired("Description is required",
                () -> controller.recordAdmissionIncident("ADM-1", value, "Reporter"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void requiresReporterForIncident(String value) {
        loginAsAdministrativeStaff();
        assertRequired("Reported by is required",
                () -> controller.recordAdmissionIncident("ADM-1", "Description", value));
    }

    @Test
    void boundViewReceivesExactFeedbackForEveryAction() {
        loginAsAdministrativeStaff();
        BillingWorkspacePanel panel = new BillingWorkspacePanel(controller);

        controller.calculateTariff("XR-1", true);
        assertEquals("Tariff for XR-1 (urgent): 125.50 EUR", panel.getFeedbackLabel().getText());
        controller.calculateTariff("XR-1", false);
        assertEquals("Tariff for XR-1 (routine): 125.50 EUR", panel.getFeedbackLabel().getText());

        controller.verifyInsurance("POL-1", "CT-1");
        assertEquals("Policy POL-1 approved by Acme Health: coverage 80% (APR-1)",
                panel.getFeedbackLabel().getText());
        fakeService.authorizationResult =
                new InsuranceAuthorizationDto("AUTH-2", "POL-1", "Acme Health", false, new BigDecimal("0"), null);
        controller.verifyInsurance("POL-1", "CT-1");
        assertEquals("Policy POL-1 not approved (Acme Health)", panel.getFeedbackLabel().getText());

        controller.generateInvoice("CIP-1", "ORD-1", null);
        assertEquals("Invoice INV-1 issued for order ORD-1: 245.75 EUR", panel.getFeedbackLabel().getText());
        controller.recordAdmissionIncident("ADM-1", "Description", "Reporter");
        assertEquals("Incident INC-1 recorded for admission ADM-1", panel.getFeedbackLabel().getText());
    }

    @Test
    void actionsWorkWithoutBoundView() {
        loginAsAdministrativeStaff();

        assertSame(fakeService.tariffResult, controller.calculateTariff("PROC-1", false));
        assertSame(fakeService.authorizationResult, controller.verifyInsurance("POL-1", "PROC-1"));
        assertSame(fakeService.invoiceResult, controller.generateInvoice("CIP-1", "ORD-1", null));
        assertSame(fakeService.incidentResult,
                controller.recordAdmissionIncident("ADM-1", "Description", "Reporter"));
        assertEquals(4, fakeService.calls);
        assertNotNull(controller.getBillingService());
        assertNotNull(controller.getSessionContext());
    }

    private void assertActionsRejectedForCurrentSession() {
        assertEquals("An authenticated ADMINISTRATIVE_STAFF session is required",
                assertThrows(IllegalStateException.class, () -> controller.calculateTariff("PROC-1", false))
                        .getMessage());
        assertEquals("An authenticated ADMINISTRATIVE_STAFF session is required",
                assertThrows(IllegalStateException.class, () -> controller.verifyInsurance("POL-1", "PROC-1"))
                        .getMessage());
        assertEquals("An authenticated ADMINISTRATIVE_STAFF session is required",
                assertThrows(IllegalStateException.class, () -> controller.generateInvoice("CIP-1", "ORD-1", null))
                        .getMessage());
        assertEquals("An authenticated ADMINISTRATIVE_STAFF session is required",
                assertThrows(IllegalStateException.class,
                        () -> controller.recordAdmissionIncident("ADM-1", "Description", "Reporter"))
                        .getMessage());
    }

    private void loginAsAdministrativeStaff() {
        sessionContext.setSession(new AuthSessionDto(
                "tok-adm", "adm.user", List.of(Role.ADMINISTRATIVE_STAFF), LocalDateTime.now().plusHours(1)));
    }

    private static void assertRequired(String expectedMessage, org.junit.jupiter.api.function.Executable action) {
        assertEquals(expectedMessage, assertThrows(IllegalArgumentException.class, action).getMessage());
    }

    private static final class FakeBillingService implements IBillingService {
        private final BigDecimal tariffResult = new BigDecimal("125.50");
        private InsuranceAuthorizationDto authorizationResult =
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
