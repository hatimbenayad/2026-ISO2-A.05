package es.uclm.esi.iso2.client.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.access.dto.AuthSessionDto;
import es.uclm.esi.iso2.common.appointments.AppointmentDto;
import es.uclm.esi.iso2.common.appointments.AppointmentStatus;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ClientAppointmentController (CU01–CU04)")
class ClientAppointmentControllerTest {
    private static final String CIP = "CLM-0001";
    private static final LocalDateTime SLOT = LocalDateTime.of(2026, 12, 20, 9, 30);

    private ClientSessionContext context;
    private StubAppointmentService service;
    private ClientAppointmentController controller;

    @BeforeEach
    void setUp() {
        context = ClientSessionContext.getInstance();
        context.clearSession();
        service = new StubAppointmentService();
        service.appointments.add(new AppointmentDto("APT-0001", CIP, "ORD-1", SLOT, AppointmentStatus.SCHEDULED,
                "RX-1", null));
        service.appointments.add(new AppointmentDto("APT-0002", "CLM-0002", "ORD-2", SLOT,
                AppointmentStatus.SCHEDULED, "RX-2", null));
        controller = new ClientAppointmentController(service, context);
        controller.setSessionPatientCip(" " + CIP + " ");
    }

    private void login(Role... roles) {
        context.setSession(new AuthSessionDto("token", "ana", List.of(roles), LocalDateTime.now().plusHours(1)));
    }

    @Test
    @DisplayName("constructor needs a service; a null context falls back to the shared one")
    void constructor() {
        assertThrows(IllegalArgumentException.class, () -> new ClientAppointmentController(null));
        ClientAppointmentController fallback = new ClientAppointmentController(service, null);
        assertSame(ClientSessionContext.getInstance(), fallback.getSessionContext());
        assertSame(ClientSessionContext.getInstance(), new ClientAppointmentController(service).getSessionContext());
        assertSame(service, fallback.getAppointmentService());
    }

    @Test
    @DisplayName("the CIP is trimmed and a blank CIP is stored as missing")
    void sessionCip() {
        assertEquals(CIP, controller.getSessionPatientCip());
        controller.setSessionPatientCip("  ");
        assertNull(controller.getSessionPatientCip());
        controller.setSessionPatientCip(null);
        assertNull(controller.getSessionPatientCip());
    }

    @Test
    @DisplayName("CU01 sends the session CIP and returns only own appointments")
    void consult() {
        login(Role.PATIENT);
        List<AppointmentDto> result = controller.consultAppointments();
        assertEquals(CIP, service.lastCip);
        assertEquals(1, result.size());
        assertEquals("APT-0001", result.get(0).appointmentId());
    }

    @Test
    @DisplayName("CU01 is open to a physician (own agenda) and handles a null answer")
    void consultAsPhysician() {
        login(Role.PHYSICIAN);
        assertEquals(1, controller.consultAppointments().size());
        service.returnNullList = true;
        assertTrue(controller.consultAppointments().isEmpty());
    }

    @Test
    @DisplayName("no session, wrong role or missing CIP are refused before calling the server")
    void refused() {
        assertThrows(IllegalStateException.class, () -> controller.consultAppointments());
        login(Role.ADMINISTRATIVE_STAFF);
        assertThrows(IllegalStateException.class, () -> controller.consultAppointments());
        login(Role.PATIENT);
        controller.setSessionPatientCip(null);
        assertThrows(IllegalStateException.class, () -> controller.consultAppointments());
        assertNull(service.lastCip);
    }

    @Test
    @DisplayName("CU02 confirms; a physician-only session cannot (D-018)")
    void confirm() {
        login(Role.PHYSICIAN);
        assertThrows(IllegalStateException.class, () -> controller.confirmAppointment("APT-0001"));
        login(Role.PATIENT);
        assertThrows(IllegalArgumentException.class, () -> controller.confirmAppointment(null));
        assertEquals(AppointmentStatus.CONFIRMED, controller.confirmAppointment(" APT-0001 ").status());
        assertEquals("APT-0001", service.lastAppointmentId);
        assertEquals(CIP, service.lastCip);
    }

    @Test
    @DisplayName("CU03 parses the date, sends the CIP and the reason")
    void reschedule() {
        login(Role.PATIENT);
        AppointmentDto result = controller.requestReschedule("APT-0001", "2026-12-28 10:15", " Exam week ");
        assertEquals(AppointmentStatus.RESCHEDULE_REQUESTED, result.status());
        assertEquals(LocalDateTime.of(2026, 12, 28, 10, 15), service.lastReschedule.requestedTime());
        assertEquals("Exam week", service.lastReschedule.justification());
        assertEquals(CIP, service.lastCip);
    }

    @Test
    @DisplayName("CU03 validates the input before calling the server")
    void rescheduleInvalid() {
        login(Role.PATIENT);
        assertThrows(IllegalArgumentException.class,
                () -> controller.requestReschedule(" ", "2026-12-28 10:15", "Reason"));
        assertThrows(IllegalArgumentException.class, () -> controller.requestReschedule("APT-0001", "", "Reason"));
        assertThrows(IllegalArgumentException.class,
                () -> controller.requestReschedule("APT-0001", "28/12/2026", "Reason"));
        assertThrows(IllegalArgumentException.class,
                () -> controller.requestReschedule("APT-0001", "2026-12-28 10:15", null));
        assertNull(service.lastReschedule);
    }

    @Test
    @DisplayName("CU04 cancels with the reason; a missing reason is refused")
    void cancel() {
        login(Role.PATIENT, Role.PHYSICIAN);
        assertThrows(IllegalArgumentException.class, () -> controller.cancelAppointment("APT-0001", " "));
        AppointmentDto result = controller.cancelAppointment("APT-0001", "Feeling better");
        assertEquals(AppointmentStatus.CANCELLED, result.status());
        assertEquals("Feeling better", service.lastJustification);
    }

    @Test
    @DisplayName("server errors reach the caller")
    void serverError() {
        login(Role.PATIENT);
        service.failure = new IllegalStateException("Only scheduled appointments can be confirmed");
        assertThrows(IllegalStateException.class, () -> controller.confirmAppointment("APT-0001"));
    }
}
