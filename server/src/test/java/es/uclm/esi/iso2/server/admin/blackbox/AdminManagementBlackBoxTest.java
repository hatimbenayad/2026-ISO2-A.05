package es.uclm.esi.iso2.server.admin.blackbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.admin.ExaminationTypeDto;
import es.uclm.esi.iso2.common.admin.MaintenanceWindowDto;
import es.uclm.esi.iso2.common.admin.ModalityConfigDto;
import es.uclm.esi.iso2.common.admin.UserAccountDto;
import es.uclm.esi.iso2.common.appointments.AppointmentStatus;
import es.uclm.esi.iso2.server.admin.domain.SafetyQuestion;
import es.uclm.esi.iso2.server.admin.persistence.InMemoryExaminationTypeRepository;
import es.uclm.esi.iso2.server.admin.persistence.InMemoryMaintenanceWindowRepository;
import es.uclm.esi.iso2.server.admin.persistence.InMemoryModalityRepository;
import es.uclm.esi.iso2.server.admin.persistence.InMemorySafetyQuestionRepository;
import es.uclm.esi.iso2.server.admin.persistence.InMemoryUserAccountRepository;
import es.uclm.esi.iso2.server.admin.service.AdminException;
import es.uclm.esi.iso2.server.admin.service.AdminFailureReason;
import es.uclm.esi.iso2.server.admin.service.ExamTypeCatalogService;
import es.uclm.esi.iso2.server.admin.service.ModalityCatalogService;
import es.uclm.esi.iso2.server.admin.service.UserAccountService;
import es.uclm.esi.iso2.server.appointments.domain.Appointment;
import es.uclm.esi.iso2.server.appointments.persistence.InMemoryAppointmentRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Black-box suite for admin management (CU27-CU29), designed with equivalence partitioning, boundary-value analysis
 * and error guessing in {@code docs/testing/it3-admin-management-test-design.md}. Operations go through the public
 * services; repositories seed accounts, modalities, and appointments for each scenario.
 */
