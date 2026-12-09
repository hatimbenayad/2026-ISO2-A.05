package es.uclm.esi.iso2.server.audit.domain;

import es.uclm.esi.iso2.common.admin.AuditEntryDto;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * One line of the security audit trail. All fields are final and there are no setters, so an entry cannot be
 * changed once it has been written.
 */
public final class AuditEntry {
    private final String auditId;
    private final String actorId;
    private final String action;
    private final String entityAffected;
    private final LocalDateTime timestamp;
    private final String ipAddress;

    /**
     * @param entityAffected identifier of the affected object; may be {@code null}
     * @param ipAddress address of the caller; may be {@code null} for actions started by the system
     * @throws IllegalArgumentException if the id, actor or action is missing or blank, or the time is missing
     */
    public AuditEntry(String auditId, String actorId, String action, String entityAffected,
            LocalDateTime timestamp, String ipAddress) {
        this.auditId = requireText(auditId, "audit id");
        this.actorId = requireText(actorId, "actor");
        this.action = requireText(action, "action");
        this.entityAffected = entityAffected;
        this.timestamp = Objects.requireNonNull(timestamp, "timestamp");
        this.ipAddress = ipAddress;
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("The " + name + " of an audit entry is required");
        }
        return value.strip();
    }

    public AuditEntryDto toDto() {
        return new AuditEntryDto(auditId, actorId, action, entityAffected, timestamp, ipAddress);
    }

    public String getAuditId() {
        return auditId;
    }

    public String getActorId() {
        return actorId;
    }

    public String getAction() {
        return action;
    }

    public String getEntityAffected() {
        return entityAffected;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public String getIpAddress() {
        return ipAddress;
    }
}
