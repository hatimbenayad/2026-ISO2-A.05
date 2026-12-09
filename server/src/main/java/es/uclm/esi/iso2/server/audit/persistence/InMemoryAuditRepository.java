package es.uclm.esi.iso2.server.audit.persistence;

import es.uclm.esi.iso2.server.audit.domain.AuditEntry;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** In-memory audit trail (D-030). */
public class InMemoryAuditRepository implements IAuditRepository {
    private final List<AuditEntry> entries = new ArrayList<>();
    private int sequence;

    @Override
    public synchronized void append(AuditEntry entry) {
        Objects.requireNonNull(entry, "entry");
        for (AuditEntry existing : entries) {
            if (existing.getAuditId().equals(entry.getAuditId())) {
                throw new IllegalStateException("Audit entries cannot be overwritten: " + entry.getAuditId());
            }
        }
        entries.add(entry);
    }

    @Override
    public synchronized List<AuditEntry> findAll() {
        return List.copyOf(entries);
    }

    @Override
    public synchronized String nextId() {
        sequence++;
        return String.format("AUD-%06d", sequence);
    }
}
