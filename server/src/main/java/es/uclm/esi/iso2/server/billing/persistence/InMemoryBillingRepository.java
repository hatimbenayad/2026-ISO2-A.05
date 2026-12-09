package es.uclm.esi.iso2.server.billing.persistence;

import es.uclm.esi.iso2.common.billing.AdmissionIncidentDto;
import es.uclm.esi.iso2.common.billing.InsuranceAuthorizationDto;
import es.uclm.esi.iso2.common.billing.InvoiceDto;
import es.uclm.esi.iso2.common.billing.TariffDto;
import es.uclm.esi.iso2.server.billing.domain.InsurancePolicy;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps billing records in memory until the team chooses the database (D-030): no SQL and no JPA, only thread-safe maps.
 * It starts empty. Records are preserved; there are no delete operations (D-015).
 */
public class InMemoryBillingRepository implements IBillingRepository {
    private final ConcurrentHashMap<String, TariffDto> tariffs = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, InsurancePolicy> policies = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, InsuranceAuthorizationDto> authorizations = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, InvoiceDto> invoices = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AdmissionIncidentDto> incidents = new ConcurrentHashMap<>();

    @Override
    public void saveTariff(TariffDto tariff) {
        Objects.requireNonNull(tariff, "tariff");
        tariffs.put(tariff.procedureCode(), tariff);
    }

    @Override
    public TariffDto findTariffByProcedureCode(String procedureCode) {
        return procedureCode == null ? null : tariffs.get(procedureCode);
    }

    @Override
    public TariffDto findTariffByModality(String modality) {
        if (modality == null) {
            return null;
        }
        return tariffs.values().stream()
                .filter(tariff -> modality.equals(tariff.modality()))
                .min(Comparator.comparing(TariffDto::procedureCode))
                .orElse(null);
    }

    @Override
    public void saveInsurancePolicy(InsurancePolicy policy) {
        Objects.requireNonNull(policy, "policy");
        policies.put(policy.policyNumber(), policy);
    }

    @Override
    public InsurancePolicy findInsurancePolicy(String policyNumber) {
        return policyNumber == null ? null : policies.get(policyNumber);
    }

    @Override
    public void saveAuthorization(InsuranceAuthorizationDto authorization) {
        Objects.requireNonNull(authorization, "authorization");
        String authId = authorization.authId();
        if (authorizations.putIfAbsent(authId, authorization) != null) {
            throw new IllegalArgumentException("The authorization " + authId + " is already stored");
        }
    }

    @Override
    public InsuranceAuthorizationDto findAuthorizationById(String authId) {
        return authId == null ? null : authorizations.get(authId);
    }

    @Override
    public void saveInvoice(InvoiceDto invoice) {
        Objects.requireNonNull(invoice, "invoice");
        String invoiceId = invoice.invoiceId();
        if (invoices.putIfAbsent(invoiceId, invoice) != null) {
            throw new IllegalArgumentException("The invoice " + invoiceId + " is already stored");
        }
    }

    @Override
    public InvoiceDto findInvoiceById(String invoiceId) {
        return invoiceId == null ? null : invoices.get(invoiceId);
    }

    @Override
    public InvoiceDto findInvoiceByOrderNumber(String orderNumber) {
        if (orderNumber == null) {
            return null;
        }
        return invoices.values().stream()
                .filter(invoice -> orderNumber.equals(invoice.orderNumber()))
                .findFirst()
                .orElse(null);
    }

    @Override
    public List<InvoiceDto> findInvoicesByPatient(String patientCip) {
        if (patientCip == null) {
            return List.of();
        }
        return invoices.values().stream()
                .filter(invoice -> patientCip.equals(invoice.patientCip()))
                .sorted(Comparator.comparing(InvoiceDto::invoiceId))
                .toList();
    }

    @Override
    public void saveIncident(AdmissionIncidentDto incident) {
        Objects.requireNonNull(incident, "incident");
        String incidentId = incident.incidentId();
        if (incidents.putIfAbsent(incidentId, incident) != null) {
            throw new IllegalArgumentException("The incident " + incidentId + " is already stored");
        }
    }

    @Override
    public AdmissionIncidentDto findIncidentById(String incidentId) {
        return incidentId == null ? null : incidents.get(incidentId);
    }

    @Override
    public List<AdmissionIncidentDto> findIncidentsByAdmission(String admissionId) {
        if (admissionId == null) {
            return List.of();
        }
        return incidents.values().stream()
                .filter(incident -> admissionId.equals(incident.admissionId()))
                .sorted(Comparator.comparing(AdmissionIncidentDto::incidentId))
                .toList();
    }
}
