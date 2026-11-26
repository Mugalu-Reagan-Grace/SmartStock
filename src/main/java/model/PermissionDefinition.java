package model;

/** A named permission that can be granted to one or more application roles. */
public record PermissionDefinition(String key, String name, String description, boolean builtIn) {
}
