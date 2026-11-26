package model;

/** Supplier or category data managed from the catalog screens. */
public record CatalogEntry(int id, String name, String contact, String details) {
    @Override
    public String toString() {
        return name;
    }
}
