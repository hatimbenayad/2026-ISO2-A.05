package es.uclm.esi.iso2.server.appointments.persistence;

import es.uclm.esi.iso2.common.appointments.AppointmentStatus;
import es.uclm.esi.iso2.server.appointments.domain.Appointment;
import java.util.List;

/** Storage of the patient appointments (CU01–CU04). There is no delete operation (D-015). */
public interface IAppointmentRepository {
    /** {@code null} when no appointment was stored with that id. */
    Appointment findById(String appointmentId);

    /**
     * The appointments of the patient, cancelled ones included (D-015), earliest scheduled time first; appointments
     * without a time yet go last, and ties keep the order of their ids. Empty when the patient has none.
     */
    List<Appointment> findByPatientCip(String patientCip);

    /** The appointments in that status, sorted by id. Empty when there are none. */
    List<Appointment> findByStatus(AppointmentStatus status);

    /**
     * Stores a new appointment.
     *
     * @throws IllegalArgumentException if an appointment with the same id is already stored
     */
    void save(Appointment appointment);

    /**
     * Replaces the stored appointment that has the same id.
     *
     * @throws IllegalArgumentException if no appointment with that id is stored
     */
    void update(Appointment appointment);

    boolean existsById(String appointmentId);
}
