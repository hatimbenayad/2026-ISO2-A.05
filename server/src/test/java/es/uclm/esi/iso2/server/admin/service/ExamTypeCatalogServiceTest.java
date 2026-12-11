package es.uclm.esi.iso2.server.admin.service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import es.uclm.esi.iso2.common.admin.ExaminationTypeDto;
import es.uclm.esi.iso2.server.admin.domain.ExaminationType;
import es.uclm.esi.iso2.server.admin.domain.ModalityConfig;
import es.uclm.esi.iso2.server.admin.domain.SafetyQuestion;
import es.uclm.esi.iso2.server.admin.persistence.InMemoryExaminationTypeRepository;
import es.uclm.esi.iso2.server.admin.persistence.InMemoryModalityRepository;
import es.uclm.esi.iso2.server.admin.persistence.InMemorySafetyQuestionRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ExamTypeCatalogService (unit)")
class ExamTypeCatalogServiceTest {
    private static final ZoneId ZONE = ZoneId.of("Europe/Madrid");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 18, 0);

    private InMemoryExaminationTypeRepository examRepository;
    private InMemorySafetyQuestionRepository questionRepository;
    private InMemoryModalityRepository modalityRepository;
    private ExamTypeCatalogService service;

    @BeforeEach
    void setUp() {
        examRepository = new InMemoryExaminationTypeRepository();
        questionRepository = new InMemorySafetyQuestionRepository();
        modalityRepository = new InMemoryModalityRepository();
        service = new ExamTypeCatalogService(examRepository, questionRepository, modalityRepository,
                Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE));
        modalityRepository.save(new ModalityConfig("CT", "CT", "Room 1", 30,
                LocalTime.of(8, 0), LocalTime.of(18, 0), true, null));
    }

    @Test
    @DisplayName("A new exam type is created with normalized codes and active safety questions")
    void createsExamTypeAndQuestions() throws AdminException {
        ExaminationTypeDto result = service.saveExamType(exam(" head ", " CT ", false),
                List.of("  Allergy?  ", "  "), List.of("  "));

        assertAll(
                () -> assertEquals("HEAD", result.examCode()),
                () -> assertEquals("CT", result.modalityCode()),
                () -> assertTrue(examRepository.findByCode("HEAD").isActive()),
                () -> assertNull(examRepository.findByCode("HEAD").getDeactivatedAt()),
                () -> assertEquals(List.of("Allergy?"), service.listActiveSafetyQuestions("head")),
                () -> assertNull(questionRepository.findByExam("HEAD").get(0).getDeactivatedAt()),
                () -> assertEquals(List.of(result), service.listExamTypes()));
    }

    @Test
    @DisplayName("Validation rejects missing exam data before checking modality or later requirements")
    void missingExamDataIsCheckedFirst() {
        assertAll(
                () -> assertReason(AdminFailureReason.MISSING_DATA,
                        () -> service.saveExamType(null, List.of(), List.of())),
                () -> assertReason(AdminFailureReason.MISSING_DATA,
                        () -> service.saveExamType(exam(" ", "missing", false), List.of(), List.of())),
                () -> assertReason(AdminFailureReason.MISSING_DATA,
                        () -> service.saveExamType(exam("HEAD", " ", false), List.of(), List.of())),
                () -> assertReason(AdminFailureReason.MISSING_DATA,
                        () -> service.saveExamType(
                                new ExaminationTypeDto("HEAD", "Head scan", " ", 30, false),
                                List.of(), List.of())));
    }

    @Test
    @DisplayName("A missing or inactive modality is rejected before contrast and safety-question validation")
    void modalityMustExistAndBeActiveBeforeLaterChecks() {
        assertReason(AdminFailureReason.UNKNOWN_MODALITY,
                () -> service.saveExamType(exam("HEAD", "missing", true), List.of(), List.of()));

        modalityRepository.save(new ModalityConfig("OFF", "Inactive", "Room 2", 30,
                LocalTime.of(8, 0), LocalTime.of(18, 0), false, NOW));
        assertReason(AdminFailureReason.UNKNOWN_MODALITY,
                () -> service.saveExamType(exam("HEAD", "off", true), List.of(), List.of()));
    }

    @Test
    @DisplayName("Contrast exams require a non-blank prerequisite before safety questions are checked")
    void contrastExamWithoutPrerequisiteIsInvalid() {
        assertAll(
                () -> assertReason(AdminFailureReason.INVALID_EXAM_DATA,
                        () -> service.saveExamType(exam("HEAD", "ct", true), List.of(), null)),
                () -> assertReason(AdminFailureReason.INVALID_EXAM_DATA,
                        () -> service.saveExamType(exam("HEAD", "ct", true), List.of(), List.of(" ", "  "))));
    }

    @Test
    @DisplayName("A null or blank-only safety-question list reports MISSING_SAFETY_QUESTIONS")
    void missingSafetyQuestionsAreRejected() {
        assertAll(
                () -> assertReason(AdminFailureReason.MISSING_SAFETY_QUESTIONS,
                        () -> service.saveExamType(exam("HEAD", "CT", false), null, List.of())),
                () -> assertReason(AdminFailureReason.MISSING_SAFETY_QUESTIONS,
                        () -> service.saveExamType(exam("HEAD", "CT", false),
                                List.of(" ", "\t"), List.of())));
    }

    @Test
    @DisplayName("Updating an exam type deactivates old questions and lists only trimmed replacements")
    void updateReplacesSafetyQuestionsWithoutDeletingOldOnes() throws AdminException {
        ExaminationTypeDto first = service.saveExamType(exam("HEAD", "CT", false),
                List.of("Old question"), List.of());
        SafetyQuestion oldQuestion = questionRepository.findByExam(first.examCode()).get(0);

        ExaminationTypeDto updated = service.saveExamType(exam("head", "CT", true),
                List.of("  New question  ", "   "), List.of("Blood test"));

        assertAll(
                () -> assertEquals(first.examCode(), updated.examCode()),
                () -> assertEquals(1, examRepository.findAll().size()),
                () -> assertEquals("CT", examRepository.findByCode("HEAD").getModalityCode()),
                () -> assertFalse(oldQuestion.isActive()),
                () -> assertEquals(NOW, oldQuestion.getDeactivatedAt()),
                () -> assertEquals(2, questionRepository.findByExam("HEAD").size()),
                () -> assertNull(questionRepository.findByExam("HEAD").get(1).getDeactivatedAt()),
                () -> assertEquals(List.of("New question"), service.listActiveSafetyQuestions("HEAD")));
    }

    @Test
    @DisplayName("Deactivating an exam type keeps it stored and finding it returns the type")
    void deactivatesWithoutDeletingExamType() throws AdminException {
        ExaminationTypeDto created = service.saveExamType(exam("HEAD", "CT", false),
                List.of("Safety question"), List.of());

        ExaminationTypeDto result = service.deactivateExamType("head");

        assertAll(
                () -> assertEquals(created, result),
                () -> assertFalse(examRepository.findByCode("HEAD").isActive()),
                () -> assertEquals(NOW, examRepository.findByCode("HEAD").getDeactivatedAt()),
                () -> assertEquals(1, service.listExamTypes().size()),
                () -> assertEquals(created, service.findExamType("HEAD")));
    }

    @Test
    @DisplayName("Deactivating or finding an unknown exam type reports INVALID_EXAM_DATA")
    void unknownExamTypeIsRejected() {
        assertAll(
                () -> assertReason(AdminFailureReason.INVALID_EXAM_DATA,
                        () -> service.findExamType("missing")),
                () -> assertReason(AdminFailureReason.INVALID_EXAM_DATA,
                        () -> service.deactivateExamType("missing")));
    }

    private static ExaminationTypeDto exam(String code, String modalityCode, boolean requiresContrast) {
        return new ExaminationTypeDto(code, "Head scan", modalityCode, 30, requiresContrast);
    }

    private static void assertReason(AdminFailureReason expected, AdminAction action) {
        AdminException exception = assertThrows(AdminException.class, action::run);
        assertEquals(expected, exception.getReason());
    }

    @FunctionalInterface
    private interface AdminAction {
        void run() throws AdminException;
    }
}
