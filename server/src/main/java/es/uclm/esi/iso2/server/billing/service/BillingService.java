package es.uclm.esi.iso2.server.billing.service;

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
import es.uclm.esi.iso2.server.billing.persistence.IBillingRepository;
import es.uclm.esi.iso2.server.orders.persistence.IOrderRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

/** Billing service for tariffs, insurance authorizations, invoices, and admission incidents. */
public final class BillingService implements IBillingService {
    private final IBillingRepository billingRepository;
    private final IOrderRepository orderRepository;
    private final Clock clock;

    private final AtomicInteger invoiceSequence = new AtomicInteger();
    private final AtomicInteger authorizationSequence = new AtomicInteger();
    private final AtomicInteger incidentSequence = new AtomicInteger();

    public BillingService(IBillingRepository billingRepository, IOrderRepository orderRepository, Clock clock) {
        this.billingRepository = Objects.requireNonNull(billingRepository, "billingRepository");
        this.orderRepository = Objects.requireNonNull(orderRepository, "orderRepository");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public BigDecimal calculateTariff(String procedureCode, boolean isUrgent) {
        String code = requireText(procedureCode, "Procedure code");
        TariffDto tariff = billingRepository.findTariffByProcedureCode(code);
        if (tariff == null) {
            throw new NoSuchElementException("Tariff not found: " + code);
        }
        return price(tariff, isUrgent);
    }

    @Override
    public InsuranceAuthorizationDto verifyInsurance(String policyNumber, String procedureCode) {
        String policyId = requireText(policyNumber, "Policy number");
        String code = requireText(procedureCode, "Procedure code");
        if (billingRepository.findTariffByProcedureCode(code) == null) {
            throw new NoSuchElementException("Tariff not found: " + code);
        }

        InsurancePolicy policy = billingRepository.findInsurancePolicy(policyId);
        boolean approved = policy != null && policy.active();
        String insurerName = policy == null ? "UNKNOWN" : policy.insurerName();
        BigDecimal coverage = approved ? policy.coveragePercentage() : new BigDecimal("0");
        String authId = nextAuthorizationId();
        String approvalCode = approved ? "APR-" + authId.substring(authId.lastIndexOf('-') + 1) : null;

        InsuranceAuthorizationDto authorization = new InsuranceAuthorizationDto(
                authId, policyId, insurerName, approved, coverage, approvalCode);
        billingRepository.saveAuthorization(authorization);
        return authorization;
    }

    @Override
    public InvoiceDto generateInvoice(String patientCip, String orderNumber, String policyNumber) {
        String cip = requireText(patientCip, "Patient CIP");
        String orderId = requireText(orderNumber, "Order number");
        String policyId = policyNumber == null || policyNumber.isBlank()
                ? null
                : requireText(policyNumber, "Policy number");

        ExaminationOrder order = orderRepository.findById(orderId);
        if (order == null) {
            throw new NoSuchElementException("Examination order not found: " + orderId);
        }
        if (order.getOrderStatus() != OrderStatus.PERFORMED && order.getOrderStatus() != OrderStatus.REPORTED) {
            throw new IllegalStateException("Only performed or reported orders can be invoiced");
        }
        if (billingRepository.findInvoiceByOrderNumber(orderId) != null) {
            throw new IllegalStateException("Order " + orderId + " is already invoiced");
        }

        String modality = order.getModality();
        TariffDto tariff = billingRepository.findTariffByModality(modality);
        if (tariff == null) {
            throw new NoSuchElementException("No tariff for modality: " + modality);
        }
        BigDecimal gross = price(tariff, order.getPriority() == Priority.URGENT);
        BigDecimal total = gross;
        if (policyId != null) {
            InsuranceAuthorizationDto authorization = verifyInsurance(policyId, tariff.procedureCode());
            if (!authorization.isApproved()) {
                throw new IllegalStateException("Insurance policy " + policyId + " is not approved");
            }
            BigDecimal uncoveredPercentage = new BigDecimal("100").subtract(authorization.coveragePercentage());
            total = gross.multiply(uncoveredPercentage)
                    .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
        }

        InvoiceDto invoice = new InvoiceDto(
                nextInvoiceId(), cip, orderId, total, InvoiceStatus.ISSUED, LocalDateTime.now(clock), policyId);
        billingRepository.saveInvoice(invoice);
        return invoice;
    }

    /**
     * Records an admission incident. The admission is not looked up because the admissions service (#145) is not
     * merged yet.
     */
    @Override
    public AdmissionIncidentDto recordAdmissionIncident(String admissionId, String description, String reportedBy) {
        String admission = requireText(admissionId, "Admission ID");
        String details = requireText(description, "Description");
        String reporter = requireText(reportedBy, "Reported by");

        AdmissionIncidentDto incident = new AdmissionIncidentDto(
                nextIncidentId(), admission, details, LocalDateTime.now(clock), reporter);
        billingRepository.saveIncident(incident);
        return incident;
    }

    private static BigDecimal price(TariffDto tariff, boolean urgent) {
        BigDecimal amount = tariff.baseRate();
        if (urgent) {
            amount = amount.multiply(tariff.urgentMultiplier());
        }
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    private static String requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be null or blank");
        }
        return value.trim();
    }

    private String nextInvoiceId() {
        String id;
        do {
            id = String.format("%s-%04d", "INV", invoiceSequence.incrementAndGet());
        } while (billingRepository.findInvoiceById(id) != null);
        return id;
    }

    private String nextAuthorizationId() {
        String id;
        do {
            id = String.format("%s-%04d", "AUTH", authorizationSequence.incrementAndGet());
        } while (billingRepository.findAuthorizationById(id) != null);
        return id;
    }

    private String nextIncidentId() {
        String id;
        do {
            id = String.format("%s-%04d", "ADM-INC", incidentSequence.incrementAndGet());
        } while (billingRepository.findIncidentById(id) != null);
        return id;
    }
}
