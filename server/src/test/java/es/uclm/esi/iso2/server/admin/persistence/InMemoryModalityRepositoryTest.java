package es.uclm.esi.iso2.server.admin.persistence;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import es.uclm.esi.iso2.server.admin.domain.ModalityConfig;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("InMemoryModalityRepository")
class InMemoryModalityRepositoryTest {
    private InMemoryModalityRepository repository;

    @BeforeEach
    void setUp() {
        repository = new InMemoryModalityRepository();
    }

    private static ModalityConfig modality(String code, String name) {
        return new ModalityConfig(code, name, "Room 1", 30,
                LocalTime.of(8, 0), LocalTime.of(18, 0), true, null);
    }

    @Test
    @DisplayName("A modality can be found by code")
    void findsSavedModalityByCode() {
        ModalityConfig ct = modality("CT", "CT");
        repository.save(ct);

        assertSame(ct, repository.findByCode("CT"));
    }

    @Test
    @DisplayName("Saving a modality with the same code replaces it and findAll keeps insertion order")
    void replacesModalityAndPreservesFindAllOrder() {
        repository.save(modality("CT", "Old CT"));
        repository.save(modality("MR", "MR"));
        repository.save(modality("CT", "New CT"));

        assertEquals(List.of("New CT", "MR"),
                repository.findAll().stream().map(ModalityConfig::getName).toList());
    }

    @Test
    @DisplayName("A missing modality code is rejected and an unknown lookup returns null")
    void rejectsMissingCodeAndReturnsNullForUnknown() {
        assertAll(
                () -> org.junit.jupiter.api.Assertions.assertThrows(NullPointerException.class,
                        () -> repository.save(modality(null, "CT"))),
                () -> assertNull(repository.findByCode("missing")));
    }
}
