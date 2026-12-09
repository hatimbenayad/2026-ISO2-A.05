package es.uclm.esi.iso2.server.admin.service;

public class AdminException extends Exception {
    private final AdminFailureReason reason;

    public AdminException(AdminFailureReason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public AdminFailureReason getReason() {
        return reason;
    }
}
