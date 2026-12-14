package es.uclm.esi.iso2.server.appointments.domain;

import es.uclm.esi.iso2.common.appointments.AppointmentDto;
import es.uclm.esi.iso2.common.appointments.AppointmentStatus;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Appointment entity of the analysis (CU01–CU04). It keeps the audit timestamps of every patient action and is never
 * deleted: a cancellation only changes the status and records when and why (D-015).
 */
public final class Appointment {
    /** Statuses from which the patient may still ask for a new date (CU03). */
    private static final Set<AppointmentStatus> RESCHEDULABLE =
            EnumSet.of(AppointmentStatus.SCHEDULED, AppointmentStatus.CONFIRMED);
    /** Statuses in which the appointment is closed and cannot be cancelled again (CU04). */
    private static final Set<AppointmentStatus> CLOSED =
            EnumSet.of(AppointmentStatus.CANCELLED, AppointmentStatus.COMPLETED);

    private final String appointmentId;
    private final String patientCip;
    private final String orderNumber;
    private LocalDateTime scheduledTime;
    private String roomNumber;
    private AppointmentStatus status;
    private LocalDateTime confirmedAt;
    private LocalDateTime rescheduleRequestedAt;
    private LocalDateTime requestedTime;
    private String rescheduleJustification;
    private LocalDateTime cancelledAt;
    private String cancellationReason;

    public Appointment(String appointmentId, String patientCip, String orderNumber, LocalDateTime scheduledTime,
            String roomNumber, AppointmentStatus status) {
        this.appointmentId = Objects.requireNonNull(appointmentId, "appointmentId");
        this.patientCip = Objects.requireNonNull(patientCip, "patientCip");
        this.status = Objects.requireNonNull(status, "status");
        this.orderNumber = orderNumber;
        this.scheduledTime = scheduledTime;
        this.roomNumber = roomNumber;
    }

    /** A booking that Admissions has already placed in a slot and room, waiting for the patient (CU02). */
    public static Appointment scheduled(String appointmentId, String patientCip, String orderNumber,
            LocalDateTime scheduledTime, String roomNumber) {
        return new Appointment(appointmentId, patientCip, orderNumber,
                Objects.requireNonNull(scheduledTime, "scheduledTime"), roomNumber, AppointmentStatus.SCHEDULED);
    }

    /** True when the appointment belongs to the patient with that CIP (own-care boundary, D-018). */
    public boolean belongsTo(String cip) {
        return patientCip.equals(cip);
    }

    /**
     * CU02 step 4: the patient confirms they will attend.
     *
     * @throws IllegalStateException if the appointment is not SCHEDULED
     */
    public void confirm(LocalDateTime now) {
        if (status != AppointmentStatus.SCHEDULED) {
            throw new IllegalStateException(
                    "Only scheduled appointments can be confirmed; appointment " + appointmentId + " is " + status);
        }
        status = AppointmentStatus.CONFIRMED;
        confirmedAt = Objects.requireNonNull(now, "now");
    }

    /**
     * CU03 step 4: the patient asks for another date. The current booking stays linked until Admissions approves
     * the change, so the scheduled time and room are not touched here.
     *
     * @throws IllegalStateException if the appointment is not SCHEDULED or CONFIRMED
     */
    public void markRescheduleRequested(LocalDateTime newTime, String justification, LocalDateTime now) {
        if (!RESCHEDULABLE.contains(status)) {
            throw new IllegalStateException("Only scheduled or confirmed appointments can be rescheduled; appointment "
                    + appointmentId + " is " + status);
        }
        status = AppointmentStatus.RESCHEDULE_REQUESTED;
        requestedTime = Objects.requireNonNull(newTime, "newTime");
        rescheduleJustification = justification;
        rescheduleRequestedAt = Objects.requireNonNull(now, "now");
    }

    /**
     * CU04 step 4: soft cancellation; the record stays stored with the reason and the time (D-015).
     *
     * @throws IllegalStateException if the appointment is already CANCELLED or COMPLETED
     */
    public void cancel(String justification, LocalDateTime now) {
        if (CLOSED.contains(status)) {
            throw new IllegalStateException(
                    "Appointment " + appointmentId + " is " + status + " and cannot be cancelled");
        }
        status = AppointmentStatus.CANCELLED;
        cancellationReason = justification;
        cancelledAt = Objects.requireNonNull(now, "now");
    }

    public AppointmentDto toDto() {
        return new AppointmentDto(appointmentId, patientCip, orderNumber, scheduledTime, status, roomNumber,
                cancellationReason);
    }

    public String getAppointmentId() {
        return appointmentId;
    }

    public String getPatientCip() {
        return patientCip;
    }

    public String getOrderNumber() {
        return orderNumber;
    }

    public LocalDateTime getScheduledTime() {
        return scheduledTime;
    }

    public String getRoomNumber() {
        return roomNumber;
    }

    public AppointmentStatus getStatus() {
        return status;
    }

    public LocalDateTime getConfirmedAt() {
        return confirmedAt;
    }

    public LocalDateTime getRescheduleRequestedAt() {
        return rescheduleRequestedAt;
    }

    public LocalDateTime getRequestedTime() {
        return requestedTime;
    }

    public String getRescheduleJustification() {
        return rescheduleJustification;
    }

    public LocalDateTime getCancelledAt() {
        return cancelledAt;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Appointment)) {
            return false;
        }
        return appointmentId.equals(((Appointment) other).appointmentId);
    }

    @Override
    public int hashCode() {
        return appointmentId.hashCode();
    }
}
