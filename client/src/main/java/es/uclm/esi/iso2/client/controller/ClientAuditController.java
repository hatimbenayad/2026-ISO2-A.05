package es.uclm.esi.iso2.client.controller;

import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.admin.AdapterEndpointConfigDto;
import es.uclm.esi.iso2.common.admin.AuditEntryDto;
import es.uclm.esi.iso2.common.admin.IAdminService;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Client controller of the administrator dashboard: security audit log viewer and external adapter configuration
 * (CU30–CU32). It talks to the server only through {@link IAdminService}.
 */
public class ClientAuditController {
    /** The external systems of the server use case diagram (E01–E04). */
    public static final List<String> SYSTEM_CODES = List.of("SSO", "EHR", "ADMISSIONS", "PACS");

    private static final Comparator<AuditEntryDto> CHRONOLOGICAL =
            Comparator.comparing(AuditEntryDto::timestamp).thenComparing(AuditEntryDto::auditId);

    private final IAdminService adminService;
    private final ClientSessionContext sessionContext;

    public ClientAuditController(IAdminService adminService) {
        this(adminService, ClientSessionContext.getInstance());
    }

    public ClientAuditController(IAdminService adminService, ClientSessionContext sessionContext) {
        this.adminService = Objects.requireNonNull(adminService, "adminService must not be null");
        this.sessionContext = Objects.requireNonNull(sessionContext, "sessionContext must not be null");
    }

    public ClientSessionContext getSessionContext() {
        return sessionContext;
    }

    /** True when the current session may open the dashboard. */
    public boolean isAdministrator() {
        return sessionContext.isAuthenticated() && sessionContext.hasRole(Role.SYSTEM_ADMINISTRATOR);
    }

    /**
     * The audit entries of a period and a user, oldest first. A {@code null} limit leaves that side of the period
     * open, and a blank user means every user.
     *
     * @throws SecurityException if the session is not a valid system administrator session
     * @throws IllegalArgumentException if the period ends before it starts
     */
    public List<AuditEntryDto> loadAuditLog(LocalDateTime from, LocalDateTime to, String actorId) {
        requireAdministrator();
        if (from != null && to != null && to.isBefore(from)) {
            throw new IllegalArgumentException("The period must not end before it starts");
        }
        String actor = actorId == null || actorId.isBlank() ? null : actorId.strip();
        List<AuditEntryDto> entries = adminService.queryAuditLog(from, to, actor);
        return entries == null ? List.of() : entries.stream().sorted(CHRONOLOGICAL).toList();
    }

    /**
     * Sends a new endpoint configuration for one external system. The server checks the values and keeps it.
     *
     * @return the configuration that was sent
     * @throws SecurityException if the session is not a valid system administrator session
     * @throws IllegalArgumentException if the system is not SSO, EHR, ADMISSIONS or PACS, the URL is blank, the
     *         timeout is not positive or the retries are negative
     */
    public AdapterEndpointConfigDto configureAdapterEndpoint(String systemCode, String serviceUrl, int timeoutSeconds,
            int retryAttempts, boolean mockMode) {
        requireAdministrator();
        String code = systemCode == null ? "" : systemCode.strip().toUpperCase(Locale.ROOT);
        if (!SYSTEM_CODES.contains(code)) {
            throw new IllegalArgumentException("Unknown external system: " + systemCode);
        }
        if (serviceUrl == null || serviceUrl.isBlank()) {
            throw new IllegalArgumentException("The service URL is required");
        }
        AdapterEndpointConfigDto config = new AdapterEndpointConfigDto(code, serviceUrl.strip(), timeoutSeconds,
                retryAttempts, mockMode);
        adminService.configureAdapterEndpoint(config);
        return config;
    }

    private void requireAdministrator() {
        if (!isAdministrator()) {
            throw new SecurityException("A system administrator session is required");
        }
    }
}
