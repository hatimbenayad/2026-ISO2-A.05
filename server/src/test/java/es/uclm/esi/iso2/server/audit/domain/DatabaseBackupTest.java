package es.uclm.esi.iso2.server.audit.domain;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("DatabaseBackup and ExternalSystem (unit)")
class DatabaseBackupTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);

    @Test
    @DisplayName("The snapshot of a backup cannot be changed from outside")
    void snapshotIsCopied() {
        byte[] data = {1, 2, 3};
        DatabaseBackup backup = DatabaseBackup.completed("BKP-0001", "admin", NOW, data);
        data[0] = 9;
        backup.getSnapshot()[1] = 9;

        assertAll(
                () -> assertArrayEquals(new byte[]{1, 2, 3}, backup.getSnapshot()),
                () -> assertEquals(3, backup.getSizeBytes()),
                () -> assertEquals(BackupStatus.COMPLETED, backup.getStatus()),
                () -> assertEquals("BKP-0001", backup.getBackupId()),
                () -> assertEquals("admin", backup.getRequestedBy()),
                () -> assertEquals(NOW, backup.getTakenAt()));
    }

    @Test
    @DisplayName("A failed backup has no snapshot")
    void failedBackup() {
        DatabaseBackup backup = DatabaseBackup.failed("BKP-0001", "admin", NOW);

        assertAll(
                () -> assertEquals(BackupStatus.FAILED, backup.getStatus()),
                () -> assertEquals(0, backup.getSizeBytes()));
    }

    @Test
    @DisplayName("External systems are found by code, ignoring case and spaces")
    void externalSystems() {
        assertAll(
                () -> assertEquals(Optional.of(ExternalSystem.PACS), ExternalSystem.fromCode(" pacs ")),
                () -> assertEquals(Optional.of(ExternalSystem.ADMISSIONS), ExternalSystem.fromCode("ADMISSIONS")),
                () -> assertTrue(ExternalSystem.fromCode("RIS").isEmpty()),
                () -> assertTrue(ExternalSystem.fromCode(null).isEmpty()));
    }
}
