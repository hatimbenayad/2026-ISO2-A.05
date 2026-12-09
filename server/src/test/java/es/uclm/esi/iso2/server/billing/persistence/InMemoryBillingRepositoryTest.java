package es.uclm.esi.iso2.server.billing.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.billing.AdmissionIncidentDto;
import es.uclm.esi.iso2.common.billing.InsuranceAuthorizationDto;
import es.uclm.esi.iso2.common.billing.InvoiceDto;
import es.uclm.esi.iso2.common.billing.InvoiceStatus;
import es.uclm.esi.iso2.common.billing.TariffDto;
import es.uclm.esi.iso2.server.billing.domain.InsurancePolicy;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("InMemoryBillingRepository")
class InMemoryBillingRepositoryTest {
    private InMemoryBillingRepository repository;

    @BeforeEach
    void setUp() {
        repository = new InMemoryBillingRepository();
    }

    private static TariffDto tariff(String code, String modality) {
        return new TariffDto(code, modality, new BigDecimal("125.00"), new BigDecimal("1.5"));
    }

    private static InsurancePolicy policy(String number, String insurer) {
        return new InsurancePolicy(number, insurer, new BigDecimal("80"), true);
    }

    private static InsuranceAuthorizationDto authorization(String id, String policyNumber) {
        return new InsuranceAuthorizationDto(
                id, policyNumber, "Health Cover", true, new BigDecimal("80"), "APP-" + id);
    }

    private static InvoiceDto invoice(String id, String patientCip, String orderNumber) {
        return new InvoiceDto(
                id, patientCip, orderNumber, new BigDecimal("125.00"), InvoiceStatus.DRAFT,
                LocalDateTime.of(2026, 12, 1, 10, 0), null);
    }

    private static AdmissionIncidentDto incident(String id, String admissionId) {
        return new AdmissionIncidentDto(
                id, admissionId, "Incident description", LocalDateTime.of(2026, 12, 1, 10, 0), "STAFF-1");
    }

    @Test
    @DisplayName("It starts empty and find methods handle missing or null keys")
    void startsEmptyAndFindMethodsHandleMissingKeys() {
        assertNull(repository.findTariffByProcedureCode("PROC-1"));
        assertNull(repository.findTariffByProcedureCode(null));
        assertNull(repository.findTariffByModality("MRI"));
        assertNull(repository.findTariffByModality(null));
        assertNull(repository.findInsurancePolicy("POL-1"));
        assertNull(repository.findInsurancePolicy(null));
        assertNull(repository.findAuthorizationById("AUTH-1"));
        assertNull(repository.findAuthorizationById(null));
        assertNull(repository.findInvoiceById("INV-1"));
        assertNull(repository.findInvoiceById(null));
        assertNull(repository.findInvoiceByOrderNumber("ORD-1"));
        assertNull(repository.findInvoiceByOrderNumber(null));
        assertTrue(repository.findInvoicesByPatient("PAT-1").isEmpty());
        assertTrue(repository.findInvoicesByPatient(null).isEmpty());
        assertNull(repository.findIncidentById("INC-1"));
        assertNull(repository.findIncidentById(null));
        assertTrue(repository.findIncidentsByAdmission("ADM-1").isEmpty());
        assertTrue(repository.findIncidentsByAdmission(null).isEmpty());
    }

    @Test
    @DisplayName("Null records cannot be saved")
    void rejectsNullRecords() {
        assertThrows(NullPointerException.class, () -> repository.saveTariff(null));
        assertThrows(NullPointerException.class, () -> repository.saveInsurancePolicy(null));
        assertThrows(NullPointerException.class, () -> repository.saveAuthorization(null));
        assertThrows(NullPointerException.class, () -> repository.saveInvoice(null));
        assertThrows(NullPointerException.class, () -> repository.saveIncident(null));
    }

