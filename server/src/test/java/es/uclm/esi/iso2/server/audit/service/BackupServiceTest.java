package es.uclm.esi.iso2.server.audit.service;

import static es.uclm.esi.iso2.server.audit.service.AuditTrailServiceTest.CLOCK;
import static es.uclm.esi.iso2.server.audit.service.AuditTrailServiceTest.NOW;
import static es.uclm.esi.iso2.server.audit.service.AuditTrailServiceTest.assertReason;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.admin.AuditEntryDto;
import es.uclm.esi.iso2.server.audit.domain.BackupStatus;
import es.uclm.esi.iso2.server.audit.domain.DatabaseBackup;
import es.uclm.esi.iso2.server.audit.persistence.ISnapshotSource;
import es.uclm.esi.iso2.server.audit.persistence.InMemoryAuditRepository;
import es.uclm.esi.iso2.server.audit.persistence.InMemoryBackupRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("BackupService (unit)")
class BackupServiceTest {
    private static final byte[] DATA = "patients=3;orders=5".getBytes(StandardCharsets.UTF_8);

    /** Data source that can be told to fail or to return nothing. */
    private static final class FakeDatabase implements ISnapshotSource {
        private byte[] content = DATA.clone();
        private boolean fail;

        @Override
        public byte[] exportSnapshot() {
            if (fail) {
                throw new IllegalStateException("database locked");
            }
            return content;
        }
    }

    private FakeDatabase database;
    private AuditTrailService trail;
    private BackupService service;

    @BeforeEach
    void setUp() {
        database = new FakeDatabase();
        trail = new AuditTrailService(new InMemoryAuditRepository(), CLOCK);
        service = new BackupService(new InMemoryBackupRepository(), database, trail, CLOCK);
    }

    private List<String> auditedActions() throws AuditException {
        return trail.queryAuditLog(null, null, null).stream().map(AuditEntryDto::action).toList();
    }

    @Test
    @DisplayName("A backup keeps a copy of the data and is audited")
    void takesBackup() throws AuditException {
        DatabaseBackup backup = service.triggerBackup(" admin ");
        database.content[0] = 'X';

        AuditEntryDto audit = trail.queryAuditLog(null, null, null).get(0);
        assertAll(
                () -> assertEquals("BKP-0001", backup.getBackupId()),
                () -> assertEquals(BackupStatus.COMPLETED, backup.getStatus()),
                () -> assertEquals("admin", backup.getRequestedBy()),
                () -> assertEquals(NOW, backup.getTakenAt()),
                () -> assertArrayEquals(DATA, backup.getSnapshot()),
                () -> assertEquals(AuditTrailService.DATABASE_BACKUP, audit.action()),
                () -> assertEquals("BKP-0001", audit.entityAffected()),
                () -> assertEquals("admin", audit.actorId()));
    }

    @Test
    @DisplayName("Every backup is kept, oldest first")
    void keepsEveryBackup() throws AuditException {
        service.triggerBackup("admin");
        service.triggerBackup("admin");

        assertEquals(List.of("BKP-0001", "BKP-0002"),
                service.listBackups().stream().map(DatabaseBackup::getBackupId).toList());
    }

    @Test
    @DisplayName("If the snapshot cannot be taken the backup is kept as FAILED and audited")
    void failedSnapshot() throws AuditException {
        database.fail = true;
        assertReason(AuditFailureReason.BACKUP_FAILED, () -> service.triggerBackup("admin"));
        database.fail = false;
        database.content = null;
        assertReason(AuditFailureReason.BACKUP_FAILED, () -> service.triggerBackup("admin"));

        assertAll(
                () -> assertEquals(List.of(BackupStatus.FAILED, BackupStatus.FAILED),
                        service.listBackups().stream().map(DatabaseBackup::getStatus).toList()),
                () -> assertEquals(List.of(AuditTrailService.DATABASE_BACKUP_FAILED,
                        AuditTrailService.DATABASE_BACKUP_FAILED), auditedActions()));
    }

    @Test
    @DisplayName("The administrator who asks for the backup is required")
    void needsAdministrator() throws AuditException {
        assertReason(AuditFailureReason.MISSING_DATA, () -> service.triggerBackup(null));
        assertReason(AuditFailureReason.MISSING_DATA, () -> service.triggerBackup("  "));
        assertTrue(service.listBackups().isEmpty());
    }

    @Test
    @DisplayName("Missing collaborators are refused")
    void requiresCollaborators() {
        assertThrows(NullPointerException.class,
                () -> new BackupService(null, database, trail));
    }
}
