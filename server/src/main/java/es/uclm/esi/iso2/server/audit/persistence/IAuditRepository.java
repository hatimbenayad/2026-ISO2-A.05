package es.uclm.esi.iso2.server.audit.persistence;

import es.uclm.esi.iso2.server.audit.domain.AuditEntry;
import java.util.List;

/** Append-only store of the audit trail: entries can be added and read, never updated or removed. */
public interface IAuditRepository {
    /** @throws IllegalStateException if an entry with the same id already exists */
    void append(AuditEntry entry);

    /** Every entry, in the order it was appended. */
    List<AuditEntry> findAll();

    String nextId();
}
