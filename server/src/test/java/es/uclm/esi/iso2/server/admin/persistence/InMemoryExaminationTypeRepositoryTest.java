package es.uclm.esi.iso2.server.admin.persistence;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import es.uclm.esi.iso2.server.admin.domain.ExaminationType;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("InMemoryExaminationTypeRepository")
class InMemoryExaminationTypeRepositoryTest {
    private InMemoryExaminationTypeRepository repository;

    @BeforeEach
    void setUp() {
        repository = new InMemoryExaminationTypeRepository();
    }

    private static ExaminationType exam(String code, String name) {
        return new ExaminationType(code, name, "CT", 30, false, List.of(), true, null);
    }

    @Test
    @DisplayName("An examination type can be found by code")
    void findsExamByCode() {
        ExaminationType exam = exam("HEAD", "Head scan");
        repository.save(exam);

        assertSame(exam, repository.findByCode("HEAD"));
    }

    @Test
    @DisplayName("Saving an existing code replaces it without changing findAll order")
    void replacesExamAndPreservesFindAllOrder() {
        repository.save(exam("HEAD", "Old head scan"));
        repository.save(exam("CHEST", "Chest scan"));
        repository.save(exam("HEAD", "New head scan"));

        assertAll(
                () -> assertEquals(List.of("New head scan", "Chest scan"),
                        repository.findAll().stream().map(ExaminationType::getName).toList()),
                () -> assertEquals("New head scan", repository.findByCode("HEAD").getName()));
    }

    @Test
    @DisplayName("A missing code is rejected and an unknown lookup returns null")
    void rejectsMissingCodeAndReturnsNullForUnknown() {
        assertAll(
                () -> org.junit.jupiter.api.Assertions.assertThrows(NullPointerException.class,
                        () -> repository.save(exam(null, "Missing code"))),
                () -> assertNull(repository.findByCode("missing")));
    }
}
