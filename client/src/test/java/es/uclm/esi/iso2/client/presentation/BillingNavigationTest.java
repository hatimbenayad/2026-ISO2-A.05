package es.uclm.esi.iso2.client.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.client.controller.ClientNotificationController;
import es.uclm.esi.iso2.client.controller.ClientOrderController;
import es.uclm.esi.iso2.client.controller.ClientSessionContext;
import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.access.dto.AuthSessionDto;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Billing workspace navigation")
class BillingNavigationTest {
    private ClientOrderController orderController;
    private ClientNotificationController notificationController;

    @BeforeEach
    void setUp() {
        ClientSessionContext.getInstance().clearSession();
        orderController = new ClientOrderController(new NoOpOrderService());
        notificationController = new ClientNotificationController(new NoOpNotificationService());
    }

    @AfterEach
    void tearDown() {
        ClientSessionContext.getInstance().clearSession();
    }

    @Test
    void billingCardIsAvailableAndGuestsAreDenied() {
        MultiRoleNavigationContainer container =
                new MultiRoleNavigationContainer(orderController, notificationController);

        assertTrue(container.getAvailableCards().contains(MultiRoleNavigationContainer.CARD_BILLING));
        assertFalse(container.getBillingNavButton().isEnabled());
        container.navigateTo(MultiRoleNavigationContainer.CARD_BILLING);

        assertEquals(MultiRoleNavigationContainer.CARD_HISTORY, container.getActiveCardKey());
        assertEquals("Access denied: ADMINISTRATIVE_STAFF role required", container.getStatusLabel().getText());
    }

    @Test
    void administrativeStaffStartsOnAdmissionsWithBillingButtonEnabled() {
        ClientSessionContext.getInstance().setSession(new AuthSessionDto(
                "tok-adm", "adm.user", List.of(Role.ADMINISTRATIVE_STAFF), LocalDateTime.now().plusHours(1)));
        MultiRoleNavigationContainer container =
                new MultiRoleNavigationContainer(orderController, notificationController);

        assertEquals(MultiRoleNavigationContainer.CARD_ADMISSIONS, container.getActiveCardKey());
        assertTrue(container.getBillingNavButton().isEnabled());
    }

    @Test
    void physicianKeepsPhysicianStartCardAndBillingIsDisabled() {
        ClientSessionContext.getInstance().setSession(new AuthSessionDto(
                "tok-doc", "dr.user", List.of(Role.PHYSICIAN), LocalDateTime.now().plusHours(1)));
        MultiRoleNavigationContainer container =
                new MultiRoleNavigationContainer(orderController, notificationController);

        assertEquals(MultiRoleNavigationContainer.CARD_PHYSICIAN, container.getActiveCardKey());
        assertFalse(container.getBillingNavButton().isEnabled());
    }

    @Test
    void threeArgumentConstructorRejectsNullBillingController() {
        assertThrows(NullPointerException.class,
                () -> new MultiRoleNavigationContainer(orderController, notificationController, null));
    }

    @Test
    void billingButtonOpensBillingCardForAdministrativeStaff() {
        ClientSessionContext.getInstance().setSession(new AuthSessionDto(
                "tok-adm", "adm.user", List.of(Role.ADMINISTRATIVE_STAFF), LocalDateTime.now().plusHours(1)));
        MultiRoleNavigationContainer container =
                new MultiRoleNavigationContainer(orderController, notificationController);

        container.navigateTo(MultiRoleNavigationContainer.CARD_HISTORY);
        assertEquals(MultiRoleNavigationContainer.CARD_HISTORY, container.getActiveCardKey());

        container.getBillingNavButton().doClick();

        assertEquals(MultiRoleNavigationContainer.CARD_BILLING, container.getActiveCardKey());
    }
}
