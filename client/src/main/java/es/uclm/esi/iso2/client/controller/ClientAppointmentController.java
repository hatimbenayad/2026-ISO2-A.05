package es.uclm.esi.iso2.client.controller;

import es.uclm.esi.iso2.client.presentation.PatientAppointmentView;
import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.appointments.AppointmentDto;
import es.uclm.esi.iso2.common.appointments.IAppointmentService;
import es.uclm.esi.iso2.common.appointments.RescheduleRequestDto;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * Client side of the patient self-service use cases CU01–CU04: it takes the patient's CIP from the session (never from
 * a text field), checks the role before calling the server and reports the result to {@link PatientAppointmentView}.
 * CU01 accepts any role that includes PATIENT; CU02–CU04 are patient-only personal actions (D-018).
 */
public class ClientAppointmentController {
    /** Format the patient types the requested date and time in (CU03). */
    public static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final IAppointmentService appointmentService;
    private final ClientSessionContext sessionContext;
    private String sessionPatientCip;
    private PatientAppointmentView view;

    public ClientAppointmentController(IAppointmentService appointmentService, ClientSessionContext sessionContext) {
        if (appointmentService == null) {
            throw new IllegalArgumentException("An appointment service is required");
        }
        this.appointmentService = appointmentService;
        this.sessionContext = sessionContext == null ? ClientSessionContext.getInstance() : sessionContext;
    }

    public ClientAppointmentController(IAppointmentService appointmentService) {
        this(appointmentService, ClientSessionContext.getInstance());
    }

    public void bind(PatientAppointmentView view) {
        this.view = view;
    }

    /** The CIP of the patient who logged in; set after the login (SCU01) together with the session. */
    public void setSessionPatientCip(String patientCip) {
        this.sessionPatientCip = patientCip == null || patientCip.isBlank() ? null : patientCip.trim();
    }

    public String getSessionPatientCip() {
        return sessionPatientCip;
    }

    // ---------------------------------------------------------------- CU01

    /** CU01: loads the patient's own appointments and shows them (empty list when there are none). */
    public List<AppointmentDto> consultAppointments() {
        String cip = requireSession(false);
        List<AppointmentDto> result = appointmentService.getPatientAppointments(cip);
        List<AppointmentDto> appointments = result == null ? List.of() : List.copyOf(result);
        if (view != null) {
            view.showAppointments(appointments);
            view.showFeedback(appointments.isEmpty()
                    ? "You have no appointments"
                    : appointments.size() == 1 ? "1 appointment" : appointments.size() + " appointments");
        }
        return appointments;
    }

    // ---------------------------------------------------------------- CU02

    /** CU02: confirms attendance to a SCHEDULED appointment. */
    public AppointmentDto confirmAppointment(String appointmentId) {
        String id = requireText(appointmentId, "Select an appointment first");
        String cip = requireSession(true);
        AppointmentDto confirmed = appointmentService.confirmAppointment(id, cip);
        consultAppointments();
        if (view != null) {
            view.showConfirmation(confirmed);
        }
        return confirmed;
    }

    // ---------------------------------------------------------------- CU03

    /**
     * CU03: asks Admissions for another date. The text must follow {@link #DATE_TIME_FORMAT}; the server checks that
     * the time is in the future.
     */
    public AppointmentDto requestReschedule(String appointmentId, String requestedTime, String justification) {
        String id = requireText(appointmentId, "Select an appointment first");
        LocalDateTime when = parseDateTime(requestedTime);
        String reason = requireText(justification, "Justification is required");
        String cip = requireSession(true);
        AppointmentDto updated = appointmentService.requestReschedule(new RescheduleRequestDto(id, when, reason), cip);
        consultAppointments();
        if (view != null) {
            view.showRequestPending(updated);
        }
        return updated;
    }

    // ---------------------------------------------------------------- CU04

    /** CU04: cancels an appointment with a reason; it stays visible as CANCELLED (D-015). */
    public AppointmentDto cancelAppointment(String appointmentId, String justification) {
        String id = requireText(appointmentId, "Select an appointment first");
        String reason = requireText(justification, "Justification is required");
        String cip = requireSession(true);
        AppointmentDto cancelled = appointmentService.cancelAppointment(id, cip, reason);
        consultAppointments();
        if (view != null) {
            view.showCancellation(cancelled);
        }
        return cancelled;
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Checks the session and returns the caller's CIP. With {@code patientRoleOnly} the session must list PATIENT
     * itself; otherwise any role that includes PATIENT is enough.
     */
    private String requireSession(boolean patientRoleOnly) {
        if (!sessionContext.isAuthenticated()) {
            throw new IllegalStateException("An authenticated session is required");
        }
        boolean allowed = patientRoleOnly
                ? sessionContext.getRoles().contains(Role.PATIENT)
                : sessionContext.hasRole(Role.PATIENT);
        if (!allowed) {
            throw new IllegalStateException("This action is only available to patients for their own care");
        }
        if (sessionPatientCip == null) {
            throw new IllegalStateException("The session has no patient CIP");
        }
        return sessionPatientCip;
    }

    static LocalDateTime parseDateTime(String text) {
        String value = requireText(text, "New date and time are required");
        try {
            return LocalDateTime.parse(value, DATE_TIME_FORMAT);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Use the format yyyy-MM-dd HH:mm", exception);
        }
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    public IAppointmentService getAppointmentService() {
        return appointmentService;
    }

    public ClientSessionContext getSessionContext() {
        return sessionContext;
    }
}
