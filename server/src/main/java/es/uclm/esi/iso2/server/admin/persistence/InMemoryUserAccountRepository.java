package es.uclm.esi.iso2.server.admin.persistence;

import es.uclm.esi.iso2.server.admin.domain.UserAccount;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Keeps user accounts in memory until the team chooses the database. */
public class InMemoryUserAccountRepository implements IUserAccountRepository {
    private final Map<String, UserAccount> users = new LinkedHashMap<>();
    private int lastNumber;

    @Override
    public UserAccount findById(String id) {
        return users.get(id);
    }

    @Override
    public UserAccount findByUsername(String username) {
        for (UserAccount user : users.values()) {
            if (user.getUsername().equalsIgnoreCase(username)) {
                return user;
            }
        }
        return null;
    }

    @Override
    public List<UserAccount> findAll() {
        return List.copyOf(new ArrayList<>(users.values()));
    }

    @Override
    public void save(UserAccount account) {
        Objects.requireNonNull(account.getUserId(), "userId");
        users.put(account.getUserId(), account);
    }

    @Override
    public String nextId() {
        lastNumber++;
        return String.format("USR-%04d", lastNumber);
    }
}
