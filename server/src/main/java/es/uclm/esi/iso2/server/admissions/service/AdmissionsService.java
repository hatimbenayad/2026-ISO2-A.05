package es.uclm.esi.iso2.server.admissions.service;

import es.uclm.esi.iso2.common.admissions.AdmissionDto;
import es.uclm.esi.iso2.common.admissions.AdmissionStatus;
import es.uclm.esi.iso2.common.admissions.BedAllocationDto;
import es.uclm.esi.iso2.common.admissions.IAdmissionsService;
import es.uclm.esi.iso2.common.admissions.RoomScheduleDto;
import es.uclm.esi.iso2.common.admissions.RoomType;
import es.uclm.esi.iso2.common.admissions.WorklistDto;
import es.uclm.esi.iso2.common.appointments.AppointmentDto;
import es.uclm.esi.iso2.common.appointments.AppointmentStatus;
import es.uclm.esi.iso2.common.orders.domain.ExaminationOrder;
import es.uclm.esi.iso2.common.orders.domain.OrderStatus;
import es.uclm.esi.iso2.common.orders.domain.Priority;
import es.uclm.esi.iso2.common.patients.domain.Patient;
import es.uclm.esi.iso2.server.admissions.persistence.IAdmissionsRepository;
import es.uclm.esi.iso2.server.appointments.domain.Appointment;
import es.uclm.esi.iso2.server.appointments.persistence.IAppointmentRepository;
import es.uclm.esi.iso2.server.appointments.persistence.InMemoryAppointmentRepository;
import es.uclm.esi.iso2.server.orders.persistence.IOrderRepository;
import es.uclm.esi.iso2.server.patients.persistence.IPatientRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Admissions management service implementing CU19–CU23 backend workflows:
 * patient admission and bed allocation, modality slot booking with overlap conflict detection (CU20),
 * appointment rescheduling (CU21), non-destructive soft-cancellation (CU22, Decision D-015),
 * and priority-sorted staff worklist generation (CU23).
 */
public final class AdmissionsService implements IAdmissionsService {
    private static final Set<AppointmentStatus> RESCHEDULABLE_STATUSES =
            EnumSet.of(AppointmentStatus.SCHEDULED, AppointmentStatus.CONFIRMED, AppointmentStatus.RESCHEDULE_REQUESTED);
    private static final Set<AppointmentStatus> CLOSED_STATUSES =
            EnumSet.of(AppointmentStatus.CANCELLED, AppointmentStatus.COMPLETED);

    private final IAdmissionsRepository admissionsRepository;
    private final IAppointmentRepository appointmentRepository;
    private final IOrderRepository orderRepository;
    private final IPatientRepository patientRepository;
    private final Clock clock;

    private final AtomicInteger admissionSequence = new AtomicInteger();
    private final AtomicInteger scheduleSequence = new AtomicInteger();
    private final AtomicInteger worklistSequence = new AtomicInteger();
    private final AtomicInteger appointmentSequence = new AtomicInteger();

    public AdmissionsService(IAdmissionsRepository admissionsRepository) {
        this(admissionsRepository, new InMemoryAppointmentRepository(), null, null, Clock.systemDefaultZone());
    }

    public AdmissionsService(IAdmissionsRepository admissionsRepository, Clock clock) {
        this(admissionsRepository, new InMemoryAppointmentRepository(), null, null, clock);
    }

