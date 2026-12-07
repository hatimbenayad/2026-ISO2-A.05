package es.uclm.esi.iso2.server.admin.service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import es.uclm.esi.iso2.common.admin.MaintenanceWindowDto;
import es.uclm.esi.iso2.common.admin.ModalityConfigDto;
import es.uclm.esi.iso2.common.appointments.AppointmentStatus;
import es.uclm.esi.iso2.server.admin.domain.ModalityConfig;
import es.uclm.esi.iso2.server.admin.persistence.InMemoryMaintenanceWindowRepository;
import es.uclm.esi.iso2.server.admin.persistence.InMemoryModalityRepository;
import es.uclm.esi.iso2.server.appointments.domain.Appointment;
import es.uclm.esi.iso2.server.appointments.persistence.InMemoryAppointmentRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ModalityCatalogService (unit)")
class ModalityCatalogServiceTest {
    private static final ZoneId ZONE = ZoneId.of("Europe/Madrid");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 18, 0);
    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 8, 9, 0);
    private static final LocalDateTime END = START.plusHours(2);

    private InMemoryModalityRepository modalityRepository;
    private InMemoryMaintenanceWindowRepository maintenanceRepository;
    private InMemoryAppointmentRepository appointmentRepository;
    private ModalityCatalogService service;

    @BeforeEach
    void setUp() {
        modalityRepository = new InMemoryModalityRepository();
        maintenanceRepository = new InMemoryMaintenanceWindowRepository();
        appointmentRepository = new InMemoryAppointmentRepository();
        service = new ModalityCatalogService(modalityRepository, maintenanceRepository, appointmentRepository,
                Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE));
    }

    @Test
    @DisplayName("Saving a new modality uppercases its code and keeps its active flag")
    void createsModalityWithNormalizedCode() throws AdminException {
        ModalityConfigDto result = service.saveModality(modality(" ct ", "CT", true,
                LocalTime.of(8, 0), LocalTime.of(18, 0)), " Room 1 ");
        ModalityConfig stored = modalityRepository.findByCode("CT");

        assertAll(
                () -> assertEquals("CT", result.modalityCode()),
                () -> assertEquals("CT", result.name()),
                () -> assertTrue(result.active()),
                () -> assertNull(stored.getDeactivatedAt()),
                () -> assertEquals("Room 1", stored.getRoomNumber()),
                () -> assertEquals(result, service.findModality("ct")),
                () -> assertEquals(List.of(result), service.listModalities()));
    }

    @Test
    @DisplayName("Saving a new inactive modality records its deactivation time")
    void createsInactiveModalityWithDeactivationTime() throws AdminException {
        service.saveModality(modality("CT", "CT", false,
                LocalTime.of(8, 0), LocalTime.of(18, 0)), "Room 1");

        assertEquals(NOW, modalityRepository.findByCode("CT").getDeactivatedAt());
    }

    @Test
    @DisplayName("Saving an existing modality updates its values and active flag")
    void updatesExistingModality() throws AdminException {
        service.saveModality(modality("CT", "Old name", true,
                LocalTime.of(8, 0), LocalTime.of(18, 0)), "Room 1");

        ModalityConfigDto updated = service.saveModality(modality(" ct ", "New name", false,
                LocalTime.of(7, 0), LocalTime.of(19, 0)), "Room 2");

        assertAll(
                () -> assertEquals(1, service.listModalities().size()),
                () -> assertEquals("CT", updated.modalityCode()),
                () -> assertEquals("New name", updated.name()),
                () -> assertFalse(updated.active()),
                () -> assertEquals("Room 2", modalityRepository.findByCode("CT").getRoomNumber()),
                () -> assertEquals(NOW, modalityRepository.findByCode("CT").getDeactivatedAt()),
                () -> assertEquals(LocalTime.of(7, 0), updated.operatingHoursStart()));
    }

    @Test
    @DisplayName("Deactivating a modality keeps it listed")
    void deactivatesWithoutDeletingModality() throws AdminException {
        service.saveModality(modality("CT", "CT", true, LocalTime.of(8, 0), LocalTime.of(18, 0)), "Room 1");

        ModalityConfigDto result = service.deactivateModality("ct");

        assertAll(
                () -> assertFalse(result.active()),
                () -> assertEquals(1, service.listModalities().size()),
                () -> assertFalse(service.listModalities().get(0).active()),
                () -> assertEquals(NOW, modalityRepository.findByCode("CT").getDeactivatedAt()));
    }

    @Test
    @DisplayName("Missing modality data reports MISSING_DATA")
    void missingModalityDataIsRejected() {
        assertAll(
                () -> assertReason(AdminFailureReason.MISSING_DATA, () -> service.saveModality(null, "Room 1")),
                () -> assertReason(AdminFailureReason.MISSING_DATA,
                        () -> service.saveModality(modality(" ", "CT", true,
                                LocalTime.of(8, 0), LocalTime.of(18, 0)), "Room 1")),
                () -> assertReason(AdminFailureReason.MISSING_DATA,
                        () -> service.saveModality(modality("CT", " ", true,
                                LocalTime.of(8, 0), LocalTime.of(18, 0)), "Room 1")),
                () -> assertReason(AdminFailureReason.MISSING_DATA,
                        () -> service.saveModality(modality("CT", "CT", true,
                                LocalTime.of(8, 0), LocalTime.of(18, 0)), " ")));
    }

    @Test
    @DisplayName("Missing or invalid operating hours report INVALID_MODALITY_DATA")
    void invalidOperatingHoursAreRejected() {
        assertAll(
                () -> assertReason(AdminFailureReason.INVALID_MODALITY_DATA,
                        () -> service.saveModality(modality("CT", "CT", true, null, LocalTime.of(18, 0)), "Room 1")),
                () -> assertReason(AdminFailureReason.INVALID_MODALITY_DATA,
                        () -> service.saveModality(modality("CT", "CT", true, LocalTime.of(8, 0), null), "Room 1")),
                () -> assertReason(AdminFailureReason.INVALID_MODALITY_DATA,
                        () -> service.saveModality(modality("CT", "CT", true,
                                LocalTime.of(8, 0), LocalTime.of(8, 0)), "Room 1")),
                () -> assertReason(AdminFailureReason.INVALID_MODALITY_DATA,
                        () -> service.saveModality(modality("CT", "CT", true,
                                LocalTime.of(18, 0), LocalTime.of(8, 0)), "Room 1")));
    }

    @Test
    @DisplayName("Finding or deactivating an unknown modality reports UNKNOWN_MODALITY")
    void unknownModalityIsRejected() {
        assertAll(
                () -> assertReason(AdminFailureReason.UNKNOWN_MODALITY, () -> service.findModality("missing")),
                () -> assertReason(AdminFailureReason.UNKNOWN_MODALITY, () -> service.deactivateModality("missing")));
    }

    @Test
    @DisplayName("Maintenance windows receive consecutive ids and are listed by room")
    void savesMaintenanceWindowsWithIds() throws AdminException {
        MaintenanceWindowDto first = service.registerMaintenanceWindow("Room 1", START, END, "Repair", "admin-1");
        MaintenanceWindowDto second = service.registerMaintenanceWindow(
                "Room 2", START, END, "Inspection", "admin-2");

        assertAll(
                () -> assertEquals("MNT-0001", first.maintenanceId()),
                () -> assertEquals("MNT-0002", second.maintenanceId()),
                () -> assertEquals(List.of(first), service.listMaintenanceWindows("Room 1")),
                () -> assertEquals(List.of(second), service.listMaintenanceWindows("Room 2")));
    }

    @Test
    @DisplayName("Missing maintenance data reports MISSING_DATA")
    void missingMaintenanceDataIsRejected() {
        assertAll(
                () -> assertReason(AdminFailureReason.MISSING_DATA,
                        () -> service.registerMaintenanceWindow(" ", START, END, "Repair", "admin")),
                () -> assertReason(AdminFailureReason.MISSING_DATA,
                        () -> service.registerMaintenanceWindow("Room 1", null, END, "Repair", "admin")),
                () -> assertReason(AdminFailureReason.MISSING_DATA,
                        () -> service.registerMaintenanceWindow("Room 1", START, null, "Repair", "admin")),
                () -> assertReason(AdminFailureReason.MISSING_DATA,
                        () -> service.registerMaintenanceWindow("Room 1", START, END, " ", "admin")),
                () -> assertReason(AdminFailureReason.MISSING_DATA,
                        () -> service.registerMaintenanceWindow("Room 1", START, END, "Repair", " ")));
    }

    @Test
    @DisplayName("Maintenance windows require a start before the end")
    void invalidMaintenanceTimesAreRejected() {
        assertAll(
                () -> assertReason(AdminFailureReason.INVALID_MODALITY_DATA,
                        () -> service.registerMaintenanceWindow("Room 1", START, START, "Repair", "admin")),
                () -> assertReason(AdminFailureReason.INVALID_MODALITY_DATA,
                        () -> service.registerMaintenanceWindow("Room 1", END, START, "Repair", "admin")));
    }

    @Test
    @DisplayName("A scheduled appointment starting exactly at maintenance start conflicts")
    void scheduledAppointmentAtMaintenanceStartConflicts() {
        saveAppointment("A1", START, "Room 1", AppointmentStatus.SCHEDULED);

        assertReason(AdminFailureReason.MAINTENANCE_CONFLICT,
                () -> service.registerMaintenanceWindow("Room 1", START, END, "Repair", "admin"));
    }

    @Test
    @DisplayName("A scheduled appointment starting inside the maintenance interval conflicts")
    void scheduledAppointmentInsideMaintenanceIntervalConflicts() {
        saveAppointment("A1", START.plusMinutes(30), "Room 1", AppointmentStatus.SCHEDULED);

        assertReason(AdminFailureReason.MAINTENANCE_CONFLICT,
                () -> service.registerMaintenanceWindow("Room 1", START, END, "Repair", "admin"));
    }

    @Test
    @DisplayName("Appointments at the end, in another room, or not scheduled do not conflict")
    void appointmentsOutsideConflictConditionsAllowMaintenance() throws AdminException {
        saveAppointment("A1", END, "Room 1", AppointmentStatus.SCHEDULED);
        saveAppointment("A2", START, "Room 2", AppointmentStatus.SCHEDULED);
        saveAppointment("A3", START, "Room 1", AppointmentStatus.CONFIRMED);

        MaintenanceWindowDto result =
                service.registerMaintenanceWindow("Room 1", START, END, "Repair", "admin");

        assertEquals("MNT-0001", result.maintenanceId());
    }

    private void saveAppointment(String id, LocalDateTime scheduledTime, String room, AppointmentStatus status) {
        appointmentRepository.save(new Appointment(id, "CIP-" + id, "ORD-" + id,
                scheduledTime, room, status));
    }

    private static ModalityConfigDto modality(String code, String name, boolean active,
            LocalTime start, LocalTime end) {
        return new ModalityConfigDto(code, name, 30, start, end, active);
    }

    private static void assertReason(AdminFailureReason expected, AdminAction action) {
        AdminException exception = assertThrows(AdminException.class, action::run);
        assertEquals(expected, exception.getReason());
    }

    @FunctionalInterface
    private interface AdminAction {
        void run() throws AdminException;
    }
}
