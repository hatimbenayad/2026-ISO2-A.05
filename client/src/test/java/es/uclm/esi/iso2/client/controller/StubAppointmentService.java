package es.uclm.esi.iso2.client.controller;

import es.uclm.esi.iso2.common.appointments.AppointmentDto;
import es.uclm.esi.iso2.common.appointments.AppointmentRequestDto;
import es.uclm.esi.iso2.common.appointments.AppointmentStatus;
import es.uclm.esi.iso2.common.appointments.IAppointmentService;
import es.uclm.esi.iso2.common.appointments.RescheduleRequestDto;
import java.util.ArrayList;
import java.util.List;

/** In-memory fake of the server contract that records what the client sent. */
public class StubAppointmentService implements IAppointmentService {
    public final List<AppointmentDto> appointments = new ArrayList<>();
    public String lastCip;
    public String lastAppointmentId;
    public String lastJustification;
    public RescheduleRequestDto lastReschedule;
    public RuntimeException failure;
    public boolean returnNullList;

    @Override
    public AppointmentDto requestAppointment(AppointmentRequestDto request) {
        throw new UnsupportedOperationException();
    }

    @Override
    public AppointmentDto confirmAppointment(String appointmentId, String patientCip) {
        record(appointmentId, patientCip, null);
        return replace(appointmentId, AppointmentStatus.CONFIRMED, null);
    }

    @Override
    public AppointmentDto requestReschedule(RescheduleRequestDto request) {
        throw new UnsupportedOperationException("The client must send the caller CIP");
    }

    @Override
    public AppointmentDto requestReschedule(RescheduleRequestDto request, String patientCip) {
        record(request.appointmentId(), patientCip, request.justification());
        lastReschedule = request;
        return replace(request.appointmentId(), AppointmentStatus.RESCHEDULE_REQUESTED, null);
    }

    @Override
    public AppointmentDto cancelAppointment(String appointmentId, String patientCip, String justification) {
        record(appointmentId, patientCip, justification);
        return replace(appointmentId, AppointmentStatus.CANCELLED, justification);
    }

    @Override
    public List<AppointmentDto> getPatientAppointments(String patientCip) {
        lastCip = patientCip;
        if (returnNullList) {
            return null;
        }
        return appointments.stream().filter(a -> a.patientCip().equals(patientCip)).toList();
    }

    private void record(String appointmentId, String patientCip, String justification) {
        if (failure != null) {
            throw failure;
        }
        lastAppointmentId = appointmentId;
        lastCip = patientCip;
        lastJustification = justification;
    }

    private AppointmentDto replace(String appointmentId, AppointmentStatus status, String reason) {
        for (int i = 0; i < appointments.size(); i++) {
            AppointmentDto old = appointments.get(i);
            if (old.appointmentId().equals(appointmentId)) {
                AppointmentDto updated = new AppointmentDto(old.appointmentId(), old.patientCip(), old.orderNumber(),
                        old.scheduledTime(), status, old.roomNumber(), reason);
                appointments.set(i, updated);
                return updated;
            }
        }
        throw new IllegalArgumentException("Appointment not found: " + appointmentId);
    }
}
