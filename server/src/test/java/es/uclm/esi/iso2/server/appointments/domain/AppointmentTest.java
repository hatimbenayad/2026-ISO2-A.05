package es.uclm.esi.iso2.server.appointments.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.appointments.AppointmentDto;
import es.uclm.esi.iso2.common.appointments.AppointmentStatus;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Appointment entity")
class AppointmentTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 10, 0);
    private static final LocalDateTime SLOT = NOW.plusDays(3);

    private static Appointment withStatus(AppointmentStatus status) {
        return new Appointment("APT-0001", "CLM-0001", "ORD-1", SLOT, "RX-1", status);
    }

    @Test
    @DisplayName("scheduled() creates a SCHEDULED appointment with all its data")
    void scheduledFactory() {
        Appointment appointment = Appointment.scheduled("APT-0001", "CLM-0001", "ORD-1", SLOT, "RX-1");
        assertEquals("APT-0001", appointment.getAppointmentId());
        assertEquals("CLM-0001", appointment.getPatientCip());
        assertEquals("ORD-1", appointment.getOrderNumber());
        assertEquals(SLOT, appointment.getScheduledTime());
        assertEquals("RX-1", appointment.getRoomNumber());
        assertEquals(AppointmentStatus.SCHEDULED, appointment.getStatus());
        assertNull(appointment.getConfirmedAt());
        assertNull(appointment.getCancelledAt());
        assertNull(appointment.getCancellationReason());
        assertNull(appointment.getRequestedTime());
        assertNull(appointment.getRescheduleJustification());
        assertNull(appointment.getRescheduleRequestedAt());
    }

    @Test
    @DisplayName("required fields cannot be null")
    void requiredFields() {
        assertThrows(NullPointerException.class,
                () -> new Appointment(null, "CLM-0001", null, null, null, AppointmentStatus.REQUESTED));
        assertThrows(NullPointerException.class,
                () -> new Appointment("APT-0001", null, null, null, null, AppointmentStatus.REQUESTED));
        assertThrows(NullPointerException.class,
                () -> new Appointment("APT-0001", "CLM-0001", null, null, null, null));
        assertThrows(NullPointerException.class,
                () -> Appointment.scheduled("APT-0001", "CLM-0001", null, null, null));
    }

    @Test
    @DisplayName("belongsTo compares the CIP exactly")
    void belongsTo() {
        Appointment appointment = withStatus(AppointmentStatus.SCHEDULED);
        assertTrue(appointment.belongsTo("CLM-0001"));
        assertFalse(appointment.belongsTo("CLM-0002"));
        assertFalse(appointment.belongsTo(null));
    }

    @Test
    @DisplayName("confirm only from SCHEDULED")
    void confirm() {
        Appointment appointment = withStatus(AppointmentStatus.SCHEDULED);
        appointment.confirm(NOW);
        assertEquals(AppointmentStatus.CONFIRMED, appointment.getStatus());
        assertEquals(NOW, appointment.getConfirmedAt());
        for (AppointmentStatus status : AppointmentStatus.values()) {
            if (status != AppointmentStatus.SCHEDULED) {
                assertThrows(IllegalStateException.class, () -> withStatus(status).confirm(NOW));
            }
        }
    }

    @Test
    @DisplayName("reschedule request only from SCHEDULED or CONFIRMED, keeping the slot")
    void rescheduleRequest() {
        for (AppointmentStatus status : AppointmentStatus.values()) {
            Appointment appointment = withStatus(status);
            if (status == AppointmentStatus.SCHEDULED || status == AppointmentStatus.CONFIRMED) {
                appointment.markRescheduleRequested(NOW.plusDays(9), "Trip", NOW);
                assertEquals(AppointmentStatus.RESCHEDULE_REQUESTED, appointment.getStatus());
                assertEquals(SLOT, appointment.getScheduledTime());
                assertEquals(NOW.plusDays(9), appointment.getRequestedTime());
                assertEquals("Trip", appointment.getRescheduleJustification());
                assertEquals(NOW, appointment.getRescheduleRequestedAt());
            } else {
                assertThrows(IllegalStateException.class,
                        () -> appointment.markRescheduleRequested(NOW.plusDays(9), "Trip", NOW));
            }
        }
    }

    @Test
    @DisplayName("cancel from every open state, never from CANCELLED or COMPLETED")
    void cancel() {
        for (AppointmentStatus status : AppointmentStatus.values()) {
            Appointment appointment = withStatus(status);
            if (status == AppointmentStatus.CANCELLED || status == AppointmentStatus.COMPLETED) {
                assertThrows(IllegalStateException.class, () -> appointment.cancel("Reason", NOW));
            } else {
                appointment.cancel("Reason", NOW);
                assertEquals(AppointmentStatus.CANCELLED, appointment.getStatus());
                assertEquals("Reason", appointment.getCancellationReason());
                assertEquals(NOW, appointment.getCancelledAt());
            }
        }
    }

    @Test
    @DisplayName("toDto copies the public data")
    void toDto() {
        Appointment appointment = withStatus(AppointmentStatus.SCHEDULED);
        appointment.cancel("Reason", NOW);
        AppointmentDto dto = appointment.toDto();
        assertEquals(new AppointmentDto("APT-0001", "CLM-0001", "ORD-1", SLOT, AppointmentStatus.CANCELLED, "RX-1",
                "Reason"), dto);
    }

    @Test
    @DisplayName("equality is by appointment id")
    void equality() {
        Appointment a = withStatus(AppointmentStatus.SCHEDULED);
        Appointment sameId = new Appointment("APT-0001", "CLM-0009", null, null, null, AppointmentStatus.REQUESTED);
        Appointment other = new Appointment("APT-0002", "CLM-0001", null, null, null, AppointmentStatus.REQUESTED);
        assertEquals(a, a);
        assertEquals(a, sameId);
        assertEquals(a.hashCode(), sameId.hashCode());
        assertNotEquals(a, other);
        assertNotEquals(a, "APT-0001");
    }
}
