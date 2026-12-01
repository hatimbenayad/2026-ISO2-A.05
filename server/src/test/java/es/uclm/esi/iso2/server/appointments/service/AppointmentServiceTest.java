package es.uclm.esi.iso2.server.appointments.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.access.domain.AuthSession;
import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.appointments.AppointmentDto;
import es.uclm.esi.iso2.common.appointments.AppointmentRequestDto;
import es.uclm.esi.iso2.common.appointments.AppointmentStatus;
import es.uclm.esi.iso2.common.appointments.RescheduleRequestDto;
import es.uclm.esi.iso2.common.patients.domain.Patient;
import es.uclm.esi.iso2.server.appointments.domain.Appointment;
import es.uclm.esi.iso2.server.appointments.persistence.InMemoryAppointmentRepository;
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

@DisplayName("AppointmentService (CU01–CU04)")
class AppointmentServiceTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 10, 0);
    private static final String OWN_CIP = "CLM-0001";
    private static final String OTHER_CIP = "CLM-0002";
    private static final String DISCHARGED_CIP = "CLM-0003";

    private InMemoryAppointmentRepository appointmentRepository;
    private AdmissionsRescheduleQueue queue;
    private AppointmentService service;

    @BeforeEach
    void setUp() {
        appointmentRepository = new InMemoryAppointmentRepository();
        InMemoryPatientRepository patientRepository = new InMemoryPatientRepository();
        patientRepository.save(patient("PAT-0001", OWN_CIP));
        patientRepository.save(patient("PAT-0002", OTHER_CIP));
        Patient discharged = patient("PAT-0003", DISCHARGED_CIP);
        discharged.discharge(NOW.minusDays(1));
        patientRepository.save(discharged);
        queue = new AdmissionsRescheduleQueue();
        Clock clock = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC);
        service = new AppointmentService(appointmentRepository, patientRepository, queue, clock);
    }

    private static Patient patient(String id, String cip) {
        return new Patient(id, "1234567" + id.charAt(id.length() - 1) + "Z", cip, "Ana", "García",
                LocalDate.of(1980, 1, 1), NOW.minusYears(1));
    }

    private Appointment store(String id, String cip, LocalDateTime time, AppointmentStatus status) {
        Appointment appointment = new Appointment(id, cip, "ORD-" + id, time, "RX-1", status);
        appointmentRepository.save(appointment);
        return appointment;
    }

    private static AuthSession session(Role... roles) {
        return new AuthSession("token", "user", List.of(roles), NOW.minusMinutes(5), NOW.plusMinutes(25));
    }

    @Test
    @DisplayName("constructor rejects null dependencies")
    void constructorRejectsNulls() {
        InMemoryPatientRepository patients = new InMemoryPatientRepository();
        assertThrows(NullPointerException.class, () -> new AppointmentService(null, patients, queue));
        assertThrows(NullPointerException.class,
                () -> new AppointmentService(appointmentRepository, null, queue));
        assertThrows(NullPointerException.class,
                () -> new AppointmentService(appointmentRepository, patients, null));
        assertThrows(NullPointerException.class,
                () -> new AppointmentService(appointmentRepository, patients, queue, null));
    }

    @Test
    @DisplayName("the constructor with the system clock works")
    void systemClockConstructor() {
        AppointmentService withSystemClock =
                new AppointmentService(appointmentRepository, new InMemoryPatientRepository(), queue);
        assertThrows(NoSuchElementException.class, () -> withSystemClock.getPatientAppointments(OWN_CIP));
    }

    @Nested
    @DisplayName("request a new appointment")
    class RequestAppointment {
        @Test
        @DisplayName("creates a REQUESTED appointment with a generated id")
        void createsRequested() {
            AppointmentDto created = service.requestAppointment(
                    new AppointmentRequestDto(" " + OWN_CIP + " ", "CT", NOW.plusDays(1), NOW.plusDays(5), "notes"));
            assertEquals("APT-0001", created.appointmentId());
            assertEquals(OWN_CIP, created.patientCip());
            assertEquals(AppointmentStatus.REQUESTED, created.status());
            assertNull(created.scheduledTime());
            assertTrue(appointmentRepository.existsById("APT-0001"));
        }

        @Test
        @DisplayName("skips ids that are already stored")
        void skipsUsedIds() {
            store("APT-0001", OWN_CIP, NOW.plusDays(2), AppointmentStatus.SCHEDULED);
            AppointmentDto created =
                    service.requestAppointment(new AppointmentRequestDto(OWN_CIP, "MR", null, null, null));
            assertEquals("APT-0002", created.appointmentId());
        }

        @Test
        @DisplayName("accepts a range that starts and ends at the same time")
        void acceptsZeroLengthRange() {
            AppointmentDto created = service.requestAppointment(
                    new AppointmentRequestDto(OWN_CIP, "CT", NOW.plusDays(1), NOW.plusDays(1), null));
            assertEquals(AppointmentStatus.REQUESTED, created.status());
        }

        @Test
        @DisplayName("rejects invalid requests")
        void rejectsInvalid() {
            assertThrows(IllegalArgumentException.class, () -> service.requestAppointment(null));
            assertThrows(IllegalArgumentException.class,
                    () -> service.requestAppointment(new AppointmentRequestDto(" ", "CT", null, null, null)));
            assertThrows(IllegalArgumentException.class,
                    () -> service.requestAppointment(new AppointmentRequestDto(OWN_CIP, "", null, null, null)));
            assertThrows(IllegalArgumentException.class, () -> service.requestAppointment(
                    new AppointmentRequestDto(OWN_CIP, "CT", NOW.plusDays(2), NOW.plusDays(1), null)));
        }

        @Test
        @DisplayName("needs an existing, active patient")
        void needsActivePatient() {
            assertThrows(NoSuchElementException.class, () -> service.requestAppointment(
                    new AppointmentRequestDto("CLM-9999", "CT", null, null, null)));
            assertThrows(IllegalStateException.class, () -> service.requestAppointment(
                    new AppointmentRequestDto(DISCHARGED_CIP, "CT", null, null, null)));
        }
    }

    @Nested
    @DisplayName("CU01 consult scheduled appointments")
    class Consult {
        @Test
        @DisplayName("returns only the caller's appointments, earliest first, cancelled ones included")
        void ownAppointmentsOnly() {
            store("APT-0003", OWN_CIP, NOW.plusDays(9), AppointmentStatus.CANCELLED);
            store("APT-0001", OWN_CIP, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            store("APT-0002", OTHER_CIP, NOW.plusDays(1), AppointmentStatus.SCHEDULED);

            List<AppointmentDto> result = service.getPatientAppointments(OWN_CIP);

            assertEquals(List.of("APT-0001", "APT-0003"),
                    result.stream().map(AppointmentDto::appointmentId).toList());
        }

        @Test
        @DisplayName("returns an empty list when the patient has no appointments")
        void emptyList() {
            assertTrue(service.getPatientAppointments(OWN_CIP).isEmpty());
        }

        @Test
        @DisplayName("rejects a missing CIP, an unknown patient and a discharged patient")
        void rejectsInvalidPatient() {
            assertThrows(IllegalArgumentException.class, () -> service.getPatientAppointments((String) null));
            assertThrows(IllegalArgumentException.class, () -> service.getPatientAppointments(""));
            assertThrows(NoSuchElementException.class, () -> service.getPatientAppointments("CLM-9999"));
            assertThrows(IllegalStateException.class, () -> service.getPatientAppointments(DISCHARGED_CIP));
        }

        @Test
        @DisplayName("a physician may consult their own agenda (role includes PATIENT)")
        void physicianOwnAgenda() {
            store("APT-0001", OWN_CIP, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            assertEquals(1, service.getPatientAppointments(session(Role.PHYSICIAN), OWN_CIP).size());
            assertEquals(1, service.getPatientAppointments(session(Role.PATIENT), OWN_CIP).size());
        }

        @Test
        @DisplayName("other roles, expired and missing sessions are refused")
        void refusedSessions() {
            assertThrows(UnauthorizedAppointmentAccessException.class,
                    () -> service.getPatientAppointments(session(Role.ADMINISTRATIVE_STAFF), OWN_CIP));
            AuthSession expired = new AuthSession("t", "user", List.of(Role.PATIENT), NOW.minusHours(2),
                    NOW.minusHours(1));
            assertThrows(UnauthorizedAppointmentAccessException.class,
                    () -> service.getPatientAppointments(expired, OWN_CIP));
            assertThrows(UnauthorizedAppointmentAccessException.class,
                    () -> service.getPatientAppointments(null, OWN_CIP));
        }
    }

    @Nested
    @DisplayName("CU02 confirm appointment")
    class Confirm {
        @Test
        @DisplayName("confirms the caller's SCHEDULED appointment and records the time")
        void confirms() {
            Appointment stored = store("APT-0001", OWN_CIP, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            AppointmentDto result = service.confirmAppointment("APT-0001", OWN_CIP);
            assertEquals(AppointmentStatus.CONFIRMED, result.status());
            assertEquals(NOW, stored.getConfirmedAt());
        }

        @Test
        @DisplayName("refuses another patient's appointment and leaves it unchanged")
        void otherPatient() {
            Appointment stored = store("APT-0001", OTHER_CIP, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            assertThrows(UnauthorizedAppointmentAccessException.class,
                    () -> service.confirmAppointment("APT-0001", OWN_CIP));
            assertEquals(AppointmentStatus.SCHEDULED, stored.getStatus());
        }

        @Test
        @DisplayName("refuses missing ids, unknown appointments and non-SCHEDULED states")
        void invalid() {
            store("APT-0001", OWN_CIP, NOW.plusDays(3), AppointmentStatus.CONFIRMED);
            assertThrows(IllegalArgumentException.class, () -> service.confirmAppointment(null, OWN_CIP));
            assertThrows(IllegalArgumentException.class, () -> service.confirmAppointment("APT-0001", " "));
            assertThrows(NoSuchElementException.class, () -> service.confirmAppointment("APT-9999", OWN_CIP));
            assertThrows(IllegalStateException.class, () -> service.confirmAppointment("APT-0001", OWN_CIP));
        }

        @Test
        @DisplayName("needs the PATIENT role itself; a physician-only session is refused (D-018)")
        void patientRoleOnly() {
            store("APT-0001", OWN_CIP, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            assertThrows(UnauthorizedAppointmentAccessException.class,
                    () -> service.confirmAppointment(session(Role.PHYSICIAN), "APT-0001", OWN_CIP));
            assertEquals(AppointmentStatus.CONFIRMED,
                    service.confirmAppointment(session(Role.PATIENT), "APT-0001", OWN_CIP).status());
        }

        @Test
        @DisplayName("an expired PATIENT session is refused")
        void expiredSession() {
            store("APT-0001", OWN_CIP, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            AuthSession expired = new AuthSession("t", "user", List.of(Role.PATIENT), NOW.minusHours(1), NOW);
            assertThrows(UnauthorizedAppointmentAccessException.class,
                    () -> service.confirmAppointment(expired, "APT-0001", OWN_CIP));
        }
    }

    @Nested
    @DisplayName("CU03 request reschedule")
    class Reschedule {
        @Test
        @DisplayName("marks RESCHEDULE_REQUESTED, keeps the slot and queues the request for Admissions")
        void queuesRequest() {
            Appointment stored = store("APT-0001", OWN_CIP, NOW.plusDays(3), AppointmentStatus.CONFIRMED);
            LocalDateTime wanted = NOW.plusDays(10);

            AppointmentDto result = service.requestReschedule(
                    new RescheduleRequestDto("APT-0001", wanted, " Work trip "), OWN_CIP);

            assertEquals(AppointmentStatus.RESCHEDULE_REQUESTED, result.status());
            assertEquals(NOW.plusDays(3), result.scheduledTime());
            assertEquals(wanted, stored.getRequestedTime());
            assertEquals("Work trip", stored.getRescheduleJustification());
            assertEquals(NOW, stored.getRescheduleRequestedAt());
            PendingRescheduleRequest pending = queue.pendingRequests().get(0);
            assertEquals("RSR-0001", pending.requestId());
            assertEquals("APT-0001", pending.appointmentId());
            assertEquals(OWN_CIP, pending.patientCip());
            assertEquals(NOW.plusDays(3), pending.currentTime());
            assertEquals(wanted, pending.requestedTime());
            assertEquals(NOW, pending.submittedAt());
        }

        @Test
        @DisplayName("a second request for the same appointment is refused")
        void noDoubleRequest() {
            store("APT-0001", OWN_CIP, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            RescheduleRequestDto request = new RescheduleRequestDto("APT-0001", NOW.plusDays(10), "Trip");
            service.requestReschedule(request, OWN_CIP);
            assertThrows(IllegalStateException.class, () -> service.requestReschedule(request, OWN_CIP));
            assertEquals(1, queue.size());
        }

        @Test
        @DisplayName("the requested time must be after now (one minute later is accepted)")
        void futureOnly() {
            store("APT-0001", OWN_CIP, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            assertThrows(IllegalArgumentException.class, () -> service.requestReschedule(
                    new RescheduleRequestDto("APT-0001", NOW, "Trip"), OWN_CIP));
            assertEquals(AppointmentStatus.RESCHEDULE_REQUESTED, service.requestReschedule(
                    new RescheduleRequestDto("APT-0001", NOW.plusMinutes(1), "Trip"), OWN_CIP).status());
        }

        @Test
        @DisplayName("refuses invalid input, other patients' and non-reschedulable appointments")
        void invalid() {
            store("APT-0001", OTHER_CIP, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            store("APT-0002", OWN_CIP, NOW.plusDays(3), AppointmentStatus.REQUESTED);
            assertThrows(IllegalArgumentException.class, () -> service.requestReschedule(null, OWN_CIP));
            assertThrows(IllegalArgumentException.class, () -> service.requestReschedule(
                    new RescheduleRequestDto("APT-0002", NOW.plusDays(5), " "), OWN_CIP));
            assertThrows(UnauthorizedAppointmentAccessException.class, () -> service.requestReschedule(
                    new RescheduleRequestDto("APT-0001", NOW.plusDays(5), "Trip"), OWN_CIP));
            assertThrows(IllegalStateException.class, () -> service.requestReschedule(
                    new RescheduleRequestDto("APT-0002", NOW.plusDays(5), "Trip"), OWN_CIP));
            assertEquals(0, queue.size());
        }

        @Test
        @DisplayName("the contract method without a caller CIP is always refused (deny by default)")
        void contractMethodDenied() {
            store("APT-0001", OWN_CIP, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            assertThrows(UnauthorizedAppointmentAccessException.class, () -> service.requestReschedule(
                    new RescheduleRequestDto("APT-0001", NOW.plusDays(5), "Trip")));
        }

        @Test
        @DisplayName("needs the PATIENT role itself")
        void patientRoleOnly() {
            store("APT-0001", OWN_CIP, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            RescheduleRequestDto request = new RescheduleRequestDto("APT-0001", NOW.plusDays(5), "Trip");
            assertThrows(UnauthorizedAppointmentAccessException.class,
                    () -> service.requestReschedule(session(Role.PHYSICIAN), request, OWN_CIP));
            assertEquals(AppointmentStatus.RESCHEDULE_REQUESTED,
                    service.requestReschedule(session(Role.PATIENT), request, OWN_CIP).status());
        }
    }

    @Nested
    @DisplayName("CU04 cancel appointment")
    class Cancel {
        @Test
        @DisplayName("soft-cancels with reason and timestamp; the record is still stored (D-015)")
        void softCancel() {
            Appointment stored = store("APT-0001", OWN_CIP, NOW.plusDays(3), AppointmentStatus.CONFIRMED);
            AppointmentDto result = service.cancelAppointment("APT-0001", OWN_CIP, " Feeling better ");
            assertEquals(AppointmentStatus.CANCELLED, result.status());
            assertEquals("Feeling better", result.cancellationReason());
            assertEquals(NOW, stored.getCancelledAt());
            assertTrue(appointmentRepository.existsById("APT-0001"));
            assertEquals(1, service.getPatientAppointments(OWN_CIP).size());
        }

        @Test
        @DisplayName("a pending reschedule request can still be cancelled")
        void cancelRescheduleRequested() {
            store("APT-0001", OWN_CIP, NOW.plusDays(3), AppointmentStatus.RESCHEDULE_REQUESTED);
            assertEquals(AppointmentStatus.CANCELLED,
                    service.cancelAppointment("APT-0001", OWN_CIP, "No longer needed").status());
        }

        @Test
        @DisplayName("CANCELLED and COMPLETED appointments cannot be cancelled")
        void closedStates() {
            store("APT-0001", OWN_CIP, NOW.minusDays(3), AppointmentStatus.COMPLETED);
            store("APT-0002", OWN_CIP, NOW.plusDays(3), AppointmentStatus.CANCELLED);
            assertThrows(IllegalStateException.class,
                    () -> service.cancelAppointment("APT-0001", OWN_CIP, "Reason"));
            assertThrows(IllegalStateException.class,
                    () -> service.cancelAppointment("APT-0002", OWN_CIP, "Reason"));
        }

        @Test
        @DisplayName("refuses a missing justification and another patient's appointment")
        void invalid() {
            Appointment stored = store("APT-0001", OTHER_CIP, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            assertThrows(IllegalArgumentException.class,
                    () -> service.cancelAppointment("APT-0001", OTHER_CIP, null));
            assertThrows(IllegalArgumentException.class,
                    () -> service.cancelAppointment("APT-0001", OTHER_CIP, "   "));
            assertThrows(UnauthorizedAppointmentAccessException.class,
                    () -> service.cancelAppointment("APT-0001", OWN_CIP, "Reason"));
            assertFalse(stored.getStatus() == AppointmentStatus.CANCELLED);
        }

        @Test
        @DisplayName("needs the PATIENT role itself")
        void patientRoleOnly() {
            store("APT-0001", OWN_CIP, NOW.plusDays(3), AppointmentStatus.SCHEDULED);
            assertThrows(UnauthorizedAppointmentAccessException.class,
                    () -> service.cancelAppointment(session(Role.PHYSICIAN), "APT-0001", OWN_CIP, "Reason"));
            assertEquals(AppointmentStatus.CANCELLED, service.cancelAppointment(
                    session(Role.PATIENT, Role.PHYSICIAN), "APT-0001", OWN_CIP, "Reason").status());
        }
    }
}
