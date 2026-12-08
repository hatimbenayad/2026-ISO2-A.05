package es.uclm.esi.iso2.server.audit.persistence;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import es.uclm.esi.iso2.server.audit.domain.AuditEntry;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("InMemoryAuditRepository (unit)")
class InMemoryAuditRepositoryTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);

    private static AuditEntry entry(String id) {
        return new AuditEntry(id, "admin", "LOGIN", null, NOW, null);
    }

    @Test
    @DisplayName("Entries are kept in the order they were appended, with consecutive ids")
    void appends() {
        InMemoryAuditRepository repository = new InMemoryAuditRepository();
        String first = repository.nextId();
        String second = repository.nextId();
        repository.append(entry(second));
        repository.append(entry(first));

        assertAll(
                () -> assertEquals("AUD-000001", first),
                () -> assertEquals("AUD-000002", second),
                () -> assertEquals(List.of("AUD-000002", "AUD-000001"),
                        repository.findAll().stream().map(AuditEntry::getAuditId).toList()));
    }

    @Test
    @DisplayName("An entry cannot be overwritten and the list returned cannot be changed")
    void cannotChange() {
        InMemoryAuditRepository repository = new InMemoryAuditRepository();
        repository.append(entry("AUD-000001"));

        assertAll(
                () -> assertThrows(IllegalStateException.class, () -> repository.append(entry("AUD-000001"))),
                () -> assertThrows(NullPointerException.class, () -> repository.append(null)),
                () -> assertThrows(UnsupportedOperationException.class, () -> repository.findAll().clear()),
                () -> assertEquals(1, repository.findAll().size()));
    }

    @Test
    @DisplayName("The repository has no operation to update or remove entries")
    void appendOnlyContract() {
        List<String> operations = Arrays.stream(IAuditRepository.class.getDeclaredMethods())
                .map(Method::getName).sorted().toList();

        assertEquals(List.of("append", "findAll", "nextId"), operations);
    }
}
