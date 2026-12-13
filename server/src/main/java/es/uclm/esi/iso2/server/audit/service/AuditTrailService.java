package es.uclm.esi.iso2.server.audit.service;

import es.uclm.esi.iso2.common.admin.AuditEntryDto;
import es.uclm.esi.iso2.server.audit.domain.AuditEntry;
import es.uclm.esi.iso2.server.audit.domain.ThroughputMetrics;
import es.uclm.esi.iso2.server.audit.persistence.IAuditRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Security audit trail (CU32): records what happens and lets it be consulted. The trail is append-only: this class
 * only adds entries and reads them, and the repository has no operation to change or remove one.
 */
public final class AuditTrailService {
    public static final String DATABASE_BACKUP = "DATABASE_BACKUP";
    public static final String DATABASE_BACKUP_FAILED = "DATABASE_BACKUP_FAILED";
    public static final String CONFIGURE_ADAPTER = "CONFIGURE_ADAPTER";

    private static final BigDecimal MINUTES_PER_HOUR = new BigDecimal("60");
    private static final Comparator<AuditEntry> CHRONOLOGICAL =
            Comparator.comparing(AuditEntry::getTimestamp).thenComparing(AuditEntry::getAuditId);

    private final IAuditRepository repository;
    private final Clock clock;

    public AuditTrailService(IAuditRepository repository) {
        this(repository, Clock.systemDefaultZone());
    }

    /** The clock is a parameter so that the tests can fix the timestamps. */
    public AuditTrailService(IAuditRepository repository, Clock clock) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Appends an action to the trail with the current time.
     *
     * @param entityAffected identifier of the affected object; may be {@code null}
     * @param ipAddress address of the caller; may be {@code null}
     * @throws IllegalArgumentException if the actor or the action is missing
     */
    public synchronized AuditEntryDto record(String actorId, String action, String entityAffected,
            String ipAddress) {
        AuditEntry entry = new AuditEntry(repository.nextId(), actorId, action, entityAffected,
                LocalDateTime.now(clock), ipAddress);
        repository.append(entry);
        return entry.toDto();
    }

    /**
     * The entries of a period and a user, oldest first ({@code IAdminService.queryAuditLog}). A {@code null} limit
     * leaves that side of the period open, and a {@code null} or blank user means every user.
     *
     * @throws AuditException INVALID_PERIOD if the period ends before it starts
     */
    public List<AuditEntryDto> queryAuditLog(LocalDateTime from, LocalDateTime to, String actorId)
            throws AuditException {
        if (from != null && to != null && to.isBefore(from)) {
            throw new AuditException(AuditFailureReason.INVALID_PERIOD);
        }
        String actor = actorId == null || actorId.isBlank() ? null : actorId.strip();
        return repository.findAll().stream()
                .filter(e -> actor == null || actor.equals(e.getActorId()))
                .filter(e -> from == null || !e.getTimestamp().isBefore(from))
                .filter(e -> to == null || !e.getTimestamp().isAfter(to))
                .sorted(CHRONOLOGICAL)
                .map(AuditEntry::toDto)
                .toList();
    }

    /**
     * Operational throughput of the period: entries in total, per action and per hour. Both limits are included. A
     * period shorter than one hour counts as one hour, so a burst of entries does not give an endless rate.
     *
     * @throws AuditException MISSING_DATA if a limit is missing, INVALID_PERIOD if the period ends before it starts
     */
    public ThroughputMetrics throughput(LocalDateTime from, LocalDateTime to) throws AuditException {
        if (from == null || to == null) {
            throw new AuditException(AuditFailureReason.MISSING_DATA);
        }
        List<AuditEntryDto> entries = queryAuditLog(from, to, null);
        Map<String, Long> perAction = new TreeMap<>();
        for (AuditEntryDto entry : entries) {
            perAction.merge(entry.action(), 1L, Long::sum);
        }
        BigDecimal hours = new BigDecimal(Duration.between(from, to).toMinutes())
                .divide(MINUTES_PER_HOUR, 4, RoundingMode.HALF_UP).max(BigDecimal.ONE);
        BigDecimal perHour = new BigDecimal(entries.size()).divide(hours, 2, RoundingMode.HALF_UP);
        return new ThroughputMetrics(from, to, entries.size(), perAction, perHour);
    }
}
