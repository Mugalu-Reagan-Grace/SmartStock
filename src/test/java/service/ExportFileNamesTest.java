package service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class ExportFileNamesTest {
    @Test
    void alwaysIncludesDateAndTimeEvenWhenUserRenamesSuggestedFile() {
        LocalDateTime time = LocalDateTime.of(2026, 11, 24, 21, 20, 16, 123_000_000);

        assertEquals("inventory_2026-11-24_21-20-16-123.xlsx",
                ExportFileNames.timestampedPath(
                        Path.of("C:\\exports\\inventory.xlsx"), ".xlsx", time)
                        .getFileName().toString());
    }

    @Test
    void doesNotDuplicateTimestampAlreadyInSuggestedName() {
        LocalDateTime time = LocalDateTime.of(2026, 11, 24, 21, 20, 16, 123_000_000);

        assertEquals("report_summary_2026-11-24_21-20-16-123.csv",
                ExportFileNames.timestampedPath(
                        Path.of("report_summary_2026-11-24_21-20-16-123.csv"), ".csv", time)
                        .getFileName().toString());
    }
}
