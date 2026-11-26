package service;

/** Document formats available for exporting a history table. */
public enum ExportFormat {
    EXCEL("Excel workbook", ".xlsx"),
    PDF("PDF document", ".pdf"),
    WORD("Word document", ".docx");

    private final String displayName;
    private final String fileExtension;

    ExportFormat(String displayName, String fileExtension) {
        this.displayName = displayName;
        this.fileExtension = fileExtension;
    }

    public String displayName() {
        return displayName;
    }

    public String fileExtension() {
        return fileExtension;
    }
}
