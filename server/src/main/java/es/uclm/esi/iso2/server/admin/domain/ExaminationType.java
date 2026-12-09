package es.uclm.esi.iso2.server.admin.domain;

import java.time.LocalDateTime;
import java.util.List;

public class ExaminationType {
    private final String examCode;
    private String name;
    private String modalityCode;
    private int estimatedMinutes;
    private boolean requiresContrast;
    private List<String> contrastPrerequisites;
    private boolean active;
    private LocalDateTime deactivatedAt;

    public ExaminationType(String examCode, String name, String modalityCode, int estimatedMinutes,
            boolean requiresContrast, List<String> contrastPrerequisites, boolean active,
            LocalDateTime deactivatedAt) {
        this.examCode = examCode;
        this.name = name;
        this.modalityCode = modalityCode;
        this.estimatedMinutes = estimatedMinutes;
        this.requiresContrast = requiresContrast;
        this.contrastPrerequisites = List.copyOf(contrastPrerequisites);
        this.active = active;
        this.deactivatedAt = deactivatedAt;
    }

    public String getExamCode() {
        return examCode;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getModalityCode() {
        return modalityCode;
    }

    public void setModalityCode(String modalityCode) {
        this.modalityCode = modalityCode;
    }

    public int getEstimatedMinutes() {
        return estimatedMinutes;
    }

    public void setEstimatedMinutes(int estimatedMinutes) {
        this.estimatedMinutes = estimatedMinutes;
    }

    public boolean isRequiresContrast() {
        return requiresContrast;
    }

    public void setRequiresContrast(boolean requiresContrast) {
        this.requiresContrast = requiresContrast;
    }

    public List<String> getContrastPrerequisites() {
        return contrastPrerequisites;
    }

    public void setContrastPrerequisites(List<String> contrastPrerequisites) {
        this.contrastPrerequisites = List.copyOf(contrastPrerequisites);
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public LocalDateTime getDeactivatedAt() {
        return deactivatedAt;
    }

    public void setDeactivatedAt(LocalDateTime deactivatedAt) {
        this.deactivatedAt = deactivatedAt;
    }
}