@DisplayName("Admin management black-box suite (#161)")
class AdminManagementBlackBoxTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 10, 0);
    private static final LocalDateTime WINDOW_START = LocalDateTime.of(2026, 12, 8, 10, 0);
    private static final LocalDateTime WINDOW_END = LocalDateTime.of(2026, 12, 8, 12, 0);
    private static final String ROOM = "MRI-ROOM";

    private InMemoryUserAccountRepository userRepository;
    private InMemoryModalityRepository modalityRepository;
    private InMemoryMaintenanceWindowRepository maintenanceRepository;
    private InMemoryExaminationTypeRepository examRepository;
    private InMemorySafetyQuestionRepository safetyQuestionRepository;
    private InMemoryAppointmentRepository appointmentRepository;
    private UserAccountService userService;
    private ModalityCatalogService modalityService;
    private ExamTypeCatalogService examService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-07T10:00:00Z"), ZoneOffset.UTC);
        userRepository = new InMemoryUserAccountRepository();
        modalityRepository = new InMemoryModalityRepository();
        maintenanceRepository = new InMemoryMaintenanceWindowRepository();
        examRepository = new InMemoryExaminationTypeRepository();
        safetyQuestionRepository = new InMemorySafetyQuestionRepository();
        appointmentRepository = new InMemoryAppointmentRepository();
        userService = new UserAccountService(userRepository, clock);
        modalityService = new ModalityCatalogService(
                modalityRepository, maintenanceRepository, appointmentRepository, clock);
        examService = new ExamTypeCatalogService(
                examRepository, safetyQuestionRepository, modalityRepository, clock);
    }

    private UserAccountDto createUser(String username, String email, Role role) throws AdminException {
        return userService.createUser(username, email, role);
    }

    private ModalityConfigDto saveModality(String code, String name, LocalTime start, LocalTime end, String room)
            throws AdminException {
        return modalityService.saveModality(new ModalityConfigDto(code, name, 30, start, end, true), room);
    }

    private MaintenanceWindowDto registerWindow(LocalDateTime start, LocalDateTime end) throws AdminException {
        return modalityService.registerMaintenanceWindow(ROOM, start, end, "Service", "admin-1");
    }

    private void seedAppointment(String id, LocalDateTime scheduledTime, String room, AppointmentStatus status) {
        appointmentRepository.save(new Appointment(id, "CIP-" + id, "ORD-" + id,
                scheduledTime, room, status));
    }

    private static ExaminationTypeDto exam(String code, String modalityCode, int minutes, boolean requiresContrast) {
        return new ExaminationTypeDto(code, "Knee scan", modalityCode, minutes, requiresContrast);
    }

    private static void assertReason(AdminFailureReason expected, AdminAction action) {
        AdminException exception = assertThrows(AdminException.class, action::run);
        assertEquals(expected, exception.getReason());
    }

    private static Stream<Arguments> missingModalityInputs() {
        LocalTime start = LocalTime.of(8, 0);
        LocalTime end = LocalTime.of(20, 0);
        return Stream.of(
                Arguments.of(new ModalityConfigDto(" ", "MRI", 30, start, end, true), ROOM),
                Arguments.of(new ModalityConfigDto("MRI", " ", 30, start, end, true), ROOM),
                Arguments.of(new ModalityConfigDto("MRI", "MRI", 30, start, end, true), " "));
    }

    private static Stream<Arguments> missingModalityHours() {
        return Stream.of(
                Arguments.of(new ModalityConfigDto("MRI", "MRI", 30, null, LocalTime.of(20, 0), true)),
                Arguments.of(new ModalityConfigDto("MRI", "MRI", 30, LocalTime.of(8, 0), null, true)));
    }

    private static Stream<Arguments> missingMaintenanceInputs() {
        return Stream.of(
                Arguments.of(" ", WINDOW_START, WINDOW_END, "Service", "admin-1"),
                Arguments.of(ROOM, WINDOW_START, WINDOW_END, " ", "admin-1"),
                Arguments.of(ROOM, WINDOW_START, WINDOW_END, "Service", " "),
                Arguments.of(ROOM, null, WINDOW_END, "Service", "admin-1"),
                Arguments.of(ROOM, WINDOW_START, null, "Service", "admin-1"));
    }

    private static Stream<Arguments> operatingHourBoundaries() {
        return Stream.of(
                Arguments.of(LocalTime.of(8, 0), LocalTime.of(8, 0), false),
                Arguments.of(LocalTime.of(7, 59), LocalTime.of(8, 0), true),
                Arguments.of(LocalTime.of(9, 0), LocalTime.of(8, 0), false));
    }

    private static Stream<Arguments> maintenanceAppointmentBoundaries() {
        return Stream.of(
                Arguments.of(WINDOW_START.minusMinutes(1), false),
                Arguments.of(WINDOW_START, true),
                Arguments.of(WINDOW_END.minusMinutes(1), true),
                Arguments.of(WINDOW_END, false));
    }

    private static Stream<Arguments> contrastPrerequisiteCases() {
        return Stream.of(
                Arguments.of((List<String>) null),
                Arguments.of(List.of()),
                Arguments.of(List.of(" ", "   ")));
    }

    private static Stream<Arguments> missingSafetyQuestionCases() {
        return Stream.of(
                Arguments.of((List<String>) null),
                Arguments.of(List.of()),
                Arguments.of(List.of(" ", "   ")));
    }

    private static Stream<Arguments> safetyQuestionCounts() {
        return Stream.of(
                Arguments.of(List.of(), false, List.of()),
                Arguments.of(List.of("One question"), true, List.of("One question")),
                Arguments.of(List.of("First question", "Second question"), true,
                        List.of("First question", "Second question")));
    }

    private static Stream<Arguments> shortestEmailCases() {
        return Stream.of(Arguments.of("a@b", true), Arguments.of("ab", false));
    }

    private static Stream<Arguments> missingExamFields() {
        return Stream.of(
                Arguments.of(new ExaminationTypeDto(" ", "Knee scan", "MRI", 30, false)),
                Arguments.of(new ExaminationTypeDto("MRI-KNEE", " ", "MRI", 30, false)),
                Arguments.of(new ExaminationTypeDto("MRI-KNEE", "Knee scan", " ", 30, false)));
    }

    @FunctionalInterface
    private interface AdminAction {
        void run() throws AdminException;
    }

    // ================================================================ CU27

    @Nested
    @DisplayName("CU27 user accounts")
    class Cu27UserAccounts {
        @ParameterizedTest
        @EnumSource(Role.class)
        @DisplayName("EP-CU27-01 create one active account for each role")
        void createsForEachRole(Role role) throws AdminException {
            UserAccountDto result = createUser("ana", "ana@uclm.es", role);

            assertEquals(role, result.role());
            assertTrue(result.isActive());
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", "   "})
        @DisplayName("EP-CU27-02 null, empty, and blank usernames")
        void missingUsernameIsRejected(String username) {
            assertReason(AdminFailureReason.MISSING_DATA,
                    () -> userService.createUser(username, "ana@uclm.es", Role.PATIENT));
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", "   "})
        @DisplayName("EP-CU27-03 null, empty, and blank emails")
        void missingEmailIsRejected(String email) {
            assertReason(AdminFailureReason.MISSING_DATA,
                    () -> userService.createUser("ana", email, Role.PATIENT));
        }

        @Test
        @DisplayName("EP-CU27-04 null role")
        void missingRoleIsRejected() {
            assertReason(AdminFailureReason.MISSING_DATA, () -> userService.createUser("ana", "ana@uclm.es", null));
        }

        @Test
        @DisplayName("EP-CU27-05 email without at sign")
        void emailWithoutAtSignIsRejected() {
            assertReason(AdminFailureReason.INVALID_EMAIL,
                    () -> userService.createUser("ana", "ana.uclm.es", Role.PATIENT));
        }

        @Test
        @DisplayName("EP-CU27-06 existing username in another case")
        void duplicateUsernameIsCaseInsensitive() throws AdminException {
            createUser("ana", "ana@uclm.es", Role.PATIENT);

            assertReason(AdminFailureReason.DUPLICATED_USERNAME,
                    () -> userService.createUser("ANA", "other@uclm.es", Role.PATIENT));
        }

        @ParameterizedTest
        @ValueSource(strings = {"assignRole", "lockUser", "unlockUser", "resetCredentials",
                "deactivateUser", "updateUser"})
        @DisplayName("EP-CU27-07 change operations on unknown id")
        void unknownUserCannotBeChanged(String operation) {
            assertReason(AdminFailureReason.UNKNOWN_USER, () -> changeUser(operation, "missing"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"assignRole", "lockUser", "unlockUser", "resetCredentials",
                "deactivateUser", "updateUser"})
        @DisplayName("EP-CU27-08 change operations on deactivated user")
        void deactivatedUserCannotBeChanged(String operation) throws AdminException {
            String id = createUser("ana", "ana@uclm.es", Role.PATIENT).userId();
            userService.deactivateUser(id);

            assertReason(AdminFailureReason.INACTIVE_USER, () -> changeUser(operation, id));
        }

        @Test
        @DisplayName("EP-CU27-09 deactivated user remains in listUsers")
        void deactivatedUserStaysListed() throws AdminException {
            String id = createUser("ana", "ana@uclm.es", Role.PATIENT).userId();
            userService.deactivateUser(id);

            assertFalse(userService.listUsers().get(0).isActive());
        }

        @Test
        @DisplayName("EP-CU27-10 resetting credentials on a locked user returns a password and unlocks the user")
        void resettingCredentialsUnlocksAccount() throws AdminException {
            String id = createUser("ana", "ana@uclm.es", Role.PATIENT).userId();
            userService.lockUser(id);

            String temporaryPassword = userService.resetCredentials(id);

            assertFalse(temporaryPassword.isBlank());
            assertFalse(userRepository.findById(id).isLocked());
        }

        @Test
        @DisplayName("BVA-CU27-01 list sizes 0, 1, and 2 in creation order")
        void userListSizesAndOrder() throws AdminException {
            assertEquals(0, userService.listUsers().size());
            createUser("ana", "ana@uclm.es", Role.PATIENT);
            assertEquals(List.of("ana"), usernames(userService.listUsers()));
            createUser("bea", "bea@uclm.es", Role.PHYSICIAN);
            assertEquals(List.of("ana", "bea"), usernames(userService.listUsers()));
        }

        @ParameterizedTest
        @MethodSource("es.uclm.esi.iso2.server.admin.blackbox.AdminManagementBlackBoxTest#shortestEmailCases")
        @DisplayName("BVA-CU27-02 shortest valid email and shortest invalid email")
        void shortestEmailBoundary(String email, boolean accepted) throws AdminException {
            if (accepted) {
                assertEquals("a@b", createUser("ana", email, Role.PATIENT).email());
            } else {
                assertReason(AdminFailureReason.INVALID_EMAIL,
                        () -> userService.createUser("ana", email, Role.PATIENT));
            }
        }

        @Test
        @DisplayName("EG-CU27-01 username with surrounding spaces is trimmed")
        void usernameIsTrimmed() throws AdminException {
            assertEquals("ana", createUser(" ana ", "ana@uclm.es", Role.PATIENT).username());
        }

        @Test
        @DisplayName("EG-CU27-02 two resets in a row return different passwords")
        void consecutiveResetsDiffer() throws AdminException {
            String id = createUser("ana", "ana@uclm.es", Role.PATIENT).userId();

            assertNotEquals(userService.resetCredentials(id), userService.resetCredentials(id));
        }

        @Test
        @DisplayName("EG-CU27-03 rejected update leaves the original email")
        void rejectedUpdateLeavesEmailUnchanged() throws AdminException {
            String id = createUser("ana", "ana@uclm.es", Role.PATIENT).userId();

            assertReason(AdminFailureReason.INVALID_EMAIL, () -> userService.updateUser(id, "bad"));

            assertEquals("ana@uclm.es", userService.listUsers().get(0).email());
        }

        private void changeUser(String operation, String id) throws AdminException {
            switch (operation) {
                case "assignRole" -> userService.assignRole(id, Role.PHYSICIAN);
                case "lockUser" -> userService.lockUser(id);
                case "unlockUser" -> userService.unlockUser(id);
                case "resetCredentials" -> userService.resetCredentials(id);
                case "deactivateUser" -> userService.deactivateUser(id);
                case "updateUser" -> userService.updateUser(id, "new@uclm.es");
                default -> throw new IllegalArgumentException("Unknown test operation: " + operation);
            }
        }

        private List<String> usernames(List<UserAccountDto> users) {
            return users.stream().map(UserAccountDto::username).toList();
        }
    }

    // ================================================================ CU28

    @Nested
    @DisplayName("CU28 modality catalog and maintenance windows")
    class Cu28ModalitiesAndMaintenance {
        @Test
        @DisplayName("EP-CU28-01 valid MRI modality is saved and found")
        void validModalityIsSavedAndFound() throws AdminException {
            ModalityConfigDto created = saveModality(
                    "MRI", "MRI", LocalTime.of(8, 0), LocalTime.of(20, 0), ROOM);

            assertEquals(created, modalityService.findModality("MRI"));
            assertEquals(30, modalityRepository.findByCode("MRI").getSlotDurationMinutes());
        }

        @Test
        @DisplayName("EP-CU28-02 saving the same code updates rather than duplicates")
        void savingSameCodeUpdatesModality() throws AdminException {
            saveModality("MRI", "Old MRI", LocalTime.of(8, 0), LocalTime.of(20, 0), ROOM);
            modalityService.saveModality(new ModalityConfigDto(
                    "MRI", "New MRI", 45, LocalTime.of(7, 0), LocalTime.of(21, 0), true), "MRI-ROOM-2");

            assertEquals(1, modalityService.listModalities().size());
            assertEquals("New MRI", modalityService.findModality("MRI").name());
        }

        @ParameterizedTest
        @MethodSource("es.uclm.esi.iso2.server.admin.blackbox.AdminManagementBlackBoxTest#missingModalityInputs")
        @DisplayName("EP-CU28-03 blank code, name, or room")
        void blankModalityInputIsRejected(ModalityConfigDto data, String room) {
            assertReason(AdminFailureReason.MISSING_DATA, () -> modalityService.saveModality(data, room));
        }

        @ParameterizedTest
        @MethodSource("es.uclm.esi.iso2.server.admin.blackbox.AdminManagementBlackBoxTest#missingModalityHours")
        @DisplayName("EP-CU28-04 null operating start or end")
        void missingOperatingHourIsRejected(ModalityConfigDto data) {
            assertReason(AdminFailureReason.INVALID_MODALITY_DATA, () -> modalityService.saveModality(data, ROOM));
        }

        @Test
        @DisplayName("EP-CU28-05 deactivated modality remains listed as inactive")
        void deactivatedModalityRemainsListed() throws AdminException {
            saveModality("MRI", "MRI", LocalTime.of(8, 0), LocalTime.of(20, 0), ROOM);

            modalityService.deactivateModality("MRI");

            assertEquals(1, modalityService.listModalities().size());
            assertFalse(modalityService.listModalities().get(0).active());
        }

        @Test
        @DisplayName("EP-CU28-06 unknown modality code")
        void unknownModalityIsRejected() {
            assertReason(AdminFailureReason.UNKNOWN_MODALITY, () -> modalityService.findModality("PET"));
        }

        @Test
        @DisplayName("EP-CU28-07 maintenance window without appointments gets MNT-0001")
        void maintenanceWithoutAppointmentsIsSaved() throws AdminException {
            assertEquals("MNT-0001", registerWindow(WINDOW_START, WINDOW_END).maintenanceId());
        }

        @Test
        @DisplayName("EP-CU28-08 scheduled appointment in same room inside window conflicts")
        void scheduledAppointmentInSameRoomConflicts() {
            seedAppointment("APT-1", WINDOW_START.plusMinutes(30), ROOM, AppointmentStatus.SCHEDULED);

            assertReason(AdminFailureReason.MAINTENANCE_CONFLICT,
                    () -> registerWindow(WINDOW_START, WINDOW_END));
        }

        @Test
        @DisplayName("EP-CU28-09 scheduled appointment in another room allows maintenance")
        void scheduledAppointmentInOtherRoomAllowsMaintenance() throws AdminException {
            seedAppointment("APT-1", WINDOW_START.plusMinutes(30), "OTHER-ROOM", AppointmentStatus.SCHEDULED);

            assertEquals("MNT-0001", registerWindow(WINDOW_START, WINDOW_END).maintenanceId());
        }

        @Test
        @DisplayName("EP-CU28-10 cancelled appointment in same room allows maintenance")
        void cancelledAppointmentAllowsMaintenance() throws AdminException {
            seedAppointment("APT-1", WINDOW_START.plusMinutes(30), ROOM, AppointmentStatus.CANCELLED);

            assertEquals("MNT-0001", registerWindow(WINDOW_START, WINDOW_END).maintenanceId());
        }

        @ParameterizedTest
        @MethodSource("es.uclm.esi.iso2.server.admin.blackbox.AdminManagementBlackBoxTest#missingMaintenanceInputs")
        @DisplayName("EP-CU28-11 blank room, reason, admin id, or null times")
        void missingMaintenanceInputIsRejected(
                String room, LocalDateTime start, LocalDateTime end, String reason, String adminId) {
            assertReason(AdminFailureReason.MISSING_DATA,
                    () -> modalityService.registerMaintenanceWindow(room, start, end, reason, adminId));
        }

        @ParameterizedTest
        @MethodSource("es.uclm.esi.iso2.server.admin.blackbox.AdminManagementBlackBoxTest#operatingHourBoundaries")
        @DisplayName("BVA-CU28-01 equal, one-minute, and reversed modality hours")
        void operatingHourBoundary(LocalTime start, LocalTime end, boolean accepted) throws AdminException {
            ModalityConfigDto data = new ModalityConfigDto("MRI", "MRI", 30, start, end, true);
            if (accepted) {
                assertEquals("MRI", modalityService.saveModality(data, ROOM).modalityCode());
            } else {
                assertReason(AdminFailureReason.INVALID_MODALITY_DATA,
                        () -> modalityService.saveModality(data, ROOM));
            }
        }

        @ParameterizedTest
        @MethodSource("es.uclm.esi.iso2.server.admin.blackbox.AdminManagementBlackBoxTest#maintenanceAppointmentBoundaries")
        @DisplayName("BVA-CU28-02 appointment at 09:59, 10:00, 11:59, and 12:00")
        void appointmentWindowBoundary(LocalDateTime scheduledTime, boolean conflict) throws AdminException {
            seedAppointment("APT-1", scheduledTime, ROOM, AppointmentStatus.SCHEDULED);
            if (conflict) {
                assertReason(AdminFailureReason.MAINTENANCE_CONFLICT,
                        () -> registerWindow(WINDOW_START, WINDOW_END));
            } else {
                assertEquals("MNT-0001", registerWindow(WINDOW_START, WINDOW_END).maintenanceId());
            }
        }

        @Test
        @DisplayName("BVA-CU28-03 maintenance window with start equal to end")
        void zeroDurationWindowIsRejected() {
            assertReason(AdminFailureReason.INVALID_MODALITY_DATA,
                    () -> registerWindow(WINDOW_START, WINDOW_START));
        }

        @Test
        @DisplayName("EG-CU28-01 lowercase modality code is stored and found uppercase")
        void lowercaseModalityCodeIsNormalized() throws AdminException {
            saveModality("mri", "MRI", LocalTime.of(8, 0), LocalTime.of(20, 0), ROOM);

            assertEquals("MRI", modalityService.findModality("mri").modalityCode());
        }

        @Test
        @DisplayName("EG-CU28-02 confirmed appointment inside window is observed as non-conflicting")
        void confirmedAppointmentAllowsMaintenance() throws AdminException {
            seedAppointment("APT-1", WINDOW_START.plusMinutes(30), ROOM, AppointmentStatus.CONFIRMED);

            assertEquals("MNT-0001", registerWindow(WINDOW_START, WINDOW_END).maintenanceId());
        }
    }

    // ================================================================ CU29

    @Nested
    @DisplayName("CU29 examination type catalog")
    class Cu29ExaminationTypes {
        @BeforeEach
        void seedExamModalities() throws AdminException {
            saveModality("MRI", "MRI", LocalTime.of(8, 0), LocalTime.of(20, 0), "MRI-ROOM");
            modalityService.saveModality(new ModalityConfigDto(
                    "CT", "CT", 30, LocalTime.of(8, 0), LocalTime.of(20, 0), false), "CT-ROOM");
        }

        @Test
        @DisplayName("EP-CU29-01 valid exam type with one safety question")
        void savesActiveExamAndListsSafetyQuestion() throws AdminException {
            ExaminationTypeDto result = examService.saveExamType(
                    exam("MRI-KNEE", "MRI", 30, false), List.of("Safety?"), List.of());

            assertEquals("MRI-KNEE", result.examCode());
            assertTrue(examRepository.findByCode("MRI-KNEE").isActive());
            assertEquals(List.of("Safety?"), examService.listActiveSafetyQuestions("MRI-KNEE"));
        }

        @ParameterizedTest
        @MethodSource("es.uclm.esi.iso2.server.admin.blackbox.AdminManagementBlackBoxTest#missingExamFields")
        @DisplayName("EP-CU29-02 blank exam code, name, or modality code")
        void blankExamFieldIsRejected(ExaminationTypeDto data) {
            assertReason(AdminFailureReason.MISSING_DATA,
                    () -> examService.saveExamType(data, List.of("Safety?"), List.of()));
        }

        @Test
        @DisplayName("EP-CU29-03 unknown PET modality")
        void unknownModalityIsRejected() {
            assertReason(AdminFailureReason.UNKNOWN_MODALITY,
                    () -> examService.saveExamType(exam("PET-BRAIN", "PET", 30, false),
                            List.of("Safety?"), List.of()));
        }

        @Test
        @DisplayName("EP-CU29-04 inactive CT modality")
        void inactiveModalityIsRejected() {
            assertReason(AdminFailureReason.UNKNOWN_MODALITY,
                    () -> examService.saveExamType(exam("CT-BRAIN", "CT", 30, false),
                            List.of("Safety?"), List.of()));
        }

        @ParameterizedTest
        @MethodSource("es.uclm.esi.iso2.server.admin.blackbox.AdminManagementBlackBoxTest#contrastPrerequisiteCases")
        @DisplayName("EP-CU29-05 contrast exam without prerequisites")
        void contrastWithoutPrerequisiteIsRejected(List<String> prerequisites) {
            assertReason(AdminFailureReason.INVALID_EXAM_DATA,
                    () -> examService.saveExamType(exam("MRI-KNEE", "MRI", 30, true),
                            List.of("Safety?"), prerequisites));
        }

        @Test
        @DisplayName("EP-CU29-06 contrast exam with one prerequisite is saved")
        void contrastWithPrerequisiteIsSaved() throws AdminException {
            assertNotNull(examService.saveExamType(exam("MRI-KNEE", "MRI", 30, true),
                    List.of("Safety?"), List.of("Blood test")));
        }

        @Test
        @DisplayName("EP-CU29-07 non-contrast exam with no prerequisites is saved")
        void nonContrastWithoutPrerequisitesIsSaved() throws AdminException {
            assertNotNull(examService.saveExamType(exam("MRI-KNEE", "MRI", 30, false),
                    List.of("Safety?"), List.of()));
        }

        @ParameterizedTest
        @MethodSource("es.uclm.esi.iso2.server.admin.blackbox.AdminManagementBlackBoxTest#missingSafetyQuestionCases")
        @DisplayName("EP-CU29-08 null, empty, or blank-only safety questions")
        void missingSafetyQuestionsAreRejected(List<String> questions) {
            assertReason(AdminFailureReason.MISSING_SAFETY_QUESTIONS,
                    () -> examService.saveExamType(exam("MRI-KNEE", "MRI", 30, false), questions, List.of()));
        }

        @Test
        @DisplayName("EP-CU29-09 replacing questions deactivates old ones and lists only new questions")
        void replacingQuestionsKeepsOnlyNewQuestionsActive() throws AdminException {
            examService.saveExamType(exam("MRI-KNEE", "MRI", 30, false),
                    List.of("Old question"), List.of());
            SafetyQuestion oldQuestion = safetyQuestionRepository.findByExam("MRI-KNEE").get(0);

            examService.saveExamType(exam("MRI-KNEE", "MRI", 30, false),
                    List.of("New question"), List.of());

            assertFalse(oldQuestion.isActive());
            assertEquals(List.of("New question"), examService.listActiveSafetyQuestions("MRI-KNEE"));
        }

        @Test
        @DisplayName("EP-CU29-10 deactivation keeps exam listed; unknown code is invalid")
        void deactivationAndUnknownExamCode() throws AdminException {
            examService.saveExamType(exam("MRI-KNEE", "MRI", 30, false),
                    List.of("Safety?"), List.of());
            examService.deactivateExamType("MRI-KNEE");

            assertFalse(examRepository.findByCode("MRI-KNEE").isActive());
            assertEquals(1, examService.listExamTypes().size());
            assertReason(AdminFailureReason.INVALID_EXAM_DATA, () -> examService.findExamType("unknown"));
            assertReason(AdminFailureReason.INVALID_EXAM_DATA, () -> examService.deactivateExamType("unknown"));
        }

        @Test
        @DisplayName("BVA-CU29-01 one minute is accepted and zero is rejected by the DTO")
        void estimatedMinutesBoundary() throws AdminException {
            assertNotNull(examService.saveExamType(exam("MRI-KNEE", "MRI", 1, false),
                    List.of("Safety?"), List.of()));
            assertThrows(IllegalArgumentException.class,
                    () -> new ExaminationTypeDto("MRI-KNEE", "Knee scan", "MRI", 0, false));
        }

        @ParameterizedTest
        @MethodSource("es.uclm.esi.iso2.server.admin.blackbox.AdminManagementBlackBoxTest#safetyQuestionCounts")
        @DisplayName("BVA-CU29-02 zero, one, or two safety questions")
        void safetyQuestionCountBoundary(
                List<String> questions, boolean accepted, List<String> expectedQuestions) throws AdminException {
            if (accepted) {
                examService.saveExamType(exam("MRI-KNEE", "MRI", 30, false), questions, List.of());
                assertEquals(expectedQuestions, examService.listActiveSafetyQuestions("MRI-KNEE"));
            } else {
                assertReason(AdminFailureReason.MISSING_SAFETY_QUESTIONS,
                        () -> examService.saveExamType(exam("MRI-KNEE", "MRI", 30, false), questions, List.of()));
            }
        }

        @Test
        @DisplayName("EG-CU29-01 lowercase exam code is stored uppercase")
        void examCodeIsNormalized() throws AdminException {
            examService.saveExamType(exam("mri-knee", "MRI", 30, false),
                    List.of("Safety?"), List.of());

            assertEquals("MRI-KNEE", examService.findExamType("mri-knee").examCode());
        }

        @Test
        @DisplayName("EG-CU29-02 safety question surrounding spaces are trimmed")
        void safetyQuestionIsTrimmed() throws AdminException {
            examService.saveExamType(exam("MRI-KNEE", "MRI", 30, false),
                    List.of(" Pacemaker? "), List.of());

            assertEquals(List.of("Pacemaker?"), examService.listActiveSafetyQuestions("MRI-KNEE"));
        }
    }
}
