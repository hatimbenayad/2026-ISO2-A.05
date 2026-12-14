package es.uclm.esi.iso2.server.appointments.service;

import es.uclm.esi.iso2.common.access.domain.AuthSession;
import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.appointments.AppointmentDto;
import es.uclm.esi.iso2.common.appointments.AppointmentRequestDto;
import es.uclm.esi.iso2.common.appointments.AppointmentStatus;
import es.uclm.esi.iso2.common.appointments.IAppointmentService;
import es.uclm.esi.iso2.common.appointments.RescheduleRequestDto;
import es.uclm.esi.iso2.common.patients.domain.Patient;
import es.uclm.esi.iso2.server.appointments.domain.Appointment;
import es.uclm.esi.iso2.server.appointments.persistence.IAppointmentRepository;
import es.uclm.esi.iso2.server.patients.persistence.IPatientRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * AppointmentController of the CU01–CU04 analysis: patient self-service over their own appointments. A patient
 * consults their agenda (CU01), confirms a scheduled booking (CU02), asks Admissions for another date (CU03) and
 * cancels an appointment (CU04).
 *
 * <p><b>Own-care RBAC boundary (D-018).</b> Every operation is limited to the appointments whose CIP is the caller's
 * own CIP; acting on someone else's appointment throws {@link UnauthorizedAppointmentAccessException}. The overloads
 * that take an {@link AuthSession} also check the role: CU01 accepts any role that includes PATIENT (a physician
 * consulting their own agenda), while CU02–CU04 are patient-only personal actions and need the PATIENT role itself.
 * Nothing is ever deleted (D-015).</p>
 */
public final class AppointmentService implements IAppointmentService {
    private final IAppointmentRepository appointmentRepository;
    private final IPatientRepository patientRepository;
    private final AdmissionsRescheduleQueue rescheduleQueue;
    private final Clock clock;
    private final AtomicInteger appointmentSequence = new AtomicInteger();

    public AppointmentService(IAppointmentRepository appointmentRepository, IPatientRepository patientRepository,
            AdmissionsRescheduleQueue rescheduleQueue) {
        this(appointmentRepository, patientRepository, rescheduleQueue, Clock.systemDefaultZone());
    }

