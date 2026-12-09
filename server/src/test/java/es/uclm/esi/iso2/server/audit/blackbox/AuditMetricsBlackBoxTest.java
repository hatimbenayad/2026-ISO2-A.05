package es.uclm.esi.iso2.server.audit.blackbox;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.admin.AdapterEndpointConfigDto;
import es.uclm.esi.iso2.common.admin.AuditEntryDto;
import es.uclm.esi.iso2.server.audit.domain.AdapterEndpointConfig;
import es.uclm.esi.iso2.server.audit.domain.BackupStatus;
import es.uclm.esi.iso2.server.audit.domain.DatabaseBackup;
import es.uclm.esi.iso2.server.audit.domain.ExternalSystem;
import es.uclm.esi.iso2.server.audit.domain.ThroughputMetrics;
import es.uclm.esi.iso2.server.audit.persistence.ISnapshotSource;
import es.uclm.esi.iso2.server.audit.persistence.InMemoryAdapterEndpointRepository;
import es.uclm.esi.iso2.server.audit.persistence.InMemoryAuditRepository;
import es.uclm.esi.iso2.server.audit.persistence.InMemoryBackupRepository;
import es.uclm.esi.iso2.server.audit.service.AdapterConfigurationService;
import es.uclm.esi.iso2.server.audit.service.AuditException;
import es.uclm.esi.iso2.server.audit.service.AuditFailureReason;
import es.uclm.esi.iso2.server.audit.service.AuditTrailService;
import es.uclm.esi.iso2.server.audit.service.BackupService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Black-box suite for the audit trail, backups, adapter configuration and throughput metrics (CU30–CU32), designed
 * with equivalence partitioning, boundary-value analysis and error guessing in
 * {@code docs/testing/it3-audit-metrics-test-design.md}. Only the public operations of the services are called; the
 * clock and the database snapshot are test doubles.
 */
