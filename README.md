# SmartStock

SmartStock is an offline Java Swing inventory manager upgraded from the original C++ coursework project. It keeps the original product/stock workflow while adding a local SQLite database, sign-in roles, supplier and category screens, saved themes, and database backup/restore.

## Features

- Product inventory with unique IDs and barcodes, unit of measure, category, location, reorder level, supplier details, quantity, selling price, optional cost price, and an optional expiry date.
- Each product can have its own expiry-alert lead time in days (30 days by default; for example, set 7 for one week or 60 for two months). Expired and nearly expiring products appear in a separate dashboard alert and can be opened as a filtered inventory list.
- Product search, location and stock-status filters, a compact sortable inventory table, add/edit/delete, restock, low-stock alerts, and movement/purchase history. Supplier, reorder, and other detailed product fields remain available in the add/edit form. Data tables throughout the app support text search and column-value filtering.
- Dashboard totals, low-stock, out-of-stock, and expiry-alert counts, stock valuation, location summaries, and recent activity.
- Separate supplier and category management screens. Existing supplier names are added to the supplier catalog during migration.
- First-run administrator setup, sign-in, and sign-out. Admin can configure grants per role from **Settings > Manage role permissions**. Each role starts with workflow-appropriate defaults, saved grant changes (including removing every grant) persist across restarts, and changes apply the next time a user signs in. Admin has all-branch access and is the only role that can view or select other branches. Every non-admin account is assigned to one branch by Admin; inventory, dashboard, stock/purchase history, cashier checkout, money-collected data, staff directory and reports are restricted to that branch. Built-in roles are Manager, Inventory Staff, Cashier, and HR; Cashier has a money-collected view, and HR has a same-branch staff directory.
- Admin and HR have a dedicated **Create role** action in Settings. New roles start with no permissions; Admin can grant permissions to them, and Admin can assign them to staff accounts. HR can create staff accounts for custom roles while the custom accounts remain branch-scoped.
- Admin can add custom permission labels and assign them to roles. These provide role-specific navigation placeholders for coursework/demo workflows; adding a permission does not implement a new business operation.
- The Cashier role has a dedicated **Point of Sale** screen. Barcode scanners that type a barcode and press Enter (keyboard-wedge scanners) and manual barcode entry are supported. Cashiers can add multiple items, choose cash/mobile money/card/bank transfer, enter cash tendered, and complete a sale.
- A separate **Sales & Profit** menu screen is available to roles with report access. It summarizes completed receipts, sales revenue, known cost of goods sold, gross profit, gross loss, and receipts with missing item costs. Receipt rows can be filtered by day, week, month, or custom inclusive date-and-time bounds and branch and exported as CSV; non-admin users remain restricted to their assigned branch.
- As a cashier types, the POS shows a dropdown of matching barcodes and product names for the cashier's branch. Scanner Enter still adds a complete barcode immediately; a matching dropdown entry can be selected to fill/scan a partial match.
- Checkout validates available stock and atomically saves a receipt, sale-item price/cost snapshots, stock deductions, and stock movement records in SQLite. Receipts show item descriptions, barcode, quantity, unit selling price, line totals, branch, date/time, payment method, total, amount paid, and change; they can be printed.
- Admins can enter each product's cost price. New sales use sale-time cost snapshots for gross-profit/loss reports. Legacy products and sales without recorded costs are explicitly marked unknown; SmartStock does not invent historic costs. Profit reports are filterable by branch and inclusive date range, and export through the Reports screen. Profit figures are gross, not net profit; operating expenses and taxes are not configured.
- Cashier's money-collected view totals recorded sale revenue and supports day, week, month, and custom date/time filters. Sales created before revenue tracking was added have no historical amount, so they display as UGX 0.00.
- Passwords are stored as salted PBKDF2-HMAC-SHA256 hashes; plaintext passwords are not stored.
- FlatLaf light/dark themes, with the selected theme remembered between launches.
- Excel, PDF, Word, and print actions for inventory and both history tables. Reports can be previewed/exported for one location/branch or all locations; stock-transaction, purchase-history, and sales profit/loss reports have day/week/month presets and reusable 24-hour date/time pickers with inclusive start/end bounds. Clear either bound for an open-ended range. Inventory summary reports are current snapshots. CSV reports are exported one at a time. Save dialogs and timestamped filenames are used.
- Manual SQLite database backup and restore, with validation of the selected backup.

The app remains a single-computer, offline coursework project. Scanner support relies on standard keyboard-wedge barcode readers; it does not connect to scanner-specific SDKs, payment gateways, or cloud services. Financial reports cover gross sales and known cost of goods sold, not full accounting, operating expenses, or configured tax.

## Requirements and running

Use JDK 17 or newer and Maven. Swing is part of the JDK; Maven resolves FlatLaf, SQLite JDBC, Apache POI, PDFBox, and JUnit.

From the project directory:

```text
mvn clean verify
mvn exec:java -Dexec.mainClass=ui.Main
```

The Maven wrapper is not included. In Eclipse, import the project as a Maven project so the dependencies are downloaded and added to the build path automatically:

1. Select **File > Import... > Maven > Existing Maven Projects**.
2. Browse to the SmartStock project folder containing `pom.xml`, select it, then choose **Finish**.
3. If prompted, set the project JRE to JDK 17 or newer.
4. Right-click the project and choose **Maven > Update Project...**; keep **Force Update of Snapshots/Releases** unchecked unless Eclipse reports a dependency issue.
5. Open `src/main/java/ui/Main.java` and choose **Run As > Java Application**.