    /** The clock is a parameter so that the tests can fix the audit timestamps. */
    public AppointmentService(IAppointmentRepository appointmentRepository, IPatientRepository patientRepository,
            AdmissionsRescheduleQueue rescheduleQueue, Clock clock) {
        this.appointmentRepository = Objects.requireNonNull(appointmentRepository, "appointmentRepository");
        this.patientRepository = Objects.requireNonNull(patientRepository, "patientRepository");
        this.rescheduleQueue = Objects.requireNonNull(rescheduleQueue, "rescheduleQueue");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    // ---------------------------------------------------------------- new request

    /**
     * Registers a patient's request for an appointment in status REQUESTED; Admissions later gives it a slot.
     *
     * @throws IllegalArgumentException if the request or the modality is missing, or the preferred range ends
     *         before it starts
     * @throws NoSuchElementException if no patient has that CIP
     * @throws IllegalStateException if the patient is discharged
     */
    @Override
    public AppointmentDto requestAppointment(AppointmentRequestDto request) {
        if (request == null) {
            throw new IllegalArgumentException("Request cannot be null");
        }
        String cip = requireText(request.patientCip(), "Patient CIP");
        requireText(request.modality(), "Modality");
        if (request.preferredDateRangeStart() != null && request.preferredDateRangeEnd() != null
                && request.preferredDateRangeEnd().isBefore(request.preferredDateRangeStart())) {
            throw new IllegalArgumentException("The preferred date range ends before it starts");
        }
        findActivePatient(cip);
        Appointment appointment = new Appointment(nextAppointmentId(), cip, null, null, null,
                AppointmentStatus.REQUESTED);
        appointmentRepository.save(appointment);
        return appointment.toDto();
    }

    // ---------------------------------------------------------------- CU01

    /**
     * CU01: the patient's own appointments in every status, earliest first. Empty when there are none.
     *
     * @throws IllegalArgumentException if the CIP is missing
     * @throws NoSuchElementException if no patient has that CIP
     * @throws IllegalStateException if the patient is discharged
     */
    @Override
    public List<AppointmentDto> getPatientAppointments(String patientCip) {
        String cip = requireText(patientCip, "Patient CIP");
        findActivePatient(cip);
        return appointmentRepository.findByPatientCip(cip).stream().map(Appointment::toDto).toList();
    }

    /** CU01 with the role check: any role that includes PATIENT, so a physician sees their own agenda. */
    public List<AppointmentDto> getPatientAppointments(AuthSession session, String sessionPatientCip) {
        requireRole(session, false);
        return getPatientAppointments(sessionPatientCip);
    }

    // ---------------------------------------------------------------- CU02

    /**
     * CU02: the patient confirms their own SCHEDULED appointment; the confirmation time is recorded.
     *
     * @throws IllegalArgumentException if an id is missing
     * @throws NoSuchElementException if the appointment does not exist
     * @throws UnauthorizedAppointmentAccessException if the appointment belongs to another patient
     * @throws IllegalStateException if the appointment is not SCHEDULED
     */
    @Override
    public AppointmentDto confirmAppointment(String appointmentId, String patientCip) {
        Appointment appointment = requireOwnAppointment(appointmentId, patientCip);
        appointment.confirm(now());
        appointmentRepository.update(appointment);
        return appointment.toDto();
    }

    /** CU02 with the role check: patient-only action (D-018). */
    public AppointmentDto confirmAppointment(AuthSession session, String appointmentId, String sessionPatientCip) {
        requireRole(session, true);
        return confirmAppointment(appointmentId, sessionPatientCip);
    }

    // ---------------------------------------------------------------- CU03

    /**
     * The contract's request carries no caller CIP, so ownership cannot be checked here and the call is refused
     * (deny by default, D-018). Use {@link #requestReschedule(RescheduleRequestDto, String)}.
     *
     * @throws UnauthorizedAppointmentAccessException always
     */
    @Override
    public AppointmentDto requestReschedule(RescheduleRequestDto request) {
        throw new UnauthorizedAppointmentAccessException(
                "A reschedule request needs the caller's CIP to check the own-care boundary (D-018)");
    }

    /**
     * CU03: marks the patient's own SCHEDULED or CONFIRMED appointment as RESCHEDULE_REQUESTED and places the request
     * in the Admissions queue. The original slot stays booked until Admissions approves the change.
     *
     * @throws IllegalArgumentException if a field is missing or the requested time is not in the future
     * @throws NoSuchElementException if the appointment does not exist
     * @throws UnauthorizedAppointmentAccessException if the appointment belongs to another patient
     * @throws IllegalStateException if the appointment is not SCHEDULED or CONFIRMED
     */
    @Override
    public AppointmentDto requestReschedule(RescheduleRequestDto request, String patientCip) {
        if (request == null) {
            throw new IllegalArgumentException("Request cannot be null");
        }
        String justification = requireText(request.justification(), "Justification");
        LocalDateTime now = now();
        if (!request.requestedTime().isAfter(now)) {
            throw new IllegalArgumentException("The requested time must be in the future");
        }
        Appointment appointment = requireOwnAppointment(request.appointmentId(), patientCip);
        LocalDateTime currentTime = appointment.getScheduledTime();
        appointment.markRescheduleRequested(request.requestedTime(), justification, now);
        appointmentRepository.update(appointment);
        rescheduleQueue.submitRequest(new PendingRescheduleRequest(rescheduleQueue.nextRequestId(),
                appointment.getAppointmentId(), appointment.getPatientCip(), currentTime, request.requestedTime(),
                justification, now));
        return appointment.toDto();
    }

    /** CU03 with the role check: patient-only action (D-018). */
    public AppointmentDto requestReschedule(AuthSession session, RescheduleRequestDto request,
            String sessionPatientCip) {
        requireRole(session, true);
        return requestReschedule(request, sessionPatientCip);
    }

    // ---------------------------------------------------------------- CU04

    /**
     * CU04: soft-cancels the patient's own appointment with the reason and the time; the record is kept (D-015).
     *
     * @throws IllegalArgumentException if an id or the justification is missing
     * @throws NoSuchElementException if the appointment does not exist
     * @throws UnauthorizedAppointmentAccessException if the appointment belongs to another patient
     * @throws IllegalStateException if the appointment is already CANCELLED or COMPLETED
     */
    @Override
    public AppointmentDto cancelAppointment(String appointmentId, String patientCip, String justification) {
        String reason = requireText(justification, "Justification");
        Appointment appointment = requireOwnAppointment(appointmentId, patientCip);
        appointment.cancel(reason, now());
        appointmentRepository.update(appointment);
        return appointment.toDto();
    }

    /** CU04 with the role check: patient-only action (D-018). */
    public AppointmentDto cancelAppointment(AuthSession session, String appointmentId, String sessionPatientCip,
            String justification) {
        requireRole(session, true);
        return cancelAppointment(appointmentId, sessionPatientCip, justification);
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Role part of the boundary. With {@code patientRoleOnly} the session must list PATIENT itself (CU02–CU04 are
     * excluded from the clinical role); otherwise any role that includes PATIENT is enough (CU01).
     *
     * @throws UnauthorizedAppointmentAccessException if the session is missing, expired or lacks the role
     */
    private void requireRole(AuthSession session, boolean patientRoleOnly) {
        if (session == null) {
            throw new UnauthorizedAppointmentAccessException("An authenticated session is required");
        }
        LocalDateTime now = now();
        boolean allowed = patientRoleOnly
                ? !session.isExpired(now) && session.getRoles().contains(Role.PATIENT)
                : session.allows(Role.PATIENT, now);
        if (!allowed) {
            throw new UnauthorizedAppointmentAccessException(
                    "The session of " + session.getUsername() + " cannot use patient self-service here");
        }
    }

    private Appointment requireOwnAppointment(String appointmentId, String patientCip) {
        String id = requireText(appointmentId, "Appointment ID");
        String cip = requireText(patientCip, "Patient CIP");
        Appointment appointment = appointmentRepository.findById(id);
        if (appointment == null) {
            throw new NoSuchElementException("Appointment not found: " + id);
        }
        if (!appointment.belongsTo(cip)) {
            throw new UnauthorizedAppointmentAccessException(
                    "Appointment " + id + " does not belong to the authenticated patient");
        }
        return appointment;
    }

    /** The CIP is the patient's health card number. */
    private Patient findActivePatient(String cip) {
        Patient patient = patientRepository.findAll().stream()
                .filter(candidate -> cip.equals(candidate.getHealthCardNumber()))
                .findFirst()
                .orElseThrow(() -> new NoSuchElementException("No patient with CIP " + cip));
        if (!patient.isActive()) {
            throw new IllegalStateException("The patient with CIP " + cip + " is discharged");
        }
        return patient;
    }

    private String nextAppointmentId() {
        String id;
        do {
            id = String.format("APT-%04d", appointmentSequence.incrementAndGet());
        } while (appointmentRepository.existsById(id));
        return id;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private static String requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " cannot be null or blank");
        }
        return value.trim();
    }
}
