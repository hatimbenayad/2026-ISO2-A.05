package es.uclm.esi.iso2.common.appointments;

import java.util.List;

public interface IAppointmentService {
    AppointmentDto requestAppointment(AppointmentRequestDto request);
    AppointmentDto confirmAppointment(String appointmentId, String patientCip);
    AppointmentDto requestReschedule(RescheduleRequestDto request);

    /**
     * CU03 with the caller's CIP, so the server can check that the appointment is the caller's own (D-018).
     * {@link RescheduleRequestDto} carries no CIP, which is why this overload exists.
     */
    AppointmentDto requestReschedule(RescheduleRequestDto request, String patientCip);

    AppointmentDto cancelAppointment(String appointmentId, String patientCip, String justification);
    List<AppointmentDto> getPatientAppointments(String patientCip);
}
