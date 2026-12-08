package es.uclm.esi.iso2.server.audit.service;

/** Error of the audit services, with the reason it happened. */
public class AuditException extends Exception {
    private static final long serialVersionUID = 1L;

    private final AuditFailureReason reason;

    public AuditException(AuditFailureReason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public AuditFailureReason getReason() {
        return reason;
    }
}
