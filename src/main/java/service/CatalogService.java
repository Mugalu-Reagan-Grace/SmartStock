package service;

import java.util.List;
import model.CatalogEntry;
import repository.CatalogRepository;

/** Validates supplier and category changes before saving them. */
public class CatalogService {
    private final CatalogRepository repository;

    public CatalogService(CatalogRepository repository) {
        this.repository = repository;
    }

    public List<CatalogEntry> suppliers() {
        return repository.findSuppliers();
    }

    public List<CatalogEntry> categories() {
        return repository.findCategories();
    }

    public void saveSupplier(CatalogEntry entry) {
        validate(entry);
        repository.saveSupplier(entry);
    }

    public void saveCategory(CatalogEntry entry) {
        validate(entry);
        repository.saveCategory(entry);
    }

    public void deleteSupplier(int id) {
        repository.deleteSupplier(id);
    }

    public void deleteCategory(int id) {
        repository.deleteCategory(id);
    }

    private static void validate(CatalogEntry entry) {
        if (entry == null || entry.name() == null || entry.name().isBlank()) {
            throw new ValidationException("A name is required.");
        }
        if (entry.name().contains("|") || entry.name().contains("\n") || entry.name().contains("\r")) {
            throw new ValidationException("Names cannot contain a pipe or line break.");
        }
    }
}
