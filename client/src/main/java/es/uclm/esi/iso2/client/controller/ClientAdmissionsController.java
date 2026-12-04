package es.uclm.esi.iso2.client.controller;

import es.uclm.esi.iso2.client.presentation.AdmissionsWorkspacePanel;
import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.admissions.AdmissionDto;
import es.uclm.esi.iso2.common.admissions.IAdmissionsService;
import es.uclm.esi.iso2.common.admissions.RoomScheduleDto;
import es.uclm.esi.iso2.common.admissions.RoomType;
import es.uclm.esi.iso2.common.admissions.WorklistDto;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;

/**
 * Client controller mediating Admissions desktop Swing views (CU20–CU23) and {@link IAdmissionsService}.
 * Enforces {@link Role#ADMINISTRATIVE_STAFF} authentication before invoking admissions actions.
 */
public class ClientAdmissionsController {
    public static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    public static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final IAdmissionsService admissionsService;
    private final ClientSessionContext sessionContext;
    private AdmissionsWorkspacePanel view;

    public ClientAdmissionsController(IAdmissionsService admissionsService) {
        this(admissionsService, ClientSessionContext.getInstance());
    }

    public ClientAdmissionsController(IAdmissionsService admissionsService, ClientSessionContext sessionContext) {
        this.admissionsService = Objects.requireNonNull(admissionsService, "admissionsService must not be null");
        this.sessionContext = sessionContext == null ? ClientSessionContext.getInstance() : sessionContext;
    }

    public void bind(AdmissionsWorkspacePanel view) {
        this.view = view;
    }

    public IAdmissionsService getAdmissionsService() {
        return admissionsService;
    }

    public ClientSessionContext getSessionContext() {
        return sessionContext;
    }

    public AdmissionDto admitPatient(String patientCip, String bedNumber) {
        requireAdmissionsRole();
        String cip = requireText(patientCip, "Patient CIP");
        String bed = requireText(bedNumber, "Bed number");
        AdmissionDto admission = admissionsService.admitPatient(cip, bed);
        if (view != null) {
            view.showFeedback("Admitted " + admission.patientCip() + " to bed " + admission.bedNumber()
                    + " (" + admission.admissionId() + ")");
        }
        return admission;
    }

    public AdmissionDto dischargePatient(String admissionId) {
        requireAdmissionsRole();
        String id = requireText(admissionId, "Admission ID");
        AdmissionDto discharged = admissionsService.dischargePatient(id);
        if (view != null) {
            view.showFeedback("Discharged admission " + discharged.admissionId() + " (" + discharged.status() + ")");
        }
        return discharged;
    }

    public RoomScheduleDto scheduleRoom(
            String roomNumber, RoomType roomType, String startText, String endText, String orderNumber) {
        requireAdmissionsRole();
        String room = requireText(roomNumber, "Room number");
        if (roomType == null) {
            throw new IllegalArgumentException("Room type is required");
        }
        LocalDateTime start = parseDateTime(startText, "Start time");
        LocalDateTime end = parseDateTime(endText, "End time");
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("End time must be after start time");
        }
        String order = requireText(orderNumber, "Order number");

        RoomScheduleDto created = admissionsService.scheduleRoom(room, roomType, start, end, order);
        List<RoomScheduleDto> daySchedules = admissionsService.getRoomSchedules(room, start.toLocalDate());
        if (view != null) {
            view.showSchedules(daySchedules);
            view.showFeedback("Scheduled " + created.scheduleId() + " in " + room + " for " + order);
        }
        return created;
    }

    public List<RoomScheduleDto> loadRoomSchedules(String roomNumber, String dateText) {
        requireAdmissionsRole();
        String room = requireText(roomNumber, "Room number");
        LocalDate date = parseDate(dateText, "Date");
        List<RoomScheduleDto> schedules = admissionsService.getRoomSchedules(room, date);
        List<RoomScheduleDto> safeList = schedules == null ? List.of() : List.copyOf(schedules);
        if (view != null) {
            view.showSchedules(safeList);
            view.showFeedback(safeList.isEmpty()
                    ? "No scheduled slots found for " + room + " on " + date
                    : "Loaded " + safeList.size() + " scheduled slot(s) for " + room);
        }
        return safeList;
    }

    public WorklistDto generateWorklist(String technicianId, String dateText) {
        requireAdmissionsRole();
        String tech = requireText(technicianId, "Technician ID");
        LocalDate date = parseDate(dateText, "Shift date");
        WorklistDto worklist = admissionsService.generateWorklist(tech, date);
        if (view != null) {
            view.showWorklist(worklist);
            view.showFeedback("Generated worklist " + worklist.worklistId() + " ("
                    + worklist.assignedOrderNumbers().size() + " order(s))");
        }
        return worklist;
    }

    private void requireAdmissionsRole() {
        if (!sessionContext.isAuthenticated() || !sessionContext.hasRole(Role.ADMINISTRATIVE_STAFF)) {
            throw new IllegalStateException("An authenticated ADMINISTRATIVE_STAFF session is required");
        }
    }

    private static LocalDateTime parseDateTime(String text, String fieldName) {
        String trimmed = requireText(text, fieldName);
        try {
            return LocalDateTime.parse(trimmed, DATE_TIME_FORMAT);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(fieldName + " must follow yyyy-MM-dd HH:mm format");
        }
    }

    private static LocalDate parseDate(String text, String fieldName) {
        String trimmed = requireText(text, fieldName);
        try {
            return LocalDate.parse(trimmed, DATE_FORMAT);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(fieldName + " must follow yyyy-MM-dd format");
        }
    }

    private static String requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " is required");
        }
        return value.trim();
    }
}
