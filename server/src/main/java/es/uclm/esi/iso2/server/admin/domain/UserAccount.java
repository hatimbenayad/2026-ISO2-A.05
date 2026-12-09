package es.uclm.esi.iso2.server.admin.domain;

import es.uclm.esi.iso2.common.access.domain.Role;
import java.time.LocalDateTime;

public class UserAccount {
    private final String userId;
    private final String username;
    private String email;
    private Role role;
    private boolean active;
    private boolean locked;
    private String passwordHash;
    private final LocalDateTime createdAt;
    private LocalDateTime credentialsResetAt;
    private LocalDateTime deactivatedAt;

    public UserAccount(String userId, String username, String email, Role role, boolean active, boolean locked,
            String passwordHash, LocalDateTime createdAt, LocalDateTime credentialsResetAt,
            LocalDateTime deactivatedAt) {
        this.userId = userId;
        this.username = username;
        this.email = email;
        this.role = role;
        this.active = active;
        this.locked = locked;
        this.passwordHash = passwordHash;
        this.createdAt = createdAt;
        this.credentialsResetAt = credentialsResetAt;
        this.deactivatedAt = deactivatedAt;
    }

    public String getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public boolean isLocked() {
        return locked;
    }

    public void setLocked(boolean locked) {
        this.locked = locked;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getCredentialsResetAt() {
        return credentialsResetAt;
    }

    public void setCredentialsResetAt(LocalDateTime credentialsResetAt) {
        this.credentialsResetAt = credentialsResetAt;
    }

    public LocalDateTime getDeactivatedAt() {
        return deactivatedAt;
    }

    public void setDeactivatedAt(LocalDateTime deactivatedAt) {
        this.deactivatedAt = deactivatedAt;
    }
}
