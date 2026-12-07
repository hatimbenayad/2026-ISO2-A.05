package es.uclm.esi.iso2.client.controller;

import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.admin.IAdminService;
import es.uclm.esi.iso2.common.admin.MaintenanceWindowDto;
import es.uclm.esi.iso2.common.admin.UserAccountDto;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Client controller mediating system-administrator desktop actions (CU27–CU29). */
public class ClientAdminController {
    public static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String REQUIRED_ROLE_MESSAGE =
            "An authenticated SYSTEM_ADMINISTRATOR session is required";

    private final IAdminService adminService;
    private final ClientSessionContext sessionContext;
    private final List<UserAccountDto> sessionAccounts = new ArrayList<>();

    public ClientAdminController(IAdminService adminService, ClientSessionContext sessionContext) {
        this.adminService = Objects.requireNonNull(adminService, "adminService must not be null");
        this.sessionContext = Objects.requireNonNull(sessionContext, "sessionContext must not be null");
    }

    public UserAccountDto createUser(String username, String email, Role role) {
        requireSystemAdministratorRole();
        String normalizedUsername = requireText(username, "Username");
        String normalizedEmail = requireText(email, "Email");
        if (!normalizedEmail.contains("@")) {
            throw new IllegalArgumentException("Email must contain @");
        }
        if (role == null) {
            throw new IllegalArgumentException("Role is required");
        }

        UserAccountDto created = adminService.createUser(normalizedUsername, normalizedEmail, role);
        sessionAccounts.add(created);
        return created;
    }

    public void deactivateUser(String userId) {
        requireSystemAdministratorRole();
        String id = requireText(userId, "User ID");
        adminService.deactivateUser(id);
        for (int index = 0; index < sessionAccounts.size(); index++) {
            UserAccountDto account = sessionAccounts.get(index);
            if (account.userId().equals(id)) {
                sessionAccounts.set(index, new UserAccountDto(account.userId(), account.username(), account.email(),
                        account.role(), false, account.createdAt()));
                break;
            }
        }
    }

    public List<UserAccountDto> getSessionAccounts() {
        requireSystemAdministratorRole();
        return List.copyOf(sessionAccounts);
    }

    public void registerMaintenanceWindow(String roomNumber, String start, String end, String reason) {
        requireSystemAdministratorRole();
        String room = requireText(roomNumber, "Room number");
        LocalDateTime startTime = parseDateTime(start, "Start time");
        LocalDateTime endTime = parseDateTime(end, "End time");
        if (!startTime.isBefore(endTime)) {
            throw new IllegalArgumentException("Start time must be before end time");
        }
        String normalizedReason = requireText(reason, "Reason");

        MaintenanceWindowDto window = new MaintenanceWindowDto(
                "MNT-CLIENT-" + UUID.randomUUID(), room, startTime, endTime, normalizedReason);
        adminService.registerMaintenanceWindow(window);
    }

    private void requireSystemAdministratorRole() {
        if (!sessionContext.isAuthenticated() || !sessionContext.hasRole(Role.SYSTEM_ADMINISTRATOR)) {
            throw new IllegalStateException(REQUIRED_ROLE_MESSAGE);
        }
    }

    private static LocalDateTime parseDateTime(String text, String fieldName) {
        String value = requireText(text, fieldName);
        try {
            return LocalDateTime.parse(value, DATE_TIME_FORMAT);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException(fieldName + " must follow yyyy-MM-dd HH:mm format");
        }
    }

    private static String requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " is required");
        }
        return value.trim();
    }
}
