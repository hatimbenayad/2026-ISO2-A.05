package es.uclm.esi.iso2.server.audit.domain;

import java.time.LocalDateTime;
import java.util.Objects;

/** A database snapshot taken on request. The snapshot is copied in and out, so it cannot be changed afterwards. */
public final class DatabaseBackup {
    private final String backupId;
    private final String requestedBy;
    private final LocalDateTime takenAt;
    private final BackupStatus status;
    private final byte[] snapshot;

    private DatabaseBackup(String backupId, String requestedBy, LocalDateTime takenAt, BackupStatus status,
            byte[] snapshot) {
        this.backupId = Objects.requireNonNull(backupId, "backupId");
        this.requestedBy = Objects.requireNonNull(requestedBy, "requestedBy");
        this.takenAt = Objects.requireNonNull(takenAt, "takenAt");
        this.status = status;
        this.snapshot = snapshot;
    }

    public static DatabaseBackup completed(String backupId, String requestedBy, LocalDateTime takenAt,
            byte[] snapshot) {
        return new DatabaseBackup(backupId, requestedBy, takenAt, BackupStatus.COMPLETED,
                Objects.requireNonNull(snapshot, "snapshot").clone());
    }

    public static DatabaseBackup failed(String backupId, String requestedBy, LocalDateTime takenAt) {
        return new DatabaseBackup(backupId, requestedBy, takenAt, BackupStatus.FAILED, new byte[0]);
    }

    public String getBackupId() {
        return backupId;
    }

    public String getRequestedBy() {
        return requestedBy;
    }

    public LocalDateTime getTakenAt() {
        return takenAt;
    }

    public BackupStatus getStatus() {
        return status;
    }

    public int getSizeBytes() {
        return snapshot.length;
    }

    /** A copy of the snapshot; empty for a failed backup. */
    public byte[] getSnapshot() {
        return snapshot.clone();
    }
}
