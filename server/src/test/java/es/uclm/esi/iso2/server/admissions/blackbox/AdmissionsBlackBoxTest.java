package es.uclm.esi.iso2.server.admissions.blackbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.admissions.AdmissionDto;
import es.uclm.esi.iso2.common.admissions.AdmissionStatus;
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
import es.uclm.esi.iso2.server.admissions.service.AdmissionsService;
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
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("IT3 Black-Box EP/BVA & Error Guessing Suite for Admissions (CU20–CU23)")
class AdmissionsBlackBoxTest {

    private static final Instant FIXED_INSTANT = Instant.parse("2026-12-04T10:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC);

    private InMemoryAdmissionsRepository admissionsRepository;
    private InMemoryAppointmentRepository appointmentRepository;
    private InMemoryOrderRepository orderRepository;
    private InMemoryPatientRepository patientRepository;
    private AdmissionsService admissionsService;

    @BeforeEach
    void setUp() {
        admissionsRepository = new InMemoryAdmissionsRepository();
        appointmentRepository = new InMemoryAppointmentRepository();
        orderRepository = new InMemoryOrderRepository();
        patientRepository = new InMemoryPatientRepository();
        admissionsService = new AdmissionsService(
                admissionsRepository, appointmentRepository, orderRepository, patientRepository, FIXED_CLOCK);

        patientRepository.save(new Patient(
                "PAT-1", "11111111A", "CLM-0001", "Ana", "Lopez",
                LocalDate.of(1990, 1, 1), Gender.FEMALE, null, null, null, LocalDateTime.now(FIXED_CLOCK)));
        patientRepository.save(new Patient(
                "PAT-2", "22222222B", "CLM-0002", "Luis", "Perez",
                LocalDate.of(1988, 2, 2), Gender.MALE, null, null, null, LocalDateTime.now(FIXED_CLOCK)));

        Patient discharged = new Patient(
                "PAT-3", "33333333C", "CLM-0003", "Eva", "Ruiz",
                LocalDate.of(1970, 3, 3), Gender.FEMALE, null, null, null, LocalDateTime.now(FIXED_CLOCK));
        discharged.discharge(LocalDateTime.now(FIXED_CLOCK).minusDays(1));
        patientRepository.save(discharged);
    }

    @Nested
    @DisplayName("CU20 Booking Partitions & Time Slot Boundary Values")
    class Cu20BookingAndBoundaries {

        @Test
        @DisplayName("EP-BOOK-01: Valid slot allocation books appointment and sets order to SCHEDULED")
        void validBooking() {
            orderRepository.save(new ExaminationOrder("ORD-1", "PAT-1", "DOC-1", "MRI", "Knee", Priority.ROUTINE));
            LocalDateTime start = LocalDateTime.of(2026, 12, 10, 9, 0);
            LocalDateTime end = LocalDateTime.of(2026, 12, 10, 9, 45);

            AppointmentDto dto = admissionsService.bookAppointment("CLM-0001", "ORD-1", "MRI-01", RoomType.MRI, start, end);
            assertEquals(AppointmentStatus.SCHEDULED, dto.status());
            assertEquals(OrderStatus.SCHEDULED, orderRepository.findById("ORD-1").getOrderStatus());
        }

        @Test
        @DisplayName("EP-BOOK-02/03/04: Rejects unknown/discharged patient, invalid order status and null/blank fields")
        void invalidBookingPartitions() {
            LocalDateTime start = LocalDateTime.of(2026, 12, 10, 9, 0);
            LocalDateTime end = start.plusMinutes(30);

            assertThrows(NoSuchElementException.class, () ->
                    admissionsService.bookAppointment("UNKNOWN", "ORD-1", "MRI-01", RoomType.MRI, start, end));
            assertThrows(IllegalStateException.class, () ->
                    admissionsService.bookAppointment("CLM-0003", "ORD-1", "MRI-01", RoomType.MRI, start, end));

            ExaminationOrder performed = new ExaminationOrder("ORD-PERF", "PAT-1", "DOC-1", "CT", "Done", Priority.ROUTINE);
            performed.setOrderStatus(OrderStatus.PERFORMED);
            orderRepository.save(performed);
            assertThrows(IllegalStateException.class, () ->
                    admissionsService.bookAppointment("CLM-0001", "ORD-PERF", "CT-01", RoomType.CT, start, end));

            assertThrows(IllegalArgumentException.class, () ->
                    admissionsService.scheduleRoom(" ", RoomType.MRI, start, end, "ORD-1"));
            assertThrows(IllegalArgumentException.class, () ->
                    admissionsService.scheduleRoom("MRI-01", null, start, end, "ORD-1"));
        }

        @Test
        @DisplayName("BVA-SLOT-01/02/03/04: Exact boundary, 1-minute overlap, zero-length/inverted and cross-room concurrency")
        void slotOverlapBoundaries() {
            LocalDateTime t0 = LocalDateTime.of(2026, 12, 10, 9, 0);
            LocalDateTime t1 = LocalDateTime.of(2026, 12, 10, 9, 45);

            admissionsService.scheduleRoom("MRI-01", RoomType.MRI, t0, t1, "ORD-A");

            // BVA-SLOT-01: Exact touch (end == nextStart) succeeds
            RoomScheduleDto adjacent = admissionsService.scheduleRoom("MRI-01", RoomType.MRI, t1, t1.plusMinutes(30), "ORD-B");
            assertEquals("ORD-B", adjacent.assignedOrderNumber());

            // BVA-SLOT-02: 1-minute overlap fails
            assertThrows(IllegalStateException.class, () ->
                    admissionsService.scheduleRoom("MRI-01", RoomType.MRI, t1.minusMinutes(1), t1.plusMinutes(20), "ORD-C"));

            // BVA-SLOT-03: Zero-length and inverted interval fail
            assertThrows(IllegalArgumentException.class, () ->
                    admissionsService.scheduleRoom("MRI-01", RoomType.MRI, t0, t0, "ORD-ZERO"));
            assertThrows(IllegalArgumentException.class, () ->
                    admissionsService.scheduleRoom("MRI-01", RoomType.MRI, t1, t0, "ORD-INV"));

            // BVA-SLOT-04: Identical time window in another room succeeds
            RoomScheduleDto otherRoom = admissionsService.scheduleRoom("MRI-02", RoomType.MRI, t0, t1, "ORD-D");
            assertEquals("MRI-02", otherRoom.roomNumber());
        }
    }

    @Nested
    @DisplayName("CU21 Rescheduling Partitions")
    class Cu21Rescheduling {

        @Test
        @DisplayName("EP-RESCHED-01/02/03/04: Transfers slot atomically, detects conflicts, handles self-shift and closed states")
        void reschedulingPartitions() {
            orderRepository.save(new ExaminationOrder("ORD-1", "PAT-1", "DOC-1", "CT", "Chest", Priority.PREFERENTIAL));
            orderRepository.save(new ExaminationOrder("ORD-2", "PAT-2", "DOC-1", "CT", "Brain", Priority.URGENT));

            LocalDateTime s1Start = LocalDateTime.of(2026, 12, 11, 10, 0);
            LocalDateTime s1End = s1Start.plusMinutes(30);
            LocalDateTime s2Start = LocalDateTime.of(2026, 12, 11, 11, 0);
            LocalDateTime s2End = s2Start.plusMinutes(30);

            AppointmentDto apt1 = admissionsService.bookAppointment("CLM-0001", "ORD-1", "CT-01", RoomType.CT, s1Start, s1End);
            admissionsService.bookAppointment("CLM-0002", "ORD-2", "CT-01", RoomType.CT, s2Start, s2End);

            // EP-RESCHED-02: Overlap conflict leaves original booking intact
            assertThrows(IllegalStateException.class, () ->
                    admissionsService.rescheduleAppointment(apt1.appointmentId(), "CT-01", RoomType.CT, s2Start, s2End, "Conflict"));
            assertEquals(s1Start, admissionsService.getAppointment(apt1.appointmentId()).scheduledTime());

            // EP-RESCHED-03: Self-shift overlapping only old own slot succeeds
            AppointmentDto shifted = admissionsService.rescheduleAppointment(
                    apt1.appointmentId(), "CT-01", RoomType.CT, s1Start.plusMinutes(15), s1End.plusMinutes(15), "Delay 15m");
            assertEquals(s1Start.plusMinutes(15), shifted.scheduledTime());

            // EP-RESCHED-01: Move to clean different room frees CT-01 old slot
            AppointmentDto moved = admissionsService.rescheduleAppointment(
                    apt1.appointmentId(), "CT-02", RoomType.CT, s2Start, s2End, "Room rebalance");
            assertEquals("CT-02", moved.roomNumber());
            assertEquals(1, admissionsService.getRoomSchedules("CT-01", s1Start.toLocalDate()).size());

            // EP-RESCHED-04: Closed/completed booking cannot be rescheduled
            Appointment completed = new Appointment("APT-DONE", "CLM-0001", null, s1Start, "CT-01", AppointmentStatus.COMPLETED);
            appointmentRepository.save(completed);
            assertThrows(IllegalStateException.class, () ->
                    admissionsService.rescheduleAppointment("APT-DONE", "CT-02", RoomType.CT, s2Start.plusHours(1), s2End.plusHours(1), "Too late"));
        }
    }

    @Nested
    @DisplayName("CU22 Non-Destructive Soft-Cancellation Partitions (D-015)")
    class Cu22SoftCancellation {

        @Test
        @DisplayName("EP-CANCEL-01/02/03: Non-destructive CANCELLED status, justification guard, and double-cancel rejection")
        void cancellationPartitions() {
            orderRepository.save(new ExaminationOrder("ORD-1", "PAT-1", "DOC-1", "XRAY", "Arm", Priority.ROUTINE));
            LocalDateTime start = LocalDateTime.of(2026, 12, 12, 9, 0);
            AppointmentDto booked = admissionsService.bookAppointment(
                    "CLM-0001", "ORD-1", "XR-01", RoomType.XRAY, start, start.plusMinutes(15));

            // EP-CANCEL-02: Blank justification rejected
            assertThrows(IllegalArgumentException.class, () ->
                    admissionsService.cancelAppointment(booked.appointmentId(), "  "));

            // EP-CANCEL-01: Soft cancel preserves entity, sets reason/timestamp, releases room, reverts order
            AppointmentDto cancelled = admissionsService.cancelAppointment(booked.appointmentId(), "Patient request");
            assertEquals(AppointmentStatus.CANCELLED, cancelled.status());
            assertEquals("Patient request", cancelled.cancellationReason());
            assertNotNull(appointmentRepository.findById(booked.appointmentId()).getCancelledAt());
            assertTrue(admissionsService.getRoomSchedules("XR-01", start.toLocalDate()).isEmpty());
            assertEquals(1, admissionsRepository.findAllRoomSchedules().size());
            assertEquals(OrderStatus.ORDERED, orderRepository.findById("ORD-1").getOrderStatus());

            // EP-CANCEL-03: Double cancellation fails
            assertThrows(IllegalStateException.class, () ->
                    admissionsService.cancelAppointment(booked.appointmentId(), "Repeat"));
        }
    }

    @Nested
    @DisplayName("CU23 Staff Worklist Dispatching & Priority Ordering")
    class Cu23WorklistDispatching {

        @Test
        @DisplayName("EP-WORK-01/02/03: Priority order sorting (URGENT > PREF > ROUTINE), cancelled exclusion and guards")
        void worklistPartitions() {
            LocalDate shiftDate = LocalDate.of(2026, 12, 13);
            orderRepository.save(new ExaminationOrder("ORD-R", "PAT-1", "DOC-1", "MRI", "Routine check", Priority.ROUTINE));
            orderRepository.save(new ExaminationOrder("ORD-P", "PAT-1", "DOC-1", "CT", "Pref scan", Priority.PREFERENTIAL));
            orderRepository.save(new ExaminationOrder("ORD-U2", "PAT-2", "DOC-1", "MRI", "Urgent late", Priority.URGENT));
            orderRepository.save(new ExaminationOrder("ORD-U1", "PAT-1", "DOC-1", "XRAY", "Urgent early", Priority.URGENT));
            orderRepository.save(new ExaminationOrder("ORD-CANC", "PAT-2", "DOC-1", "US", "Cancelled", Priority.URGENT));

            admissionsService.scheduleRoom("MRI-1", RoomType.MRI, shiftDate.atTime(8, 0), shiftDate.atTime(8, 30), "ORD-R");
            admissionsService.scheduleRoom("CT-1", RoomType.CT, shiftDate.atTime(9, 0), shiftDate.atTime(9, 30), "ORD-P");
            admissionsService.scheduleRoom("MRI-1", RoomType.MRI, shiftDate.atTime(14, 0), shiftDate.atTime(14, 30), "ORD-U2");
            admissionsService.scheduleRoom("XR-1", RoomType.XRAY, shiftDate.atTime(10, 0), shiftDate.atTime(10, 30), "ORD-U1");

            AppointmentDto cancelledSlot = admissionsService.bookAppointment(
                    "CLM-0002", "ORD-CANC", "US-1", RoomType.ULTRASOUND, shiftDate.atTime(11, 0), shiftDate.atTime(11, 30));
            admissionsService.cancelAppointment(cancelledSlot.appointmentId(), "Removed before shift");

            // EP-WORK-01 & EP-WORK-02: Cancelled slot omitted, remaining sorted strictly by clinical priority + time
            WorklistDto worklist = admissionsService.generateWorklist("TECH-01", shiftDate);
            assertEquals(List.of("ORD-U1", "ORD-U2", "ORD-P", "ORD-R"), worklist.assignedOrderNumbers());

            // EP-WORK-03: Empty shift date and invalid inputs
            WorklistDto emptyDay = admissionsService.generateWorklist("TECH-01", shiftDate.plusDays(1));
            assertTrue(emptyDay.assignedOrderNumbers().isEmpty());
            assertThrows(IllegalArgumentException.class, () -> admissionsService.generateWorklist(" ", shiftDate));
            assertThrows(IllegalArgumentException.class, () -> admissionsService.generateWorklist("TECH-01", null));
        }
    }

    @Nested
    @DisplayName("Error Guessing & Cross-Workflow Invariants")
    class ErrorGuessingAndInvariants {

        @Test
        @DisplayName("EG-ADM-01/02/03: Slot reuse after cancellation, bed exclusivity and whitespace trimming")
        void errorGuessingCases() {
            orderRepository.save(new ExaminationOrder("ORD-REUSE", "PAT-1", "DOC-1", "CT", "Chest", Priority.ROUTINE));
            LocalDateTime start = LocalDateTime.of(2026, 12, 14, 15, 0);
            LocalDateTime end = start.plusMinutes(30);

            AppointmentDto apt = admissionsService.bookAppointment(
                    " CLM-0001 ", " ORD-REUSE ", " CT-1 ", RoomType.CT, start, end);
            admissionsService.cancelAppointment(apt.appointmentId(), "Rebook same slot");

            // EG-ADM-01 & EG-ADM-03: Exact same slot & trimmed IDs succeed after cancellation
            AppointmentDto rebooked = admissionsService.bookAppointment(
                    "CLM-0001", "ORD-REUSE", "CT-1", RoomType.CT, start, end);
            assertEquals(AppointmentStatus.SCHEDULED, rebooked.status());
            assertEquals("CT-1", rebooked.roomNumber());

            // EG-ADM-02: Bed double-booking rejected, freed after discharge
            AdmissionDto adm1 = admissionsService.admitPatient("CLM-0001", "ICU-01");
            assertThrows(IllegalStateException.class, () -> admissionsService.admitPatient("CLM-0002", "ICU-01"));
            admissionsService.dischargePatient(adm1.admissionId());
            assertFalse(admissionsService.getBedAllocation("ICU-01").isOccupied());
            AdmissionDto adm2 = admissionsService.admitPatient("CLM-0002", "ICU-01");
            assertEquals(AdmissionStatus.ADMITTED, adm2.status());
        }
    }
}
