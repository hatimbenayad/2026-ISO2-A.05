package es.uclm.esi.iso2.client.presentation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.client.controller.ClientAdmissionsController;
import es.uclm.esi.iso2.client.controller.ClientAuditController;
import es.uclm.esi.iso2.client.controller.ClientBillingController;
import es.uclm.esi.iso2.client.controller.ClientNotificationController;
import es.uclm.esi.iso2.client.controller.ClientOrderController;
import es.uclm.esi.iso2.client.controller.ClientSessionContext;
import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.access.dto.AuthSessionDto;
import es.uclm.esi.iso2.common.admin.AdapterEndpointConfigDto;
import es.uclm.esi.iso2.common.admin.AuditEntryDto;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Headless audit log viewer and adapter configuration dashboard (CU30–CU32)")
class AuditDashboardPanelTest {
    private static final LocalDateTime DAY = LocalDateTime.of(2026, 12, 7, 0, 0);

    /** Admin service that answers with a fixed log and keeps what the panel sends. */
    private static final class RecordingAdminService extends NoOpAdminService {
        private List<AuditEntryDto> log = List.of();
        private final List<LocalDateTime> periods = new ArrayList<>();
        private final List<AdapterEndpointConfigDto> configs = new ArrayList<>();

        @Override
        public List<AuditEntryDto> queryAuditLog(LocalDateTime from, LocalDateTime to, String actorId) {
            periods.add(from);
            periods.add(to);
            return log;
        }

        @Override
        public void configureAdapterEndpoint(AdapterEndpointConfigDto config) {
            configs.add(config);
        }
    }

    private RecordingAdminService service;
    private AuditDashboardPanel panel;

    @BeforeEach
    void setUp() {
        signIn("admin", Role.SYSTEM_ADMINISTRATOR);
        service = new RecordingAdminService();
        service.log = List.of(
                new AuditEntryDto("AUD-000002", "jlopez", "LOGIN", null, DAY.withHour(12), "10.0.0.7"),
                new AuditEntryDto("AUD-000001", "admin", "DATABASE_BACKUP", "BKP-0001", DAY.withHour(7), null));
        panel = new AuditDashboardPanel(new ClientAuditController(service));
    }

    @AfterEach
    void tearDown() {
        ClientSessionContext.getInstance().clearSession();
    }

    private static void signIn(String user, Role role) {
        ClientSessionContext.getInstance().setSession(
                new AuthSessionDto("tok-" + user, user, List.of(role), LocalDateTime.now().plusHours(1)));
    }

    @Test
    @DisplayName("The dashboard starts with an empty log and the four external systems")
    void startsEmpty() {
        assertAll(
                () -> assertEquals(0, panel.getAuditTableModel().getRowCount()),
                () -> assertEquals(5, panel.getAuditTableModel().getColumnCount()),
                () -> assertEquals(4, panel.getSystemComboBox().getItemCount()),
                () -> assertTrue(panel.getMockModeCheckBox().isSelected()),
                () -> assertTrue(panel.getAuditTable() != null));
    }

    @Test
    @DisplayName("Loading the log fills the read-only table, oldest first")
    void loadsLog() {
        panel.getFromField().setText("2026-12-07 00:00");
        panel.getToField().setText(" 2026-12-08 00:00 ");
        panel.getActorField().setText("");
        panel.getLoadButton().doClick();

        assertAll(
                () -> assertEquals(List.of(DAY, DAY.plusDays(1)), service.periods),
                () -> assertEquals(2, panel.getAuditTableModel().getRowCount()),
                () -> assertEquals("2026-12-07 07:00", panel.getAuditTableModel().getValueAt(0, 0)),
                () -> assertEquals("admin", panel.getAuditTableModel().getValueAt(0, 1)),
                () -> assertEquals("DATABASE_BACKUP", panel.getAuditTableModel().getValueAt(0, 2)),
                () -> assertEquals("BKP-0001", panel.getAuditTableModel().getValueAt(0, 3)),
                () -> assertEquals("", panel.getAuditTableModel().getValueAt(0, 4)),
                () -> assertEquals("", panel.getAuditTableModel().getValueAt(1, 3)),
                () -> assertEquals("10.0.0.7", panel.getAuditTableModel().getValueAt(1, 4)),
                () -> assertEquals("Loaded 2 audit entries", panel.getFeedbackLabel().getText()),
                () -> assertFalse(panel.getAuditTableModel().isCellEditable(0, 0)));
    }

    @Test
    @DisplayName("Empty period fields leave the period open")
    void openPeriod() {
        panel.loadAuditLog();

        assertEquals(Arrays.asList(null, null), service.periods);
    }

    @Test
    @DisplayName("A date in another format or a backwards period is reported and nothing is loaded")
    void badPeriod() {
        panel.getFromField().setText("07/12/2026");
        panel.loadAuditLog();
        String wrongFormat = panel.getFeedbackLabel().getText();
        panel.getFromField().setText("2026-12-07 10:00");
        panel.getToField().setText("2026-12-07 09:59");
        panel.loadAuditLog();

        assertAll(
                () -> assertEquals("Error: From must be written as yyyy-MM-dd HH:mm", wrongFormat),
                () -> assertEquals("Error: The period must not end before it starts",
                        panel.getFeedbackLabel().getText()),
                () -> assertTrue(service.periods.isEmpty()),
                () -> assertEquals(0, panel.getAuditTableModel().getRowCount()));
    }

