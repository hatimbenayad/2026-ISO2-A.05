package es.uclm.esi.iso2.server.admissions.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.admissions.AdmissionDto;
import es.uclm.esi.iso2.common.admissions.AdmissionStatus;
import es.uclm.esi.iso2.common.admissions.BedAllocationDto;
import es.uclm.esi.iso2.common.admissions.RoomScheduleDto;
import es.uclm.esi.iso2.common.admissions.RoomType;
import es.uclm.esi.iso2.common.admissions.WorklistDto;
import es.uclm.esi.iso2.common.appointments.AppointmentDto;
import es.uclm.esi.iso2.common.appointments.AppointmentStatus;
import es.uclm.esi.iso2.common.orders.domain.ExaminationOrder;
import es.uclm.esi.iso2.common.orders.domain.OrderStatus;
import es.uclm.esi.iso2.common.orders.domain.Priority;
import es.uclm.esi.iso2.common.patients.domain.Gender;
import es.uclm.esi.iso2.common.patients.domain.Patient;
import es.uclm.esi.iso2.server.admissions.persistence.InMemoryAdmissionsRepository;
import es.uclm.esi.iso2.server.appointments.domain.Appointment;
import es.uclm.esi.iso2.server.appointments.persistence.InMemoryAppointmentRepository;
import es.uclm.esi.iso2.server.orders.persistence.InMemoryOrderRepository;
import es.uclm.esi.iso2.server.patients.persistence.InMemoryPatientRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AdmissionsServiceTest {

    private static final Instant FIXED_INSTANT = Instant.parse("2026-12-04T10:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC);

    private InMemoryAdmissionsRepository admissionsRepository;
    private InMemoryAppointmentRepository appointmentRepository;
    private InMemoryOrderRepository orderRepository;
    private InMemoryPatientRepository patientRepository;
    private AdmissionsService service;

    @BeforeEach
    void setUp() {
        admissionsRepository = new InMemoryAdmissionsRepository();
        appointmentRepository = new InMemoryAppointmentRepository();
        orderRepository = new InMemoryOrderRepository();
        patientRepository = new InMemoryPatientRepository();
        service = new AdmissionsService(
                admissionsRepository, appointmentRepository, orderRepository, patientRepository, FIXED_CLOCK);

        Patient activePatient = new Patient(
                "PAT-1", "12345678A", "CLM-0001", "Ana", "Lopez",
                LocalDate.of(1990, 5, 10), Gender.FEMALE, null, null, null, LocalDateTime.now(FIXED_CLOCK));
        patientRepository.save(activePatient);

        Patient secondPatient = new Patient(
                "PAT-2", "87654321B", "CLM-0002", "Luis", "Perez",
                LocalDate.of(1985, 3, 20), Gender.MALE, null, null, null, LocalDateTime.now(FIXED_CLOCK));
        patientRepository.save(secondPatient);

        Patient dischargedPatient = new Patient(
                "PAT-3", "11223344C", "CLM-0003", "Eva", "Ruiz",
                LocalDate.of(1975, 1, 1), Gender.FEMALE, null, null, null, LocalDateTime.now(FIXED_CLOCK));
        dischargedPatient.discharge(LocalDateTime.now(FIXED_CLOCK).minusDays(1));
        patientRepository.save(dischargedPatient);
    }

    @Test
    @DisplayName("CU19: admit, discharge, soft-cancel and prevent bed or patient double-booking")
    void admissionAndBedLifecycle() {
        AdmissionDto admission = service.admitPatient("CLM-0001", "W2-204");
        assertEquals("ADM-0001", admission.admissionId());
        assertEquals(AdmissionStatus.ADMITTED, admission.status());
        assertNotNull(admission.admissionTime());
        assertNull(admission.dischargeTime());

        BedAllocationDto bed = service.getBedAllocation("W2-204");
        assertTrue(bed.isOccupied());
        assertEquals("W2", bed.wardNumber());

        assertThrows(IllegalStateException.class, () -> service.admitPatient("CLM-0001", "W2-205"));
        assertThrows(IllegalStateException.class, () -> service.admitPatient("CLM-0002", "W2-204"));
        assertThrows(NoSuchElementException.class, () -> service.admitPatient("UNKNOWN-CIP", "W2-205"));
        assertThrows(IllegalStateException.class, () -> service.admitPatient("CLM-0003", "W2-205"));

        AdmissionDto discharged = service.dischargePatient("ADM-0001");
        assertEquals(AdmissionStatus.DISCHARGED, discharged.status());
        assertNotNull(discharged.dischargeTime());
        assertFalse(service.getBedAllocation("W2-204").isOccupied());
        assertThrows(IllegalStateException.class, () -> service.dischargePatient("ADM-0001"));
        assertThrows(IllegalStateException.class, () -> service.cancelAdmission("ADM-0001"));

        AdmissionDto second = service.admitPatient("CLM-0002", "BED10");
        assertEquals("GENERAL", service.getBedAllocation("BED10").wardNumber());
        AdmissionDto cancelled = service.cancelAdmission(second.admissionId());
        assertEquals(AdmissionStatus.CANCELLED, cancelled.status());
        assertEquals(cancelled, service.getAdmission(second.admissionId()));
        assertFalse(service.getBedAllocation("BED10").isOccupied());

        assertThrows(NoSuchElementException.class, () -> service.getAdmission("MISSING"));
        assertThrows(IllegalArgumentException.class, () -> service.admitPatient(" ", "W2-204"));
    }

    @Test
    @DisplayName("CU20: book appointment transitions order to SCHEDULED and prevents slot conflicts")
    void bookAppointmentAndConflictDetection() {
        ExaminationOrder order1 = new ExaminationOrder("ORD-0001", "PAT-1", "DOC-1", "MRI", "Knee pain", Priority.URGENT);
        ExaminationOrder order2 = new ExaminationOrder("ORD-0002", "PAT-2", "DOC-1", "MRI", "Checkup", Priority.ROUTINE);
        orderRepository.save(order1);
        orderRepository.save(order2);

        LocalDateTime start = LocalDateTime.of(2026, 12, 6, 9, 0);
        LocalDateTime end = LocalDateTime.of(2026, 12, 6, 9, 45);

        AppointmentDto booked = service.bookAppointment("CLM-0001", "ORD-0001", "MRI-01", RoomType.MRI, start, end);
        assertEquals("APT-0001", booked.appointmentId());
        assertEquals(AppointmentStatus.SCHEDULED, booked.status());
        assertEquals(OrderStatus.SCHEDULED, orderRepository.findById("ORD-0001").getOrderStatus());
        assertEquals(1, service.getRoomSchedules("MRI-01", start.toLocalDate()).size());

        // Overlapping slot on same room must fail
        assertThrows(IllegalStateException.class, () ->
                service.bookAppointment("CLM-0002", "ORD-0002", "MRI-01", RoomType.MRI,
                        start.plusMinutes(15), end.plusMinutes(15)));

        // Already-scheduled order cannot be booked again
        assertThrows(IllegalStateException.class, () ->
                service.bookAppointment("CLM-0001", "ORD-0001", "MRI-02", RoomType.MRI, start, end));

        // Adjacent non-overlapping slot succeeds
        AppointmentDto adjacent = service.bookAppointment("CLM-0002", "ORD-0002", "MRI-01", RoomType.MRI, end, end.plusMinutes(30));
        assertEquals(AppointmentStatus.SCHEDULED, adjacent.status());
        assertEquals(2, service.getRoomSchedules("MRI-01", start.toLocalDate()).size());

        // Unknown order or invalid time range checks
        assertThrows(NoSuchElementException.class, () ->
                service.bookAppointment("CLM-0001", "ORD-9999", "MRI-02", RoomType.MRI, start, end));
        assertThrows(IllegalArgumentException.class, () ->
                service.scheduleRoom("MRI-02", RoomType.MRI, end, start, "ORD-0003"));
        assertThrows(IllegalArgumentException.class, () ->
                service.scheduleRoom("MRI-02", null, start, end, "ORD-0003"));
        assertThrows(IllegalArgumentException.class, () -> service.getRoomSchedules("MRI-01", null));
    }

    @Test
    @DisplayName("CU21: reschedule appointment transfers slot atomically and checks overlap")
    void rescheduleAppointmentWorkflow() {
        ExaminationOrder order1 = new ExaminationOrder("ORD-0001", "PAT-1", "DOC-1", "CT", "Sinus", Priority.ROUTINE);
        ExaminationOrder order2 = new ExaminationOrder("ORD-0002", "PAT-2", "DOC-1", "CT", "Headache", Priority.URGENT);
        orderRepository.save(order1);
        orderRepository.save(order2);

        LocalDateTime slot1Start = LocalDateTime.of(2026, 12, 7, 10, 0);
        LocalDateTime slot1End = slot1Start.plusMinutes(30);
        LocalDateTime slot2Start = LocalDateTime.of(2026, 12, 7, 11, 0);
        LocalDateTime slot2End = slot2Start.plusMinutes(30);

        AppointmentDto apt1 = service.bookAppointment("CLM-0001", "ORD-0001", "CT-01", RoomType.CT, slot1Start, slot1End);
        service.bookAppointment("CLM-0002", "ORD-0002", "CT-01", RoomType.CT, slot2Start, slot2End);

        // Attempt to reschedule into occupied slot2 must fail and preserve apt1's original slot
        assertThrows(IllegalStateException.class, () ->
                service.rescheduleAppointment(apt1.appointmentId(), "CT-01", RoomType.CT, slot2Start, slot2End, "Conflict test"));
        assertEquals(slot1Start, service.getAppointment(apt1.appointmentId()).scheduledTime());

        // Rescheduling to an overlapping partial time with own old slot (10:15-10:45) succeeds cleanly
        AppointmentDto rescheduled = service.rescheduleAppointment(
                apt1.appointmentId(), "CT-01", RoomType.CT, slot1Start.plusMinutes(15), slot1End.plusMinutes(15), "Shift 15 mins");
        assertEquals(slot1Start.plusMinutes(15), rescheduled.scheduledTime());
        assertEquals(AppointmentStatus.SCHEDULED, rescheduled.status());

        // Original 10:00-10:15 was released, and 10:15-10:45 is active
        List<RoomScheduleDto> activeSlots = service.getRoomSchedules("CT-01", slot1Start.toLocalDate());
        assertEquals(2, activeSlots.size());
        assertEquals(3, admissionsRepository.findAllRoomSchedules().size());

        // Non-reschedulable completed appointment throws
        Appointment completed = new Appointment("APT-COMP", "CLM-0001", null, slot1Start, "CT-01", AppointmentStatus.COMPLETED);
        appointmentRepository.save(completed);
        assertThrows(IllegalStateException.class, () ->
                service.rescheduleAppointment("APT-COMP", "CT-02", RoomType.CT, slot2Start, slot2End, "Late change"));
        assertThrows(NoSuchElementException.class, () ->
                service.rescheduleAppointment("MISSING", "CT-02", RoomType.CT, slot2Start, slot2End, "Unknown"));
    }

    @Test
    @DisplayName("CU22: soft-cancellation marks CANCELLED with justification, releases slot and reverts order (D-015)")
    void cancelAppointmentNonDestructive() {
        ExaminationOrder order = new ExaminationOrder("ORD-0010", "PAT-1", "DOC-1", "XRAY", "Chest", Priority.PREFERENTIAL);
        orderRepository.save(order);

        LocalDateTime start = LocalDateTime.of(2026, 12, 8, 9, 0);
        LocalDateTime end = start.plusMinutes(20);
        AppointmentDto booked = service.bookAppointment("CLM-0001", "ORD-0010", "XR-01", RoomType.XRAY, start, end);

        assertThrows(IllegalArgumentException.class, () -> service.cancelAppointment(booked.appointmentId(), " "));

        AppointmentDto cancelled = service.cancelAppointment(booked.appointmentId(), "Patient unavailable");
        assertEquals(AppointmentStatus.CANCELLED, cancelled.status());
        assertEquals("Patient unavailable", cancelled.cancellationReason());

        // Appointment record still exists in repository (non-destructive, D-015)
        Appointment stored = appointmentRepository.findById(booked.appointmentId());
        assertNotNull(stored);
        assertEquals(AppointmentStatus.CANCELLED, stored.getStatus());
        assertNotNull(stored.getCancelledAt());

        // Room slot is freed so another booking can use it, while schedule history remains
        assertTrue(service.getRoomSchedules("XR-01", start.toLocalDate()).isEmpty());
        assertEquals(1, admissionsRepository.findAllRoomSchedules().size());

        // Order reverted back to ORDERED so it can be rebooked cleanly
        assertEquals(OrderStatus.ORDERED, orderRepository.findById("ORD-0010").getOrderStatus());

        // Already cancelled cannot be cancelled again
        assertThrows(IllegalStateException.class, () -> service.cancelAppointment(booked.appointmentId(), "Duplicate"));

        // Rebooking freed slot and reverted order now works
        AppointmentDto rebooked = service.bookAppointment("CLM-0001", "ORD-0010", "XR-01", RoomType.XRAY, start, end);
        assertEquals(AppointmentStatus.SCHEDULED, rebooked.status());
    }

    @Test
    @DisplayName("CU23: worklists sort strictly by URGENT > PREFERENTIAL > ROUTINE and time")
    void generateWorklistSortedByClinicalPriority() {
        LocalDate date = LocalDate.of(2026, 12, 9);
        orderRepository.save(new ExaminationOrder("ORD-ROUTINE", "PAT-1", "DOC-1", "MRI", "Follow-up", Priority.ROUTINE));
        orderRepository.save(new ExaminationOrder("ORD-PREF", "PAT-1", "DOC-1", "CT", "Pain", Priority.PREFERENTIAL));
        orderRepository.save(new ExaminationOrder("ORD-URGENT-LATE", "PAT-2", "DOC-1", "MRI", "Trauma", Priority.URGENT));
        orderRepository.save(new ExaminationOrder("ORD-URGENT-EARLY", "PAT-1", "DOC-1", "XRAY", "Acute", Priority.URGENT));

        service.scheduleRoom("MRI-1", RoomType.MRI, date.atTime(8, 0), date.atTime(8, 30), "ORD-ROUTINE");
        service.scheduleRoom("CT-1", RoomType.CT, date.atTime(9, 0), date.atTime(9, 30), "ORD-PREF");
        service.scheduleRoom("MRI-1", RoomType.MRI, date.atTime(14, 0), date.atTime(14, 30), "ORD-URGENT-LATE");
        service.scheduleRoom("XR-1", RoomType.XRAY, date.atTime(10, 0), date.atTime(10, 30), "ORD-URGENT-EARLY");

        WorklistDto worklist = service.generateWorklist("TECH-07", date);
        assertEquals("WRK-0001", worklist.worklistId());
        assertEquals("TECH-07", worklist.technicianId());
        assertEquals(
                List.of("ORD-URGENT-EARLY", "ORD-URGENT-LATE", "ORD-PREF", "ORD-ROUTINE"),
                worklist.assignedOrderNumbers());
        assertEquals(1, service.getWorklistsByDate(date).size());

        assertThrows(IllegalArgumentException.class, () -> service.generateWorklist("TECH-07", null));
        assertThrows(IllegalArgumentException.class, () -> service.getWorklistsByDate(null));
    }

    @Test
    @DisplayName("Standalone constructors work without external repositories")
    void standaloneConstructors() {
        AdmissionsService standalone = new AdmissionsService(new InMemoryAdmissionsRepository());
        AdmissionsService fixedStandalone = new AdmissionsService(new InMemoryAdmissionsRepository(), FIXED_CLOCK);

        AdmissionDto admission = standalone.admitPatient("CLM-777", "B-01");
        assertEquals(AdmissionStatus.ADMITTED, admission.status());

        LocalDateTime start = LocalDateTime.of(2026, 12, 10, 9, 0);
        AppointmentDto booked = fixedStandalone.bookAppointment(
                "CLM-888", "ORD-STANDALONE", "US-01", RoomType.ULTRASOUND, start, start.plusMinutes(30));
        assertEquals(AppointmentStatus.SCHEDULED, booked.status());
        assertEquals(1, fixedStandalone.generateWorklist("TECH-01", start.toLocalDate()).assignedOrderNumbers().size());
    }

    @Test
    @DisplayName("Edge cases: null arguments, pre-occupied beds, different room concurrency, and state transitions")
    void edgeCasesAndBranchCoverage() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 11, 8, 0);
        LocalDateTime end = start.plusMinutes(30);

        // Pre-occupied bed guard even without active AdmissionDto
        admissionsRepository.saveOrUpdateBedAllocation(new BedAllocationDto("PRE-01", "PRE", true, "EXT-1"));
        assertThrows(IllegalStateException.class, () -> service.admitPatient("PAT-1", "PRE-01"));

        // Match patient directly by patientId ("PAT-1") instead of CIP
        AdmissionDto byId = service.admitPatient("PAT-1", "W1-01");
        assertEquals("PAT-1", byId.patientCip());
        assertNotNull(service.getBedAllocation("W1-01"));
        assertThrows(IllegalArgumentException.class, () -> service.getBedAllocation(" "));

        // Invalid time range guards
        assertThrows(IllegalArgumentException.class, () -> service.scheduleRoom("R-1", RoomType.CT, null, end, "ORD-X"));
        assertThrows(IllegalArgumentException.class, () -> service.scheduleRoom("R-1", RoomType.CT, start, null, "ORD-X"));
        assertThrows(IllegalArgumentException.class, () -> service.scheduleRoom("R-1", RoomType.CT, start, start, "ORD-X"));
        assertThrows(IllegalArgumentException.class, () -> service.scheduleRoom(" ", RoomType.CT, start, end, "ORD-X"));

        // Non-ORDERED examination order cannot be booked
        ExaminationOrder performed = new ExaminationOrder("ORD-DONE", "PAT-1", "DOC-1", "CT", "Done", Priority.ROUTINE);
        performed.setOrderStatus(OrderStatus.PERFORMED);
        orderRepository.save(performed);
        assertThrows(IllegalStateException.class, () ->
                service.bookAppointment("CLM-0001", "ORD-DONE", "CT-1", RoomType.CT, start, end));

        // Same time slot across different rooms succeeds cleanly
        service.scheduleRoom("CT-1", RoomType.CT, start, end, "ORD-ROOM-1");
        service.scheduleRoom("CT-2", RoomType.CT, start, end, "ORD-ROOM-2");
        assertEquals(List.of("ORD-ROOM-1", "ORD-ROOM-2"),
                service.generateWorklist("TECH-2", start.toLocalDate()).assignedOrderNumbers());

        // Reschedule an appointment without linked order and missing room type validation
        Appointment standaloneApt = Appointment.scheduled("APT-99", "CLM-0001", null, start.plusHours(3), "US-02");
        appointmentRepository.save(standaloneApt);
        assertThrows(IllegalArgumentException.class, () ->
                service.rescheduleAppointment("APT-99", "US-03", null, start.plusHours(4), end.plusHours(4), "Reason"));
        AppointmentDto moved = service.rescheduleAppointment(
                "APT-99", "US-03", RoomType.ULTRASOUND, start.plusHours(4), end.plusHours(4), "Room change");
        assertEquals("US-03", moved.roomNumber());

        // Rescheduling same room to completely earlier non-overlapping slot releases old slot
        AppointmentDto movedAgain = service.rescheduleAppointment(
                "APT-99", "US-03", RoomType.ULTRASOUND, start.plusHours(5), end.plusHours(5), "Later");
        assertEquals(start.plusHours(5), movedAgain.scheduledTime());

        // Soft cancel appointment whose order is null or already cancelled/missing
        AppointmentDto cancelledStandalone = service.cancelAppointment("APT-99", "No longer needed");
        assertEquals(AppointmentStatus.CANCELLED, cancelledStandalone.status());
        assertThrows(NoSuchElementException.class, () -> service.getAppointment("APT-NONE"));
        assertThrows(NoSuchElementException.class, () -> service.cancelAppointment("APT-NONE", "Reason"));
    }
}
