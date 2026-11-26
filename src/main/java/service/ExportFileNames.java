package service;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Pattern;

/** Builds export names with a visible, filesystem-safe local date and time. */
public final class ExportFileNames {
    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS");
    private static final Pattern TRAILING_TIMESTAMP =
            Pattern.compile("_\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}-\\d{3}$");

    private ExportFileNames() {
    }

    public static String timestampedName(String baseName, String extension, LocalDateTime time) {
        String cleanExtension = extension.startsWith(".") ? extension : "." + extension;
        String cleanBase = stripExtension(baseName, cleanExtension);
        cleanBase = TRAILING_TIMESTAMP.matcher(cleanBase).replaceFirst("");
        return cleanBase + "_" + TIMESTAMP.format(time) + cleanExtension;
    }

    public static Path timestampedPath(Path selectedFile, String extension, LocalDateTime time) {
        Path fileName = selectedFile.getFileName();
        if (fileName == null) {
            throw new IllegalArgumentException("Select a file name for the export.");
        }
        String name = timestampedName(fileName.toString(), extension, time);
        return selectedFile.resolveSibling(name);
    }

    private static String stripExtension(String name, String extension) {
        return name.toLowerCase(Locale.ROOT).endsWith(extension.toLowerCase(Locale.ROOT))
                ? name.substring(0, name.length() - extension.length()) : name;
    }
}
