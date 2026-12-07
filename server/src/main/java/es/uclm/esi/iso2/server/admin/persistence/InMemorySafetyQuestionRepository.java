package es.uclm.esi.iso2.server.admin.persistence;

import es.uclm.esi.iso2.server.admin.domain.SafetyQuestion;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Keeps safety questions in memory until the team chooses the database. */
public class InMemorySafetyQuestionRepository implements ISafetyQuestionRepository {
    private final Map<String, SafetyQuestion> safetyQuestions = new LinkedHashMap<>();
    private int lastNumber;

    @Override
    public List<SafetyQuestion> findByExam(String examCode) {
        return safetyQuestions.values().stream()
                .filter(question -> question.getExamCode().equals(examCode))
                .toList();
    }

    @Override
    public void save(SafetyQuestion question) {
        String id = Objects.requireNonNull(question.getQuestionId(), "questionId");
        safetyQuestions.put(id, question);
    }

    @Override
    public String nextId() {
        lastNumber++;
        return String.format("SQ-%04d", lastNumber);
    }
}