If importing the existing Eclipse project instead, use **File > Import... > Existing Projects into Workspace**, then right-click the project and choose **Configure > Convert to Maven Project** (if it is not already one), followed by **Maven > Update Project...**. Do not manually download individual JARs when using the Maven project.

## Database and migration

The app creates `smartstock.db` in its working directory. SQLite is the main store for products, stock transactions, purchase history, suppliers, categories, user accounts, and application metadata.

At first startup, SmartStock imports the existing `inventory_data.csv`, or if that is absent, `simple_inventory_data.csv` / `inventory.txt`, along with the existing transaction and purchase history files. The import is recorded in the SQLite database and runs only once. The existing CSV/text files are retained; they are not deleted. Older four-, seven-, nine-, ten-, eleven-, and twelve-column product formats and old history formats are supported. A missing unit defaults to `units`; products without a category are assigned `Uncategorized`. Legacy products have unknown cost until an administrator records it; new fields are added with a backward-compatible SQLite migration.

Completed sales are stored in the `sale_receipts` and `sale_items` tables. Each receipt item preserves the name, barcode, quantity, selling price, cost price (when known), branch, and totals as they were at checkout, so later product edits do not rewrite sale history. Stock deductions, receipt headers/items, and sale movement records commit in one SQLite transaction. Existing SQLite databases receive a `users.branch` migration; older non-admin accounts are assigned the database's first available branch (or `MainStore`) and Admin can reassign them in staff management.

The migration reads `inventory_data.csv` in preference to the simpler legacy files when both are present. Before running for the first time, keep a copy of the project data files. After migration, SQLite is authoritative; edits to the old CSV files are not automatically imported again.

Backups can be created or restored from **Settings** while signed in as a role with the backup permission (enabled for Admin and Manager by default). Admins can use **Manage staff** to create accounts, assign roles, reset staff passwords, or remove accounts. The last administrator cannot be removed or demoted, and the signed-in administrator cannot remove their own account. Managers and HR can create accounts only for roles allowed by the account-assignment safeguards. Restoring replaces the current database, so SmartStock asks for confirmation first. Only roles granted the history-deletion permission can permanently delete a stock transaction or purchase-history entry; only Admin has that permission by default. Product deletion is granted to Admin and Manager by default, and can be changed by Admin.

## Project structure

```text
src/main/java/
  model/       Product, user, catalog, and stock-history models
  repository/  Product, SQLite, catalog, and user persistence contracts
  service/     Inventory rules, authentication, backup, catalog, and exports
  ui/          Swing screens, dialogs, theme handling, and table models
src/test/java/ Repository, service, and UI tests
```

## Tests

Run the full build and test suite with:

```text
mvn clean verify
```

Tests cover inventory rules, checkout/payment validation, receipt and cost-snapshot persistence, stock updates, legacy CSV migration and compatibility, SQLite persistence and one-time imports, role defaults and configurable grants, inclusive report date/time bounds and location filters, catalog/user storage, password verification, database backup/restore, exports, and inventory table snapshots.

## Design decisions to explain

- **Repository pattern:** `InventoryService` depends on `ProductRepository`, not on Swing or CSV parsing. `SqliteProductRepository` is the production implementation; `CsvInventoryRepository` remains as the legacy-data reader.
- **Migration:** an application metadata row makes the CSV import one-time. Existing files are retained as a fallback copy, and a failed import is rolled back rather than marked complete.
- **Service/UI separation:** inventory validation, password hashing, catalog validation, and backup checks are in services; Swing classes gather input and show results.
- **Permissions:** built-in role defaults are seeded once into SQLite; custom role definitions and configurable grants are persisted there as well. New custom roles have no grants until Admin assigns them. Configurable grants are the authorization source for non-Admin screens and actions. Admin access stays complete, and permission administration is deliberately Admin-only.
- **Password storage:** PBKDF2-HMAC-SHA256 with a random salt is stronger and more appropriate for password storage than a single SHA-256 digest.
- **Quantity units:** values of different units are not added into a misleading total; stock summaries group by location and unit.
- **Cost and profit:** sale-time costs are snapshotted for auditable gross profit/loss. Missing legacy cost is unknown, not assumed to be zero; profit is only reported for sales whose item costs are complete. No tax or overhead is fabricated.
- **Checkout:** cashier barcode scanners use keyboard-wedge input, which keeps the app hardware-independent. A single receipt is restricted to one branch and saved atomically with the stock movement.
- **Offline scope:** SQLite keeps the project portable and explainable without requiring a server or network connection.

## Suggested presentation screenshots

1. Dashboard showing valuation, reorder counts, and recent activity.
2. Inventory table with category, quantity unit, status, and search/filter controls.
3. Stock transaction and purchase history tables with export options.
4. Supplier and category management screens.
5. Settings showing the theme and Admin backup controls.
6. First-run administrator setup or the sign-in dialog (use a demo account, never show a real password).
7. Cashier Point of Sale with a sample barcode scan, multi-item cart, payment method, and printed receipt preview.
8. Profit/loss report showing a selected branch and chosen inclusive date/time range.

## Related project direction

The Java version keeps the ideas most relevant to the original C++ project—stock by location, reorder alerts, barcode values, suppliers, stock and purchase history, and reports. Broader ERP features such as manufacturing, accounting, and cloud services are intentionally outside the coursework scope.
#   S m a r t S t o c k  
 