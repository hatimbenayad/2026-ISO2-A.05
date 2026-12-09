package es.uclm.esi.iso2.server.admissions.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.admissions.AdmissionDto;
import es.uclm.esi.iso2.common.admissions.AdmissionStatus;
import es.uclm.esi.iso2.common.admissions.BedAllocationDto;
import es.uclm.esi.iso2.common.admissions.RoomScheduleDto;
import es.uclm.esi.iso2.common.admissions.RoomType;
import es.uclm.esi.iso2.common.admissions.WorklistDto;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class InMemoryAdmissionsRepositoryTest {

    private final InMemoryAdmissionsRepository repository = new InMemoryAdmissionsRepository();

    @Test
    @DisplayName("Admissions: save, find, update and duplicate/missing guards")
    void admissionsCrudAndGuards() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 4, 9, 0);
        AdmissionDto admission = new AdmissionDto("ADM-0001", "CLM-100", AdmissionStatus.ADMITTED, now, null, "W1-101");

        repository.saveAdmission(admission);
        assertTrue(repository.existsAdmissionById("ADM-0001"));
        assertFalse(repository.existsAdmissionById(null));
        assertFalse(repository.existsAdmissionById("MISSING"));
        assertNull(repository.findAdmissionById(null));
        assertEquals(admission, repository.findAdmissionById("ADM-0001"));
        assertEquals(1, repository.findAllAdmissions().size());

        assertThrows(IllegalArgumentException.class, () -> repository.saveAdmission(admission));

        AdmissionDto discharged = new AdmissionDto(
                "ADM-0001", "CLM-100", AdmissionStatus.DISCHARGED, now, now.plusDays(1), "W1-101");
        repository.updateAdmission(discharged);
        assertEquals(AdmissionStatus.DISCHARGED, repository.findAdmissionById("ADM-0001").status());

        AdmissionDto missing = new AdmissionDto("ADM-9999", "CLM-999", AdmissionStatus.PENDING, now, null, "W1-999");
        assertThrows(IllegalArgumentException.class, () -> repository.updateAdmission(missing));
    }

    @Test
    @DisplayName("Beds: save, update and lookup")
    void bedAllocations() {
        BedAllocationDto occupied = new BedAllocationDto("W1-101", "W1", true, "CLM-100");
        repository.saveOrUpdateBedAllocation(occupied);
        assertNull(repository.findBedAllocation(null));
        assertEquals(occupied, repository.findBedAllocation("W1-101"));
        assertEquals(1, repository.findAllBedAllocations().size());

        BedAllocationDto freed = new BedAllocationDto("W1-101", "W1", false, null);
        repository.saveOrUpdateBedAllocation(freed);
        assertFalse(repository.findBedAllocation("W1-101").isOccupied());
    }

    @Test
    @DisplayName("Room schedules: save, filter active by room/date, and non-destructive release (D-015)")
    void roomSchedulesAndSoftRelease() {
        LocalDate date = LocalDate.of(2026, 12, 5);
        RoomScheduleDto slot2 = new RoomScheduleDto(
                "SCH-0002", "MRI-1", RoomType.MRI, date.atTime(11, 0), date.atTime(12, 0), "ORD-0002");
        RoomScheduleDto slot1 = new RoomScheduleDto(
                "SCH-0001", "MRI-1", RoomType.MRI, date.atTime(9, 0), date.atTime(10, 0), "ORD-0001");
        RoomScheduleDto otherRoom = new RoomScheduleDto(
                "SCH-0003", "CT-1", RoomType.CT, date.atTime(9, 0), date.atTime(10, 0), "ORD-0003");

        repository.saveRoomSchedule(slot2);
        repository.saveRoomSchedule(slot1);
        repository.saveRoomSchedule(otherRoom);

        assertTrue(repository.existsRoomScheduleById("SCH-0001"));
        assertFalse(repository.existsRoomScheduleById(null));
        assertNull(repository.findRoomScheduleById(null));
        assertEquals(slot1, repository.findRoomScheduleById("SCH-0001"));
        assertThrows(IllegalArgumentException.class, () -> repository.saveRoomSchedule(slot1));

        List<RoomScheduleDto> mriDay = repository.findActiveRoomSchedules("MRI-1", date);
        assertEquals(List.of("SCH-0001", "SCH-0002"), mriDay.stream().map(RoomScheduleDto::scheduleId).toList());
        assertEquals(3, repository.findActiveRoomSchedulesByDate(date).size());
        assertTrue(repository.findActiveRoomSchedules(null, date).isEmpty());
        assertTrue(repository.findActiveRoomSchedules("MRI-1", null).isEmpty());
        assertTrue(repository.findActiveRoomSchedulesByDate(null).isEmpty());

        repository.releaseRoomSchedule("SCH-0001");
        assertTrue(repository.isRoomScheduleReleased("SCH-0001"));
        assertFalse(repository.isRoomScheduleReleased(null));
        assertEquals(1, repository.findActiveRoomSchedules("MRI-1", date).size());
        assertEquals(3, repository.findAllRoomSchedules().size());

        assertThrows(IllegalArgumentException.class, () -> repository.releaseRoomSchedule("MISSING"));
        assertThrows(IllegalArgumentException.class, () -> repository.releaseRoomSchedule(null));
    }

    @Test
    @DisplayName("Worklists: save, lookup and filter by shift date")
    void worklistsStorage() {
        LocalDate date = LocalDate.of(2026, 12, 5);
        WorklistDto worklist = new WorklistDto("WRK-0001", "TECH-01", date, List.of("ORD-0001", "ORD-0002"));
        repository.saveWorklist(worklist);

        assertTrue(repository.existsWorklistById("WRK-0001"));
        assertFalse(repository.existsWorklistById(null));
        assertNull(repository.findWorklistById(null));
        assertEquals(worklist, repository.findWorklistById("WRK-0001"));
        assertEquals(1, repository.findWorklistsByDate(date).size());
        assertTrue(repository.findWorklistsByDate(null).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> repository.saveWorklist(worklist));
    }
}
