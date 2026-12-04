package es.uclm.esi.iso2.server.appointments.service;

/**
 * UNAUTHORIZED_ACCESS of the CU02–CU04 analysis: the caller tried to act on an appointment that is not their own.
 * Patient self-service is limited to the patient's own care (D-018).
 */
public class UnauthorizedAppointmentAccessException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public UnauthorizedAppointmentAccessException(String message) {
        super(message);
    }
}
