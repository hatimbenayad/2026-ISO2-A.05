package es.uclm.esi.iso2.server.appointments.persistence;

import es.uclm.esi.iso2.common.appointments.AppointmentStatus;
import es.uclm.esi.iso2.server.appointments.domain.Appointment;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps the appointments in memory until the team chooses the database (D-030): only a thread-safe map, no SQL.
 */
public class InMemoryAppointmentRepository implements IAppointmentRepository {
    private static final Comparator<Appointment> BY_TIME_THEN_ID =
            Comparator.comparing(Appointment::getScheduledTime,
                            Comparator.nullsLast(Comparator.<LocalDateTime>naturalOrder()))
                    .thenComparing(Appointment::getAppointmentId);

    private final ConcurrentHashMap<String, Appointment> appointments = new ConcurrentHashMap<>();

    @Override
    public Appointment findById(String appointmentId) {
        return appointmentId == null ? null : appointments.get(appointmentId);
    }

    @Override
    public List<Appointment> findByPatientCip(String patientCip) {
        if (patientCip == null) {
            return List.of();
        }
        return appointments.values().stream()
                .filter(appointment -> appointment.belongsTo(patientCip))
                .sorted(BY_TIME_THEN_ID)
                .toList();
    }

    @Override
    public List<Appointment> findByStatus(AppointmentStatus status) {
        if (status == null) {
            return List.of();
        }
        return appointments.values().stream()
                .filter(appointment -> appointment.getStatus() == status)
                .sorted(Comparator.comparing(Appointment::getAppointmentId))
                .toList();
    }

    @Override
    public void save(Appointment appointment) {
        String id = Objects.requireNonNull(appointment.getAppointmentId(), "appointmentId");
        // putIfAbsent is atomic, so two threads saving the same id cannot both succeed
        if (appointments.putIfAbsent(id, appointment) != null) {
            throw new IllegalArgumentException("The appointment " + id + " is already stored");
        }
    }

    @Override
    public void update(Appointment appointment) {
        String id = Objects.requireNonNull(appointment.getAppointmentId(), "appointmentId");
        if (appointments.replace(id, appointment) == null) {
            throw new IllegalArgumentException("The appointment " + id + " is not stored");
        }
    }

    @Override
    public boolean existsById(String appointmentId) {
        return appointmentId != null && appointments.containsKey(appointmentId);
    }
}
