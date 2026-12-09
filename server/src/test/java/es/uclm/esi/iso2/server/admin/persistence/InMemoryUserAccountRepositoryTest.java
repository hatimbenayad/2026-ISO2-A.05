package es.uclm.esi.iso2.server.admin.persistence;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.server.admin.domain.UserAccount;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("InMemoryUserAccountRepository")
class InMemoryUserAccountRepositoryTest {
    private InMemoryUserAccountRepository repository;

    @BeforeEach
    void setUp() {
        repository = new InMemoryUserAccountRepository();
    }

    private static UserAccount account(String id, String username) {
        return new UserAccount(id, username, username + "@example.test", Role.PATIENT, true, false,
                "hash", LocalDateTime.of(2026, 12, 7, 10, 0), null, null);
    }

    @Test
    @DisplayName("It starts empty and generates consecutive account ids")
    void startsEmptyAndGeneratesIds() {
        assertAll(
                () -> assertEquals(List.of(), repository.findAll()),
                () -> assertEquals("USR-0001", repository.nextId()),
                () -> assertEquals("USR-0002", repository.nextId()));
    }

    @Test
    @DisplayName("An account can be found by id and username ignoring case")
    void findsAccountByIdAndUsernameIgnoringCase() {
        UserAccount user = account("USR-0001", "Mina");
        repository.save(user);

        assertAll(
                () -> assertSame(user, repository.findById("USR-0001")),
                () -> assertSame(user, repository.findByUsername("mINA")));
    }

    @Test
    @DisplayName("Saving an account with the same id replaces it without changing insertion order")
    void replacesAccountAndKeepsFindAllOrder() {
        repository.save(account("USR-0001", "Mina"));
        repository.save(account("USR-0002", "Noor"));
        repository.save(account("USR-0001", "Mina New"));

        assertAll(
                () -> assertEquals(List.of("Mina New", "Noor"),
                        repository.findAll().stream().map(UserAccount::getUsername).toList()),
                () -> assertEquals("Mina New", repository.findById("USR-0001").getUsername()));
    }

    @Test
    @DisplayName("An account without an id cannot be saved and unknown lookups return null")
    void rejectsMissingIdAndReturnsNullForUnknownLookups() {
        assertAll(
                () -> assertThrows(NullPointerException.class, () -> repository.save(account(null, "Mina"))),
                () -> assertNull(repository.findById("missing")),
                () -> assertNull(repository.findByUsername("missing")));
    }

    @Test
    @DisplayName("The result of findAll is read-only")
    void findAllReturnsReadOnlyList() {
        repository.save(account("USR-0001", "Mina"));

        assertThrows(UnsupportedOperationException.class, () -> repository.findAll().clear());
    }
}
