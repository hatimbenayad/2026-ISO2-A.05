package es.uclm.esi.iso2.server.admin.domain;

import java.time.LocalDateTime;

public class SafetyQuestion {
    private final String questionId;
    private final String examCode;
    private final String text;
    private boolean active;
    private LocalDateTime deactivatedAt;

    public SafetyQuestion(String questionId, String examCode, String text, boolean active,
            LocalDateTime deactivatedAt) {
        this.questionId = questionId;
        this.examCode = examCode;
        this.text = text;
        this.active = active;
        this.deactivatedAt = deactivatedAt;
    }

    public String getQuestionId() {
        return questionId;
    }

    public String getExamCode() {
        return examCode;
    }

    public String getText() {
        return text;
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
