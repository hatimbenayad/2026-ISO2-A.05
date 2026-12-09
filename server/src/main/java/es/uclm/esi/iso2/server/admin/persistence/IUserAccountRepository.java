package es.uclm.esi.iso2.server.admin.persistence;

import es.uclm.esi.iso2.server.admin.domain.UserAccount;
import java.util.List;

public interface IUserAccountRepository {
    /** {@code null} when no account was saved with that id. */
    UserAccount findById(String id);

    /** {@code null} when no account was saved with that username. */
    UserAccount findByUsername(String username);

    /** Every stored account, inactive ones included: nothing is deleted (D-015). */
    List<UserAccount> findAll();

    /** Adds the account, or replaces the stored one with the same id. There is no delete operation. */
    void save(UserAccount account);

    /** A new id that no stored account has. */
    String nextId();
}
