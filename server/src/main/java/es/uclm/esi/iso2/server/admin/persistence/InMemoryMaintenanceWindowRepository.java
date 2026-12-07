package es.uclm.esi.iso2.server.admin.persistence;

import es.uclm.esi.iso2.server.admin.domain.MaintenanceWindow;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Keeps maintenance windows in memory until the team chooses the database. */
public class InMemoryMaintenanceWindowRepository implements IMaintenanceWindowRepository {
    private final Map<String, MaintenanceWindow> maintenanceWindows = new LinkedHashMap<>();
    private int lastNumber;

    @Override
    public List<MaintenanceWindow> findByRoom(String roomNumber) {
        return maintenanceWindows.values().stream()
                .filter(window -> window.getRoomNumber().equals(roomNumber))
                .toList();
    }

    @Override
    public List<MaintenanceWindow> findAll() {
        return List.copyOf(maintenanceWindows.values());
    }

    @Override
    public void save(MaintenanceWindow maintenanceWindow) {
        String id = Objects.requireNonNull(maintenanceWindow.getMaintenanceId(), "maintenanceId");
        maintenanceWindows.put(id, maintenanceWindow);
    }

    @Override
    public String nextId() {
        lastNumber++;
        return String.format("MNT-%04d", lastNumber);
    }
}
