package repository;

import java.util.List;
import java.util.Optional;
import model.AppUser;
import model.UserRole;

/** Persistence contract for local user accounts. */
public interface UserRepository {
    boolean hasUsers();
    Optional<AppUser> findUser(String username);
    List<AppUser> findUsers();
    boolean roleExists(UserRole role);
    void saveUser(AppUser user);
    void deleteUser(String username);
}
