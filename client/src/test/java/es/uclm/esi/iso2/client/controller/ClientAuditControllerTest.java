package es.uclm.esi.iso2.client.controller;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("ClientAuditController (CU30–CU32 dashboard)")
class ClientAuditControllerTest {
    private static final LocalDateTime DAY = LocalDateTime.of(2026, 12, 7, 0, 0);

    /** Admin service that records what the client sends and answers with a fixed list. */
    static final class FakeAdminService implements IAdminService {
        List<AuditEntryDto> answer = List.of();
        final List<Object[]> queries = new ArrayList<>();
        final List<AdapterEndpointConfigDto> configs = new ArrayList<>();
        RuntimeException configureError;

        @Override
        public UserAccountDto createUser(String username, String email, Role role) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void deactivateUser(String userId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void registerMaintenanceWindow(MaintenanceWindowDto window) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<AuditEntryDto> queryAuditLog(LocalDateTime from, LocalDateTime to, String actorId) {
            queries.add(new Object[]{from, to, actorId});
            return answer;
        }

        @Override
        public void configureAdapterEndpoint(AdapterEndpointConfigDto config) {
            if (configureError != null) {
                throw configureError;
            }
            configs.add(config);
        }
    }

    private FakeAdminService service;
    private ClientAuditController controller;

    @BeforeEach
    void setUp() {
        service = new FakeAdminService();
        controller = new ClientAuditController(service);
        signIn("admin", Role.SYSTEM_ADMINISTRATOR, LocalDateTime.now().plusHours(1));
    }

    @AfterEach
    void tearDown() {
        ClientSessionContext.getInstance().clearSession();
    }

    static void signIn(String user, Role role, LocalDateTime expiresAt) {
        ClientSessionContext.getInstance().setSession(
                new AuthSessionDto("tok-" + user, user, List.of(role), expiresAt));
    }

    static AuditEntryDto entry(int id, LocalDateTime time, String actor) {
        return new AuditEntryDto(String.format("AUD-%06d", id), actor, "LOGIN", null, time, null);
    }

    @Test
    @DisplayName("Only a valid system administrator session may use the dashboard")
    void needsAdministrator() {
        assertTrue(controller.isAdministrator());
        assertEquals(ClientSessionContext.getInstance(), controller.getSessionContext());

        ClientSessionContext.getInstance().clearSession();
        assertFalse(controller.isAdministrator());
        assertThrows(SecurityException.class, () -> controller.loadAuditLog(null, null, null));

        signIn("doctor", Role.PHYSICIAN, LocalDateTime.now().plusHours(1));
        assertThrows(SecurityException.class,
                () -> controller.configureAdapterEndpoint("PACS", "https://pacs.local", 10, 1, true));

        signIn("admin", Role.SYSTEM_ADMINISTRATOR, LocalDateTime.now().minusMinutes(1));
        assertThrows(SecurityException.class, () -> controller.loadAuditLog(null, null, null));
        assertTrue(service.queries.isEmpty() && service.configs.isEmpty());
    }

    @Test
    @DisplayName("Missing collaborators are refused")
    void requiresCollaborators() {
        assertThrows(NullPointerException.class, () -> new ClientAuditController(null));
        assertThrows(NullPointerException.class, () -> new ClientAuditController(service, null));
    }

    @Test
    @DisplayName("The period and the user are sent to the server; a blank user means every user")
    void sendsFilter() {
        controller.loadAuditLog(DAY.withHour(8), DAY.withHour(20), "  jlopez ");
        controller.loadAuditLog(null, null, "   ");
        controller.loadAuditLog(DAY, DAY, null);

        assertAll(
                () -> assertEquals(DAY.withHour(8), service.queries.get(0)[0]),
                () -> assertEquals(DAY.withHour(20), service.queries.get(0)[1]),
                () -> assertEquals("jlopez", service.queries.get(0)[2]),
                () -> assertNull(service.queries.get(1)[2]),
                () -> assertNull(service.queries.get(2)[2]));
    }

    @Test
    @DisplayName("A period that ends before it starts is refused without asking the server")
    void refusesBackwardsPeriod() {
        assertThrows(IllegalArgumentException.class,
                () -> controller.loadAuditLog(DAY.withHour(10), DAY.withHour(10).minusMinutes(1), null));
        assertTrue(service.queries.isEmpty());
    }

    @Test
    @DisplayName("Entries are shown oldest first, ties by id, and no answer is an empty list")
    void sortsEntries() {
        service.answer = List.of(entry(3, DAY.withHour(9), "b"), entry(2, DAY.withHour(9), "a"),
                entry(1, DAY.withHour(12), "c"));
        List<String> ids = controller.loadAuditLog(null, null, null).stream().map(AuditEntryDto::auditId).toList();
        service.answer = null;

        assertAll(
                () -> assertEquals(List.of("AUD-000002", "AUD-000003", "AUD-000001"), ids),
                () -> assertTrue(controller.loadAuditLog(null, null, null).isEmpty()));
    }

    @Test
    @DisplayName("A configuration is sent with the code in upper case and the URL without spaces")
    void sendsEndpoint() {
        AdapterEndpointConfigDto sent = controller.configureAdapterEndpoint(" pacs ", "  https://pacs.local/dicom ",
                30, 3, false);

        assertAll(
                () -> assertEquals(List.of(sent), service.configs),
                () -> assertEquals("PACS", sent.adapterCode()),
                () -> assertEquals("https://pacs.local/dicom", sent.serviceUrl()),
                () -> assertEquals(30, sent.timeoutSeconds()),
                () -> assertEquals(3, sent.retryAttempts()),
                () -> assertFalse(sent.mockMode()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"RIS", "", "  "})
    @DisplayName("Only SSO, EHR, ADMISSIONS and PACS can be configured")
    void unknownSystem(String code) {
        assertThrows(IllegalArgumentException.class,
                () -> controller.configureAdapterEndpoint(code, "https://x.local", 10, 1, true));
        assertThrows(IllegalArgumentException.class,
                () -> controller.configureAdapterEndpoint(null, "https://x.local", 10, 1, true));
        assertTrue(service.configs.isEmpty());
    }

    @Test
    @DisplayName("The URL is required, the timeout must be positive and the retries not negative")
    void requiredValues() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class,
                        () -> controller.configureAdapterEndpoint("SSO", null, 10, 1, true)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> controller.configureAdapterEndpoint("SSO", "  ", 10, 1, true)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> controller.configureAdapterEndpoint("SSO", "https://sso.local", 0, 1, true)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> controller.configureAdapterEndpoint("SSO", "https://sso.local", 10, -1, true)),
                () -> assertTrue(service.configs.isEmpty()));
        controller.configureAdapterEndpoint("SSO", "https://sso.local", 1, 0, true);
        assertEquals(1, service.configs.size());
    }

    @Test
    @DisplayName("A refusal of the server reaches the caller")
    void serverRefusal() {
        service.configureError = new IllegalStateException("Invalid endpoint configuration");

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> controller.configureAdapterEndpoint("EHR", "https://ehr.local", 10, 1, true));
        assertEquals("Invalid endpoint configuration", e.getMessage());
    }
}
