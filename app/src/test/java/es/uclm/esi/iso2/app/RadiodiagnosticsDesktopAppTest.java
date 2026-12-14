package es.uclm.esi.iso2.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.app.RadiodiagnosticsDesktopApp.ApplicationBundle;
import es.uclm.esi.iso2.client.controller.ClientSessionContext;
import es.uclm.esi.iso2.client.presentation.MainWindowFrame;
import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.access.dto.AuthSessionDto;
import es.uclm.esi.iso2.common.admin.AdapterEndpointConfigDto;
import es.uclm.esi.iso2.common.admin.UserAccountDto;
import es.uclm.esi.iso2.common.orders.domain.OrderStatus;
import java.awt.GraphicsEnvironment;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link RadiodiagnosticsDesktopApp} and {@link ServerAdminFacade}. */
class RadiodiagnosticsDesktopAppTest {

    @AfterEach
    void clearSession() {
        ClientSessionContext.getInstance().clearSession();
    }

    @Test
    void createApplicationBundleSeedsDemoDataAndMainReturnsSafelyWithNoGuiFlag() {
        RadiodiagnosticsDesktopApp.main(new String[] {"--no-gui"});

        ApplicationBundle bundle = RadiodiagnosticsDesktopApp.createApplicationBundle();
        assertNotNull(bundle.patientRegistryService().findByNationalId("12345678A"));
        assertFalse(bundle.orderService().listOrders(OrderStatus.REPORTED).isEmpty());
        assertFalse(bundle.orderService().listOrders(OrderStatus.ORDERED).isEmpty());
        assertFalse(bundle.notificationService().getUnreadNotifications("CIP-DEMO-001").isEmpty());
        assertFalse(bundle.notificationService().getUnreadNotifications("PAT-0001").isEmpty());
        assertFalse(bundle.notificationService().getPatientHistory("CIP-DEMO-001").isEmpty());
        assertFalse(bundle.notificationService().getPatientHistory("PAT-0001").isEmpty());
        assertTrue(bundle.notificationService().exportSignedReportPdf("REPORT-1", "CIP-DEMO-001").length > 0);
    }

    @Test
    void launchFrameAndShouldLaunchGuiHandleHeadlessAndFlagsDeterministically() {
        assertFalse(RadiodiagnosticsDesktopApp.shouldLaunchGui(null, true));
        assertFalse(RadiodiagnosticsDesktopApp.shouldLaunchGui(new String[] {"--no-gui"}, false));
        assertTrue(RadiodiagnosticsDesktopApp.shouldLaunchGui(null, false));
        assertTrue(RadiodiagnosticsDesktopApp.shouldLaunchGui(new String[] {"--verbose"}, false));
        assertFalse(RadiodiagnosticsDesktopApp.start(new String[0], true, bundle -> { }));
        assertTrue(RadiodiagnosticsDesktopApp.start(new String[] {"--gui"}, false, bundle -> { }));

        ApplicationBundle bundle = RadiodiagnosticsDesktopApp.createApplicationBundle();
        MainWindowFrame frame = RadiodiagnosticsDesktopApp.launchFrame(bundle);
        if (GraphicsEnvironment.isHeadless()) {
            assertEquals(null, frame);
        } else {
            assertNotNull(frame);
            frame.switchDemoRole(Role.SYSTEM_ADMINISTRATOR, "admin.demo");
            AuthSessionDto adminSession = ClientSessionContext.getInstance().getSession();
            assertNotNull(adminSession);
            assertEquals(List.of(Role.SYSTEM_ADMINISTRATOR), adminSession.roles());
            frame.switchDemoRole(null, null);
            assertEquals(null, ClientSessionContext.getInstance().getSession());
            frame.dispose();
        }
    }

    @Test
    void adminFacadeDelegatesOperationsAndTranslatesCheckedExceptions() {
        ApplicationBundle bundle = RadiodiagnosticsDesktopApp.createApplicationBundle();
        UserAccountDto created = bundle.adminFacade().createUser("auditor.1", "auditor1@sescam.demo", Role.PHYSICIAN);
        bundle.adminFacade().deactivateUser(created.userId());

        assertThrows(IllegalArgumentException.class,
                () -> bundle.adminFacade().createUser("dr.demo", "invalid-email", Role.PHYSICIAN));
        assertThrows(IllegalArgumentException.class,
                () -> bundle.adminFacade().deactivateUser("UNKNOWN-USER-ID"));
        assertThrows(IllegalArgumentException.class,
                () -> bundle.adminFacade().registerMaintenanceWindow(null));
        assertThrows(IllegalArgumentException.class,
                () -> bundle.adminFacade().configureAdapterEndpoint(
                        new AdapterEndpointConfigDto("BAD", "https://example.org", 10, 1, true)));
        assertThrows(IllegalArgumentException.class,
                () -> bundle.adminFacade().queryAuditLog(
                        LocalDateTime.of(2026, 12, 12, 12, 0),
                        LocalDateTime.of(2026, 12, 11, 12, 0),
                        null));
    }
}