@DisplayName("Audit trail and system metrics black-box suite (#163)")
class AuditMetricsBlackBoxTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);
    private static final LocalDateTime DAY = LocalDateTime.of(2026, 12, 7, 0, 0);
    private static final String DATA = "patients=3;orders=5";
    private static final String[] BLANKS = {null, "", "  "};

    /** Clock that the tests can move to write entries at a given time. */
    private static final class MovableClock extends Clock {
        private Instant instant;

        void set(LocalDateTime time) {
            instant = time.toInstant(ZoneOffset.UTC);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    /** The data of the server; it can be told to fail or to return nothing. */
    private static final class FakeDatabase implements ISnapshotSource {
        private byte[] content = DATA.getBytes(StandardCharsets.UTF_8);
        private boolean fail;

        @Override
        public byte[] exportSnapshot() {
            if (fail) {
                throw new IllegalStateException("database locked");
            }
            return content;
        }
    }

    private MovableClock clock;
    private AuditTrailService trail;
    private FakeDatabase database;
    private BackupService backups;
    private AdapterConfigurationService adapters;

    @BeforeEach
    void setUp() {
        clock = new MovableClock();
        clock.set(NOW);
        trail = new AuditTrailService(new InMemoryAuditRepository(), clock);
        database = new FakeDatabase();
        backups = new BackupService(new InMemoryBackupRepository(), database, trail, clock);
        adapters = new AdapterConfigurationService(new InMemoryAdapterEndpointRepository(), trail, clock);
    }

    private static void assertReason(AuditFailureReason expected, Executable call) {
        AuditException e = assertThrows(AuditException.class, call);
        assertEquals(expected, e.getReason());
    }

    /** Writes an audit entry as if it happened at {@code time}. */
    private void recordAt(LocalDateTime time, String actor, String action) {
        clock.set(time);
        trail.record(actor, action, null, null);
        clock.set(NOW);
    }

    private void seedTrail() {
        recordAt(DAY.withHour(7).withMinute(59).withSecond(59), "admin", "DATABASE_BACKUP");
        recordAt(DAY.withHour(8), "admin", "CONFIGURE_ADAPTER");
        recordAt(DAY.withHour(12), "jlopez", "LOGIN");
        recordAt(DAY.withHour(20), "admin", "LOGIN");
        recordAt(DAY.withHour(20).withSecond(1), "system", "DATABASE_BACKUP");
    }

    /** Ids of the seeded entries, by their number in the design document. */
    private static List<String> entries(int... numbers) {
        return Arrays.stream(numbers).mapToObj(n -> String.format("AUD-%06d", n)).toList();
    }

    private static List<String> ids(List<AuditEntryDto> list) {
        return list.stream().map(AuditEntryDto::auditId).toList();
    }

    private List<String> auditedActions() throws AuditException {
        return trail.queryAuditLog(null, null, null).stream().map(AuditEntryDto::action).toList();
    }

    private static AdapterEndpointConfigDto request(String code, String url, int timeout, int retries) {
        return new AdapterEndpointConfigDto(code, url, timeout, retries, true);
    }

    // ================================================================ CU32 audit trail

    @Nested
    @DisplayName("CU32 audit trail")
    class AuditTrail {
        @BeforeEach
        void seed() {
            seedTrail();
        }

        @Test
        @DisplayName("EP-LOG-01 without a filter the whole trail is returned, oldest first")
        void wholeTrail() throws AuditException {
            assertEquals(entries(1, 2, 3, 4, 5), ids(trail.queryAuditLog(null, null, null)));
        }

        @Test
        @DisplayName("EP-LOG-02/03 filter by an existing and by an unknown actor")
        void byActor() throws AuditException {
            assertAll(
                    () -> assertEquals(entries(3), ids(trail.queryAuditLog(null, null, "jlopez"))),
                    () -> assertTrue(trail.queryAuditLog(null, null, "nobody").isEmpty()));
        }

        @Test
        @DisplayName("EP-LOG-04 a missing or blank actor means every user")
        void noActor() throws AuditException {
            for (String actor : BLANKS) {
                assertEquals(5, trail.queryAuditLog(null, null, actor).size());
            }
        }

        @Test
        @DisplayName("EP-LOG-05 a period that ends before it starts is refused")
        void backwardsPeriod() {
            assertReason(AuditFailureReason.INVALID_PERIOD,
                    () -> trail.queryAuditLog(DAY.withHour(12), DAY.withHour(11), null));
        }

        @Test
        @DisplayName("EP-LOG-06 consulting the trail does not write in it")
        void readOnly() throws AuditException {
            trail.queryAuditLog(null, null, null);
            trail.throughput(DAY, DAY.plusDays(1));

            assertEquals(5, trail.queryAuditLog(null, null, null).size());
        }

        @Test
        @DisplayName("EP-LOG-07 an entry without actor or action is not written")
        void recordNeedsActorAndAction() throws AuditException {
            assertAll(
                    () -> assertThrows(IllegalArgumentException.class, () -> trail.record(null, "LOGIN", null, null)),
                    () -> assertThrows(IllegalArgumentException.class, () -> trail.record("admin", "  ", null, null)),
                    () -> assertEquals(5, trail.queryAuditLog(null, null, null).size()));
        }

        @Test
        @DisplayName("BVA-LOG-01 an entry at the start of the period is included and one second before is not")
        void startOfPeriod() throws AuditException {
            assertEquals(entries(2, 3, 4, 5), ids(trail.queryAuditLog(DAY.withHour(8), null, null)));
        }

        @Test
        @DisplayName("BVA-LOG-02 an entry at the end of the period is included and one second after is not")
        void endOfPeriod() throws AuditException {
            assertEquals(entries(1, 2, 3, 4), ids(trail.queryAuditLog(null, DAY.withHour(20), null)));
        }

        @Test
        @DisplayName("BVA-LOG-03 a period of zero length is valid and one that ends a second before it starts is not")
        void lengthOfPeriod() throws AuditException {
            LocalDateTime noon = DAY.withHour(12);

            assertAll(
                    () -> assertEquals(entries(3), ids(trail.queryAuditLog(noon, noon, null))),
                    () -> assertReason(AuditFailureReason.INVALID_PERIOD,
                            () -> trail.queryAuditLog(noon, noon.minusSeconds(1), null)));
        }

        @Test
        @DisplayName("EG-LOG-01/02 the actor is trimmed but must match the case")
        void actorSpacesAndCase() throws AuditException {
            assertAll(
                    () -> assertEquals(entries(1, 2, 4), ids(trail.queryAuditLog(null, null, " admin "))),
                    () -> assertTrue(trail.queryAuditLog(null, null, "ADMIN").isEmpty()));
        }

        @Test
        @DisplayName("EG-LOG-04 the returned list cannot be used to change the trail")
        void resultCannotChange() throws AuditException {
            List<AuditEntryDto> result = trail.queryAuditLog(null, null, null);

            assertThrows(UnsupportedOperationException.class, result::clear);
            assertEquals(5, trail.queryAuditLog(null, null, null).size());
        }
    }

    @Test
    @DisplayName("EG-LOG-03 two entries in the same second are ordered by entry id")
    void sameSecond() throws AuditException {
        recordAt(DAY.withHour(9), "zeta", "LOGIN");
        recordAt(DAY.withHour(9), "alpha", "LOGIN");

        assertEquals(List.of("zeta", "alpha"),
                trail.queryAuditLog(null, null, null).stream().map(AuditEntryDto::actorId).toList());
    }

    // ================================================================ CU32 metrics

    @Nested
    @DisplayName("CU32 throughput metrics")
    class Metrics {
        @Test
        @DisplayName("EP-MET-01/02 only the entries of the period are counted, in total, per action and per hour")
        void periodWithEntries() throws AuditException {
            seedTrail();

            ThroughputMetrics metrics = trail.throughput(DAY.withHour(8), DAY.withHour(20));

            assertAll(
                    () -> assertEquals(3, metrics.totalEntries()),
                    () -> assertEquals(Map.of("CONFIGURE_ADAPTER", 1L, "LOGIN", 2L), metrics.entriesPerAction()),
                    () -> assertEquals(new BigDecimal("0.25"), metrics.entriesPerHour()));
        }

        @Test
        @DisplayName("EP-MET-03/04 both limits are needed and the period cannot end before it starts")
        void invalidPeriod() {
            assertAll(
                    () -> assertReason(AuditFailureReason.MISSING_DATA, () -> trail.throughput(null, DAY)),
                    () -> assertReason(AuditFailureReason.MISSING_DATA, () -> trail.throughput(DAY, null)),
                    () -> assertReason(AuditFailureReason.INVALID_PERIOD,
                            () -> trail.throughput(DAY, DAY.minusMinutes(1))));
        }

        @ParameterizedTest
        @CsvSource({"59, 2.00", "60, 2.00", "61, 1.97", "120, 1.00"})
        @DisplayName("BVA-MET-01 a period shorter than one hour counts as one hour")
        void lengthOfPeriod(int minutes, BigDecimal expected) throws AuditException {
            LocalDateTime start = DAY.withHour(10);
            recordAt(start, "admin", "LOGIN");
            recordAt(start.plusMinutes(minutes), "admin", "LOGIN");

            assertEquals(expected, trail.throughput(start, start.plusMinutes(minutes)).entriesPerHour());
        }

        @Test
        @DisplayName("BVA-MET-02 the rate is rounded half-up to two decimals")
        void rounding() throws AuditException {
            recordAt(DAY.withHour(10), "admin", "LOGIN");

            assertEquals(new BigDecimal("0.13"), trail.throughput(DAY.withHour(8), DAY.withHour(16)).entriesPerHour());
        }

        @Test
        @DisplayName("BVA-MET-03 zero entries give 0.00 and one entry in one hour gives 1.00")
        void numberOfEntries() throws AuditException {
            BigDecimal none = trail.throughput(DAY.withHour(10), DAY.withHour(11)).entriesPerHour();
            recordAt(DAY.withHour(10), "admin", "LOGIN");

            assertAll(
                    () -> assertEquals(new BigDecimal("0.00"), none),
                    () -> assertEquals(new BigDecimal("1.00"),
                            trail.throughput(DAY.withHour(10), DAY.withHour(11)).entriesPerHour()));
        }

        @Test
        @DisplayName("EG-MET-01 a burst of entries in the same second does not divide by zero")
        void burst() throws AuditException {
            for (int i = 0; i < 10; i++) {
                recordAt(DAY.withHour(10), "admin", "LOGIN");
            }

            assertEquals(new BigDecimal("10.00"),
                    trail.throughput(DAY.withHour(10), DAY.withHour(10)).entriesPerHour());
        }
    }

    // ================================================================ CU30 backup

    @Nested
    @DisplayName("CU30 database snapshot backup")
    class Backup {
        @Test
        @DisplayName("EP-BKP-01 a backup keeps a copy of the data and is audited")
        void completed() throws AuditException {
            DatabaseBackup backup = backups.triggerBackup("admin");

            AuditEntryDto audit = trail.queryAuditLog(null, null, null).get(0);
            assertAll(
                    () -> assertEquals("BKP-0001", backup.getBackupId()),
                    () -> assertEquals(BackupStatus.COMPLETED, backup.getStatus()),
                    () -> assertEquals(NOW, backup.getTakenAt()),
                    () -> assertArrayEquals(DATA.getBytes(StandardCharsets.UTF_8), backup.getSnapshot()),
                    () -> assertEquals(AuditTrailService.DATABASE_BACKUP, audit.action()),
                    () -> assertEquals("BKP-0001", audit.entityAffected()),
                    () -> assertEquals("admin", audit.actorId()));
        }

        @Test
        @DisplayName("EP-BKP-02 if the source fails the backup is kept as FAILED and audited")
        void sourceFails() throws AuditException {
            database.fail = true;

            assertReason(AuditFailureReason.BACKUP_FAILED, () -> backups.triggerBackup("admin"));
            assertAll(
                    () -> assertEquals(BackupStatus.FAILED, backups.listBackups().get(0).getStatus()),
                    () -> assertEquals(List.of(AuditTrailService.DATABASE_BACKUP_FAILED), auditedActions()));
        }

        @Test
        @DisplayName("EP-BKP-03 if the source returns nothing the backup is kept as FAILED")
        void sourceReturnsNothing() {
            database.content = null;

            assertReason(AuditFailureReason.BACKUP_FAILED, () -> backups.triggerBackup("admin"));
            assertEquals(BackupStatus.FAILED, backups.listBackups().get(0).getStatus());
        }

        @Test
        @DisplayName("EP-BKP-04 without an administrator nothing is kept or audited")
        void missingAdministrator() throws AuditException {
            for (String administrator : BLANKS) {
                assertReason(AuditFailureReason.MISSING_DATA, () -> backups.triggerBackup(administrator));
            }
            assertAll(
                    () -> assertTrue(backups.listBackups().isEmpty()),
                    () -> assertTrue(auditedActions().isEmpty()));
        }

        @Test
        @DisplayName("EP-BKP-05 every backup is listed, failed ones included, oldest first")
        void list() throws AuditException {
            backups.triggerBackup("admin");
            database.fail = true;
            assertReason(AuditFailureReason.BACKUP_FAILED, () -> backups.triggerBackup("admin"));

            List<DatabaseBackup> list = backups.listBackups();
            assertAll(
                    () -> assertEquals(List.of("BKP-0001", "BKP-0002"),
                            list.stream().map(DatabaseBackup::getBackupId).toList()),
                    () -> assertEquals(List.of(BackupStatus.COMPLETED, BackupStatus.FAILED),
                            list.stream().map(DatabaseBackup::getStatus).toList()));
        }

        @Test
        @DisplayName("BVA-BKP-01 data of 0 and 1 bytes can be backed up")
        void sizeOfTheData() throws AuditException {
            database.content = new byte[0];
            DatabaseBackup empty = backups.triggerBackup("admin");
            database.content = new byte[]{42};
            DatabaseBackup oneByte = backups.triggerBackup("admin");

            assertAll(
                    () -> assertEquals(BackupStatus.COMPLETED, empty.getStatus()),
                    () -> assertEquals(0, empty.getSizeBytes()),
                    () -> assertEquals(BackupStatus.COMPLETED, oneByte.getStatus()),
                    () -> assertEquals(1, oneByte.getSizeBytes()));
        }

        @Test
        @DisplayName("EG-BKP-01/02 later changes of the data do not reach the backup; the administrator is trimmed")
        void copyAndTrim() throws AuditException {
            DatabaseBackup backup = backups.triggerBackup(" admin ");
            database.content[0] = 'X';

            assertAll(
                    () -> assertEquals(DATA, new String(backup.getSnapshot(), StandardCharsets.UTF_8)),
                    () -> assertEquals("admin", backup.getRequestedBy()));
        }
    }

    // ================================================================ CU31 adapters

    @Nested
    @DisplayName("CU31 external adapter configuration")
    class Adapters {
        private static final String PACS_URL = "https://pacs.hospital.local/dicom";

        @ParameterizedTest
        @ValueSource(strings = {"SSO", "EHR", "ADMISSIONS", "PACS"})
        @DisplayName("EP-ADP-01 each external system can be configured and the change is audited")
        void eachSystem(String code) throws AuditException {
            AdapterEndpointConfig saved = adapters.configureEndpoint("admin",
                    request(code, "https://" + code.toLowerCase() + ".local", 10, 2));

            AuditEntryDto audit = trail.queryAuditLog(null, null, null).get(0);
            assertAll(
                    () -> assertEquals(code, saved.getSystem().name()),
                    () -> assertSame(saved, adapters.currentConfiguration(saved.getSystem())),
                    () -> assertEquals(AuditTrailService.CONFIGURE_ADAPTER, audit.action()),
                    () -> assertEquals(code, audit.entityAffected()));
        }

        @Test
        @DisplayName("EP-ADP-02 the code may be in another case or have spaces around it")
        void codeNormalised() throws AuditException {
            assertAll(
                    () -> assertEquals(ExternalSystem.PACS,
                            adapters.configureEndpoint("admin", request("pacs", PACS_URL, 10, 1)).getSystem()),
                    () -> assertEquals(ExternalSystem.EHR,
                            adapters.configureEndpoint("admin", request(" Ehr ", "https://ehr.local", 10, 1))
                                    .getSystem()));
        }

        @ParameterizedTest
        @ValueSource(strings = {"RIS", ""})
        @DisplayName("EP-ADP-03 an unknown or blank system code is refused and nothing is saved or audited")
        void unknownCode(String code) throws AuditException {
            assertReason(AuditFailureReason.INVALID_ENDPOINT_CONFIG,
                    () -> adapters.configureEndpoint("admin", request(code, PACS_URL, 10, 1)));
            assertAll(
                    () -> assertNull(adapters.currentConfiguration(ExternalSystem.PACS)),
                    () -> assertTrue(auditedActions().isEmpty()));
        }

        @ParameterizedTest
        @ValueSource(strings = {"http://ehr.local:8080/api", "https://pacs.local/dicom"})
        @DisplayName("EP-ADP-04 absolute http and https URLs are accepted")
        void validUrl(String url) throws AuditException {
            assertEquals(url, adapters.configureEndpoint("admin", request("PACS", url, 10, 1)).getServiceUrl());
        }

        @ParameterizedTest
        @ValueSource(strings = {"ftp://pacs.local", "pacs.local", "https://", ""})
        @DisplayName("EP-ADP-05 a URL that is not an absolute http(s) URL is refused")
        void invalidUrl(String url) {
            assertReason(AuditFailureReason.INVALID_ENDPOINT_CONFIG,
                    () -> adapters.configureEndpoint("admin", request("PACS", url, 10, 1)));
        }

        @Test
        @DisplayName("EP-ADP-06 the request and the administrator are required")
        void missingData() {
            assertReason(AuditFailureReason.MISSING_DATA, () -> adapters.configureEndpoint("admin", null));
            for (String administrator : BLANKS) {
                assertReason(AuditFailureReason.MISSING_DATA,
                        () -> adapters.configureEndpoint(administrator, request("PACS", PACS_URL, 10, 1)));
            }
        }

        @Test
        @DisplayName("EP-ADP-07 a new configuration replaces the previous one; systems never configured have none")
        void replaces() throws AuditException {
            adapters.configureEndpoint("admin", request("PACS", PACS_URL, 10, 1));
            AdapterEndpointConfig tuned = adapters.configureEndpoint("admin", request("PACS", PACS_URL, 60, 4));

            assertAll(
                    () -> assertSame(tuned, adapters.currentConfiguration(ExternalSystem.PACS)),
                    () -> assertNull(adapters.currentConfiguration(ExternalSystem.SSO)));
        }

        @Test
        @DisplayName("EP-ADP-08 the contract does not let a request with timeout 0 or negative retries exist")
        void contractLimits() {
            assertAll(
                    () -> assertThrows(IllegalArgumentException.class, () -> request("PACS", PACS_URL, 0, 1)),
                    () -> assertThrows(IllegalArgumentException.class, () -> request("PACS", PACS_URL, 10, -1)));
        }

        @ParameterizedTest
        @CsvSource({"1, true", "2, true", "119, true", "120, true", "121, false"})
        @DisplayName("BVA-ADP-01 the timeout goes from 1 to 120 seconds")
        void timeoutLimits(int timeout, boolean accepted) throws AuditException {
            AdapterEndpointConfigDto dto = request("PACS", PACS_URL, timeout, 1);
            if (accepted) {
                assertEquals(timeout, adapters.configureEndpoint("admin", dto).getTimeoutSeconds());
            } else {
                assertReason(AuditFailureReason.INVALID_ENDPOINT_CONFIG,
                        () -> adapters.configureEndpoint("admin", dto));
            }
        }

        @ParameterizedTest
        @CsvSource({"0, true", "1, true", "4, true", "5, true", "6, false"})
        @DisplayName("BVA-ADP-02 the retry attempts go from 0 to 5")
        void retryLimits(int retries, boolean accepted) throws AuditException {
            AdapterEndpointConfigDto dto = request("PACS", PACS_URL, 10, retries);
            if (accepted) {
                assertEquals(retries, adapters.configureEndpoint("admin", dto).getRetryAttempts());
            } else {
                assertReason(AuditFailureReason.INVALID_ENDPOINT_CONFIG,
                        () -> adapters.configureEndpoint("admin", dto));
            }
        }

        @Test
        @DisplayName("EG-ADP-01/02 spaces around the URL are removed and live mode is stored as given")
        void urlSpacesAndLiveMode() throws AuditException {
            AdapterEndpointConfig saved = adapters.configureEndpoint("admin",
                    new AdapterEndpointConfigDto("SSO", "  https://sso.local  ", 10, 1, false));

            assertAll(
                    () -> assertEquals("https://sso.local", saved.getServiceUrl()),
                    () -> assertFalse(saved.isMockMode()));
        }
    }
}
