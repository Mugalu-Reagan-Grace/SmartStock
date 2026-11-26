package model;

/** A user account with a password hash, application role, and assigned branch. */
public record AppUser(String username, UserRole role, String salt, String passwordHash,
        String branch) {
    public AppUser(String username, UserRole role, String salt, String passwordHash) {
        this(username, role, salt, passwordHash, "");
    }

    public AppUser {
        branch = branch == null ? "" : branch.trim();
    }
}
