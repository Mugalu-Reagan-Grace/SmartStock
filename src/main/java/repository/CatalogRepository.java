package repository;

import java.util.List;
import model.CatalogEntry;

/** Persistence contract for suppliers and product categories. */
public interface CatalogRepository {
    List<CatalogEntry> findSuppliers();
    void saveSupplier(CatalogEntry supplier);
    void deleteSupplier(int id);
    List<CatalogEntry> findCategories();
    void saveCategory(CatalogEntry category);
    void deleteCategory(int id);
}
