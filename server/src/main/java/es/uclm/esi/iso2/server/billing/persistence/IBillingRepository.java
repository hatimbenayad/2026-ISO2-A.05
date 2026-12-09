package es.uclm.esi.iso2.server.billing.persistence;

import es.uclm.esi.iso2.common.billing.AdmissionIncidentDto;
import es.uclm.esi.iso2.common.billing.InsuranceAuthorizationDto;
import es.uclm.esi.iso2.common.billing.InvoiceDto;
import es.uclm.esi.iso2.common.billing.TariffDto;
import es.uclm.esi.iso2.server.billing.domain.InsurancePolicy;
import java.util.List;

/**
 * Storage contract for billing records. Find methods return {@code null} or an empty list for null keys or no matches.
 * There are no delete operations (D-015).
 */
public interface IBillingRepository {
    /** Inserts or replaces the tariff for its procedure code. */
    void saveTariff(TariffDto tariff);

    /** Returns the tariff for the procedure code, or {@code null}. */
    TariffDto findTariffByProcedureCode(String procedureCode);

    /** Returns the matching tariff with the lowest procedure code, or {@code null}. */
    TariffDto findTariffByModality(String modality);

    /** Inserts or replaces the policy for its policy number. */
    void saveInsurancePolicy(InsurancePolicy policy);

    /** Returns the policy for the policy number, or {@code null}. */
    InsurancePolicy findInsurancePolicy(String policyNumber);

    /**
     * Stores an authorization.
     *
     * @throws IllegalArgumentException if its id is already stored
     */
    void saveAuthorization(InsuranceAuthorizationDto authorization);

    /** Returns the authorization with that id, or {@code null}. */
    InsuranceAuthorizationDto findAuthorizationById(String authId);

    /**
     * Stores an invoice.
     *
     * @throws IllegalArgumentException if its id is already stored
     */
    void saveInvoice(InvoiceDto invoice);

    /** Returns the invoice with that id, or {@code null}. */
    InvoiceDto findInvoiceById(String invoiceId);

    /** Returns the invoice for the order number, or {@code null}. */
    InvoiceDto findInvoiceByOrderNumber(String orderNumber);

    /** Returns the patient's invoices sorted by invoice id. */
    List<InvoiceDto> findInvoicesByPatient(String patientCip);

    /**
     * Stores an incident.
     *
     * @throws IllegalArgumentException if its id is already stored
     */
    void saveIncident(AdmissionIncidentDto incident);

    /** Returns the incident with that id, or {@code null}. */
    AdmissionIncidentDto findIncidentById(String incidentId);

    /** Returns the admission's incidents sorted by incident id. */
    List<AdmissionIncidentDto> findIncidentsByAdmission(String admissionId);
}
