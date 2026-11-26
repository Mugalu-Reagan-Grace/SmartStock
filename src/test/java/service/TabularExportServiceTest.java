package service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipFile;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;

class TabularExportServiceTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void createsExcelPdfAndWordExports() throws Exception {
        TabularData data = new TabularData("Stock transactions",
                List.of("Product", "Quantity", "Location"),
                List.of(List.of("Blue pen", 12, "Main store")));
        TabularExportService exporter = new TabularExportService();

        Path excel = temporaryDirectory.resolve("transactions.xlsx");
        Path pdf = temporaryDirectory.resolve("transactions.pdf");
        Path word = temporaryDirectory.resolve("transactions.docx");
        exporter.export(data, excel, ExportFormat.EXCEL);
        exporter.export(data, pdf, ExportFormat.PDF);
        exporter.export(data, word, ExportFormat.WORD);

        try (XSSFWorkbook workbook = new XSSFWorkbook(Files.newInputStream(excel))) {
            assertEquals("Blue pen", workbook.getSheetAt(0).getRow(1).getCell(0).getStringCellValue());
            assertEquals(12, workbook.getSheetAt(0).getRow(1).getCell(1).getNumericCellValue());
        }
        try (var document = Loader.loadPDF(pdf.toFile())) {
            assertTrue(new PDFTextStripper().getText(document).contains("Blue pen"));
        }
        try (XWPFDocument document = new XWPFDocument(Files.newInputStream(word))) {
            assertTrue(document.getTables().get(0).getText().contains("Blue pen"));
        }
        try (ZipFile excelZip = new ZipFile(excel.toFile());
                ZipFile wordZip = new ZipFile(word.toFile())) {
            assertTrue(excelZip.getEntry("xl/workbook.xml") != null);
            assertTrue(wordZip.getEntry("word/document.xml") != null);
        }
    }

    @Test
    void rejectsTableWithoutColumns() {
        TabularData data = new TabularData("Empty", List.of(), List.of());

        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new TabularExportService().export(
                        data, temporaryDirectory.resolve("empty.xlsx"), ExportFormat.EXCEL));
        assertEquals(false, Files.exists(temporaryDirectory.resolve("empty.xlsx")));
    }
}
