package es.uclm.esi.iso2.server.admin.persistence;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import es.uclm.esi.iso2.server.admin.domain.SafetyQuestion;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("InMemorySafetyQuestionRepository")
class InMemorySafetyQuestionRepositoryTest {
    private InMemorySafetyQuestionRepository repository;

    @BeforeEach
    void setUp() {
        repository = new InMemorySafetyQuestionRepository();
    }

    private static SafetyQuestion question(String id, String examCode, String text) {
        return new SafetyQuestion(id, examCode, text, true, null);
    }

    @Test
    @DisplayName("Safety-question ids follow SQ-0001, SQ-0002...")
    void idsAreConsecutive() {
        assertAll(
                () -> assertEquals("SQ-0001", repository.nextId()),
                () -> assertEquals("SQ-0002", repository.nextId()));
    }

    @Test
    @DisplayName("Questions can be found by exam in insertion order")
    void findsQuestionsByExam() {
        SafetyQuestion first = question("SQ-0001", "HEAD", "Allergy?");
        SafetyQuestion otherExam = question("SQ-0002", "CHEST", "Pregnancy?");
        SafetyQuestion second = question("SQ-0003", "HEAD", "Implant?");
        repository.save(first);
        repository.save(otherExam);
        repository.save(second);

        assertEquals(List.of(first, second), repository.findByExam("HEAD"));
    }

    @Test
    @DisplayName("A question without an id cannot be saved")
    void rejectsQuestionWithoutId() {
        assertThrows(NullPointerException.class, () -> repository.save(question(null, "HEAD", "Allergy?")));
    }
}
