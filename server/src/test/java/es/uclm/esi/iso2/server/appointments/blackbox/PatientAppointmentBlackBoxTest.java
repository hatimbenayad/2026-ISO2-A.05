package es.uclm.esi.iso2.server.appointments.blackbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.appointments.AppointmentDto;
import es.uclm.esi.iso2.common.appointments.AppointmentStatus;
import es.uclm.esi.iso2.common.appointments.IAppointmentService;
import es.uclm.esi.iso2.common.appointments.RescheduleRequestDto;
import es.uclm.esi.iso2.common.patients.domain.Patient;
import es.uclm.esi.iso2.server.appointments.domain.Appointment;
import es.uclm.esi.iso2.server.appointments.persistence.InMemoryAppointmentRepository;
import es.uclm.esi.iso2.server.appointments.service.AdmissionsRescheduleQueue;
import es.uclm.esi.iso2.server.appointments.service.AppointmentService;
import es.uclm.esi.iso2.server.appointments.service.UnauthorizedAppointmentAccessException;
import es.uclm.esi.iso2.server.patients.persistence.InMemoryPatientRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.List;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Black-box suite for patient self-service (CU01–CU04), designed with equivalence partitioning, boundary-value
 * analysis and error guessing in {@code docs/testing/it3-patient-appointment-test-design.md}. The actions go only
 * through the {@link IAppointmentService} contract; the repository is used just to seed the fixture.
 */
