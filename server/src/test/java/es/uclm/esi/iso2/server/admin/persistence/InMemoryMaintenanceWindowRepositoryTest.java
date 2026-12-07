package es.uclm.esi.iso2.server.admin.persistence;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import es.uclm.esi.iso2.server.admin.domain.MaintenanceWindow;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("InMemoryMaintenanceWindowRepository")
class InMemoryMaintenanceWindowRepositoryTest {
    private InMemoryMaintenanceWindowRepository repository;

    @BeforeEach
    void setUp() {
        repository = new InMemoryMaintenanceWindowRepository();
    }

    private static MaintenanceWindow window(String id, String room) {
        LocalDateTime start = LocalDateTime.of(2026, 12, 8, 9, 0);
        return new MaintenanceWindow(id, room, start, start.plusHours(1), "Repair", "admin");
    }

    @Test
    @DisplayName("Maintenance ids follow MNT-0001, MNT-0002...")
    void idsAreConsecutive() {
        assertAll(
                () -> assertEquals("MNT-0001", repository.nextId()),
                () -> assertEquals("MNT-0002", repository.nextId()));
    }

    @Test
    @DisplayName("Room lookup and findAll retain registration order")
    void findsWindowsByRoomAndKeepsFindAllOrder() {
        MaintenanceWindow first = window("MNT-0001", "Room 1");
        MaintenanceWindow second = window("MNT-0002", "Room 2");
        MaintenanceWindow third = window("MNT-0003", "Room 1");
        repository.save(first);
        repository.save(second);
        repository.save(third);

        assertAll(
                () -> assertEquals(List.of(first, third), repository.findByRoom("Room 1")),
                () -> assertEquals(List.of(first, second, third), repository.findAll()),
                () -> assertSame(first, repository.findAll().get(0)));
    }
}