    public AdmissionsService(
            IAdmissionsRepository admissionsRepository,
            IAppointmentRepository appointmentRepository,
            IOrderRepository orderRepository,
            IPatientRepository patientRepository,
            Clock clock) {
        this.admissionsRepository = Objects.requireNonNull(admissionsRepository, "admissionsRepository");
        this.appointmentRepository = Objects.requireNonNull(appointmentRepository, "appointmentRepository");
        this.orderRepository = orderRepository;
        this.patientRepository = patientRepository;
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    // ---------------------------------------------------------------- Admission & Bed Lifecycle (CU19)

    @Override
    public AdmissionDto admitPatient(String patientCip, String bedNumber) {
        String cip = requireText(patientCip, "Patient CIP");
        String bed = requireText(bedNumber, "Bed number");
        requireActivePatientIfTracked(cip);

        for (AdmissionDto existing : admissionsRepository.findAllAdmissions()) {
            if (existing.status() == AdmissionStatus.ADMITTED && cip.equals(existing.patientCip())) {
                throw new IllegalStateException("Patient " + cip + " is already admitted");
            }
            if (existing.status() == AdmissionStatus.ADMITTED && bed.equals(existing.bedNumber())) {
                throw new IllegalStateException("Bed " + bed + " is already occupied");
            }
        }
        BedAllocationDto existingBed = admissionsRepository.findBedAllocation(bed);
        if (existingBed != null && existingBed.isOccupied()) {
            throw new IllegalStateException("Bed " + bed + " is already occupied");
        }

        AdmissionDto admission = new AdmissionDto(
                nextAdmissionId(), cip, AdmissionStatus.ADMITTED, LocalDateTime.now(clock), null, bed);
        admissionsRepository.saveAdmission(admission);
        admissionsRepository.saveOrUpdateBedAllocation(
                new BedAllocationDto(bed, deriveWardNumber(bed), true, cip));
        return admission;
    }

    @Override
    public AdmissionDto dischargePatient(String admissionId) {
        String id = requireText(admissionId, "Admission ID");
        AdmissionDto current = requireAdmission(id);
        if (current.status() != AdmissionStatus.ADMITTED) {
            throw new IllegalStateException(
                    "Only admitted patients can be discharged; admission " + id + " is " + current.status());
        }
        AdmissionDto discharged = new AdmissionDto(
                current.admissionId(),
                current.patientCip(),
                AdmissionStatus.DISCHARGED,
                current.admissionTime(),
                LocalDateTime.now(clock),
                current.bedNumber());
        admissionsRepository.updateAdmission(discharged);
        releaseBedIfAssigned(current.bedNumber());
        return discharged;
    }

    /**
     * Non-destructive soft cancellation of an admission record (Decision D-015).
     */
    public AdmissionDto cancelAdmission(String admissionId) {
        String id = requireText(admissionId, "Admission ID");
        AdmissionDto current = requireAdmission(id);
        if (current.status() == AdmissionStatus.CANCELLED || current.status() == AdmissionStatus.DISCHARGED) {
            throw new IllegalStateException(
                    "Admission " + id + " is " + current.status() + " and cannot be cancelled");
        }
        AdmissionDto cancelled = new AdmissionDto(
                current.admissionId(),
                current.patientCip(),
                AdmissionStatus.CANCELLED,
                current.admissionTime(),
                LocalDateTime.now(clock),
                current.bedNumber());
        admissionsRepository.updateAdmission(cancelled);
        releaseBedIfAssigned(current.bedNumber());
        return cancelled;
    }

    public AdmissionDto getAdmission(String admissionId) {
        String id = requireText(admissionId, "Admission ID");
        return requireAdmission(id);
    }

    public BedAllocationDto getBedAllocation(String bedId) {
        String id = requireText(bedId, "Bed ID");
        return admissionsRepository.findBedAllocation(id);
    }

    // ---------------------------------------------------------------- Room Scheduling & Booking (CU20)

    @Override
    public RoomScheduleDto scheduleRoom(
            String roomNumber,
            RoomType roomType,
            LocalDateTime start,
            LocalDateTime end,
            String orderNumber) {
        String room = requireText(roomNumber, "Room number");
        if (roomType == null) {
            throw new IllegalArgumentException("Room type cannot be null");
        }
        validateTimeRange(start, end);
        String order = requireText(orderNumber, "Order number");

        ensureNoSlotConflict(room, start, end, null);
        ensureOrderNotAlreadyScheduled(order);

        RoomScheduleDto schedule = new RoomScheduleDto(nextScheduleId(), room, roomType, start, end, order);
        admissionsRepository.saveRoomSchedule(schedule);
        return schedule;
    }

    @Override
    public List<RoomScheduleDto> getRoomSchedules(String roomNumber, LocalDate date) {
        String room = requireText(roomNumber, "Room number");
        if (date == null) {
            throw new IllegalArgumentException("Date cannot be null");
        }
        return admissionsRepository.findActiveRoomSchedules(room, date);
    }

    /**
     * CU20: allocates a modality/room slot without overlap and creates a SCHEDULED appointment.
     */
    public AppointmentDto bookAppointment(
            String patientCip,
            String orderNumber,
            String roomNumber,
            RoomType roomType,
            LocalDateTime start,
            LocalDateTime end) {
        String cip = requireText(patientCip, "Patient CIP");
        String orderId = requireText(orderNumber, "Order number");
        requireActivePatientIfTracked(cip);

        ExaminationOrder order = null;
        if (orderRepository != null) {
            order = orderRepository.findById(orderId);
            if (order == null) {
                throw new NoSuchElementException("Examination order not found: " + orderId);
            }
            if (order.getOrderStatus() != OrderStatus.ORDERED) {
                throw new IllegalStateException(
                        "Only ORDERED procedures can be booked; order " + orderId + " is " + order.getOrderStatus());
            }
        }

        scheduleRoom(roomNumber, roomType, start, end, orderId);

        if (order != null) {
            order.setOrderStatus(OrderStatus.SCHEDULED);
            orderRepository.update(order);
        }

        Appointment appointment = Appointment.scheduled(
                nextAppointmentId(), cip, orderId, start, roomNumber.trim());
        appointmentRepository.save(appointment);
        return appointment.toDto();
    }

    // ---------------------------------------------------------------- Appointment Rescheduling (CU21)

    /**
     * CU21: moves a reschedulable appointment to a validated non-overlapping slot and updates room schedules.
     */
    public AppointmentDto rescheduleAppointment(
            String appointmentId,
            String newRoomNumber,
            RoomType newRoomType,
            LocalDateTime newStart,
            LocalDateTime newEnd,
            String justification) {
        String id = requireText(appointmentId, "Appointment ID");
        String room = requireText(newRoomNumber, "Room number");
        if (newRoomType == null) {
            throw new IllegalArgumentException("Room type cannot be null");
        }
        validateTimeRange(newStart, newEnd);
        requireText(justification, "Justification");

        Appointment current = requireAppointment(id);
        if (!RESCHEDULABLE_STATUSES.contains(current.getStatus())) {
            throw new IllegalStateException(
                    "Appointment " + id + " cannot be rescheduled in status " + current.getStatus());
        }

        RoomScheduleDto previousSchedule = findActiveScheduleForAppointment(current);
        String excludedScheduleId = previousSchedule != null ? previousSchedule.scheduleId() : null;
        ensureNoSlotConflict(room, newStart, newEnd, excludedScheduleId);

        if (previousSchedule != null) {
            admissionsRepository.releaseRoomSchedule(previousSchedule.scheduleId());
        }

        String linkedOrder = current.getOrderNumber() != null ? current.getOrderNumber() : id;
        RoomScheduleDto newSchedule = new RoomScheduleDto(
                nextScheduleId(), room, newRoomType, newStart, newEnd, linkedOrder);
        admissionsRepository.saveRoomSchedule(newSchedule);

        Appointment updated = Appointment.scheduled(
                current.getAppointmentId(),
                current.getPatientCip(),
                current.getOrderNumber(),
                newStart,
                room);
        appointmentRepository.update(updated);
        return updated.toDto();
    }

    // ---------------------------------------------------------------- Soft Cancellation (CU22, D-015)

    /**
     * CU22: non-destructively transitions an appointment to CANCELLED with justification and audit timestamp,
     * releases its room slot for future bookings, and returns linked SCHEDULED orders to ORDERED.
     */
    public AppointmentDto cancelAppointment(String appointmentId, String justification) {
        String id = requireText(appointmentId, "Appointment ID");
        String reason = requireText(justification, "Cancellation justification");

        Appointment current = requireAppointment(id);
        if (CLOSED_STATUSES.contains(current.getStatus())) {
            throw new IllegalStateException(
                    "Appointment " + id + " is " + current.getStatus() + " and cannot be cancelled");
        }

        current.cancel(reason, LocalDateTime.now(clock));
        appointmentRepository.update(current);

        RoomScheduleDto activeSchedule = findActiveScheduleForAppointment(current);
        if (activeSchedule != null) {
            admissionsRepository.releaseRoomSchedule(activeSchedule.scheduleId());
        }

        if (orderRepository != null && current.getOrderNumber() != null) {
            ExaminationOrder order = orderRepository.findById(current.getOrderNumber());
            if (order != null && order.getOrderStatus() == OrderStatus.SCHEDULED) {
                order.setOrderStatus(OrderStatus.ORDERED);
                orderRepository.update(order);
            }
        }
        return current.toDto();
    }

    public AppointmentDto getAppointment(String appointmentId) {
        String id = requireText(appointmentId, "Appointment ID");
        return requireAppointment(id).toDto();
    }

    // ---------------------------------------------------------------- Worklist Dispatching (CU23)

    /**
     * CU23: generates a staff worklist for a shift date sorted strictly by clinical priority
     * (URGENT, PREFERENTIAL, ROUTINE) and chronological start time.
     */
    @Override
    public WorklistDto generateWorklist(String technicianId, LocalDate date) {
        String tech = requireText(technicianId, "Technician ID");
        if (date == null) {
            throw new IllegalArgumentException("Date cannot be null");
        }

        List<RoomScheduleDto> activeSchedules = admissionsRepository.findActiveRoomSchedulesByDate(date);
        Comparator<RoomScheduleDto> byPriorityThenTime = Comparator
                .comparing(this::resolvePriorityForSchedule)
                .thenComparing(RoomScheduleDto::startTime)
                .thenComparing(RoomScheduleDto::scheduleId);

        List<String> sortedOrderNumbers = activeSchedules.stream()
                .filter(schedule -> schedule.assignedOrderNumber() != null && !schedule.assignedOrderNumber().isBlank())
                .sorted(byPriorityThenTime)
                .map(RoomScheduleDto::assignedOrderNumber)
                .toList();

        WorklistDto worklist = new WorklistDto(nextWorklistId(), tech, date, sortedOrderNumbers);
        admissionsRepository.saveWorklist(worklist);
        return worklist;
    }

    public List<WorklistDto> getWorklistsByDate(LocalDate date) {
        if (date == null) {
            throw new IllegalArgumentException("Date cannot be null");
        }
        return admissionsRepository.findWorklistsByDate(date);
    }

    // ---------------------------------------------------------------- Internal Helpers

    private void ensureNoSlotConflict(String roomNumber, LocalDateTime start, LocalDateTime end, String excludeScheduleId) {
        for (RoomScheduleDto existing : admissionsRepository.findAllRoomSchedules()) {
            if (admissionsRepository.isRoomScheduleReleased(existing.scheduleId())) {
                continue;
            }
            if (excludeScheduleId != null && excludeScheduleId.equals(existing.scheduleId())) {
                continue;
            }
            if (roomNumber.equals(existing.roomNumber())
                    && existing.startTime().isBefore(end)
                    && existing.endTime().isAfter(start)) {
                throw new IllegalStateException(
                        "Slot conflict: room " + roomNumber + " already reserved between "
                                + existing.startTime() + " and " + existing.endTime());
            }
        }
    }

    private void ensureOrderNotAlreadyScheduled(String orderNumber) {
        for (RoomScheduleDto existing : admissionsRepository.findAllRoomSchedules()) {
            if (!admissionsRepository.isRoomScheduleReleased(existing.scheduleId())
                    && orderNumber.equals(existing.assignedOrderNumber())) {
                throw new IllegalStateException("Order " + orderNumber + " already has an active room reservation");
            }
        }
    }

    private RoomScheduleDto findActiveScheduleForAppointment(Appointment appointment) {
        for (RoomScheduleDto schedule : admissionsRepository.findAllRoomSchedules()) {
            if (admissionsRepository.isRoomScheduleReleased(schedule.scheduleId())) {
                continue;
            }
            if (appointment.getOrderNumber() != null
                    && appointment.getOrderNumber().equals(schedule.assignedOrderNumber())) {
                return schedule;
            }
            if (appointment.getRoomNumber() != null
                    && appointment.getRoomNumber().equals(schedule.roomNumber())
                    && appointment.getScheduledTime() != null
                    && appointment.getScheduledTime().equals(schedule.startTime())) {
                return schedule;
            }
        }
        return null;
    }

    private Priority resolvePriorityForSchedule(RoomScheduleDto schedule) {
        if (orderRepository == null || schedule.assignedOrderNumber() == null) {
            return Priority.ROUTINE;
        }
        ExaminationOrder order = orderRepository.findById(schedule.assignedOrderNumber());
        return order != null && order.getPriority() != null ? order.getPriority() : Priority.ROUTINE;
    }

    private void releaseBedIfAssigned(String bedNumber) {
        if (bedNumber == null || bedNumber.isBlank()) {
            return;
        }
        BedAllocationDto currentBed = admissionsRepository.findBedAllocation(bedNumber);
        String ward = currentBed != null ? currentBed.wardNumber() : deriveWardNumber(bedNumber);
        admissionsRepository.saveOrUpdateBedAllocation(new BedAllocationDto(bedNumber, ward, false, null));
    }

    private static String deriveWardNumber(String bedNumber) {
        int dashIdx = bedNumber.indexOf('-');
        return dashIdx > 0 ? bedNumber.substring(0, dashIdx) : "GENERAL";
    }

    private void requireActivePatientIfTracked(String patientCip) {
        if (patientRepository == null) {
            return;
        }
        Patient patient = findPatientByCipOrId(patientCip);
        if (patient == null) {
            throw new NoSuchElementException("Patient not found: " + patientCip);
        }
        if (!patient.isActive()) {
            throw new IllegalStateException("Patient " + patientCip + " is discharged");
        }
    }

    private Patient findPatientByCipOrId(String identifier) {
        Patient byId = patientRepository.findById(identifier);
        if (byId != null) {
            return byId;
        }
        for (Patient candidate : patientRepository.findAll()) {
            if (identifier.equals(candidate.getHealthCardNumber())) {
                return candidate;
            }
        }
        return null;
    }

    private AdmissionDto requireAdmission(String admissionId) {
        AdmissionDto admission = admissionsRepository.findAdmissionById(admissionId);
        if (admission == null) {
            throw new NoSuchElementException("Admission not found: " + admissionId);
        }
        return admission;
    }

    private Appointment requireAppointment(String appointmentId) {
        Appointment appointment = appointmentRepository.findById(appointmentId);
        if (appointment == null) {
            throw new NoSuchElementException("Appointment not found: " + appointmentId);
        }
        return appointment;
    }

    private static void validateTimeRange(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null) {
            throw new IllegalArgumentException("Start and end times cannot be null");
        }
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("End time must be strictly after start time");
        }
    }

    private static String requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " cannot be null or blank");
        }
        return value.trim();
    }

    private String nextAdmissionId() {
        String id;
        do {
            id = String.format("ADM-%04d", admissionSequence.incrementAndGet());
        } while (admissionsRepository.existsAdmissionById(id));
        return id;
    }

    private String nextScheduleId() {
        String id;
        do {
            id = String.format("SCH-%04d", scheduleSequence.incrementAndGet());
        } while (admissionsRepository.existsRoomScheduleById(id));
        return id;
    }

    private String nextWorklistId() {
        String id;
        do {
            id = String.format("WRK-%04d", worklistSequence.incrementAndGet());
        } while (admissionsRepository.existsWorklistById(id));
        return id;
    }

    private String nextAppointmentId() {
        String id;
        do {
            id = String.format("APT-%04d", appointmentSequence.incrementAndGet());
        } while (appointmentRepository.existsById(id));
        return id;
    }
}
