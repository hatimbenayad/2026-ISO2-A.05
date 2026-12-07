package es.uclm.esi.iso2.server.admin.persistence;

import es.uclm.esi.iso2.server.admin.domain.MaintenanceWindow;
import java.util.List;

public interface IMaintenanceWindowRepository {
    /** Maintenance windows for the room, in registration order. */
    List<MaintenanceWindow> findByRoom(String roomNumber);

    /** Every stored maintenance window, in registration order. */
    List<MaintenanceWindow> findAll();

    /** Adds the maintenance window. There is no delete operation. */
    void save(MaintenanceWindow maintenanceWindow);

    /** A new id that no stored maintenance window has. */
    String nextId();
}
