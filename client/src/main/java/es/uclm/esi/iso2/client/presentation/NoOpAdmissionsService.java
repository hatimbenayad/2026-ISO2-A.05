package es.uclm.esi.iso2.client.presentation;

import es.uclm.esi.iso2.common.admissions.AdmissionDto;
import es.uclm.esi.iso2.common.admissions.AdmissionStatus;
import es.uclm.esi.iso2.common.admissions.IAdmissionsService;
import es.uclm.esi.iso2.common.admissions.RoomScheduleDto;
import es.uclm.esi.iso2.common.admissions.RoomType;
import es.uclm.esi.iso2.common.admissions.WorklistDto;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Default no-op admissions service used when launching the standalone desktop shell. */
public class NoOpAdmissionsService implements IAdmissionsService {
    @Override
    public AdmissionDto admitPatient(String patientCip, String bedNumber) {
        return new AdmissionDto("ADM-NOOP", patientCip, AdmissionStatus.ADMITTED, LocalDateTime.now(), null, bedNumber);
    }

    @Override
    public AdmissionDto dischargePatient(String admissionId) {
        return new AdmissionDto(admissionId, "CLM-NOOP", AdmissionStatus.DISCHARGED, LocalDateTime.now(), LocalDateTime.now(), "B-00");
    }

    @Override
    public RoomScheduleDto scheduleRoom(
            String roomNumber, RoomType roomType, LocalDateTime start, LocalDateTime end, String orderNumber) {
        return new RoomScheduleDto("SCH-NOOP", roomNumber, roomType, start, end, orderNumber);
    }

    @Override
    public List<RoomScheduleDto> getRoomSchedules(String roomNumber, LocalDate date) {
        return List.of();
    }

    @Override
    public WorklistDto generateWorklist(String technicianId, LocalDate date) {
        return new WorklistDto("WRK-NOOP", technicianId, date, List.of());
    }
}
