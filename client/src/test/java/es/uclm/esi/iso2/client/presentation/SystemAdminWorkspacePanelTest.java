package es.uclm.esi.iso2.client.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.client.controller.ClientAdminController;
import es.uclm.esi.iso2.client.controller.ClientSessionContext;
import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.access.dto.AuthSessionDto;
import es.uclm.esi.iso2.common.admin.AdapterEndpointConfigDto;
import es.uclm.esi.iso2.common.admin.AuditEntryDto;
import es.uclm.esi.iso2.common.admin.IAdminService;
import es.uclm.esi.iso2.common.admin.MaintenanceWindowDto;
import es.uclm.esi.iso2.common.admin.UserAccountDto;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("SystemAdminWorkspacePanel Swing tests")
class SystemAdminWorkspacePanelTest {
    private ClientSessionContext sessionContext;
    private FakeAdminService adminService;
    private SystemAdminWorkspacePanel panel;

    @BeforeEach
    void setUp() {
        sessionContext = ClientSessionContext.getInstance();
        sessionContext.clearSession();
        sessionContext.setSession(new AuthSessionDto(
                "tok-admin", "system.admin", List.of(Role.SYSTEM_ADMINISTRATOR), LocalDateTime.now().plusHours(1)));
        adminService = new FakeAdminService();
        panel = new SystemAdminWorkspacePanel(new ClientAdminController(adminService, sessionContext));
    }

    @Test
    void createdUserAppearsInTableAndDeactivationUpdatesIt() {
        panel.getUsernameField().setText("ana");
        panel.getEmailField().setText("ana@uclm.es");
        panel.getRoleComboBox().setSelectedItem(Role.PHYSICIAN);
        panel.triggerCreateUser();

        assertEquals(1, panel.getUserTableModel().getRowCount());
        assertEquals("ana", panel.getUserTableModel().getValueAt(0, 1));
        assertEquals(Role.PHYSICIAN, panel.getUserTableModel().getValueAt(0, 3));
        assertTrue((Boolean) panel.getUserTableModel().getValueAt(0, 4));
        assertFalse(panel.getUserTableModel().isCellEditable(0, 0));
        assertTrue(panel.getStatusLabel().getText().contains("User created"));

        panel.getUserTable().setRowSelectionInterval(0, 0);
        panel.triggerDeactivateSelectedUser();

        assertEquals(Boolean.FALSE, panel.getUserTableModel().getValueAt(0, 4));
        assertTrue(panel.getStatusLabel().getText().contains("User deactivated"));
    }

    @Test
    void invalidEmailIsShownAsErrorWithoutCreatingUser() {
        panel.getUsernameField().setText("ana");
        panel.getEmailField().setText("bad");
        panel.triggerCreateUser();

        assertTrue(panel.getStatusLabel().getText().startsWith("Error:"));
        assertEquals(0, adminService.createdUsers.size());
        assertEquals(0, panel.getUserTableModel().getRowCount());
    }

    @Test
    void maintenanceSuccessAndErrorAreShownWithoutCrashing() {
        panel.getRoomField().setText("MRI-1");
        panel.getStartField().setText("2026-12-07 10:00");
        panel.getEndField().setText("2026-12-07 11:00");
        panel.getReasonField().setText("Repair");
        panel.triggerRegisterMaintenanceWindow();

        assertEquals(1, adminService.maintenanceWindows.size());
        assertTrue(panel.getStatusLabel().getText().contains("Maintenance window registered"));

        adminService.maintenanceFailure = new IllegalStateException("maintenance unavailable");
        panel.triggerRegisterMaintenanceWindow();
        assertEquals("Error: maintenance unavailable", panel.getStatusLabel().getText());
    }

    private static final class FakeAdminService implements IAdminService {
        private final List<UserAccountDto> createdUsers = new ArrayList<>();
        private final List<MaintenanceWindowDto> maintenanceWindows = new ArrayList<>();
        private RuntimeException maintenanceFailure;

        @Override
        public UserAccountDto createUser(String username, String email, Role role) {
            UserAccountDto account = new UserAccountDto(
                    "USR-" + (createdUsers.size() + 1), username, email, role, true, LocalDateTime.now());
            createdUsers.add(account);
            return account;
        }

        @Override
        public void deactivateUser(String userId) {
        }

        @Override
        public void registerMaintenanceWindow(MaintenanceWindowDto window) {
            if (maintenanceFailure != null) {
                throw maintenanceFailure;
            }
            maintenanceWindows.add(window);
        }

        @Override
        public List<AuditEntryDto> queryAuditLog(LocalDateTime from, LocalDateTime to, String actorId) {
            return List.of();
        }

        @Override
        public void configureAdapterEndpoint(AdapterEndpointConfigDto config) {
        }
    }
}