@DisplayName("Patient appointment self-service black-box suite (#157)")
class PatientAppointmentBlackBoxTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 10, 0);
    private static final String OWN = "CLM-0001";
    private static final String OTHER = "CLM-0002";
    private static final String DISCHARGED = "CLM-0003";
    private static final String[] BLANKS = {null, "", "   "};

    private InMemoryAppointmentRepository repository;
    private AdmissionsRescheduleQueue queue;
    private IAppointmentService service;

    @BeforeEach
    void setUp() {
        repository = new InMemoryAppointmentRepository();
        queue = new AdmissionsRescheduleQueue();
        InMemoryPatientRepository patients = new InMemoryPatientRepository();
        patients.save(patient("PAT-0001", OWN));
        patients.save(patient("PAT-0002", OTHER));
        Patient discharged = patient("PAT-0003", DISCHARGED);
        discharged.discharge(NOW.minusDays(1));
        patients.save(discharged);
        Clock clock = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC);
        service = new AppointmentService(repository, patients, queue, clock);
    }

    private static Patient patient(String id, String cip) {
        return new Patient(id, "1234567" + id.charAt(id.length() - 1) + "Z", cip, "Ana", "García",
                LocalDate.of(1985, 5, 5), NOW.minusYears(2));
    }

    private void seed(String id, String cip, LocalDateTime time, AppointmentStatus status) {
        repository.save(new Appointment(id, cip, "ORD-" + id, time, time == null ? null : "RX-1", status));
    }

    private AppointmentStatus statusOf(String id) {
        return repository.findById(id).getStatus();
    }

    private static List<String> ids(List<AppointmentDto> appointments) {
        return appointments.stream().map(AppointmentDto::appointmentId).toList();
    }

    private static RescheduleRequestDto reschedule(String id, LocalDateTime when, String reason) {
        return new RescheduleRequestDto(id, when, reason);
    }

    // ================================================================ CU01

    @Nested
    @DisplayName("CU01 consult scheduled appointments")
    class Cu01Consult {
        @Test
        @DisplayName("EP-CU01-01/02/03 own appointments only, earliest first, cancelled included")
        void ownAppointments() {
            seed("APT-0002", OWN, NOW.plusDays(8), AppointmentStatus.CANCELLED);
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            seed("APT-0009", OTHER, NOW.plusDays(1), AppointmentStatus.SCHEDULED);

            List<AppointmentDto> result = service.getPatientAppointments(OWN);

            assertEquals(List.of("APT-0001", "APT-0002"), ids(result));
            assertEquals(AppointmentStatus.CANCELLED, result.get(1).status());
            assertTrue(result.stream().allMatch(appointment -> OWN.equals(appointment.patientCip())));
        }

        @Test
        @DisplayName("EP-CU01-04 missing CIP")
        void missingCip() {
            for (String blank : BLANKS) {
                assertThrows(IllegalArgumentException.class, () -> service.getPatientAppointments(blank));
            }
        }

        @Test
        @DisplayName("EP-CU01-05 unknown CIP")
        void unknownCip() {
            assertThrows(NoSuchElementException.class, () -> service.getPatientAppointments("CLM-9999"));
        }

        @Test
        @DisplayName("EP-CU01-06 discharged patient")
        void dischargedPatient() {
            assertThrows(IllegalStateException.class, () -> service.getPatientAppointments(DISCHARGED));
        }

        @Test
        @DisplayName("BVA-CU01-01 result size 0, 1 and 2")
        void resultSizes() {
            assertTrue(service.getPatientAppointments(OWN).isEmpty());
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            assertEquals(1, service.getPatientAppointments(OWN).size());
            seed("APT-0002", OWN, NOW.plusDays(1), AppointmentStatus.SCHEDULED);
            assertEquals(List.of("APT-0002", "APT-0001"), ids(service.getPatientAppointments(OWN)));
        }

        @Test
        @DisplayName("BVA-CU01-02 same time, tie broken by id")
        void sameTime() {
            seed("APT-0002", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            assertEquals(List.of("APT-0001", "APT-0002"), ids(service.getPatientAppointments(OWN)));
        }

        @Test
        @DisplayName("EG-CU01-01 CIP with surrounding spaces is trimmed")
        void cipWithSpaces() {
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            assertEquals(List.of("APT-0001"), ids(service.getPatientAppointments(" " + OWN + " ")));
        }

        @Test
        @DisplayName("EG-CU01-02 CIP in another case does not match")
        void cipOtherCase() {
            assertThrows(NoSuchElementException.class, () -> service.getPatientAppointments("clm-0001"));
        }

        @Test
        @DisplayName("EG-CU01-03 request without a slot goes last")
        void unscheduledLast() {
            seed("APT-0001", OWN, null, AppointmentStatus.REQUESTED);
            seed("APT-0002", OWN, NOW.plusDays(30), AppointmentStatus.SCHEDULED);
            assertEquals(List.of("APT-0002", "APT-0001"), ids(service.getPatientAppointments(OWN)));
        }
    }

    // ================================================================ CU02

    @Nested
    @DisplayName("CU02 confirm appointment")
    class Cu02Confirm {
        @Test
        @DisplayName("EP-CU02-01 own SCHEDULED appointment is confirmed")
        void confirmsOwn() {
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            AppointmentDto result = service.confirmAppointment("APT-0001", OWN);
            assertEquals(AppointmentStatus.CONFIRMED, result.status());
            assertEquals(AppointmentStatus.CONFIRMED, statusOf("APT-0001"));
        }

        @Test
        @DisplayName("EP-CU02-02 another patient's appointment")
        void otherPatient() {
            seed("APT-0009", OTHER, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            assertThrows(UnauthorizedAppointmentAccessException.class,
                    () -> service.confirmAppointment("APT-0009", OWN));
            assertEquals(AppointmentStatus.SCHEDULED, statusOf("APT-0009"));
        }

        @Test
        @DisplayName("EP-CU02-03 unknown appointment")
        void unknown() {
            assertThrows(NoSuchElementException.class, () -> service.confirmAppointment("APT-9999", OWN));
        }

        @Test
        @DisplayName("EP-CU02-04 missing appointment id or CIP")
        void missingInput() {
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            for (String blank : BLANKS) {
                assertThrows(IllegalArgumentException.class, () -> service.confirmAppointment(blank, OWN));
                assertThrows(IllegalArgumentException.class, () -> service.confirmAppointment("APT-0001", blank));
            }
        }

        @Test
        @DisplayName("EP-CU02-05 every status other than SCHEDULED is refused")
        void notScheduled() {
            int n = 0;
            for (AppointmentStatus status : EnumSet.complementOf(EnumSet.of(AppointmentStatus.SCHEDULED))) {
                String id = "APT-01" + n++;
                seed(id, OWN, NOW.plusDays(3), status);
                assertThrows(IllegalStateException.class, () -> service.confirmAppointment(id, OWN));
                assertEquals(status, statusOf(id));
            }
            assertEquals(5, n);
        }

        @Test
        @DisplayName("EG-CU02-01 confirming twice")
        void twice() {
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            service.confirmAppointment("APT-0001", OWN);
            assertThrows(IllegalStateException.class, () -> service.confirmAppointment("APT-0001", OWN));
        }

        @Test
        @DisplayName("EG-CU02-02 confirming after cancelling")
        void afterCancel() {
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            service.cancelAppointment("APT-0001", OWN, "Changed plans");
            assertThrows(IllegalStateException.class, () -> service.confirmAppointment("APT-0001", OWN));
        }
    }

    // ================================================================ CU03

    @Nested
    @DisplayName("CU03 request reschedule")
    class Cu03Reschedule {
        @Test
        @DisplayName("EP-CU03-01 own SCHEDULED and CONFIRMED appointments, slot kept, request queued")
        void validRequest() {
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            seed("APT-0002", OWN, NOW.plusDays(4), AppointmentStatus.CONFIRMED);

            AppointmentDto first = service.requestReschedule(reschedule("APT-0001", NOW.plusDays(7), "Exam week"), OWN);
            AppointmentDto second = service.requestReschedule(reschedule("APT-0002", NOW.plusDays(9), "Trip"), OWN);

            assertEquals(AppointmentStatus.RESCHEDULE_REQUESTED, first.status());
            assertEquals(AppointmentStatus.RESCHEDULE_REQUESTED, second.status());
            assertEquals(NOW.plusDays(3), first.scheduledTime());
            assertEquals(2, queue.size());
            assertEquals(NOW.plusDays(7), queue.findByAppointment("APT-0001").orElseThrow().requestedTime());
        }

        @Test
        @DisplayName("EP-CU03-02 other statuses are refused and nothing is queued")
        void wrongStatus() {
            int n = 0;
            for (AppointmentStatus status : EnumSet.of(AppointmentStatus.REQUESTED,
                    AppointmentStatus.RESCHEDULE_REQUESTED, AppointmentStatus.CANCELLED, AppointmentStatus.COMPLETED)) {
                String id = "APT-02" + n++;
                seed(id, OWN, NOW.plusDays(3), status);
                assertThrows(IllegalStateException.class,
                        () -> service.requestReschedule(reschedule(id, NOW.plusDays(7), "Trip"), OWN));
            }
            assertEquals(0, queue.size());
        }

        @Test
        @DisplayName("EP-CU03-03 requested time in the past")
        void pastTime() {
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            assertThrows(IllegalArgumentException.class,
                    () -> service.requestReschedule(reschedule("APT-0001", NOW.minusDays(1), "Trip"), OWN));
        }

        @Test
        @DisplayName("EP-CU03-04 missing justification")
        void missingJustification() {
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            for (String blank : BLANKS) {
                assertThrows(IllegalArgumentException.class,
                        () -> service.requestReschedule(reschedule("APT-0001", NOW.plusDays(7), blank), OWN));
            }
            assertEquals(AppointmentStatus.SCHEDULED, statusOf("APT-0001"));
        }

        @Test
        @DisplayName("EP-CU03-05 another patient's appointment")
        void otherPatient() {
            seed("APT-0009", OTHER, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            assertThrows(UnauthorizedAppointmentAccessException.class,
                    () -> service.requestReschedule(reschedule("APT-0009", NOW.plusDays(7), "Trip"), OWN));
            assertEquals(0, queue.size());
        }

        @Test
        @DisplayName("EP-CU03-06 unknown appointment")
        void unknown() {
            assertThrows(NoSuchElementException.class,
                    () -> service.requestReschedule(reschedule("APT-9999", NOW.plusDays(7), "Trip"), OWN));
        }

        @Test
        @DisplayName("EP-CU03-07 contract call without the caller CIP is denied")
        void withoutCip() {
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            assertThrows(UnauthorizedAppointmentAccessException.class,
                    () -> service.requestReschedule(reschedule("APT-0001", NOW.plusDays(7), "Trip")));
            assertEquals(AppointmentStatus.SCHEDULED, statusOf("APT-0001"));
        }

        @Test
        @DisplayName("BVA-CU03-01/02/03 requested time now - 1 min, now, now + 1 min")
        void timeBoundaries() {
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            assertThrows(IllegalArgumentException.class,
                    () -> service.requestReschedule(reschedule("APT-0001", NOW.minusMinutes(1), "Trip"), OWN));
            assertThrows(IllegalArgumentException.class,
                    () -> service.requestReschedule(reschedule("APT-0001", NOW, "Trip"), OWN));
            assertEquals(AppointmentStatus.RESCHEDULE_REQUESTED,
                    service.requestReschedule(reschedule("APT-0001", NOW.plusMinutes(1), "Trip"), OWN).status());
        }

        @Test
        @DisplayName("BVA-CU03-04 one-character justification")
        void shortestJustification() {
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            assertEquals(AppointmentStatus.RESCHEDULE_REQUESTED,
                    service.requestReschedule(reschedule("APT-0001", NOW.plusDays(7), "x"), OWN).status());
        }

        @Test
        @DisplayName("EG-CU03-01 second request for the same appointment")
        void twice() {
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            service.requestReschedule(reschedule("APT-0001", NOW.plusDays(7), "Trip"), OWN);
            assertThrows(IllegalStateException.class,
                    () -> service.requestReschedule(reschedule("APT-0001", NOW.plusDays(8), "Trip"), OWN));
            assertEquals(1, queue.size());
        }

        @Test
        @DisplayName("EG-CU03-02 cancel while the request is pending")
        void cancelWhilePending() {
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            service.requestReschedule(reschedule("APT-0001", NOW.plusDays(7), "Trip"), OWN);
            assertEquals(AppointmentStatus.CANCELLED,
                    service.cancelAppointment("APT-0001", OWN, "No longer needed").status());
        }
    }

    // ================================================================ CU04

    @Nested
    @DisplayName("CU04 cancel appointment")
    class Cu04Cancel {
        @Test
        @DisplayName("EP-CU04-01 every open status is soft-cancelled and stays listed")
        void openStatuses() {
            int n = 0;
            for (AppointmentStatus status : EnumSet.of(AppointmentStatus.REQUESTED, AppointmentStatus.SCHEDULED,
                    AppointmentStatus.CONFIRMED, AppointmentStatus.RESCHEDULE_REQUESTED)) {
                String id = "APT-03" + n++;
                seed(id, OWN, NOW.plusDays(3), status);
                AppointmentDto result = service.cancelAppointment(id, OWN, "Feeling better");
                assertEquals(AppointmentStatus.CANCELLED, result.status());
                assertEquals("Feeling better", result.cancellationReason());
            }
            assertEquals(4, service.getPatientAppointments(OWN).size());
        }

        @Test
        @DisplayName("EP-CU04-02 CANCELLED and COMPLETED are refused")
        void closedStatuses() {
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.CANCELLED);
            seed("APT-0002", OWN, NOW.minusDays(3), AppointmentStatus.COMPLETED);
            assertThrows(IllegalStateException.class, () -> service.cancelAppointment("APT-0001", OWN, "Reason"));
            assertThrows(IllegalStateException.class, () -> service.cancelAppointment("APT-0002", OWN, "Reason"));
            assertEquals(AppointmentStatus.COMPLETED, statusOf("APT-0002"));
        }

        @Test
        @DisplayName("EP-CU04-03 missing justification")
        void missingJustification() {
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            for (String blank : BLANKS) {
                assertThrows(IllegalArgumentException.class,
                        () -> service.cancelAppointment("APT-0001", OWN, blank));
            }
            assertEquals(AppointmentStatus.SCHEDULED, statusOf("APT-0001"));
        }

        @Test
        @DisplayName("EP-CU04-04 another patient's appointment")
        void otherPatient() {
            seed("APT-0009", OTHER, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            assertThrows(UnauthorizedAppointmentAccessException.class,
                    () -> service.cancelAppointment("APT-0009", OWN, "Reason"));
            assertEquals(AppointmentStatus.SCHEDULED, statusOf("APT-0009"));
        }

        @Test
        @DisplayName("EP-CU04-05 unknown appointment")
        void unknown() {
            assertThrows(NoSuchElementException.class, () -> service.cancelAppointment("APT-9999", OWN, "Reason"));
        }

        @Test
        @DisplayName("BVA-CU04-01 one-character justification")
        void shortestJustification() {
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            assertEquals("x", service.cancelAppointment("APT-0001", OWN, "x").cancellationReason());
        }

        @Test
        @DisplayName("BVA-CU04-02 justification is stored trimmed")
        void trimmedJustification() {
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            assertEquals("Better", service.cancelAppointment("APT-0001", OWN, "  Better  ").cancellationReason());
        }

        @Test
        @DisplayName("EG-CU04-01 cancelling twice")
        void twice() {
            seed("APT-0001", OWN, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            service.cancelAppointment("APT-0001", OWN, "Reason");
            assertThrows(IllegalStateException.class, () -> service.cancelAppointment("APT-0001", OWN, "Reason"));
        }

        @Test
        @DisplayName("EG-CU04-02 missing reason is reported before the ownership check")
        void inputCheckedFirst() {
            seed("APT-0009", OTHER, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            assertThrows(IllegalArgumentException.class, () -> service.cancelAppointment("APT-0009", OWN, " "));
        }
    }
}
