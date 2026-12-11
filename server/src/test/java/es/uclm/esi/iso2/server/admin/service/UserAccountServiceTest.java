package es.uclm.esi.iso2.server.admin.service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.admin.UserAccountDto;
import es.uclm.esi.iso2.server.admin.domain.UserAccount;
import es.uclm.esi.iso2.server.admin.persistence.InMemoryUserAccountRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HexFormat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("UserAccountService (unit)")
class UserAccountServiceTest {
    private static final ZoneId ZONE = ZoneId.of("Europe/Madrid");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 18, 0);

    private InMemoryUserAccountRepository repository;
    private UserAccountService service;

    @BeforeEach
    void setUp() {
        repository = new InMemoryUserAccountRepository();
        service = new UserAccountService(repository, Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE));
    }

    @Test
    @DisplayName("A valid user is created active and its temporary password is stored as a hash")
    void createUserCreatesActiveAccountWithHashedTemporaryPassword() throws AdminException {
        // Act
        UserAccountDto result = service.createUser(" mina ", " mina@example.test ", Role.PHYSICIAN);
        UserAccount stored = repository.findById(result.userId());

        // Assert
        assertAll(
                () -> assertEquals("USR-0001", result.userId()),
                () -> assertEquals("mina", result.username()),
                () -> assertEquals("mina@example.test", result.email()),
                () -> assertEquals(Role.PHYSICIAN, result.role()),
                () -> assertTrue(result.isActive()),
                () -> assertEquals(NOW, result.createdAt()),
                () -> assertNull(stored.getDeactivatedAt()),
                () -> assertTrue(stored.getPasswordHash().matches("[0-9a-f]{64}")),
                () -> assertTrue(stored.isActive()),
                () -> assertFalse(stored.isLocked()));
    }

    @Test
    @DisplayName("Missing mandatory user data reports MISSING_DATA for each required input")
    void createAndUpdateWithMissingDataAreRejected() throws AdminException {
        String id = service.createUser("mina", "mina@example.test", Role.PATIENT).userId();
        assertAll(
                () -> assertReason(AdminFailureReason.MISSING_DATA,
                        () -> service.createUser(" ", "valid@example.test", Role.PATIENT)),
                () -> assertReason(AdminFailureReason.MISSING_DATA,
                        () -> service.createUser("mina", null, Role.PATIENT)),
                () -> assertReason(AdminFailureReason.MISSING_DATA,
                        () -> service.createUser("mina", " ", Role.PATIENT)),
                () -> assertReason(AdminFailureReason.MISSING_DATA,
                        () -> service.createUser("mina", "valid@example.test", null)),
                () -> assertReason(AdminFailureReason.MISSING_DATA,
                        () -> service.updateUser(id, " ")),
                () -> assertReason(AdminFailureReason.MISSING_DATA, () -> service.assignRole(id, null)));
    }

    @Test
    @DisplayName("An email without an at sign reports INVALID_EMAIL")
    void invalidEmailIsRejected() {
        assertReason(AdminFailureReason.INVALID_EMAIL,
                () -> service.createUser("mina", "not-an-email", Role.PATIENT));
    }

    @Test
    @DisplayName("A username duplicate ignoring case reports DUPLICATED_USERNAME")
    void duplicatedUsernameIgnoringCaseIsRejected() throws AdminException {
        service.createUser("Mina", "mina@example.test", Role.PATIENT);

        assertReason(AdminFailureReason.DUPLICATED_USERNAME,
                () -> service.createUser(" mINA ", "other@example.test", Role.PHYSICIAN));
    }

    @Test
    @DisplayName("Updating, assigning a role, locking, unlocking, resetting, or deactivating changes an active user")
    void userOperationsUpdateTheAccount() throws AdminException {
        UserAccountDto created = service.createUser("mina", "mina@example.test", Role.PATIENT);

        UserAccountDto updated = service.updateUser(created.userId(), "new@example.test");
        UserAccountDto assigned = service.assignRole(created.userId(), Role.PHYSICIAN);
        UserAccountDto locked = service.lockUser(created.userId());
        boolean wasLocked = repository.findById(created.userId()).isLocked();
        UserAccountDto unlocked = service.unlockUser(created.userId());
        boolean wasUnlocked = !repository.findById(created.userId()).isLocked();
        UserAccountDto deactivated = service.deactivateUser(created.userId());

        assertAll(
                () -> assertEquals("new@example.test", updated.email()),
                () -> assertEquals(Role.PHYSICIAN, assigned.role()),
                () -> assertTrue(locked.isActive()),
                () -> assertTrue(wasLocked),
                () -> assertTrue(unlocked.isActive()),
                () -> assertTrue(wasUnlocked),
                () -> assertFalse(deactivated.isActive()),
                () -> assertEquals(NOW, repository.findById(created.userId()).getDeactivatedAt()),
                () -> assertEquals(1, service.listUsers().size()));
    }

    @Test
    @DisplayName("Unknown user ids report UNKNOWN_USER for every change operation")
    void changingUnknownUserIsRejected() {
        assertAll(
                () -> assertReason(AdminFailureReason.UNKNOWN_USER,
                        () -> service.updateUser("missing", "valid@example.test")),
                () -> assertReason(AdminFailureReason.UNKNOWN_USER,
                        () -> service.assignRole("missing", Role.PATIENT)),
                () -> assertReason(AdminFailureReason.UNKNOWN_USER, () -> service.lockUser("missing")),
                () -> assertReason(AdminFailureReason.UNKNOWN_USER, () -> service.unlockUser("missing")),
                () -> assertReason(AdminFailureReason.UNKNOWN_USER, () -> service.resetCredentials("missing")),
                () -> assertReason(AdminFailureReason.UNKNOWN_USER, () -> service.deactivateUser("missing")));
    }

    @Test
    @DisplayName("An inactive user cannot be changed but remains visible in the list")
    void inactiveUserCannotBeChanged() throws AdminException {
        String id = service.createUser("mina", "mina@example.test", Role.PATIENT).userId();
        service.deactivateUser(id);

        assertAll(
                () -> assertReason(AdminFailureReason.INACTIVE_USER,
                        () -> service.updateUser(id, "new@example.test")),
                () -> assertReason(AdminFailureReason.INACTIVE_USER, () -> service.assignRole(id, Role.PHYSICIAN)),
                () -> assertReason(AdminFailureReason.INACTIVE_USER, () -> service.lockUser(id)),
                () -> assertReason(AdminFailureReason.INACTIVE_USER, () -> service.unlockUser(id)),
                () -> assertReason(AdminFailureReason.INACTIVE_USER, () -> service.resetCredentials(id)),
                () -> assertReason(AdminFailureReason.INACTIVE_USER, () -> service.deactivateUser(id)),
                () -> assertEquals(1, service.listUsers().size()),
                () -> assertFalse(service.listUsers().get(0).isActive()),
                () -> assertEquals(NOW, repository.findById(id).getDeactivatedAt()));
    }

    @Test
    @DisplayName("Reset returns a fresh password, stores only its SHA-256 hash, timestamps it, and unlocks the account")
    void resetCredentialsReplacesHashAndUnlocksAccount() throws AdminException {
        String id = service.createUser("mina", "mina@example.test", Role.PATIENT).userId();
        service.lockUser(id);
        String originalHash = repository.findById(id).getPasswordHash();

        String firstPassword = service.resetCredentials(id);
        String firstHash = repository.findById(id).getPasswordHash();
        String secondPassword = service.resetCredentials(id);
        UserAccount stored = repository.findById(id);

        assertAll(
                () -> assertNotEquals(firstPassword, secondPassword),
                () -> assertNotEquals(originalHash, firstHash),
                () -> assertEquals(sha256(firstPassword), firstHash),
                () -> assertNotEquals(firstPassword, firstHash),
                () -> assertEquals(sha256(secondPassword), stored.getPasswordHash()),
                () -> assertNotEquals(secondPassword, stored.getPasswordHash()),
                () -> assertEquals(NOW, stored.getCredentialsResetAt()),
                () -> assertFalse(stored.isLocked()));
    }

    @Test
    @DisplayName("A rejected update leaves the account unchanged")
    void rejectedUpdateLeavesAccountUnchanged() throws AdminException {
        String id = service.createUser("mina", "mina@example.test", Role.PATIENT).userId();
        UserAccount user = repository.findById(id);
        String oldEmail = user.getEmail();

        assertReason(AdminFailureReason.INVALID_EMAIL, () -> service.updateUser(id, "invalid"));

        assertEquals(oldEmail, user.getEmail());
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new AssertionError(exception);
        }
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
