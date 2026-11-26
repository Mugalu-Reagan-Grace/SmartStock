package service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import repository.SqliteProductRepository;

/** Copies and validates the local SQLite database for backup and restore. */
public class BackupService {
    private static final byte[] SQLITE_HEADER = "SQLite format 3\0".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    private final SqliteProductRepository repository;

    public BackupService(SqliteProductRepository repository) {
        this.repository = repository;
    }

    public void createBackup(Path destination) {
        Path target = destination.toAbsolutePath();
        try {
            if (target.equals(repository.databaseFile())) {
                throw new ValidationException("Choose a different file for the backup.");
            }
            Files.createDirectories(target.getParent());
            Files.copy(repository.databaseFile(), target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("Could not create database backup.", e);
        }
    }

    public void restoreBackup(Path source) {
        Path backup = source.toAbsolutePath();
        Path database = repository.databaseFile();
        if (!isSqliteDatabase(backup)) {
            throw new ValidationException("The selected file is not a valid SmartStock SQLite backup.");
        }
        try {
            Path temporary = Files.createTempFile(database.getParent(), "smartstock-restore-", ".db");
            try {
                Files.copy(backup, temporary, StandardCopyOption.REPLACE_EXISTING);
                Files.move(temporary, database, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(temporary, database, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not restore the selected database backup.", e);
        }
        repository.ensureCurrentSchema();
    }

    private static boolean isSqliteDatabase(Path path) {
        if (!Files.isRegularFile(path)) return false;
        try (var input = Files.newInputStream(path)) {
            byte[] header = input.readNBytes(SQLITE_HEADER.length);
            if (!java.util.Arrays.equals(header, SQLITE_HEADER)) return false;
        } catch (IOException e) {
            throw new IllegalStateException("Could not read the selected backup file.", e);
        }
        try (var connection = java.sql.DriverManager.getConnection("jdbc:sqlite:" + path);
                var check = connection.createStatement();
                var result = check.executeQuery("PRAGMA quick_check")) {
            if (!result.next() || !"ok".equalsIgnoreCase(result.getString(1))) return false;
            try (var tables = check.executeQuery("""
                    SELECT COUNT(*) FROM sqlite_master
                    WHERE type='table' AND name IN ('products','app_metadata')
                    """)) {
                return tables.next() && tables.getInt(1) == 2;
            }
        } catch (java.sql.SQLException e) {
            throw new IllegalStateException("Could not validate the selected backup database.", e);
        }
    }
}
