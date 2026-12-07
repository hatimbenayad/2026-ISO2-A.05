package es.uclm.esi.iso2.server.admin.domain;

import java.time.LocalDateTime;

public class MaintenanceWindow {
    private final String maintenanceId;
    private final String roomNumber;
    private final LocalDateTime startWindow;
    private final LocalDateTime endWindow;
    private final String reason;
    private final String registeredBy;

    public MaintenanceWindow(String maintenanceId, String roomNumber, LocalDateTime startWindow,
            LocalDateTime endWindow, String reason, String registeredBy) {
        this.maintenanceId = maintenanceId;
        this.roomNumber = roomNumber;
        this.startWindow = startWindow;
        this.endWindow = endWindow;
        this.reason = reason;
        this.registeredBy = registeredBy;
    }

    public String getMaintenanceId() {
        return maintenanceId;
    }

    public String getRoomNumber() {
        return roomNumber;
    }

    public LocalDateTime getStartWindow() {
        return startWindow;
    }

    public LocalDateTime getEndWindow() {
        return endWindow;
    }

    public String getReason() {
        return reason;
    }

    public String getRegisteredBy() {
        return registeredBy;
    }
}