    @Test
    @DisplayName("Tariffs can be found by code or modality and replaced by code")
    void savesAndFindsTariffs() {
        TariffDto original = tariff("PROC-3", "MRI");
        TariffDto lowest = tariff("PROC-1", "MRI");
        TariffDto other = tariff("PROC-2", "CT");
        repository.saveTariff(original);
        repository.saveTariff(other);
        repository.saveTariff(lowest);

        TariffDto replacement = tariff("PROC-3", "CT");
        repository.saveTariff(replacement);

        assertSame(replacement, repository.findTariffByProcedureCode("PROC-3"));
        assertSame(lowest, repository.findTariffByModality("MRI"));
        assertSame(other, repository.findTariffByModality("CT"));
        assertNull(repository.findTariffByProcedureCode("PROC-9"));
        assertNull(repository.findTariffByModality("XRAY"));
    }

    @Test
    @DisplayName("Insurance policies can be found and replaced by policy number")
    void savesAndFindsInsurancePolicies() {
        InsurancePolicy original = policy("POL-1", "First Insurer");
        repository.saveInsurancePolicy(original);
        InsurancePolicy replacement = policy("POL-1", "Replacement Insurer");
        repository.saveInsurancePolicy(replacement);

        assertSame(replacement, repository.findInsurancePolicy("POL-1"));
        assertNull(repository.findInsurancePolicy("POL-2"));
    }

    @Test
    @DisplayName("Duplicate authorization ids are rejected and the original remains stored")
    void savesAndFindsAuthorizations() {
        InsuranceAuthorizationDto original = authorization("AUTH-1", "POL-1");
        repository.saveAuthorization(original);

        assertThrows(IllegalArgumentException.class,
                () -> repository.saveAuthorization(authorization("AUTH-1", "POL-2")));
        assertSame(original, repository.findAuthorizationById("AUTH-1"));
        assertNull(repository.findAuthorizationById("AUTH-2"));
    }

    @Test
    @DisplayName("Duplicate invoice ids are rejected and invoices can be looked up and sorted")
    void savesAndFindsInvoices() {
        InvoiceDto third = invoice("INV-3", "PAT-1", "ORD-3");
        InvoiceDto first = invoice("INV-1", "PAT-1", "ORD-1");
        InvoiceDto second = invoice("INV-2", "PAT-2", "ORD-2");
        repository.saveInvoice(third);
        repository.saveInvoice(second);
        repository.saveInvoice(first);

        assertThrows(IllegalArgumentException.class,
                () -> repository.saveInvoice(invoice("INV-1", "PAT-2", "ORD-9")));
        assertSame(first, repository.findInvoiceById("INV-1"));
        assertSame(second, repository.findInvoiceByOrderNumber("ORD-2"));
        assertNull(repository.findInvoiceById("INV-9"));
        assertNull(repository.findInvoiceByOrderNumber("ORD-9"));
        assertEquals(List.of("INV-1", "INV-3"), repository.findInvoicesByPatient("PAT-1")
                .stream().map(InvoiceDto::invoiceId).toList());
        assertEquals(List.of("INV-2"), repository.findInvoicesByPatient("PAT-2")
                .stream().map(InvoiceDto::invoiceId).toList());
    }

    @Test
    @DisplayName("Duplicate incident ids are rejected and incidents can be found sorted by admission")
    void savesAndFindsIncidents() {
        AdmissionIncidentDto third = incident("INC-3", "ADM-1");
        AdmissionIncidentDto first = incident("INC-1", "ADM-1");
        AdmissionIncidentDto second = incident("INC-2", "ADM-2");
        repository.saveIncident(third);
        repository.saveIncident(second);
        repository.saveIncident(first);

        assertThrows(IllegalArgumentException.class,
                () -> repository.saveIncident(incident("INC-1", "ADM-2")));
        assertSame(first, repository.findIncidentById("INC-1"));
        assertNull(repository.findIncidentById("INC-9"));
        assertEquals(List.of("INC-1", "INC-3"), repository.findIncidentsByAdmission("ADM-1")
                .stream().map(AdmissionIncidentDto::incidentId).toList());
        assertEquals(List.of("INC-2"), repository.findIncidentsByAdmission("ADM-2")
                .stream().map(AdmissionIncidentDto::incidentId).toList());
    }
}
