package es.uclm.esi.iso2.server.audit.service;

/** Why an audit, backup or adapter operation was refused. */
public enum AuditFailureReason {
    MISSING_DATA,
    INVALID_PERIOD,
    INVALID_ENDPOINT_CONFIG,
    BACKUP_FAILED
}
