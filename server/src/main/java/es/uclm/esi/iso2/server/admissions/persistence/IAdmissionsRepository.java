package es.uclm.esi.iso2.server.admissions.persistence;

import es.uclm.esi.iso2.common.admissions.AdmissionDto;
import es.uclm.esi.iso2.common.admissions.BedAllocationDto;
import es.uclm.esi.iso2.common.admissions.RoomScheduleDto;
import es.uclm.esi.iso2.common.admissions.WorklistDto;
import java.time.LocalDate;
import java.util.List;

/**
 * In-memory persistence contract for Admissions operations (CU19–CU23).
 * Records are never physically deleted; room slots and admissions transition non-destructively (D-015).
 */
public interface IAdmissionsRepository {

    void saveAdmission(AdmissionDto admission);

    void updateAdmission(AdmissionDto admission);

    AdmissionDto findAdmissionById(String admissionId);

    List<AdmissionDto> findAllAdmissions();

    boolean existsAdmissionById(String admissionId);

    void saveOrUpdateBedAllocation(BedAllocationDto allocation);

    BedAllocationDto findBedAllocation(String bedId);

    List<BedAllocationDto> findAllBedAllocations();

    void saveRoomSchedule(RoomScheduleDto schedule);

    RoomScheduleDto findRoomScheduleById(String scheduleId);

    List<RoomScheduleDto> findActiveRoomSchedules(String roomNumber, LocalDate date);

    List<RoomScheduleDto> findActiveRoomSchedulesByDate(LocalDate date);

    List<RoomScheduleDto> findAllRoomSchedules();

    void releaseRoomSchedule(String scheduleId);

    boolean isRoomScheduleReleased(String scheduleId);

    boolean existsRoomScheduleById(String scheduleId);

    void saveWorklist(WorklistDto worklist);

    WorklistDto findWorklistById(String worklistId);

    List<WorklistDto> findWorklistsByDate(LocalDate date);

    boolean existsWorklistById(String worklistId);
}
