package es.uclm.esi.iso2.server.admin.domain;

import java.time.LocalDateTime;
import java.time.LocalTime;

public class ModalityConfig {
    private final String modalityCode;
    private String name;
    private String roomNumber;
    private int slotDurationMinutes;
    private LocalTime operatingHoursStart;
    private LocalTime operatingHoursEnd;
    private boolean active;
    private LocalDateTime deactivatedAt;

    public ModalityConfig(String modalityCode, String name, String roomNumber, int slotDurationMinutes,
            LocalTime operatingHoursStart, LocalTime operatingHoursEnd, boolean active, LocalDateTime deactivatedAt) {
        this.modalityCode = modalityCode;
        this.name = name;
        this.roomNumber = roomNumber;
        this.slotDurationMinutes = slotDurationMinutes;
        this.operatingHoursStart = operatingHoursStart;
        this.operatingHoursEnd = operatingHoursEnd;
        this.active = active;
        this.deactivatedAt = deactivatedAt;
    }

    public String getModalityCode() {
        return modalityCode;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getRoomNumber() {
        return roomNumber;
    }

    public void setRoomNumber(String roomNumber) {
        this.roomNumber = roomNumber;
    }

    public int getSlotDurationMinutes() {
        return slotDurationMinutes;
    }

    public void setSlotDurationMinutes(int slotDurationMinutes) {
        this.slotDurationMinutes = slotDurationMinutes;
    }

    public LocalTime getOperatingHoursStart() {
        return operatingHoursStart;
    }

    public void setOperatingHoursStart(LocalTime operatingHoursStart) {
        this.operatingHoursStart = operatingHoursStart;
    }

    public LocalTime getOperatingHoursEnd() {
        return operatingHoursEnd;
    }

    public void setOperatingHoursEnd(LocalTime operatingHoursEnd) {
        this.operatingHoursEnd = operatingHoursEnd;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public LocalDateTime getDeactivatedAt() {
        return deactivatedAt;
    }

    public void setDeactivatedAt(LocalDateTime deactivatedAt) {
        this.deactivatedAt = deactivatedAt;
    }
}
