package es.uclm.esi.iso2.server.admin.service;

import es.uclm.esi.iso2.common.admin.MaintenanceWindowDto;
import es.uclm.esi.iso2.common.admin.ModalityConfigDto;
import es.uclm.esi.iso2.common.appointments.AppointmentStatus;
import es.uclm.esi.iso2.server.admin.domain.MaintenanceWindow;
import es.uclm.esi.iso2.server.admin.domain.ModalityConfig;
import es.uclm.esi.iso2.server.admin.persistence.IMaintenanceWindowRepository;
import es.uclm.esi.iso2.server.admin.persistence.IModalityRepository;
import es.uclm.esi.iso2.server.appointments.domain.Appointment;
import es.uclm.esi.iso2.server.appointments.persistence.IAppointmentRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

public class ModalityCatalogService {
    private final IModalityRepository modalityRepository;
    private final IMaintenanceWindowRepository maintenanceWindowRepository;
    private final IAppointmentRepository appointments;
    private final Clock clock;

    public ModalityCatalogService(IModalityRepository modalityRepository,
            IMaintenanceWindowRepository maintenanceWindowRepository, IAppointmentRepository appointments,
            Clock clock) {
        this.modalityRepository = modalityRepository;
        this.maintenanceWindowRepository = maintenanceWindowRepository;
        this.appointments = appointments;
        this.clock = clock;
    }

    public ModalityConfigDto saveModality(ModalityConfigDto data, String roomNumber) throws AdminException {
        if (data == null || isBlank(data.modalityCode()) || isBlank(data.name()) || isBlank(roomNumber)) {
            throw new AdminException(AdminFailureReason.MISSING_DATA);
        }
        if (data.operatingHoursStart() == null || data.operatingHoursEnd() == null
                || !data.operatingHoursStart().isBefore(data.operatingHoursEnd())) {
            throw new AdminException(AdminFailureReason.INVALID_MODALITY_DATA);
        }

        String code = data.modalityCode().trim().toUpperCase(Locale.ROOT);
        ModalityConfig modality = modalityRepository.findByCode(code);
        if (modality == null) {
            modality = new ModalityConfig(code, data.name().trim(), roomNumber.trim(),
                    data.slotDurationMinutes(), data.operatingHoursStart(), data.operatingHoursEnd(), data.active(),
                    data.active() ? null : LocalDateTime.now(clock));
        } else {
            if (data.active()) {
                modality.setDeactivatedAt(null);
            } else if (modality.isActive() || modality.getDeactivatedAt() == null) {
                modality.setDeactivatedAt(LocalDateTime.now(clock));
            }
            modality.setName(data.name().trim());
            modality.setRoomNumber(roomNumber.trim());
            modality.setSlotDurationMinutes(data.slotDurationMinutes());
            modality.setOperatingHoursStart(data.operatingHoursStart());
            modality.setOperatingHoursEnd(data.operatingHoursEnd());
            modality.setActive(data.active());
        }
        modalityRepository.save(modality);
        return toDto(modality);
    }

    public ModalityConfigDto deactivateModality(String modalityCode) throws AdminException {
        ModalityConfig modality = existingModality(modalityCode);
        if (modality.isActive() || modality.getDeactivatedAt() == null) {
            modality.setDeactivatedAt(LocalDateTime.now(clock));
        }
        modality.setActive(false);
        modalityRepository.save(modality);
        return toDto(modality);
    }

    public ModalityConfigDto findModality(String modalityCode) throws AdminException {
        return toDto(existingModality(modalityCode));
    }

    public List<ModalityConfigDto> listModalities() {
        return modalityRepository.findAll().stream()
                .map(ModalityCatalogService::toDto)
                .toList();
    }

    public MaintenanceWindowDto registerMaintenanceWindow(String roomNumber, LocalDateTime start,
            LocalDateTime end, String reason, String adminId) throws AdminException {
        if (isBlank(roomNumber) || isBlank(reason) || isBlank(adminId) || start == null || end == null) {
            throw new AdminException(AdminFailureReason.MISSING_DATA);
        }
        if (!start.isBefore(end)) {
            throw new AdminException(AdminFailureReason.INVALID_MODALITY_DATA);
        }

        String normalizedRoom = roomNumber.trim();
        boolean conflict = appointments.findByStatus(AppointmentStatus.SCHEDULED).stream()
                .anyMatch(appointment -> occupiesRoomDuring(appointment, normalizedRoom, start, end));
        if (conflict) {
            throw new AdminException(AdminFailureReason.MAINTENANCE_CONFLICT);
        }

        MaintenanceWindow window = new MaintenanceWindow(maintenanceWindowRepository.nextId(), normalizedRoom,
                start, end, reason.trim(), adminId.trim());
        maintenanceWindowRepository.save(window);
        return toDto(window);
    }

    public List<MaintenanceWindowDto> listMaintenanceWindows(String roomNumber) {
        return maintenanceWindowRepository.findByRoom(roomNumber).stream()
                .map(ModalityCatalogService::toDto)
                .toList();
    }

    private ModalityConfig existingModality(String modalityCode) throws AdminException {
        ModalityConfig modality = isBlank(modalityCode)
                ? null
                : modalityRepository.findByCode(modalityCode.trim().toUpperCase(Locale.ROOT));
        if (modality == null) {
            throw new AdminException(AdminFailureReason.UNKNOWN_MODALITY);
        }
        return modality;
    }

    private static boolean occupiesRoomDuring(Appointment appointment, String roomNumber,
            LocalDateTime start, LocalDateTime end) {
        LocalDateTime scheduledTime = appointment.getScheduledTime();
        return roomNumber.equals(appointment.getRoomNumber())
                && scheduledTime != null
                && !scheduledTime.isBefore(start)
                && scheduledTime.isBefore(end);
    }

    private static ModalityConfigDto toDto(ModalityConfig modality) {
        return new ModalityConfigDto(modality.getModalityCode(), modality.getName(),
                modality.getSlotDurationMinutes(), modality.getOperatingHoursStart(),
                modality.getOperatingHoursEnd(), modality.isActive());
    }

    private static MaintenanceWindowDto toDto(MaintenanceWindow window) {
        return new MaintenanceWindowDto(window.getMaintenanceId(), window.getRoomNumber(),
                window.getStartWindow(), window.getEndWindow(), window.getReason());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
