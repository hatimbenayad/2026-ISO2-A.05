package es.uclm.esi.iso2.server.appointments.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.appointments.AppointmentStatus;
import es.uclm.esi.iso2.server.appointments.domain.Appointment;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("InMemoryAppointmentRepository")
class InMemoryAppointmentRepositoryTest {
    private static final LocalDateTime T = LocalDateTime.of(2026, 12, 10, 9, 0);

    private InMemoryAppointmentRepository repository;

    @BeforeEach
    void setUp() {
        repository = new InMemoryAppointmentRepository();
    }

    private static Appointment appointment(String id, String cip, LocalDateTime time, AppointmentStatus status) {
        return new Appointment(id, cip, null, time, null, status);
    }

    private static List<String> ids(List<Appointment> appointments) {
        return appointments.stream().map(Appointment::getAppointmentId).toList();
    }

    @Test
    @DisplayName("save then findById and existsById")
    void saveAndFind() {
        Appointment stored = appointment("APT-0001", "CLM-1", T, AppointmentStatus.SCHEDULED);
        repository.save(stored);
        assertSame(stored, repository.findById("APT-0001"));
        assertTrue(repository.existsById("APT-0001"));
        assertNull(repository.findById("APT-0002"));
        assertNull(repository.findById(null));
        assertFalse(repository.existsById("APT-0002"));
        assertFalse(repository.existsById(null));
    }

    @Test
    @DisplayName("save rejects a duplicate id")
    void duplicate() {
        repository.save(appointment("APT-0001", "CLM-1", T, AppointmentStatus.SCHEDULED));
        assertThrows(IllegalArgumentException.class,
                () -> repository.save(appointment("APT-0001", "CLM-2", T, AppointmentStatus.SCHEDULED)));
    }

    @Test
    @DisplayName("update replaces a stored appointment and rejects an unknown one")
    void update() {
        repository.save(appointment("APT-0001", "CLM-1", T, AppointmentStatus.SCHEDULED));
        Appointment replacement = appointment("APT-0001", "CLM-1", T, AppointmentStatus.CONFIRMED);
        repository.update(replacement);
        assertSame(replacement, repository.findById("APT-0001"));
        assertThrows(IllegalArgumentException.class,
                () -> repository.update(appointment("APT-0009", "CLM-1", T, AppointmentStatus.SCHEDULED)));
    }

    @Test
    @DisplayName("findByPatientCip: earliest first, unscheduled last, ties by id")
    void byPatient() {
        repository.save(appointment("APT-0004", "CLM-1", null, AppointmentStatus.REQUESTED));
        repository.save(appointment("APT-0003", "CLM-1", T, AppointmentStatus.SCHEDULED));
        repository.save(appointment("APT-0002", "CLM-1", T, AppointmentStatus.CANCELLED));
        repository.save(appointment("APT-0001", "CLM-1", T.plusDays(1), AppointmentStatus.SCHEDULED));
        repository.save(appointment("APT-0005", "CLM-2", T.minusDays(1), AppointmentStatus.SCHEDULED));

        assertEquals(List.of("APT-0002", "APT-0003", "APT-0001", "APT-0004"),
                ids(repository.findByPatientCip("CLM-1")));
        assertTrue(repository.findByPatientCip("CLM-9").isEmpty());
        assertTrue(repository.findByPatientCip(null).isEmpty());
    }

    @Test
    @DisplayName("findByStatus sorted by id")
    void byStatus() {
        repository.save(appointment("APT-0002", "CLM-1", T, AppointmentStatus.SCHEDULED));
        repository.save(appointment("APT-0001", "CLM-2", T, AppointmentStatus.SCHEDULED));
        repository.save(appointment("APT-0003", "CLM-1", T, AppointmentStatus.CANCELLED));
        assertEquals(List.of("APT-0001", "APT-0002"), ids(repository.findByStatus(AppointmentStatus.SCHEDULED)));
        assertTrue(repository.findByStatus(AppointmentStatus.COMPLETED).isEmpty());
        assertTrue(repository.findByStatus(null).isEmpty());
    }
}
