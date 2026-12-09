package es.uclm.esi.iso2.server.audit.service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.admin.AuditEntryDto;
import es.uclm.esi.iso2.server.audit.domain.AuditEntry;
import es.uclm.esi.iso2.server.audit.domain.ThroughputMetrics;
import es.uclm.esi.iso2.server.audit.persistence.InMemoryAuditRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("AuditTrailService (unit)")
class AuditTrailServiceTest {
    static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);
    static final Clock CLOCK = Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
    private static final LocalDateTime DAY = LocalDateTime.of(2026, 12, 7, 0, 0);

    private InMemoryAuditRepository repository;
    private AuditTrailService service;

    @BeforeEach
    void setUp() {
        repository = new InMemoryAuditRepository();
        service = new AuditTrailService(repository, CLOCK);
    }

    static void assertReason(AuditFailureReason expected, Executable call) {
        AuditException e = assertThrows(AuditException.class, call);
        assertEquals(expected, e.getReason());
    }

    /** Writes an entry with a given time straight into the trail. */
    private void seed(LocalDateTime time, String actor, String action) {
        repository.append(new AuditEntry(repository.nextId(), actor, action, null, time, null));
    }

    private static List<String> ids(List<AuditEntryDto> entries) {
        return entries.stream().map(AuditEntryDto::auditId).toList();
    }

    @Test
    @DisplayName("record appends an entry with the current time")
    void records() {
        AuditEntryDto dto = service.record("admin", "LOGIN", null, "10.0.0.1");

        assertAll(
                () -> assertEquals("AUD-000001", dto.auditId()),
                () -> assertEquals(NOW, dto.timestamp()),
                () -> assertEquals(1, repository.findAll().size()),
                () -> assertThrows(IllegalArgumentException.class, () -> service.record(null, "LOGIN", null, null)),
                () -> assertThrows(IllegalArgumentException.class, () -> service.record("admin", " ", null, null)));
    }

    @Test
    @DisplayName("The query filters by user and period, both limits included, oldest first")
    void queries() throws AuditException {
        seed(DAY.withHour(12), "jlopez", "LOGIN");
        seed(DAY.withHour(8), "admin", "LOGIN");
        seed(DAY.withHour(8).minusSeconds(1), "admin", "LOGIN");
        seed(DAY.withHour(20), "admin", "LOGIN");
        seed(DAY.withHour(20).plusSeconds(1), "admin", "LOGIN");

        assertAll(
                () -> assertEquals(List.of("AUD-000003", "AUD-000002", "AUD-000001", "AUD-000004", "AUD-000005"),
                        ids(service.queryAuditLog(null, null, null))),
                () -> assertEquals(List.of("AUD-000002", "AUD-000004"),
                        ids(service.queryAuditLog(DAY.withHour(8), DAY.withHour(20), " admin "))),
                () -> assertEquals(5, service.queryAuditLog(null, null, "  ").size()),
                () -> assertTrue(service.queryAuditLog(null, null, "nobody").isEmpty()),
                () -> assertEquals(List.of("AUD-000001"),
                        ids(service.queryAuditLog(DAY.withHour(12), DAY.withHour(12), null))));
    }

    @Test
    @DisplayName("A period that ends before it starts is refused")
    void invalidPeriod() {
        assertReason(AuditFailureReason.INVALID_PERIOD,
                () -> service.queryAuditLog(DAY.withHour(12), DAY.withHour(12).minusSeconds(1), null));
    }

    @Test
    @DisplayName("Querying does not write in the trail")
    void readOnly() throws AuditException {
        seed(DAY, "admin", "LOGIN");
        service.queryAuditLog(null, null, null);
        service.throughput(DAY, DAY.plusDays(1));

        assertEquals(1, repository.findAll().size());
    }

    @Test
    @DisplayName("Throughput counts the entries of the period in total and per action")
    void throughputCounts() throws AuditException {
        seed(DAY.withHour(9), "admin", "DATABASE_BACKUP");
        seed(DAY.withHour(10), "admin", "LOGIN");
        seed(DAY.withHour(11), "jlopez", "LOGIN");
        seed(DAY.withHour(18), "admin", "LOGIN");

        ThroughputMetrics metrics = service.throughput(DAY.withHour(9), DAY.withHour(17));

        assertAll(
                () -> assertEquals(3, metrics.totalEntries()),
                () -> assertEquals(Map.of("DATABASE_BACKUP", 1L, "LOGIN", 2L), metrics.entriesPerAction()),
                () -> assertEquals(new BigDecimal("0.38"), metrics.entriesPerHour()),
                () -> assertEquals(DAY.withHour(9), metrics.from()),
                () -> assertEquals(DAY.withHour(17), metrics.to()));
    }

    @ParameterizedTest
    @CsvSource({"59, 2.00", "60, 2.00", "61, 1.97", "120, 1.00", "0, 2.00"})
    @DisplayName("A period shorter than one hour counts as one hour")
    void throughputPeriod(int minutes, BigDecimal expected) throws AuditException {
        seed(DAY.withHour(10), "admin", "LOGIN");
        seed(DAY.withHour(10).plusMinutes(minutes), "admin", "LOGIN");

        assertEquals(expected, service.throughput(DAY.withHour(10), DAY.withHour(10).plusMinutes(minutes))
                .entriesPerHour());
    }

    @Test
    @DisplayName("The rate is rounded half-up and is zero without entries")
    void throughputRounding() throws AuditException {
        BigDecimal none = service.throughput(DAY.withHour(8), DAY.withHour(16)).entriesPerHour();
        seed(DAY.withHour(10), "admin", "LOGIN");

        assertAll(
                () -> assertEquals(new BigDecimal("0.00"), none),
                () -> assertEquals(new BigDecimal("0.13"),
                        service.throughput(DAY.withHour(8), DAY.withHour(16)).entriesPerHour()));
    }

    @Test
    @DisplayName("Throughput needs both limits of a valid period")
    void throughputValidation() {
        assertAll(
                () -> assertReason(AuditFailureReason.MISSING_DATA, () -> service.throughput(null, DAY)),
                () -> assertReason(AuditFailureReason.MISSING_DATA, () -> service.throughput(DAY, null)),
                () -> assertReason(AuditFailureReason.INVALID_PERIOD,
                        () -> service.throughput(DAY, DAY.minusMinutes(1))));
    }

    @Test
    @DisplayName("Missing collaborators are refused")
    void requiresCollaborators() {
        assertThrows(NullPointerException.class, () -> new AuditTrailService(null));
        assertThrows(NullPointerException.class, () -> new AuditTrailService(repository, null));
    }
}
