package es.uclm.esi.iso2.server.billing.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.billing.AdmissionIncidentDto;
import es.uclm.esi.iso2.common.billing.InsuranceAuthorizationDto;
import es.uclm.esi.iso2.common.billing.InvoiceDto;
import es.uclm.esi.iso2.common.billing.InvoiceStatus;
import es.uclm.esi.iso2.common.billing.TariffDto;
import es.uclm.esi.iso2.common.orders.domain.ExaminationOrder;
import es.uclm.esi.iso2.common.orders.domain.OrderStatus;
import es.uclm.esi.iso2.common.orders.domain.Priority;
import es.uclm.esi.iso2.server.billing.domain.InsurancePolicy;
import es.uclm.esi.iso2.server.billing.persistence.InMemoryBillingRepository;
import es.uclm.esi.iso2.server.orders.persistence.InMemoryOrderRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("BillingService")
class BillingServiceTest {
    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-12-07T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 7, 10, 0);

    private InMemoryBillingRepository billingRepository;
    private InMemoryOrderRepository orderRepository;
    private BillingService service;

    @BeforeEach
    void setUp() {
        billingRepository = new InMemoryBillingRepository();
        orderRepository = new InMemoryOrderRepository();
        service = new BillingService(billingRepository, orderRepository, FIXED_CLOCK);

        billingRepository.saveTariff(
                new TariffDto("CT-001", "CT", new BigDecimal("100.00"), new BigDecimal("1.50")));
        billingRepository.saveTariff(
                new TariffDto("MRI-001", "MRI", new BigDecimal("33.335"), new BigDecimal("1.25")));
        billingRepository.saveInsurancePolicy(
                new InsurancePolicy("POL-ACTIVE", "Health Cover", new BigDecimal("80"), true));
        billingRepository.saveInsurancePolicy(
                new InsurancePolicy("POL-PARTIAL", "Partial Cover", new BigDecimal("33.33"), true));
        billingRepository.saveInsurancePolicy(
                new InsurancePolicy("POL-INACTIVE", "Old Cover", new BigDecimal("50"), false));
    }

    private ExaminationOrder saveOrder(String orderId, String modality, Priority priority, OrderStatus status) {
        ExaminationOrder order =
                new ExaminationOrder(orderId, "PAT-1", "DOC-1", modality, "Indication", priority);
        if (status == OrderStatus.CANCELLED) {
            order.cancel(FIXED_TIME);
        } else {
            order.setOrderStatus(status);
        }
        orderRepository.save(order);
        return order;
    }

    @Test
    @DisplayName("Constructor requires all dependencies")
    void constructorRejectsNullDependencies() {
        assertThrows(NullPointerException.class,
                () -> new BillingService(null, orderRepository, FIXED_CLOCK));
        assertThrows(NullPointerException.class,
                () -> new BillingService(billingRepository, null, FIXED_CLOCK));
        assertThrows(NullPointerException.class,
                () -> new BillingService(billingRepository, orderRepository, null));
    }

    @Test
    @DisplayName("Tariff prices use the urgency multiplier and round half up to two decimals")
    void calculatesTariffs() {
        assertEquals(new BigDecimal("100.00"), service.calculateTariff("CT-001", false));
        assertEquals(new BigDecimal("150.00"), service.calculateTariff("CT-001", true));
        assertEquals(new BigDecimal("33.34"), service.calculateTariff("MRI-001", false));
        assertEquals(new BigDecimal("41.67"), service.calculateTariff("MRI-001", true));
        assertThrows(NoSuchElementException.class, () -> service.calculateTariff("UNKNOWN", false));
        assertEquals(new BigDecimal("100.00"), service.calculateTariff(" CT-001 ", false));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    @DisplayName("Tariff calculation rejects a missing procedure code")
    void calculateTariffRejectsInvalidCode(String code) {
        assertThrows(IllegalArgumentException.class, () -> service.calculateTariff(code, false));
    }

    @Test
    @DisplayName("Active insurance is approved and its authorization is stored")
    void approvesActiveInsurance() {
        InsuranceAuthorizationDto authorization = service.verifyInsurance("POL-ACTIVE", "CT-001");

        assertEquals("AUTH-0001", authorization.authId());
        assertEquals("POL-ACTIVE", authorization.policyNumber());
        assertEquals("Health Cover", authorization.insurerName());
        assertTrue(authorization.isApproved());
        assertEquals(new BigDecimal("80"), authorization.coveragePercentage());
        assertEquals("APR-0001", authorization.approvalCode());
        assertSame(authorization, billingRepository.findAuthorizationById("AUTH-0001"));
    }

    @Test
    @DisplayName("Inactive and unknown policies are declined")
    void declinesInactiveAndUnknownInsurance() {
        InsuranceAuthorizationDto inactive = service.verifyInsurance("POL-INACTIVE", "CT-001");
        assertFalse(inactive.isApproved());
        assertEquals("Old Cover", inactive.insurerName());
        assertEquals(new BigDecimal("0"), inactive.coveragePercentage());
        assertNull(inactive.approvalCode());

        InsuranceAuthorizationDto unknown = service.verifyInsurance("POL-UNKNOWN", "CT-001");
        assertFalse(unknown.isApproved());
        assertEquals("UNKNOWN", unknown.insurerName());
        assertEquals(new BigDecimal("0"), unknown.coveragePercentage());
        assertNull(unknown.approvalCode());
    }

    @Test
    @DisplayName("Insurance verification requires a tariff")
    void verifyInsuranceRequiresTariff() {
        assertThrows(NoSuchElementException.class, () -> service.verifyInsurance("POL-ACTIVE", "UNKNOWN"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    @DisplayName("Insurance verification rejects a missing policy number")
    void verifyInsuranceRejectsInvalidPolicyNumber(String policyNumber) {
        assertThrows(IllegalArgumentException.class, () -> service.verifyInsurance(policyNumber, "CT-001"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    @DisplayName("Insurance verification rejects a missing procedure code")
    void verifyInsuranceRejectsInvalidProcedureCode(String procedureCode) {
        assertThrows(IllegalArgumentException.class, () -> service.verifyInsurance("POL-ACTIVE", procedureCode));
    }

    @Test
    @DisplayName("Self-pay invoices use the fixed clock, are issued, and are stored")
    void generatesSelfPayInvoices() {
        saveOrder("ORD-NULL-POLICY", "CT", Priority.ROUTINE, OrderStatus.PERFORMED);
        saveOrder("ORD-BLANK-POLICY", "CT", Priority.ROUTINE, OrderStatus.PERFORMED);

        InvoiceDto withoutPolicy = service.generateInvoice("PAT-1", "ORD-NULL-POLICY", null);
        InvoiceDto blankPolicy = service.generateInvoice("PAT-1", "ORD-BLANK-POLICY", "  ");

        assertEquals("INV-0001", withoutPolicy.invoiceId());
        assertEquals(new BigDecimal("100.00"), withoutPolicy.totalAmount());
        assertEquals(InvoiceStatus.ISSUED, withoutPolicy.status());
        assertEquals(FIXED_TIME, withoutPolicy.issueDate());
        assertNull(withoutPolicy.insurancePolicyNumber());
        assertSame(withoutPolicy, billingRepository.findInvoiceById("INV-0001"));

        assertEquals("INV-0002", blankPolicy.invoiceId());
        assertEquals(new BigDecimal("100.00"), blankPolicy.totalAmount());
        assertNull(blankPolicy.insurancePolicyNumber());
        assertSame(blankPolicy, billingRepository.findInvoiceById("INV-0002"));
    }

    @Test
    @DisplayName("Urgent orders use the urgent tariff")
    void urgentOrderUsesUrgentTariff() {
        saveOrder("ORD-URGENT", "CT", Priority.URGENT, OrderStatus.PERFORMED);

        InvoiceDto invoice = service.generateInvoice("PAT-1", "ORD-URGENT", null);

        assertEquals(new BigDecimal("150.00"), invoice.totalAmount());
    }

    @Test
    @DisplayName("Insurance coverage is deducted from the gross tariff")
    void appliesInsuranceCoverage() {
        saveOrder("ORD-ACTIVE", "CT", Priority.ROUTINE, OrderStatus.PERFORMED);
        saveOrder("ORD-PARTIAL", "CT", Priority.ROUTINE, OrderStatus.PERFORMED);

        InvoiceDto covered = service.generateInvoice("PAT-1", "ORD-ACTIVE", "POL-ACTIVE");
        InvoiceDto partial = service.generateInvoice("PAT-1", "ORD-PARTIAL", "POL-PARTIAL");

        assertEquals(new BigDecimal("20.00"), covered.totalAmount());
        assertEquals(new BigDecimal("66.67"), partial.totalAmount());
        assertEquals("POL-ACTIVE", covered.insurancePolicyNumber());
        assertEquals("POL-PARTIAL", partial.insurancePolicyNumber());
    }

    @Test
    @DisplayName("Reported orders can be invoiced")
    void invoicesReportedOrder() {
        saveOrder("ORD-REPORTED", "CT", Priority.ROUTINE, OrderStatus.REPORTED);

        InvoiceDto invoice = service.generateInvoice("PAT-1", "ORD-REPORTED", null);

        assertEquals("ORD-REPORTED", invoice.orderNumber());
        assertEquals(InvoiceStatus.ISSUED, invoice.status());
    }

    @Test
    @DisplayName("Only performed or reported orders can be invoiced")
    void rejectsOrdersInOtherStatuses() {
        saveOrder("ORD-ORDERED", "CT", Priority.ROUTINE, OrderStatus.ORDERED);
        saveOrder("ORD-SCHEDULED", "CT", Priority.ROUTINE, OrderStatus.SCHEDULED);
        saveOrder("ORD-CANCELLED", "CT", Priority.ROUTINE, OrderStatus.CANCELLED);

        assertThrows(IllegalStateException.class,
                () -> service.generateInvoice("PAT-1", "ORD-ORDERED", null));
        assertThrows(IllegalStateException.class,
                () -> service.generateInvoice("PAT-1", "ORD-SCHEDULED", null));
        assertThrows(IllegalStateException.class,
                () -> service.generateInvoice("PAT-1", "ORD-CANCELLED", null));
    }

    @Test
    @DisplayName("Unknown orders and modalities cannot be invoiced")
    void rejectsUnknownOrderAndModality() {
        assertThrows(NoSuchElementException.class, () -> service.generateInvoice("PAT-1", "ORD-UNKNOWN", null));

        saveOrder("ORD-XRAY", "XRAY", Priority.ROUTINE, OrderStatus.PERFORMED);
        assertThrows(NoSuchElementException.class, () -> service.generateInvoice("PAT-1", "ORD-XRAY", null));
    }

    @Test
    @DisplayName("An order cannot be invoiced twice")
    void rejectsSecondInvoiceForOrder() {
        saveOrder("ORD-ONCE", "CT", Priority.ROUTINE, OrderStatus.PERFORMED);
        service.generateInvoice("PAT-1", "ORD-ONCE", null);

        assertThrows(IllegalStateException.class, () -> service.generateInvoice("PAT-1", "ORD-ONCE", null));
    }

    @Test
    @DisplayName("Inactive insurance rejects an invoice without storing it")
    void inactiveInsuranceDoesNotStoreInvoice() {
        saveOrder("ORD-INACTIVE", "CT", Priority.ROUTINE, OrderStatus.PERFORMED);

        assertThrows(IllegalStateException.class,
                () -> service.generateInvoice("PAT-1", "ORD-INACTIVE", "POL-INACTIVE"));
        assertNull(billingRepository.findInvoiceByOrderNumber("ORD-INACTIVE"));
    }

    @Test
    @DisplayName("Invoice ids increase for successive invoices")
    void incrementsInvoiceIds() {
        saveOrder("ORD-1", "CT", Priority.ROUTINE, OrderStatus.PERFORMED);
        saveOrder("ORD-2", "CT", Priority.ROUTINE, OrderStatus.PERFORMED);

        assertEquals("INV-0001", service.generateInvoice("PAT-1", "ORD-1", null).invoiceId());
        assertEquals("INV-0002", service.generateInvoice("PAT-1", "ORD-2", null).invoiceId());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    @DisplayName("Invoice generation rejects a missing patient CIP")
    void generateInvoiceRejectsInvalidPatientCip(String patientCip) {
        saveOrder("ORD-1", "CT", Priority.ROUTINE, OrderStatus.PERFORMED);
        assertThrows(IllegalArgumentException.class, () -> service.generateInvoice(patientCip, "ORD-1", null));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    @DisplayName("Invoice generation rejects a missing order number")
    void generateInvoiceRejectsInvalidOrderNumber(String orderNumber) {
        assertThrows(IllegalArgumentException.class, () -> service.generateInvoice("PAT-1", orderNumber, null));
    }

    @Test
    @DisplayName("Admission incidents are trimmed, timestamped, and stored")
    void recordsAdmissionIncident() {
        AdmissionIncidentDto incident = service.recordAdmissionIncident(" ADM-1 ", "  Equipment issue  ", " STAFF-1 ");

        assertEquals("ADM-INC-0001", incident.incidentId());
        assertEquals("ADM-1", incident.admissionId());
        assertEquals("Equipment issue", incident.description());
        assertEquals("STAFF-1", incident.reportedBy());
        assertEquals(FIXED_TIME, incident.recordedAt());
        assertSame(incident, billingRepository.findIncidentById("ADM-INC-0001"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    @DisplayName("Incident recording rejects a missing admission id")
    void recordIncidentRejectsInvalidAdmissionId(String admissionId) {
        assertThrows(IllegalArgumentException.class,
                () -> service.recordAdmissionIncident(admissionId, "Incident", "STAFF-1"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    @DisplayName("Incident recording rejects a missing description")
    void recordIncidentRejectsInvalidDescription(String description) {
        assertThrows(IllegalArgumentException.class,
                () -> service.recordAdmissionIncident("ADM-1", description, "STAFF-1"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    @DisplayName("Incident recording rejects a missing reporter")
    void recordIncidentRejectsInvalidReporter(String reportedBy) {
        assertThrows(IllegalArgumentException.class,
                () -> service.recordAdmissionIncident("ADM-1", "Incident", reportedBy));
    }

    @Test
    @DisplayName("Generated ids skip ids that are already stored")
    void skipsStoredIds() {
        billingRepository.saveInvoice(new InvoiceDto(
                "INV-0001", "PAT-OTHER", "ORD-OTHER", new BigDecimal("1.00"), InvoiceStatus.ISSUED, FIXED_TIME, null));
        billingRepository.saveAuthorization(new InsuranceAuthorizationDto(
                "AUTH-0001", "POL-ACTIVE", "Health Cover", true, new BigDecimal("80"), "APR-0001"));
        billingRepository.saveIncident(new AdmissionIncidentDto(
                "ADM-INC-0001", "ADM-OTHER", "Incident", FIXED_TIME, "STAFF-OTHER"));
        saveOrder("ORD-1", "CT", Priority.ROUTINE, OrderStatus.PERFORMED);

        assertEquals("INV-0002", service.generateInvoice("PAT-1", "ORD-1", null).invoiceId());
        assertEquals("AUTH-0002", service.verifyInsurance("POL-ACTIVE", "CT-001").authId());
        assertEquals("ADM-INC-0002",
                service.recordAdmissionIncident("ADM-1", "Incident", "STAFF-1").incidentId());
    }
}