    @Test
    @DisplayName("Without an administrator session the log is not loaded")
    void needsAdministrator() {
        signIn("doctor", Role.PHYSICIAN);

        panel.loadAuditLog();

        assertEquals("Error: A system administrator session is required", panel.getFeedbackLabel().getText());
    }

    @Test
    @DisplayName("The adapter form sends the selected system and its timeout and retries")
    void appliesEndpoint() {
        panel.getSystemComboBox().setSelectedItem("EHR");
        panel.getUrlField().setText("https://ehr.hospital.local/api");
        panel.getTimeoutField().setText(" 30 ");
        panel.getRetriesField().setText("3");
        panel.getMockModeCheckBox().setSelected(false);

        panel.getApplyEndpointButton().doClick();

        AdapterEndpointConfigDto sent = service.configs.get(0);
        assertAll(
                () -> assertEquals("EHR", sent.adapterCode()),
                () -> assertEquals(30, sent.timeoutSeconds()),
                () -> assertEquals(3, sent.retryAttempts()),
                () -> assertFalse(sent.mockMode()),
                () -> assertEquals("Configuration of EHR sent: https://ehr.hospital.local/api",
                        panel.getFeedbackLabel().getText()));
    }

    @Test
    @DisplayName("Non-numeric or invalid values are reported and not sent")
    void badEndpointValues() {
        panel.getUrlField().setText("https://sso.local");
        panel.getTimeoutField().setText("abc");
        panel.applyEndpoint();
        String notNumber = panel.getFeedbackLabel().getText();
        panel.getTimeoutField().setText("10");
        panel.getRetriesField().setText("");
        panel.applyEndpoint();
        String emptyRetries = panel.getFeedbackLabel().getText();
        panel.getRetriesField().setText("2");
        panel.getTimeoutField().setText("0");
        panel.applyEndpoint();

        assertAll(
                () -> assertEquals("Error: The timeout must be a whole number", notNumber),
                () -> assertEquals("Error: The retry attempts must be a whole number", emptyRetries),
                () -> assertEquals("Error: timeoutSeconds must be positive", panel.getFeedbackLabel().getText()),
                () -> assertTrue(service.configs.isEmpty()));
    }

    @Test
    @DisplayName("Null messages and entries are shown safely")
    void nullSafety() {
        panel.showFeedback(null);
        String feedback = panel.getFeedbackLabel().getText();
        panel.showError(null);
        panel.showEntries(null);

        assertAll(
                () -> assertEquals(" ", feedback),
                () -> assertEquals("Error: Unexpected error", panel.getFeedbackLabel().getText()),
                () -> assertEquals(0, panel.getAuditTableModel().getRowCount()),
                () -> assertThrows(NullPointerException.class, () -> new AuditDashboardPanel(null)));
    }

    @Test
    @DisplayName("Only an administrator can open the dashboard from the navigation")
    void navigation() {
        MultiRoleNavigationContainer container = new MultiRoleNavigationContainer(
                new ClientOrderController(new NoOpOrderService()),
                new ClientNotificationController(new NoOpNotificationService()),
                new ClientAdmissionsController(new NoOpAdmissionsService()),
                new ClientBillingController(new NoOpBillingService()),
                new ClientAuditController(service));
        boolean adminEnabled = container.getAuditNavButton().isEnabled();
        String adminCard = container.getActiveCardKey();

        signIn("doctor", Role.PHYSICIAN);
        container.refreshForCurrentSession();
        container.navigateTo(MultiRoleNavigationContainer.CARD_AUDIT);

        assertAll(
                () -> assertTrue(adminEnabled),
                () -> assertEquals(MultiRoleNavigationContainer.CARD_AUDIT, adminCard),
                () -> assertFalse(container.getAuditNavButton().isEnabled()),
                () -> assertEquals(MultiRoleNavigationContainer.CARD_PHYSICIAN, container.getActiveCardKey()),
                () -> assertEquals("Access denied: SYSTEM_ADMINISTRATOR role required",
                        container.getStatusLabel().getText()),
                () -> assertTrue(container.getAvailableCards().contains(MultiRoleNavigationContainer.CARD_AUDIT)),
                () -> assertTrue(container.getAuditDashboardPanel() != null));
    }

    @Test
    @DisplayName("The shell keeps working with the default admin service")
    void defaultService() {
        MultiRoleNavigationContainer container = new MultiRoleNavigationContainer(
                new ClientOrderController(new NoOpOrderService()),
                new ClientNotificationController(new NoOpNotificationService()));
        container.getAuditNavButton().doClick();
        container.getAuditDashboardPanel().loadAuditLog();

        assertAll(
                () -> assertEquals(MultiRoleNavigationContainer.CARD_AUDIT, container.getActiveCardKey()),
                () -> assertEquals("Loaded 0 audit entries",
                        container.getAuditDashboardPanel().getFeedbackLabel().getText()));
    }
}
