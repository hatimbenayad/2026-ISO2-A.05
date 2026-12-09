package es.uclm.esi.iso2.server.admissions.persistence;

import es.uclm.esi.iso2.common.admissions.AdmissionDto;
import es.uclm.esi.iso2.common.admissions.BedAllocationDto;
import es.uclm.esi.iso2.common.admissions.RoomScheduleDto;
import es.uclm.esi.iso2.common.admissions.WorklistDto;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory store for admissions, bed allocations, modality room schedules, and staff worklists (D-030).
 * No physical delete operations exist; cancelled/released entities are preserved for auditability (D-015).
 */
public class InMemoryAdmissionsRepository implements IAdmissionsRepository {
    private static final Comparator<RoomScheduleDto> BY_START_THEN_ID =
            Comparator.comparing(RoomScheduleDto::startTime).thenComparing(RoomScheduleDto::scheduleId);

    private final ConcurrentHashMap<String, AdmissionDto> admissions = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, BedAllocationDto> bedAllocations = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, RoomScheduleDto> roomSchedules = new ConcurrentHashMap<>();
    private final Set<String> releasedScheduleIds = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<String, WorklistDto> worklists = new ConcurrentHashMap<>();

    @Override
    public void saveAdmission(AdmissionDto admission) {
        Objects.requireNonNull(admission, "admission");
        if (admissions.putIfAbsent(admission.admissionId(), admission) != null) {
            throw new IllegalArgumentException("The admission " + admission.admissionId() + " is already stored");
        }
    }

    @Override
    public void updateAdmission(AdmissionDto admission) {
        Objects.requireNonNull(admission, "admission");
        if (admissions.replace(admission.admissionId(), admission) == null) {
            throw new IllegalArgumentException("The admission " + admission.admissionId() + " is not stored");
        }
    }

    @Override
    public AdmissionDto findAdmissionById(String admissionId) {
        return admissionId == null ? null : admissions.get(admissionId);
    }

    @Override
    public List<AdmissionDto> findAllAdmissions() {
        return admissions.values().stream()
                .sorted(Comparator.comparing(AdmissionDto::admissionId))
                .toList();
    }

    @Override
    public boolean existsAdmissionById(String admissionId) {
        return admissionId != null && admissions.containsKey(admissionId);
    }

    @Override
    public void saveOrUpdateBedAllocation(BedAllocationDto allocation) {
        Objects.requireNonNull(allocation, "allocation");
        bedAllocations.put(allocation.bedId(), allocation);
    }

    @Override
    public BedAllocationDto findBedAllocation(String bedId) {
        return bedId == null ? null : bedAllocations.get(bedId);
    }

    @Override
    public List<BedAllocationDto> findAllBedAllocations() {
        return bedAllocations.values().stream()
                .sorted(Comparator.comparing(BedAllocationDto::bedId))
                .toList();
    }

    @Override
    public void saveRoomSchedule(RoomScheduleDto schedule) {
        Objects.requireNonNull(schedule, "schedule");
        if (roomSchedules.putIfAbsent(schedule.scheduleId(), schedule) != null) {
            throw new IllegalArgumentException("The room schedule " + schedule.scheduleId() + " is already stored");
        }
    }

    @Override
    public RoomScheduleDto findRoomScheduleById(String scheduleId) {
        return scheduleId == null ? null : roomSchedules.get(scheduleId);
    }

    @Override
    public List<RoomScheduleDto> findActiveRoomSchedules(String roomNumber, LocalDate date) {
        if (roomNumber == null || date == null) {
            return List.of();
        }
        return roomSchedules.values().stream()
                .filter(schedule -> !releasedScheduleIds.contains(schedule.scheduleId()))
                .filter(schedule -> roomNumber.equals(schedule.roomNumber()))
                .filter(schedule -> date.equals(schedule.startTime().toLocalDate()))
                .sorted(BY_START_THEN_ID)
                .toList();
    }

    @Override
    public List<RoomScheduleDto> findActiveRoomSchedulesByDate(LocalDate date) {
        if (date == null) {
            return List.of();
        }
        return roomSchedules.values().stream()
                .filter(schedule -> !releasedScheduleIds.contains(schedule.scheduleId()))
                .filter(schedule -> date.equals(schedule.startTime().toLocalDate()))
                .sorted(BY_START_THEN_ID)
                .toList();
    }

    @Override
    public List<RoomScheduleDto> findAllRoomSchedules() {
        return roomSchedules.values().stream()
                .sorted(BY_START_THEN_ID)
                .toList();
    }

    @Override
    public void releaseRoomSchedule(String scheduleId) {
        if (scheduleId == null || !roomSchedules.containsKey(scheduleId)) {
            throw new IllegalArgumentException("The room schedule " + scheduleId + " is not stored");
        }
        releasedScheduleIds.add(scheduleId);
    }

    @Override
    public boolean isRoomScheduleReleased(String scheduleId) {
        return scheduleId != null && releasedScheduleIds.contains(scheduleId);
    }

    @Override
    public boolean existsRoomScheduleById(String scheduleId) {
        return scheduleId != null && roomSchedules.containsKey(scheduleId);
    }

    @Override
    public void saveWorklist(WorklistDto worklist) {
        Objects.requireNonNull(worklist, "worklist");
        if (worklists.putIfAbsent(worklist.worklistId(), worklist) != null) {
            throw new IllegalArgumentException("The worklist " + worklist.worklistId() + " is already stored");
        }
    }

    @Override
    public WorklistDto findWorklistById(String worklistId) {
        return worklistId == null ? null : worklists.get(worklistId);
    }

    @Override
    public List<WorklistDto> findWorklistsByDate(LocalDate date) {
        if (date == null) {
            return List.of();
        }
        return worklists.values().stream()
                .filter(worklist -> date.equals(worklist.shiftDate()))
                .sorted(Comparator.comparing(WorklistDto::worklistId))
                .toList();
    }

    @Override
    public boolean existsWorklistById(String worklistId) {
        return worklistId != null && worklists.containsKey(worklistId);
    }
}
