package es.uclm.esi.iso2.server.audit.service;

import es.uclm.esi.iso2.common.admin.AdapterEndpointConfigDto;
import es.uclm.esi.iso2.server.audit.domain.AdapterEndpointConfig;
import es.uclm.esi.iso2.server.audit.domain.ExternalSystem;
import es.uclm.esi.iso2.server.audit.persistence.IAdapterEndpointRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;

/** Endpoint configuration of the external adapters (CU31): URL, timeout, retries and mock mode (D-012). */
public final class AdapterConfigurationService {
    private final IAdapterEndpointRepository repository;
    private final AuditTrailService auditTrail;
    private final Clock clock;

    public AdapterConfigurationService(IAdapterEndpointRepository repository, AuditTrailService auditTrail) {
        this(repository, auditTrail, Clock.systemDefaultZone());
    }

    public AdapterConfigurationService(IAdapterEndpointRepository repository, AuditTrailService auditTrail,
            Clock clock) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.auditTrail = Objects.requireNonNull(auditTrail, "auditTrail");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Saves the configuration of one external system, replacing the previous one, and audits the change.
     *
     * @throws AuditException MISSING_DATA if the administrator or the request is missing, INVALID_ENDPOINT_CONFIG if
     *         the system is not SSO, EHR, ADMISSIONS or PACS, the URL is not an absolute http(s) URL, the timeout is
     *         outside 1..120 seconds or the retries outside 0..5
     */
    public synchronized AdapterEndpointConfig configureEndpoint(String administratorId,
            AdapterEndpointConfigDto request) throws AuditException {
        if (administratorId == null || administratorId.isBlank() || request == null) {
            throw new AuditException(AuditFailureReason.MISSING_DATA);
        }
        ExternalSystem system = ExternalSystem.fromCode(request.adapterCode())
                .orElseThrow(() -> new AuditException(AuditFailureReason.INVALID_ENDPOINT_CONFIG));
        AdapterEndpointConfig config;
        try {
            config = new AdapterEndpointConfig(system, request.serviceUrl(), request.timeoutSeconds(),
                    request.retryAttempts(), request.mockMode(), administratorId.strip(), LocalDateTime.now(clock));
        } catch (IllegalArgumentException e) {
            throw new AuditException(AuditFailureReason.INVALID_ENDPOINT_CONFIG);
        }
        repository.save(config);
        auditTrail.record(config.getUpdatedBy(), AuditTrailService.CONFIGURE_ADAPTER, system.name(), null);
        return config;
    }

    /** The configuration in force for the system, or {@code null} if it was never configured. */
    public AdapterEndpointConfig currentConfiguration(ExternalSystem system) {
        return repository.findBySystem(system);
    }
}
