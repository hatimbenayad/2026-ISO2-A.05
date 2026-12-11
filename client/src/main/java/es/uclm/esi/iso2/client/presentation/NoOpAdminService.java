package es.uclm.esi.iso2.client.presentation;

import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.admin.AdapterEndpointConfigDto;
import es.uclm.esi.iso2.common.admin.AuditEntryDto;
import es.uclm.esi.iso2.common.admin.IAdminService;
import es.uclm.esi.iso2.common.admin.MaintenanceWindowDto;
import es.uclm.esi.iso2.common.admin.UserAccountDto;
import java.time.LocalDateTime;
import java.util.List;

/** Default no-op admin service used when launching the standalone desktop shell. */
public class NoOpAdminService implements IAdminService {
    @Override
    public UserAccountDto createUser(String username, String email, Role role) {
        return new UserAccountDto("USR-NOOP", username, email, role, true, LocalDateTime.now());
    }

    @Override
    public void deactivateUser(String userId) {
    }

    @Override
    public void registerMaintenanceWindow(MaintenanceWindowDto window) {
    }

    @Override
    public List<AuditEntryDto> queryAuditLog(LocalDateTime from, LocalDateTime to, String actorId) {
        return List.of();
    }

    @Override
    public void configureAdapterEndpoint(AdapterEndpointConfigDto config) {
    }
}
