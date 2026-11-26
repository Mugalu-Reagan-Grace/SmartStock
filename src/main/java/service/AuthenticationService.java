package service;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import model.AppUser;
import model.UserRole;
import repository.UserRepository;

/** Creates salted password hashes and verifies local account credentials. */
public class AuthenticationService {
    private static final int ITERATIONS = 120_000;
    private static final int KEY_BITS = 256;
    private static final SecureRandom RANDOM = new SecureRandom();
    private final UserRepository users;

    public AuthenticationService(UserRepository users) {
        this.users = users;
    }

    public boolean hasUsers() {
        return users.hasUsers();
    }

    public void createFirstAdmin(String username, char[] password) {
        if (users.hasUsers()) {
            throw new ValidationException("The first administrator has already been created.");
        }
        saveUser(username, password, UserRole.ADMIN);
    }

    public void createUser(String username, char[] password, UserRole role) {
        saveUser(username, password, role, role == UserRole.ADMIN ? "" : "MainStore");
    }

    public void createUser(String username, char[] password, UserRole role, String branch) {
        saveUser(username, password, role, branch);
    }

    public void updateUserRole(String username, UserRole role, String actingUsername) {
        requireAdministrator(actingUsername);
        AppUser existing = requireUser(username);
        updateUserRole(username, role,
                role == UserRole.ADMIN ? "" : existing.branch().isBlank() ? "MainStore" : existing.branch(),
                actingUsername);
    }

    public void updateUserRole(String username, UserRole role, String branch, String actingUsername) {
        requireAdministrator(actingUsername);
        AppUser existing = requireUser(username);
        if (role == null) throw new ValidationException("Choose a user role.");
        if (existing.role() == UserRole.ADMIN && role != UserRole.ADMIN
                && countAdministrators() <= 1) {
            throw new ValidationException("The last administrator cannot be changed to another role.");
        }
        String cleanBranch = branch == null ? "" : branch.trim();
        if (role != UserRole.ADMIN && cleanBranch.isBlank()) {
            throw new ValidationException("Assign a branch to every non-administrator account.");
        }
        if (role == UserRole.ADMIN) cleanBranch = "";
        users.saveUser(new AppUser(existing.username(), role, existing.salt(),
                existing.passwordHash(), cleanBranch));
    }

    public void updateUserBranch(String username, String branch, String actingUsername) {
        requireAdministrator(actingUsername);
        AppUser existing = requireUser(username);
        if (existing.role() == UserRole.ADMIN) {
            throw new ValidationException("Administrator accounts have access to all branches.");
        }
        String cleanBranch = branch == null ? "" : branch.trim();
        if (cleanBranch.isBlank()) {
            throw new ValidationException("Assign a branch to every non-administrator account.");
        }
        users.saveUser(new AppUser(existing.username(), existing.role(), existing.salt(),
                existing.passwordHash(), cleanBranch));
    }

    public void resetPassword(String username, char[] newPassword, String actingUsername) {
        requireAdministrator(actingUsername);
        AppUser existing = requireUser(username);
        byte[] salt = newSalt();
        String encodedSalt = Base64.getEncoder().encodeToString(salt);
        String passwordHash;
        try {
            passwordHash = hash(validatePassword(newPassword), salt);
        } finally {
            clear(newPassword);
        }
        users.saveUser(new AppUser(existing.username(), existing.role(), encodedSalt,
                passwordHash, existing.branch()));
    }

    public void deleteUser(String username, String actingUsername) {
        requireAdministrator(actingUsername);
        AppUser existing = requireUser(username);
        if (existing.username().equalsIgnoreCase(actingUsername)) {
            throw new ValidationException("You cannot delete the account you are currently using.");
        }
        if (existing.role() == UserRole.ADMIN && countAdministrators() <= 1) {
            throw new ValidationException("The last administrator account cannot be deleted.");
        }
        users.deleteUser(existing.username());
    }

    private void saveUser(String username, char[] password, UserRole role) {
        saveUser(username, password, role, "");
    }

    private void saveUser(String username, char[] password, UserRole role, String branch) {
        String cleanUsername = username == null ? "" : username.trim();
        if (cleanUsername.length() < 3 || cleanUsername.length() > 40
                || !cleanUsername.matches("[A-Za-z0-9._-]+")) {
            clear(password);
            throw new ValidationException("Username must be 3–40 letters, numbers, dots, underscores, or hyphens.");
        }
        if (password == null || password.length < 8) {
            clear(password);
            throw new ValidationException("Password must contain at least 8 characters.");
        }
        if (role == null) {
            clear(password);
            throw new ValidationException("Choose a user role.");
        }
        if (!users.roleExists(role)) {
            clear(password);
            throw new ValidationException("That role does not exist. Create it before assigning it to an account.");
        }
        String cleanBranch = branch == null ? "" : branch.trim();
        if (role != UserRole.ADMIN && cleanBranch.isBlank()) {
            clear(password);
            throw new ValidationException("Choose the branch this account is assigned to.");
        }
        if (role == UserRole.ADMIN) {
            cleanBranch = "";
        }
        if (users.findUser(cleanUsername).isPresent()) {
            clear(password);
            throw new ValidationException("That username already exists.");
        }
        byte[] saltBytes = newSalt();
        String salt = Base64.getEncoder().encodeToString(saltBytes);
        String hash;
        try {
            hash = hash(validatePassword(password), saltBytes);
        } finally {
            clear(password);
        }
        users.saveUser(new AppUser(cleanUsername, role, salt, hash, cleanBranch));
    }

    public Optional<AppUser> authenticate(String username, char[] password) {
        String cleanUsername = username == null ? "" : username.trim();
        Optional<AppUser> account = users.findUser(cleanUsername);
        if (account.isEmpty() || password == null) {
            clear(password);
            return Optional.empty();
        }
        AppUser user = account.get();
        boolean matches;
        try {
            byte[] calculated = hash(password, Base64.getDecoder().decode(user.salt()))
                    .getBytes(java.nio.charset.StandardCharsets.US_ASCII);
            byte[] stored = user.passwordHash().getBytes(java.nio.charset.StandardCharsets.US_ASCII);
            matches = MessageDigest.isEqual(calculated, stored);
        } finally {
            clear(password);
        }
        return matches ? account : Optional.empty();
    }

    public java.util.List<AppUser> users() {
        return users.findUsers();
    }

    private void requireAdministrator(String actingUsername) {
        AppUser actor = requireUser(actingUsername);
        if (actor.role() != UserRole.ADMIN) {
            throw new ValidationException("Only an administrator can manage staff accounts.");
        }
    }

    private AppUser requireUser(String username) {
        return users.findUser(username == null ? "" : username.trim())
                .orElseThrow(() -> new ValidationException("User account not found."));
    }

    private long countAdministrators() {
        return users.findUsers().stream().filter(user -> user.role() == UserRole.ADMIN).count();
    }

    private static byte[] newSalt() {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return salt;
    }

    private static char[] validatePassword(char[] password) {
        if (password == null || password.length < 8) {
            throw new ValidationException("Password must contain at least 8 characters.");
        }
        return password;
    }

    private static String hash(char[] password, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, KEY_BITS);
        try {
            byte[] result = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
            return Base64.getEncoder().encodeToString(result);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Secure password hashing is unavailable.", e);
        } finally {
            spec.clearPassword();
        }
    }

    private static void clear(char[] password) {
        if (password != null) java.util.Arrays.fill(password, '\0');
    }
}
