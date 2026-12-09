package es.uclm.esi.iso2.server.billing.blackbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.billing.AdmissionIncidentDto;
import es.uclm.esi.iso2.common.billing.IBillingService;
import es.uclm.esi.iso2.common.billing.InsuranceAuthorizationDto;
import es.uclm.esi.iso2.common.billing.InvoiceDto;
import es.uclm.esi.iso2.common.billing.InvoiceStatus;
import es.uclm.esi.iso2.common.billing.TariffDto;
import es.uclm.esi.iso2.common.orders.domain.ExaminationOrder;
import es.uclm.esi.iso2.common.orders.domain.OrderStatus;
import es.uclm.esi.iso2.common.orders.domain.Priority;
import es.uclm.esi.iso2.server.billing.domain.InsurancePolicy;
import es.uclm.esi.iso2.server.billing.persistence.InMemoryBillingRepository;
import es.uclm.esi.iso2.server.billing.service.BillingService;
import es.uclm.esi.iso2.server.orders.persistence.InMemoryOrderRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("IT3 Black-Box EP/BVA & Error Guessing Suite for Billing (CU24–CU26)")
class BillingBlackBoxTest {

    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-12-07T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 7, 10, 0);

    private InMemoryBillingRepository billingRepository;
    private InMemoryOrderRepository orderRepository;
    private IBillingService billingService;

    @BeforeEach
    void setUp() {
        billingRepository = new InMemoryBillingRepository();
        orderRepository = new InMemoryOrderRepository();
        billingService = new BillingService(billingRepository, orderRepository, FIXED_CLOCK);

        billingRepository.saveTariff(
                new TariffDto("CT-001", "CT", new BigDecimal("100.00"), new BigDecimal("1.50")));
        billingRepository.saveTariff(
                new TariffDto("MRI-001", "MRI", new BigDecimal("33.335"), new BigDecimal("1.25")));
        billingRepository.saveTariff(
                new TariffDto("US-001", "ULTRASOUND", new BigDecimal("0.00"), new BigDecimal("2.00")));

        billingRepository.saveInsurancePolicy(
                new InsurancePolicy("POL-FULL", "Full Cover", new BigDecimal("100"), true));
        billingRepository.saveInsurancePolicy(
                new InsurancePolicy("POL-80", "Eighty Percent Cover", new BigDecimal("80"), true));
        billingRepository.saveInsurancePolicy(
                new InsurancePolicy("POL-ZERO", "Zero Cover", new BigDecimal("0"), true));
        billingRepository.saveInsurancePolicy(
                new InsurancePolicy("POL-INACTIVE", "Inactive Cover", new BigDecimal("50"), false));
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

    @Nested
    @DisplayName("Tariff Calculation (EP-TAR, BVA-TAR)")
    class TariffCalculation {

        @Test
        @DisplayName("EP-TAR-01: Known procedure with routine priority returns its base tariff")
        void calculatesRoutineTariff() {
            assertEquals(new BigDecimal("100.00"), billingService.calculateTariff("CT-001", false));
        }

        @Test
        @DisplayName("EP-TAR-02: Known procedure with urgent priority applies the urgent multiplier")
        void calculatesUrgentTariff() {
            assertEquals(new BigDecimal("150.00"), billingService.calculateTariff("CT-001", true));
        }

        @Test
        @DisplayName("EP-TAR-03: Unknown procedure code throws NoSuchElementException")
        void rejectsUnknownProcedureCode() {
            assertThrows(NoSuchElementException.class, () -> billingService.calculateTariff("XX-999", false));
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {" "})
        @DisplayName("EP-TAR-04: Null, empty, or blank procedure code throws IllegalArgumentException")
        void rejectsMissingProcedureCode(String procedureCode) {
            assertThrows(IllegalArgumentException.class, () -> billingService.calculateTariff(procedureCode, false));
        }

        @Test
        @DisplayName("BVA-TAR-01: Half-cent tariff boundaries round half up for routine and urgent prices")
        void roundsHalfCentBoundaries() {
            assertEquals(new BigDecimal("33.34"), billingService.calculateTariff("MRI-001", false));
            assertEquals(new BigDecimal("41.67"), billingService.calculateTariff("MRI-001", true));
        }

        @Test
        @DisplayName("BVA-TAR-02: Zero base rate remains zero for routine and urgent prices")
        void zeroBaseRateRemainsZero() {
            assertEquals(new BigDecimal("0.00"), billingService.calculateTariff("US-001", false));
            assertEquals(new BigDecimal("0.00"), billingService.calculateTariff("US-001", true));
        }
    }

    @Nested
    @DisplayName("Insurance Authorization (EP-INS)")
    class InsuranceAuthorization {

        @Test
        @DisplayName("EP-INS-01: Active registered policy is approved and its authorization is stored")
        void approvesActivePolicy() {
            InsuranceAuthorizationDto authorization = billingService.verifyInsurance("POL-80", "CT-001");

            assertTrue(authorization.isApproved());
            assertEquals("POL-80", authorization.policyNumber());
            assertEquals("Eighty Percent Cover", authorization.insurerName());
            assertEquals(new BigDecimal("80"), authorization.coveragePercentage());
            assertTrue(authorization.authId().matches("AUTH-\\d{4}"));
            assertTrue(authorization.approvalCode().matches("APR-\\d{4}"));
            assertEquals("APR-" + authorization.authId().substring("AUTH-".length()),
                    authorization.approvalCode());
            assertEquals(authorization, billingRepository.findAuthorizationById(authorization.authId()));
        }

        @Test
        @DisplayName("EP-INS-02: Inactive registered policy is declined with zero coverage")
        void declinesInactivePolicy() {
            InsuranceAuthorizationDto authorization = billingService.verifyInsurance("POL-INACTIVE", "CT-001");

            assertFalse(authorization.isApproved());
            assertEquals("POL-INACTIVE", authorization.policyNumber());
            assertEquals("Inactive Cover", authorization.insurerName());
            assertEquals(new BigDecimal("0"), authorization.coveragePercentage());
            assertNull(authorization.approvalCode());
        }

        @Test
        @DisplayName("EP-INS-03: Unregistered policy is declined and reports UNKNOWN insurer")
        void declinesUnregisteredPolicy() {
            InsuranceAuthorizationDto authorization = billingService.verifyInsurance("POL-NONE", "CT-001");

            assertFalse(authorization.isApproved());
            assertEquals("UNKNOWN", authorization.insurerName());
            assertEquals(new BigDecimal("0"), authorization.coveragePercentage());
        }

        @Test
        @DisplayName("EP-INS-04: Procedure without a tariff throws NoSuchElementException")
        void rejectsProcedureWithoutTariff() {
            assertThrows(NoSuchElementException.class,
                    () -> billingService.verifyInsurance("POL-80", "XX-999"));
        }

        @Test
        @DisplayName("EP-INS-05: Null or blank policy number or procedure code throws IllegalArgumentException")
        void rejectsMissingPolicyOrProcedure() {
            assertThrows(IllegalArgumentException.class, () -> billingService.verifyInsurance(null, "CT-001"));
            assertThrows(IllegalArgumentException.class, () -> billingService.verifyInsurance(" ", "CT-001"));
            assertThrows(IllegalArgumentException.class, () -> billingService.verifyInsurance("POL-80", null));
            assertThrows(IllegalArgumentException.class, () -> billingService.verifyInsurance("POL-80", " "));
        }
    }

    @Nested
    @DisplayName("Invoice Generation (EP-INV, BVA-INV)")
    class InvoiceGeneration {

        @Test
        @DisplayName("EP-INV-01: Performed routine self-pay order generates a stored issued invoice")
        void invoicesPerformedRoutineOrderAsSelfPay() {
            saveOrder("ORD-1", "CT", Priority.ROUTINE, OrderStatus.PERFORMED);

            InvoiceDto invoice = billingService.generateInvoice("PAT-1", "ORD-1", null);

            assertEquals(new BigDecimal("100.00"), invoice.totalAmount());
            assertEquals(InvoiceStatus.ISSUED, invoice.status());
            assertEquals(FIXED_TIME, invoice.issueDate());
            assertNull(invoice.insurancePolicyNumber());
            assertEquals(invoice, billingRepository.findInvoiceByOrderNumber("ORD-1"));
        }

        @Test
        @DisplayName("EP-INV-02: Reported order can be invoiced")
        void invoicesReportedOrder() {
            saveOrder("ORD-2", "CT", Priority.ROUTINE, OrderStatus.REPORTED);

            InvoiceDto invoice = billingService.generateInvoice("PAT-1", "ORD-2", null);

            assertEquals("ORD-2", invoice.orderNumber());
            assertEquals(InvoiceStatus.ISSUED, invoice.status());
        }

        @Test
        @DisplayName("EP-INV-03: Ordered, scheduled, or cancelled order cannot be invoiced")
        void rejectsNonBillableStatuses() {
            saveOrder("ORD-ORDERED", "CT", Priority.ROUTINE, OrderStatus.ORDERED);
            saveOrder("ORD-SCHEDULED", "CT", Priority.ROUTINE, OrderStatus.SCHEDULED);
            saveOrder("ORD-CANCELLED", "CT", Priority.ROUTINE, OrderStatus.CANCELLED);

            assertThrows(IllegalStateException.class,
                    () -> billingService.generateInvoice("PAT-1", "ORD-ORDERED", null));
            assertThrows(IllegalStateException.class,
                    () -> billingService.generateInvoice("PAT-1", "ORD-SCHEDULED", null));
            assertThrows(IllegalStateException.class,
                    () -> billingService.generateInvoice("PAT-1", "ORD-CANCELLED", null));
        }

        @Test
        @DisplayName("EP-INV-04: Unknown order or modality without a tariff throws NoSuchElementException")
        void rejectsUnknownOrderAndUntariffedModality() {
            assertThrows(NoSuchElementException.class,
                    () -> billingService.generateInvoice("PAT-1", "ORD-999", null));

            saveOrder("ORD-XRAY", "XRAY", Priority.ROUTINE, OrderStatus.PERFORMED);
            assertThrows(NoSuchElementException.class,
                    () -> billingService.generateInvoice("PAT-1", "ORD-XRAY", null));
        }

        @Test
        @DisplayName("EP-INV-05: Urgent self-pay order uses the urgent tariff")
        void invoicesUrgentOrderAtUrgentTariff() {
            saveOrder("ORD-U", "CT", Priority.URGENT, OrderStatus.PERFORMED);

            InvoiceDto invoice = billingService.generateInvoice("PAT-1", "ORD-U", null);

            assertEquals(new BigDecimal("150.00"), invoice.totalAmount());
        }

        @Test
        @DisplayName("EP-INV-06: An order cannot be invoiced more than once")
        void rejectsSecondInvoiceForOrder() {
            saveOrder("ORD-1", "CT", Priority.ROUTINE, OrderStatus.PERFORMED);
            billingService.generateInvoice("PAT-1", "ORD-1", null);

            assertThrows(IllegalStateException.class,
                    () -> billingService.generateInvoice("PAT-1", "ORD-1", null));
        }

        @Test
        @DisplayName("EP-INV-07: Non-approved insurance policy rejects invoice without storing it")
        void rejectsInvoiceWithNonApprovedPolicy() {
            saveOrder("ORD-1", "CT", Priority.ROUTINE, OrderStatus.PERFORMED);

            assertThrows(IllegalStateException.class,
                    () -> billingService.generateInvoice("PAT-1", "ORD-1", "POL-INACTIVE"));
            assertNull(billingRepository.findInvoiceByOrderNumber("ORD-1"));
            assertThrows(IllegalStateException.class,
                    () -> billingService.generateInvoice("PAT-1", "ORD-1", "POL-NONE"));
            assertNull(billingRepository.findInvoiceByOrderNumber("ORD-1"));
        }

        @Test
        @DisplayName("EP-INV-08: Null or blank patient CIP or order number throws IllegalArgumentException")
        void rejectsMissingPatientOrOrderNumber() {
            saveOrder("ORD-1", "CT", Priority.ROUTINE, OrderStatus.PERFORMED);

            assertThrows(IllegalArgumentException.class,
                    () -> billingService.generateInvoice(null, "ORD-1", null));
            assertThrows(IllegalArgumentException.class,
                    () -> billingService.generateInvoice(" ", "ORD-1", null));
            assertThrows(IllegalArgumentException.class,
                    () -> billingService.generateInvoice("PAT-1", null, null));
            assertThrows(IllegalArgumentException.class,
                    () -> billingService.generateInvoice("PAT-1", " ", null));
        }

        @Test
        @DisplayName("BVA-INV-01: Zero percent coverage leaves the full routine tariff payable")
        void zeroCoverageLeavesFullAmount() {
            saveOrder("ORD-ZERO", "CT", Priority.ROUTINE, OrderStatus.PERFORMED);

            InvoiceDto invoice = billingService.generateInvoice("PAT-1", "ORD-ZERO", "POL-ZERO");

            assertEquals(new BigDecimal("100.00"), invoice.totalAmount());
        }

        @Test
        @DisplayName("BVA-INV-02: One hundred percent coverage leaves no amount payable")
        void fullCoverageLeavesZeroAmount() {
            saveOrder("ORD-FULL", "CT", Priority.ROUTINE, OrderStatus.PERFORMED);

            InvoiceDto invoice = billingService.generateInvoice("PAT-1", "ORD-FULL", "POL-FULL");

            assertEquals(new BigDecimal("0.00"), invoice.totalAmount());
        }

        @Test
        @DisplayName("BVA-INV-03: Eighty percent coverage is deducted for routine and urgent orders")
        void deductsIntermediateCoverage() {
            saveOrder("ORD-ROUTINE", "CT", Priority.ROUTINE, OrderStatus.PERFORMED);
            saveOrder("ORD-URGENT", "CT", Priority.URGENT, OrderStatus.PERFORMED);

            InvoiceDto routine = billingService.generateInvoice("PAT-1", "ORD-ROUTINE", "POL-80");
            InvoiceDto urgent = billingService.generateInvoice("PAT-1", "ORD-URGENT", "POL-80");

            assertEquals(new BigDecimal("20.00"), routine.totalAmount());
            assertEquals(new BigDecimal("30.00"), urgent.totalAmount());
        }
    }

    @Nested
    @DisplayName("Admission Incidents (EP-ADI)")
    class AdmissionIncidents {

        @Test
        @DisplayName("EP-ADI-01: Valid admission incident receives an id, fixed timestamp, and is stored")
        void recordsAdmissionIncident() {
            AdmissionIncidentDto incident =
                    billingService.recordAdmissionIncident("ADM-1", "Delay in admission", "STAFF-1");

            assertEquals("ADM-INC-0001", incident.incidentId());
            assertEquals("ADM-1", incident.admissionId());
            assertEquals("Delay in admission", incident.description());
            assertEquals(FIXED_TIME, incident.recordedAt());
            assertEquals("STAFF-1", incident.reportedBy());
            assertEquals(incident, billingRepository.findIncidentById("ADM-INC-0001"));
        }

        @Test
        @DisplayName("EP-ADI-02: Null or blank admission id, description, or reporter throws IllegalArgumentException")
        void rejectsMissingIncidentFields() {
            assertThrows(IllegalArgumentException.class,
                    () -> billingService.recordAdmissionIncident(null, "Incident", "STAFF-1"));
            assertThrows(IllegalArgumentException.class,
                    () -> billingService.recordAdmissionIncident(" ", "Incident", "STAFF-1"));
            assertThrows(IllegalArgumentException.class,
                    () -> billingService.recordAdmissionIncident("ADM-1", null, "STAFF-1"));
            assertThrows(IllegalArgumentException.class,
                    () -> billingService.recordAdmissionIncident("ADM-1", " ", "STAFF-1"));
            assertThrows(IllegalArgumentException.class,
                    () -> billingService.recordAdmissionIncident("ADM-1", "Incident", null));
            assertThrows(IllegalArgumentException.class,
                    () -> billingService.recordAdmissionIncident("ADM-1", "Incident", " "));
        }
    }

    @Nested
    @DisplayName("Error Guessing (EG-BIL)")
    class ErrorGuessing {

        @Test
        @DisplayName("EG-BIL-01: Whitespace padding around procedure, order, and admission ids is trimmed")
        void trimsPaddedInputs() {
            saveOrder("ORD-1", "CT", Priority.ROUTINE, OrderStatus.PERFORMED);

            assertEquals(new BigDecimal("100.00"), billingService.calculateTariff(" CT-001 ", false));
            InvoiceDto invoice = billingService.generateInvoice("PAT-1", " ORD-1 ", null);
            AdmissionIncidentDto incident =
                    billingService.recordAdmissionIncident(" ADM-1 ", "Delay in admission", "STAFF-1");

            assertEquals("ORD-1", invoice.orderNumber());
            assertEquals("ADM-1", incident.admissionId());
        }

        @Test
        @DisplayName("EG-BIL-02: Lowercase procedure code is not treated as a known tariff")
        void procedureCodesAreCaseSensitive() {
            assertThrows(NoSuchElementException.class, () -> billingService.calculateTariff("ct-001", false));
        }

        @Test
        @DisplayName("EG-BIL-03: Blank policy number is treated as self-pay")
        void blankPolicyUsesSelfPay() {
            saveOrder("ORD-1", "CT", Priority.ROUTINE, OrderStatus.PERFORMED);

            InvoiceDto invoice = billingService.generateInvoice("PAT-1", "ORD-1", "  ");

            assertEquals(new BigDecimal("100.00"), invoice.totalAmount());
            assertNull(invoice.insurancePolicyNumber());
        }

        @Test
        @DisplayName("EG-BIL-04: Failed insured invoice does not block a self-pay retry")
        void failedInvoiceCanBeRetriedAsSelfPay() {
            saveOrder("ORD-1", "CT", Priority.ROUTINE, OrderStatus.PERFORMED);

            assertThrows(IllegalStateException.class,
                    () -> billingService.generateInvoice("PAT-1", "ORD-1", "POL-INACTIVE"));
            assertNull(billingRepository.findInvoiceByOrderNumber("ORD-1"));

            InvoiceDto retry = billingService.generateInvoice("PAT-1", "ORD-1", null);

            assertEquals(new BigDecimal("100.00"), retry.totalAmount());
            assertEquals(retry, billingRepository.findInvoiceByOrderNumber("ORD-1"));
        }

        @Test
        @DisplayName("EG-BIL-05: Multiple admission incidents receive distinct ids and are retained")
        void retainsMultipleIncidents() {
            AdmissionIncidentDto first =
                    billingService.recordAdmissionIncident("ADM-1", "Delay in admission", "STAFF-1");
            AdmissionIncidentDto second =
                    billingService.recordAdmissionIncident("ADM-1", "Missing documentation", "STAFF-2");

            assertNotEquals(first.incidentId(), second.incidentId());
            assertEquals(2, billingRepository.findIncidentsByAdmission("ADM-1").size());
            assertEquals(first, billingRepository.findIncidentById(first.incidentId()));
            assertEquals(second, billingRepository.findIncidentById(second.incidentId()));
        }
    }
}
