package es.uclm.esi.iso2.server.audit.service;

import es.uclm.esi.iso2.server.audit.domain.DatabaseBackup;
import es.uclm.esi.iso2.server.audit.persistence.IBackupRepository;
import es.uclm.esi.iso2.server.audit.persistence.ISnapshotSource;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/** Database snapshot backup trigger (CU30). Every backup, failed ones included, is kept and audited. */
public final class BackupService {
    private final IBackupRepository backups;
    private final ISnapshotSource source;
    private final AuditTrailService auditTrail;
    private final Clock clock;

    public BackupService(IBackupRepository backups, ISnapshotSource source, AuditTrailService auditTrail) {
        this(backups, source, auditTrail, Clock.systemDefaultZone());
    }

    public BackupService(IBackupRepository backups, ISnapshotSource source, AuditTrailService auditTrail,
            Clock clock) {
        this.backups = Objects.requireNonNull(backups, "backups");
        this.source = Objects.requireNonNull(source, "source");
        this.auditTrail = Objects.requireNonNull(auditTrail, "auditTrail");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Takes a snapshot of the current data and keeps it as a new backup.
     *
     * @throws AuditException MISSING_DATA if the administrator is missing, BACKUP_FAILED if the snapshot cannot be
     *         taken; the failed backup is still kept and audited
     */
    public synchronized DatabaseBackup triggerBackup(String administratorId) throws AuditException {
        if (administratorId == null || administratorId.isBlank()) {
            throw new AuditException(AuditFailureReason.MISSING_DATA);
        }
        String administrator = administratorId.strip();
        String id = backups.nextId();
        LocalDateTime now = LocalDateTime.now(clock);
        byte[] snapshot;
        try {
            snapshot = source.exportSnapshot();
        } catch (RuntimeException e) {
            snapshot = null;
        }
        if (snapshot == null) {
            backups.save(DatabaseBackup.failed(id, administrator, now));
            auditTrail.record(administrator, AuditTrailService.DATABASE_BACKUP_FAILED, id, null);
            throw new AuditException(AuditFailureReason.BACKUP_FAILED);
        }
        DatabaseBackup backup = DatabaseBackup.completed(id, administrator, now, snapshot);
        backups.save(backup);
        auditTrail.record(administrator, AuditTrailService.DATABASE_BACKUP, id, null);
        return backup;
    }

    /** Every backup, oldest first. */
    public List<DatabaseBackup> listBackups() {
        return backups.findAll();
    }
}
