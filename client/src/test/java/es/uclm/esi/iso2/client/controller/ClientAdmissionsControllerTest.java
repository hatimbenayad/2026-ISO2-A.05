package es.uclm.esi.iso2.client.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.client.presentation.NoOpAdmissionsService;
import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.access.dto.AuthSessionDto;
import es.uclm.esi.iso2.common.admissions.AdmissionDto;
import es.uclm.esi.iso2.common.admissions.AdmissionStatus;
import es.uclm.esi.iso2.common.admissions.IAdmissionsService;
import es.uclm.esi.iso2.common.admissions.RoomScheduleDto;
import es.uclm.esi.iso2.common.admissions.RoomType;
import es.uclm.esi.iso2.common.admissions.WorklistDto;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ClientAdmissionsController RBAC, parsing and contract delegation")
class ClientAdmissionsControllerTest {

    private ClientSessionContext sessionContext;
    private StubAdmissionsService stubService;
    private ClientAdmissionsController controller;

    @BeforeEach
    void setUp() {
        sessionContext = ClientSessionContext.getInstance();
        sessionContext.clearSession();
        stubService = new StubAdmissionsService();
        controller = new ClientAdmissionsController(stubService, sessionContext);
    }

    @Test
    void rejectsUnauthenticatedOrUnauthorizedRoles() {
        assertThrows(IllegalStateException.class, () -> controller.admitPatient("CLM-1", "B-101"));

        sessionContext.setSession(new AuthSessionDto(
                "tok-doc", "dr.garcia", List.of(Role.PHYSICIAN), LocalDateTime.now().plusHours(1)));
        assertThrows(IllegalStateException.class, () ->
                controller.scheduleRoom("MRI-1", RoomType.MRI, "2026-12-06 09:00", "2026-12-06 09:30", "ORD-1"));
        assertThrows(IllegalStateException.class, () -> controller.generateWorklist("TECH-1", "2026-12-06"));
    }

    @Test
    void allowsAdmissionsStaffAndValidatesInputs() {
        sessionContext.setSession(new AuthSessionDto(
                "tok-adm", "admin.staff", List.of(Role.ADMINISTRATIVE_STAFF), LocalDateTime.now().plusHours(1)));

        AdmissionDto admitted = controller.admitPatient(" CLM-001 ", " W1-01 ");
        assertEquals(AdmissionStatus.ADMITTED, admitted.status());
        AdmissionDto discharged = controller.dischargePatient(admitted.admissionId());
        assertEquals(AdmissionStatus.DISCHARGED, discharged.status());

        RoomScheduleDto slot = controller.scheduleRoom(
                "MRI-01", RoomType.MRI, "2026-12-06 09:00", "2026-12-06 09:45", "ORD-10");
        assertEquals("MRI-01", slot.roomNumber());

        List<RoomScheduleDto> day = controller.loadRoomSchedules("MRI-01", "2026-12-06");
        assertEquals(1, day.size());

        WorklistDto worklist = controller.generateWorklist("TECH-04", "2026-12-06");
        assertEquals(List.of("ORD-10"), worklist.assignedOrderNumbers());

        assertThrows(IllegalArgumentException.class, () -> controller.admitPatient(" ", "W1-01"));
        assertThrows(IllegalArgumentException.class, () ->
                controller.scheduleRoom("MRI-01", null, "2026-12-06 09:00", "2026-12-06 09:30", "ORD-1"));
        assertThrows(IllegalArgumentException.class, () ->
                controller.scheduleRoom("MRI-01", RoomType.MRI, "bad-date", "2026-12-06 09:30", "ORD-1"));
        assertThrows(IllegalArgumentException.class, () ->
                controller.scheduleRoom("MRI-01", RoomType.MRI, "2026-12-06 10:00", "2026-12-06 09:30", "ORD-1"));
        assertThrows(IllegalArgumentException.class, () -> controller.loadRoomSchedules("MRI-01", "06/12/2026"));
        assertNotNull(controller.getAdmissionsService());
        assertNotNull(controller.getSessionContext());

        ClientAdmissionsController defaultCtx = new ClientAdmissionsController(new NoOpAdmissionsService());
        assertTrue(defaultCtx.loadRoomSchedules("MRI-01", "2026-12-06").isEmpty());
    }

    private static final class StubAdmissionsService implements IAdmissionsService {
        private final List<RoomScheduleDto> slots = new ArrayList<>();

        @Override
        public AdmissionDto admitPatient(String patientCip, String bedNumber) {
            return new AdmissionDto("ADM-1", patientCip, AdmissionStatus.ADMITTED, LocalDateTime.now(), null, bedNumber);
        }

        @Override
        public AdmissionDto dischargePatient(String admissionId) {
            return new AdmissionDto(admissionId, "CLM-001", AdmissionStatus.DISCHARGED, LocalDateTime.now(), LocalDateTime.now(), "W1-01");
        }

        @Override
        public RoomScheduleDto scheduleRoom(
                String roomNumber, RoomType roomType, LocalDateTime start, LocalDateTime end, String orderNumber) {
            RoomScheduleDto dto = new RoomScheduleDto("SCH-" + (slots.size() + 1), roomNumber, roomType, start, end, orderNumber);
            slots.add(dto);
            return dto;
        }

        @Override
        public List<RoomScheduleDto> getRoomSchedules(String roomNumber, LocalDate date) {
            return slots.stream()
                    .filter(s -> roomNumber.equals(s.roomNumber()) && date.equals(s.startTime().toLocalDate()))
                    .toList();
        }

        @Override
        public WorklistDto generateWorklist(String technicianId, LocalDate date) {
            return new WorklistDto("WRK-1", technicianId, date,
                    slots.stream().map(RoomScheduleDto::assignedOrderNumber).toList());
        }
    }
}
