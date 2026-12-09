package es.uclm.esi.iso2.server.admin.service;

import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.admin.UserAccountDto;
import es.uclm.esi.iso2.server.admin.domain.UserAccount;
import es.uclm.esi.iso2.server.admin.persistence.IUserAccountRepository;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;

public class UserAccountService {
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final IUserAccountRepository userAccountRepository;
    private final Clock clock;

    public UserAccountService(IUserAccountRepository repo, Clock clock) {
        this.userAccountRepository = repo;
        this.clock = clock;
    }

    public UserAccountDto createUser(String username, String email, Role role) throws AdminException {
        if (isBlank(username) || isBlank(email) || role == null) {
            throw new AdminException(AdminFailureReason.MISSING_DATA);
        }
        String normalizedEmail = email.trim();
        if (!normalizedEmail.contains("@")) {
            throw new AdminException(AdminFailureReason.INVALID_EMAIL);
        }
        String normalizedUsername = username.trim();
        if (userAccountRepository.findByUsername(normalizedUsername) != null) {
            throw new AdminException(AdminFailureReason.DUPLICATED_USERNAME);
        }

        String temporaryPassword = generateTemporaryPassword();
        UserAccount user = new UserAccount(userAccountRepository.nextId(), normalizedUsername, normalizedEmail,
                role, true, false, hashPassword(temporaryPassword), LocalDateTime.now(clock), null, null);
        userAccountRepository.save(user);
        return toDto(user);
    }

    public UserAccountDto updateUser(String userId, String email) throws AdminException {
        UserAccount user = existingActiveUser(userId);
        if (isBlank(email)) {
            throw new AdminException(AdminFailureReason.MISSING_DATA);
        }
        String normalizedEmail = email.trim();
        if (!normalizedEmail.contains("@")) {
            throw new AdminException(AdminFailureReason.INVALID_EMAIL);
        }

        user.setEmail(normalizedEmail);
        userAccountRepository.save(user);
        return toDto(user);
    }

    public UserAccountDto assignRole(String userId, Role role) throws AdminException {
        UserAccount user = existingActiveUser(userId);
        if (role == null) {
            throw new AdminException(AdminFailureReason.MISSING_DATA);
        }

        user.setRole(role);
        userAccountRepository.save(user);
        return toDto(user);
    }

    public UserAccountDto lockUser(String userId) throws AdminException {
        UserAccount user = existingActiveUser(userId);
        user.setLocked(true);
        userAccountRepository.save(user);
        return toDto(user);
    }

    public UserAccountDto unlockUser(String userId) throws AdminException {
        UserAccount user = existingActiveUser(userId);
        user.setLocked(false);
        userAccountRepository.save(user);
        return toDto(user);
    }

    public String resetCredentials(String userId) throws AdminException {
        UserAccount user = existingActiveUser(userId);
        String temporaryPassword = generateTemporaryPassword();
        String passwordHash = hashPassword(temporaryPassword);
        LocalDateTime resetAt = LocalDateTime.now(clock);

        user.setPasswordHash(passwordHash);
        user.setCredentialsResetAt(resetAt);
        user.setLocked(false);
        userAccountRepository.save(user);
        return temporaryPassword;
    }

    public UserAccountDto deactivateUser(String userId) throws AdminException {
        UserAccount user = existingActiveUser(userId);
        user.setActive(false);
        user.setDeactivatedAt(LocalDateTime.now(clock));
        userAccountRepository.save(user);
        return toDto(user);
    }

    public List<UserAccountDto> listUsers() {
        return userAccountRepository.findAll().stream()
                .map(UserAccountService::toDto)
                .toList();
    }

    private UserAccount existingActiveUser(String userId) throws AdminException {
        UserAccount user = userAccountRepository.findById(userId);
        if (user == null) {
            throw new AdminException(AdminFailureReason.UNKNOWN_USER);
        }
        if (!user.isActive()) {
            throw new AdminException(AdminFailureReason.INACTIVE_USER);
        }
        return user;
    }

    private static UserAccountDto toDto(UserAccount user) {
        return new UserAccountDto(user.getUserId(), user.getUsername(), user.getEmail(), user.getRole(),
                user.isActive(), user.getCreatedAt());
    }

    private static String generateTemporaryPassword() {
        byte[] randomBytes = new byte[24];
        SECURE_RANDOM.nextBytes(randomBytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
    }

    private static String hashPassword(String password) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(password.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
