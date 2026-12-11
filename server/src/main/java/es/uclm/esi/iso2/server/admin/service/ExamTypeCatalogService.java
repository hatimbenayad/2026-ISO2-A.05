package es.uclm.esi.iso2.server.admin.service;

import es.uclm.esi.iso2.common.admin.ExaminationTypeDto;
import es.uclm.esi.iso2.server.admin.domain.ExaminationType;
import es.uclm.esi.iso2.server.admin.domain.ModalityConfig;
import es.uclm.esi.iso2.server.admin.domain.SafetyQuestion;
import es.uclm.esi.iso2.server.admin.persistence.IExaminationTypeRepository;
import es.uclm.esi.iso2.server.admin.persistence.IModalityRepository;
import es.uclm.esi.iso2.server.admin.persistence.ISafetyQuestionRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

public class ExamTypeCatalogService {
    private final IExaminationTypeRepository examinationTypeRepository;
    private final ISafetyQuestionRepository safetyQuestionRepository;
    private final IModalityRepository modalityRepository;
    private final Clock clock;

    public ExamTypeCatalogService(IExaminationTypeRepository examinationTypeRepository,
            ISafetyQuestionRepository safetyQuestionRepository, IModalityRepository modalityRepository, Clock clock) {
        this.examinationTypeRepository = examinationTypeRepository;
        this.safetyQuestionRepository = safetyQuestionRepository;
        this.modalityRepository = modalityRepository;
        this.clock = clock;
    }

    public ExaminationTypeDto saveExamType(ExaminationTypeDto data, List<String> safetyQuestions,
            List<String> contrastPrerequisites) throws AdminException {
        if (data == null || isBlank(data.examCode()) || isBlank(data.name()) || isBlank(data.modalityCode())) {
            throw new AdminException(AdminFailureReason.MISSING_DATA);
        }
        if (data.estimatedMinutes() <= 0) {
            throw new AdminException(AdminFailureReason.INVALID_EXAM_DATA);
        }

        String examCode = data.examCode().trim().toUpperCase(Locale.ROOT);
        String modalityCode = data.modalityCode().trim().toUpperCase(Locale.ROOT);
        ModalityConfig modality = modalityRepository.findByCode(modalityCode);
        if (modality == null || !modality.isActive()) {
            throw new AdminException(AdminFailureReason.UNKNOWN_MODALITY);
        }

        List<String> normalizedPrerequisites = nonBlankTrimmed(contrastPrerequisites);
        if (data.requiresContrast() && normalizedPrerequisites.isEmpty()) {
            throw new AdminException(AdminFailureReason.INVALID_EXAM_DATA);
        }
        List<String> normalizedQuestions = nonBlankTrimmed(safetyQuestions);
        if (normalizedQuestions.isEmpty()) {
            throw new AdminException(AdminFailureReason.MISSING_SAFETY_QUESTIONS);
        }

        ExaminationType examinationType = examinationTypeRepository.findByCode(examCode);
        if (examinationType == null) {
            examinationType = new ExaminationType(examCode, data.name().trim(), modalityCode,
                    data.estimatedMinutes(), data.requiresContrast(), normalizedPrerequisites, true, null);
        } else {
            examinationType.setName(data.name().trim());
            examinationType.setModalityCode(modalityCode);
            examinationType.setEstimatedMinutes(data.estimatedMinutes());
            examinationType.setRequiresContrast(data.requiresContrast());
            examinationType.setContrastPrerequisites(normalizedPrerequisites);
        }

        examinationTypeRepository.save(examinationType);
        for (SafetyQuestion question : safetyQuestionRepository.findByExam(examCode)) {
            if (question.isActive()) {
                question.setActive(false);
                question.setDeactivatedAt(LocalDateTime.now(clock));
                safetyQuestionRepository.save(question);
            }
        }
        for (String questionText : normalizedQuestions) {
            safetyQuestionRepository.save(new SafetyQuestion(safetyQuestionRepository.nextId(),
                    examCode, questionText, true, null));
        }
        return toDto(examinationType);
    }

    public ExaminationTypeDto deactivateExamType(String examCode) throws AdminException {
        ExaminationType examinationType = existingExamType(examCode);
        if (examinationType.isActive() || examinationType.getDeactivatedAt() == null) {
            examinationType.setDeactivatedAt(LocalDateTime.now(clock));
        }
        examinationType.setActive(false);
        examinationTypeRepository.save(examinationType);
        return toDto(examinationType);
    }

    public ExaminationTypeDto findExamType(String examCode) throws AdminException {
        return toDto(existingExamType(examCode));
    }

    public List<ExaminationTypeDto> listExamTypes() {
        return examinationTypeRepository.findAll().stream()
                .map(ExamTypeCatalogService::toDto)
                .toList();
    }

    public List<String> listActiveSafetyQuestions(String examCode) {
        String normalizedCode = isBlank(examCode) ? null : examCode.trim().toUpperCase(Locale.ROOT);
        if (normalizedCode == null) {
            return List.of();
        }
        return safetyQuestionRepository.findByExam(normalizedCode).stream()
                .filter(SafetyQuestion::isActive)
                .map(SafetyQuestion::getText)
                .toList();
    }

    private ExaminationType existingExamType(String examCode) throws AdminException {
        ExaminationType examinationType = isBlank(examCode)
                ? null
                : examinationTypeRepository.findByCode(examCode.trim().toUpperCase(Locale.ROOT));
        if (examinationType == null) {
            throw new AdminException(AdminFailureReason.INVALID_EXAM_DATA);
        }
        return examinationType;
    }

    private static ExaminationTypeDto toDto(ExaminationType examinationType) {
        return new ExaminationTypeDto(examinationType.getExamCode(), examinationType.getName(),
                examinationType.getModalityCode(), examinationType.getEstimatedMinutes(),
                examinationType.isRequiresContrast());
    }

    private static List<String> nonBlankTrimmed(List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream()
                .filter(value -> !isBlank(value))
                .map(String::trim)
                .toList();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
