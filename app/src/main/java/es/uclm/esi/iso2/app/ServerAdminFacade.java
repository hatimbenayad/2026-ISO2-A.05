package es.uclm.esi.iso2.app;

import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.admin.AdapterEndpointConfigDto;
import es.uclm.esi.iso2.common.admin.AuditEntryDto;
import es.uclm.esi.iso2.common.admin.IAdminService;
import es.uclm.esi.iso2.common.admin.MaintenanceWindowDto;
import es.uclm.esi.iso2.common.admin.UserAccountDto;
import es.uclm.esi.iso2.server.admin.service.AdminException;
import es.uclm.esi.iso2.server.admin.service.ModalityCatalogService;
import es.uclm.esi.iso2.server.admin.service.UserAccountService;
import es.uclm.esi.iso2.server.audit.service.AdapterConfigurationService;
import es.uclm.esi.iso2.server.audit.service.AuditException;
import es.uclm.esi.iso2.server.audit.service.AuditTrailService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Facade uniting the server administrative and audit services behind the {@link IAdminService} contract (D-030).
 */
public final class ServerAdminFacade implements IAdminService {
    private static final String DEFAULT_ADMIN_ID = "admin.demo";

    private final UserAccountService userAccountService;
    private final ModalityCatalogService modalityCatalogService;
    private final AuditTrailService auditTrailService;
    private final AdapterConfigurationService adapterConfigurationService;

    public ServerAdminFacade(
            UserAccountService userAccountService,
            ModalityCatalogService modalityCatalogService,
            AuditTrailService auditTrailService,
            AdapterConfigurationService adapterConfigurationService) {
        this.userAccountService = Objects.requireNonNull(userAccountService, "userAccountService must not be null");
        this.modalityCatalogService = Objects.requireNonNull(
                modalityCatalogService, "modalityCatalogService must not be null");
        this.auditTrailService = Objects.requireNonNull(auditTrailService, "auditTrailService must not be null");
        this.adapterConfigurationService = Objects.requireNonNull(
                adapterConfigurationService, "adapterConfigurationService must not be null");
    }

    @Override
    public UserAccountDto createUser(String username, String email, Role role) {
        try {
            UserAccountDto created = userAccountService.createUser(username, email, role);
            auditTrailService.record(DEFAULT_ADMIN_ID, "CREATE_USER", created.userId(), null);
            return created;
        } catch (AdminException ex) {
            throw new IllegalArgumentException("Unable to create user: " + ex.getReason().name(), ex);
        }
    }

    @Override
    public void deactivateUser(String userId) {
        try {
            userAccountService.deactivateUser(userId);
            auditTrailService.record(DEFAULT_ADMIN_ID, "DEACTIVATE_USER", userId, null);
        } catch (AdminException ex) {
            throw new IllegalArgumentException("Unable to deactivate user: " + ex.getReason().name(), ex);
        }
    }

    @Override
    public void registerMaintenanceWindow(MaintenanceWindowDto window) {
        if (window == null) {
            throw new IllegalArgumentException("Maintenance window is required");
        }
        try {
            modalityCatalogService.registerMaintenanceWindow(
                    window.roomNumber(),
                    window.startWindow(),
                    window.endWindow(),
                    window.reason(),
                    DEFAULT_ADMIN_ID);
            auditTrailService.record(DEFAULT_ADMIN_ID, "REGISTER_MAINTENANCE_WINDOW", window.roomNumber(), null);
        } catch (AdminException ex) {
            throw new IllegalArgumentException("Unable to register maintenance window: " + ex.getReason().name(), ex);
        }
    }

    @Override
    public List<AuditEntryDto> queryAuditLog(LocalDateTime from, LocalDateTime to, String actorId) {
        try {
            return auditTrailService.queryAuditLog(from, to, actorId);
        } catch (AuditException ex) {
            throw new IllegalArgumentException("Invalid audit query: " + ex.getReason().name(), ex);
        }
    }

    @Override
    public void configureAdapterEndpoint(AdapterEndpointConfigDto config) {
        try {
            adapterConfigurationService.configureEndpoint(DEFAULT_ADMIN_ID, config);
        } catch (AuditException ex) {
            throw new IllegalArgumentException("Invalid adapter endpoint configuration: " + ex.getReason().name(), ex);
        }
    }
}
