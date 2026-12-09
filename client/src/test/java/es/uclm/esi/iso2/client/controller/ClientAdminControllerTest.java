package es.uclm.esi.iso2.client.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.access.dto.AuthSessionDto;
import es.uclm.esi.iso2.common.admin.AdapterEndpointConfigDto;
import es.uclm.esi.iso2.common.admin.AuditEntryDto;
import es.uclm.esi.iso2.common.admin.IAdminService;
import es.uclm.esi.iso2.common.admin.MaintenanceWindowDto;
import es.uclm.esi.iso2.common.admin.UserAccountDto;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ClientAdminController RBAC, parsing and contract delegation")
class ClientAdminControllerTest {
    private ClientSessionContext sessionContext;
    private StubAdminService stubService;
    private ClientAdminController controller;

    @BeforeEach
    void setUp() {
        sessionContext = ClientSessionContext.getInstance();
        sessionContext.clearSession();
        stubService = new StubAdminService();
        controller = new ClientAdminController(stubService, sessionContext);
    }

    @Test
    void requiresAuthenticatedSystemAdministratorForEveryAction() {
        assertUnauthorizedActions();

        sessionContext.setSession(new AuthSessionDto(
                "tok-doc", "physician", List.of(Role.PHYSICIAN), LocalDateTime.now().plusHours(1)));
        assertUnauthorizedActions();
        assertEquals(0, stubService.createCalls);
        assertEquals(0, stubService.deactivateCalls);
        assertEquals(0, stubService.maintenanceCalls);
    }

    @Test
    void allowsSystemAdministratorAndStoresCreatedAccountsInSession() {
        authenticate();

        UserAccountDto created = controller.createUser(" ana ", " ana@uclm.es ", Role.PATIENT);

        assertEquals("ana", stubService.createdUsername);
        assertEquals("ana@uclm.es", stubService.createdEmail);
        assertEquals(Role.PATIENT, stubService.createdRole);
        assertEquals(created, controller.getSessionAccounts().get(0));
    }

    @Test
    void validatesUserInputsBeforeCallingService() {
        authenticate();

        assertThrows(IllegalArgumentException.class, () -> controller.createUser(" ", "a@b", Role.PATIENT));
        assertThrows(IllegalArgumentException.class, () -> controller.createUser("ana", " ", Role.PATIENT));
        assertThrows(IllegalArgumentException.class, () -> controller.createUser("ana", "bad", Role.PATIENT));
        assertThrows(IllegalArgumentException.class, () -> controller.createUser("ana", "a@b", null));
        assertEquals(0, stubService.createCalls);
    }

    @Test
    void deactivatesUserAndUpdatesItsSessionEntry() {
        authenticate();
        UserAccountDto created = controller.createUser("ana", "ana@uclm.es", Role.PATIENT);

        controller.deactivateUser(created.userId());

        assertEquals(1, stubService.deactivateCalls);
        assertEquals(created.userId(), stubService.deactivatedId);
        assertFalse(controller.getSessionAccounts().get(0).isActive());
    }

    @Test
    void parsesMaintenanceDateTimesAndDelegatesWindow() {
        authenticate();

        controller.registerMaintenanceWindow(" Room 1 ", "2026-12-07 10:00", "2026-12-07 11:30", " Repair ");

        assertEquals(1, stubService.maintenanceCalls);
        assertEquals("Room 1", stubService.window.roomNumber());
        assertEquals(LocalDateTime.of(2026, 12, 7, 10, 0), stubService.window.startWindow());
        assertEquals(LocalDateTime.of(2026, 12, 7, 11, 30), stubService.window.endWindow());
        assertEquals("Repair", stubService.window.reason());
    }

    @Test
    void rejectsMalformedMaintenanceDatesAndNonIncreasingIntervals() {
        authenticate();

        assertThrows(IllegalArgumentException.class,
                () -> controller.registerMaintenanceWindow("Room 1", "bad-date", "2026-12-07 11:30", "Repair"));
        assertThrows(IllegalArgumentException.class,
                () -> controller.registerMaintenanceWindow("Room 1", "2026-12-07 10:00", "bad-date", "Repair"));
        assertThrows(IllegalArgumentException.class,
                () -> controller.registerMaintenanceWindow(
                        "Room 1", "2026-12-07 10:00", "2026-12-07 10:00", "Repair"));
        assertThrows(IllegalArgumentException.class,
                () -> controller.registerMaintenanceWindow(
                        "Room 1", "2026-12-07 11:00", "2026-12-07 10:00", "Repair"));
        assertEquals(0, stubService.maintenanceCalls);
    }

    @Test
    void rethrowsServiceExceptions() {
        authenticate();
        IllegalStateException failure = new IllegalStateException("service unavailable");
        stubService.createFailure = failure;

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> controller.createUser("ana", "ana@uclm.es", Role.PATIENT));

        assertSame(failure, thrown);
        assertTrue(controller.getSessionAccounts().isEmpty());
    }

    private void authenticate() {
        sessionContext.setSession(new AuthSessionDto(
                "tok-admin", "system.admin", List.of(Role.SYSTEM_ADMINISTRATOR), LocalDateTime.now().plusHours(1)));
    }

    private void assertUnauthorizedActions() {
        IllegalStateException create = assertThrows(IllegalStateException.class,
                () -> controller.createUser("ana", "ana@uclm.es", Role.PATIENT));
        assertEquals("An authenticated SYSTEM_ADMINISTRATOR session is required", create.getMessage());
        assertThrows(IllegalStateException.class, () -> controller.deactivateUser("USR-1"));
        assertThrows(IllegalStateException.class, controller::getSessionAccounts);
        assertThrows(IllegalStateException.class,
                () -> controller.registerMaintenanceWindow(
                        "Room 1", "2026-12-07 10:00", "2026-12-07 11:00", "Repair"));
    }

    private static final class StubAdminService implements IAdminService {
        private int createCalls;
        private int deactivateCalls;
        private int maintenanceCalls;
        private String createdUsername;
        private String createdEmail;
        private Role createdRole;
        private String deactivatedId;
        private MaintenanceWindowDto window;
        private RuntimeException createFailure;
        @Override
        public UserAccountDto createUser(String username, String email, Role role) {
            createCalls++;
            if (createFailure != null) {
                throw createFailure;
            }
            createdUsername = username;
            createdEmail = email;
            createdRole = role;
            UserAccountDto created = new UserAccountDto(
                    "USR-" + createCalls, username, email, role, true, LocalDateTime.now());
            return created;
        }

        @Override
        public void deactivateUser(String userId) {
            deactivateCalls++;
            deactivatedId = userId;
        }

        @Override
        public void registerMaintenanceWindow(MaintenanceWindowDto window) {
            maintenanceCalls++;
            this.window = window;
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
