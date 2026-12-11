package es.uclm.esi.iso2.server.audit.service;

import static es.uclm.esi.iso2.server.audit.service.AuditTrailServiceTest.CLOCK;
import static es.uclm.esi.iso2.server.audit.service.AuditTrailServiceTest.NOW;
import static es.uclm.esi.iso2.server.audit.service.AuditTrailServiceTest.assertReason;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.admin.AdapterEndpointConfigDto;
import es.uclm.esi.iso2.common.admin.AuditEntryDto;
import es.uclm.esi.iso2.server.audit.domain.AdapterEndpointConfig;
import es.uclm.esi.iso2.server.audit.domain.ExternalSystem;
import es.uclm.esi.iso2.server.audit.persistence.InMemoryAdapterEndpointRepository;
import es.uclm.esi.iso2.server.audit.persistence.InMemoryAuditRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("AdapterConfigurationService (unit)")
class AdapterConfigurationServiceTest {
    private static final String PACS_URL = "https://pacs.hospital.local/dicom";

    private AuditTrailService trail;
    private AdapterConfigurationService service;

    @BeforeEach
    void setUp() {
        trail = new AuditTrailService(new InMemoryAuditRepository(), CLOCK);
        service = new AdapterConfigurationService(new InMemoryAdapterEndpointRepository(), trail, CLOCK);
    }

    private static AdapterEndpointConfigDto request(String code, String url, int timeout, int retries) {
        return new AdapterEndpointConfigDto(code, url, timeout, retries, true);
    }

    @Test
    @DisplayName("A valid configuration with its timeout and retries is saved and audited")
    void saves() throws AuditException {
        AdapterEndpointConfig saved = service.configureEndpoint("admin", request("pacs", PACS_URL, 30, 3));

        AuditEntryDto audit = trail.queryAuditLog(null, null, null).get(0);
        assertAll(
                () -> assertEquals(ExternalSystem.PACS, saved.getSystem()),
                () -> assertEquals(30, saved.getTimeoutSeconds()),
                () -> assertEquals(3, saved.getRetryAttempts()),
                () -> assertEquals(NOW, saved.getUpdatedAt()),
                () -> assertSame(saved, service.currentConfiguration(ExternalSystem.PACS)),
                () -> assertEquals(AuditTrailService.CONFIGURE_ADAPTER, audit.action()),
                () -> assertEquals("PACS", audit.entityAffected()));
    }

    @Test
    @DisplayName("A new configuration replaces the previous one; systems never configured have none")
    void replaces() throws AuditException {
        service.configureEndpoint("admin", request("EHR", "https://ehr.local", 10, 1));
        AdapterEndpointConfig tuned = service.configureEndpoint("admin", request("EHR", "https://ehr.local", 60, 5));

        assertAll(
                () -> assertSame(tuned, service.currentConfiguration(ExternalSystem.EHR)),
                () -> assertNull(service.currentConfiguration(ExternalSystem.SSO)),
                () -> assertEquals(2, trail.queryAuditLog(null, null, null).size()));
    }

    @Test
    @DisplayName("Unknown systems, bad URLs and values outside the limits are refused and not audited")
    void refusesInvalid() throws AuditException {
        assertAll(
                () -> assertReason(AuditFailureReason.INVALID_ENDPOINT_CONFIG,
                        () -> service.configureEndpoint("admin", request("RIS", PACS_URL, 10, 1))),
                () -> assertReason(AuditFailureReason.INVALID_ENDPOINT_CONFIG,
                        () -> service.configureEndpoint("admin", request("PACS", "ftp://pacs", 10, 1))),
                () -> assertReason(AuditFailureReason.INVALID_ENDPOINT_CONFIG,
                        () -> service.configureEndpoint("admin", request("PACS", PACS_URL, 121, 1))),
                () -> assertReason(AuditFailureReason.INVALID_ENDPOINT_CONFIG,
                        () -> service.configureEndpoint("admin", request("PACS", PACS_URL, 10, 6))));
        assertTrue(trail.queryAuditLog(null, null, null).isEmpty());
    }

    @Test
    @DisplayName("The administrator and the request are required")
    void requiresData() {
        assertAll(
                () -> assertReason(AuditFailureReason.MISSING_DATA, () -> service.configureEndpoint("admin", null)),
                () -> assertReason(AuditFailureReason.MISSING_DATA,
                        () -> service.configureEndpoint(" ", request("PACS", PACS_URL, 10, 1))),
                () -> assertReason(AuditFailureReason.MISSING_DATA,
                        () -> service.configureEndpoint(null, request("PACS", PACS_URL, 10, 1))),
                () -> assertThrows(NullPointerException.class,
                        () -> new AdapterConfigurationService(null, trail)));
    }
}
