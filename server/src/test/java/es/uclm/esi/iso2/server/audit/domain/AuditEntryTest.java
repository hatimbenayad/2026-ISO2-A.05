package es.uclm.esi.iso2.server.audit.domain;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.admin.AuditEntryDto;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("AuditEntry (unit)")
class AuditEntryTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);

    @Test
    @DisplayName("An entry keeps its data and converts to the contract DTO")
    void keepsData() {
        AuditEntryDto dto = new AuditEntry("AUD-000001", " admin ", "DATABASE_BACKUP", "BKP-0001", NOW, "10.0.0.1")
                .toDto();

        assertAll(
                () -> assertEquals("AUD-000001", dto.auditId()),
                () -> assertEquals("admin", dto.actorId()),
                () -> assertEquals("DATABASE_BACKUP", dto.action()),
                () -> assertEquals("BKP-0001", dto.entityAffected()),
                () -> assertEquals(NOW, dto.timestamp()),
                () -> assertEquals("10.0.0.1", dto.ipAddress()));
    }

    @Test
    @DisplayName("The entity and the IP address are optional")
    void optionalFields() {
        AuditEntry entry = new AuditEntry("AUD-000001", "system", "DATABASE_BACKUP", null, NOW, null);

        assertAll(
                () -> assertNull(entry.getEntityAffected()),
                () -> assertNull(entry.getIpAddress()),
                () -> assertEquals("system", entry.getActorId()),
                () -> assertEquals(NOW, entry.getTimestamp()));
    }

    @Test
    @DisplayName("Id, actor, action and time are required")
    void requiredFields() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new AuditEntry(null, "admin", "LOGIN", null, NOW, null)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new AuditEntry("AUD-1", "  ", "LOGIN", null, NOW, null)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new AuditEntry("AUD-1", "admin", "", null, NOW, null)),
                () -> assertThrows(NullPointerException.class,
                        () -> new AuditEntry("AUD-1", "admin", "LOGIN", null, null, null)));
    }

    @Test
    @DisplayName("An entry cannot be changed: every field is final and there are no setters")
    void immutable() {
        for (Field field : AuditEntry.class.getDeclaredFields()) {
            assertTrue(Modifier.isFinal(field.getModifiers()), field.getName());
        }
        for (Method method : AuditEntry.class.getDeclaredMethods()) {
            assertTrue(!method.getName().startsWith("set"), method.getName());
        }
        assertTrue(Modifier.isFinal(AuditEntry.class.getModifiers()));
    }
}
