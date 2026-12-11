package es.uclm.esi.iso2.server.audit.persistence;

import es.uclm.esi.iso2.server.audit.domain.DatabaseBackup;
import java.util.List;

/** Store of the database backups. */
public interface IBackupRepository {
    void save(DatabaseBackup backup);

    /** Every backup, oldest first. */
    List<DatabaseBackup> findAll();

    String nextId();
}
