package es.uclm.esi.iso2.server.appointments.service;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * A reschedule request waiting in the Admissions queue (CU03 step 5) until administrative staff approve or reject it
 * (CU21). The original slot is kept so staff can see what the patient wants to move.
 */
public record PendingRescheduleRequest(
        String requestId,
        String appointmentId,
        String patientCip,
        LocalDateTime currentTime,
        LocalDateTime requestedTime,
        String justification,
        LocalDateTime submittedAt
) {
    public PendingRescheduleRequest {
        Objects.requireNonNull(requestId, "requestId");
        Objects.requireNonNull(appointmentId, "appointmentId");
        Objects.requireNonNull(patientCip, "patientCip");
        Objects.requireNonNull(requestedTime, "requestedTime");
        Objects.requireNonNull(submittedAt, "submittedAt");
    }
}
