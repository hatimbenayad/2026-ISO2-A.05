package es.uclm.esi.iso2.server.audit.persistence;

import es.uclm.esi.iso2.server.audit.domain.DatabaseBackup;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** In-memory backup store (D-030). */
public class InMemoryBackupRepository implements IBackupRepository {
    private final List<DatabaseBackup> backups = new ArrayList<>();
    private int sequence;

    @Override
    public synchronized void save(DatabaseBackup backup) {
        backups.add(Objects.requireNonNull(backup, "backup"));
    }

    @Override
    public synchronized List<DatabaseBackup> findAll() {
        return List.copyOf(backups);
    }

    @Override
    public synchronized String nextId() {
        sequence++;
        return String.format("BKP-%04d", sequence);
    }
}
