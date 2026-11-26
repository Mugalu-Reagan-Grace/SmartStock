package service;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/** Creates Excel, PDF, and Word files from history table snapshots. */
public class TabularExportService {
    private static final DateTimeFormatter GENERATED_AT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final float PDF_MARGIN = 32;
    private static final float PDF_ROW_HEIGHT = 22;

    public void export(TabularData data, Path destination, ExportFormat format) {
        if (data.headers().isEmpty()) {
            throw new IllegalArgumentException("The table has no columns to export.");
        }
        try {
            Path absolute = destination.toAbsolutePath();
            Files.createDirectories(absolute.getParent());
            switch (format) {
                case EXCEL -> writeExcel(data, absolute);
                case PDF -> writePdf(data, absolute);
                case WORD -> writeWord(data, absolute);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not export " + format.displayName() + ".", e);
        }
    }

    private static void writeExcel(TabularData data, Path destination) throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            var sheet = workbook.createSheet(sheetName(data.title()));
            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            var headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);

            Row header = sheet.createRow(0);
            for (int column = 0; column < data.headers().size(); column++) {
                Cell cell = header.createCell(column);
                cell.setCellValue(data.headers().get(column));
                cell.setCellStyle(headerStyle);
            }
            for (int rowIndex = 0; rowIndex < data.rows().size(); rowIndex++) {
                Row row = sheet.createRow(rowIndex + 1);
                List<Object> values = data.rows().get(rowIndex);
                for (int column = 0; column < data.headers().size(); column++) {
                    Object value = column < values.size() ? values.get(column) : "";
                    Cell cell = row.createCell(column);
                    if (value instanceof Number number) {
                        cell.setCellValue(number.doubleValue());
                    } else {
                        cell.setCellValue(String.valueOf(value));
                    }
                }
            }
            sheet.createFreezePane(0, 1);
            if (!data.rows().isEmpty()) {
                sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(
                        0, data.rows().size(), 0, data.headers().size() - 1));
            }
            for (int column = 0; column < data.headers().size(); column++) {
                sheet.autoSizeColumn(column);
                sheet.setColumnWidth(column, Math.min(sheet.getColumnWidth(column), 14000));
            }
            try (OutputStream output = Files.newOutputStream(destination)) {
                workbook.write(output);
            }
        }
    }

    private static void writeWord(TabularData data, Path destination) throws IOException {
        try (XWPFDocument document = new XWPFDocument()) {
            XWPFParagraph title = document.createParagraph();
            title.setStyle("Title");
            XWPFRun titleRun = title.createRun();
            titleRun.setText(data.title());
            titleRun.setBold(true);
            titleRun.setFontSize(18);

            XWPFParagraph generated = document.createParagraph();
            XWPFRun generatedRun = generated.createRun();
            generatedRun.setText("Generated " + GENERATED_AT.format(LocalDateTime.now()));
            generatedRun.setFontSize(9);
            generatedRun.setColor("64748B");

            XWPFTable table = document.createTable(data.rows().size() + 1, data.headers().size());
            table.setWidth("100%");
            for (int column = 0; column < data.headers().size(); column++) {
                var cell = table.getRow(0).getCell(column);
                cell.setColor("183756");
                var run = cell.getParagraphs().get(0).createRun();
                run.setText(data.headers().get(column));
                run.setBold(true);
                run.setColor("FFFFFF");
            }
            for (int row = 0; row < data.rows().size(); row++) {
                List<Object> values = data.rows().get(row);
                for (int column = 0; column < data.headers().size(); column++) {
                    Object value = column < values.size() ? values.get(column) : "";
                    table.getRow(row + 1).getCell(column).setText(String.valueOf(value));
                }
            }
            try (OutputStream output = Files.newOutputStream(destination)) {
                document.write(output);
            }
        }
    }

    private static void writePdf(TabularData data, Path destination) throws IOException {
        try (PDDocument document = new PDDocument()) {
            PDRectangle pageSize = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
            PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            int rowIndex = 0;
            int pageNumber = 0;
            do {
                PDPage page = new PDPage(pageSize);
                document.addPage(page);
                pageNumber++;
                float tableWidth = pageSize.getWidth() - 2 * PDF_MARGIN;
                float columnWidth = tableWidth / data.headers().size();
                float y = pageSize.getHeight() - PDF_MARGIN;
                try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                    drawText(stream, bold, 15, PDF_MARGIN, y, data.title());
                    y -= 18;
                    drawText(stream, regular, 8, PDF_MARGIN, y,
                            "Generated " + GENERATED_AT.format(LocalDateTime.now())
                            + "    Page " + pageNumber);
                    y -= 18;
                    y = drawPdfRow(stream, data.headers(), bold, 8, PDF_MARGIN, y,
                            columnWidth, tableWidth, new float[] {0.88f, 0.92f, 0.97f});
                    while (rowIndex < data.rows().size() && y > PDF_MARGIN + PDF_ROW_HEIGHT) {
                        List<Object> values = data.rows().get(rowIndex++);
                        List<String> cells = new java.util.ArrayList<>();
                        for (int column = 0; column < data.headers().size(); column++) {
                            cells.add(column < values.size() ? String.valueOf(values.get(column)) : "");
                        }
                        y = drawPdfRow(stream, cells, regular, 7.5f, PDF_MARGIN, y,
                                columnWidth, tableWidth, rowIndex % 2 == 0
                                        ? new float[] {0.96f, 0.97f, 0.98f}
                                        : new float[] {1f, 1f, 1f});
                    }
                }
            } while (rowIndex < data.rows().size());
            document.save(destination.toFile());
        }
    }

    private static float drawPdfRow(PDPageContentStream stream, List<String> values,
            PDType1Font font, float fontSize, float x, float y, float columnWidth,
            float tableWidth, float[] fill) throws IOException {
        float bottom = y - PDF_ROW_HEIGHT;
        stream.setNonStrokingColor(fill[0], fill[1], fill[2]);
        stream.addRect(x, bottom, tableWidth, PDF_ROW_HEIGHT);
        stream.fill();
        stream.setStrokingColor(0.82f, 0.85f, 0.89f);
        stream.addRect(x, bottom, tableWidth, PDF_ROW_HEIGHT);
        stream.stroke();

        for (int column = 0; column < values.size(); column++) {
            float cellX = x + column * columnWidth;
            if (column > 0) {
                stream.moveTo(cellX, bottom);
                stream.lineTo(cellX, y);
                stream.stroke();
            }
            String text = fitText(values.get(column), font, fontSize, columnWidth - 8);
            drawText(stream, font, fontSize, cellX + 4, bottom + 7, text);
        }
        return bottom;
    }

    private static void drawText(PDPageContentStream stream, PDType1Font font,
            float fontSize, float x, float y, String value) throws IOException {
        stream.beginText();
        stream.setFont(font, fontSize);
        stream.newLineAtOffset(x, y);
        stream.showText(pdfSafeText(value));
        stream.endText();
    }

    private static String fitText(String value, PDType1Font font,
            float fontSize, float maxWidth) throws IOException {
        String text = pdfSafeText(value);
        while (!text.isEmpty() && font.getStringWidth(text) * fontSize / 1000 > maxWidth) {
            text = text.substring(0, text.length() - 1);
        }
        if (!text.equals(pdfSafeText(value)) && text.length() > 2) {
            return text.substring(0, text.length() - 2) + "..";
        }
        return text;
    }

    private static String pdfSafeText(String value) {
        StringBuilder safe = new StringBuilder();
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            safe.append(character >= 32 && character <= 255 ? character : '?');
        }
        return safe.toString();
    }

    private static String sheetName(String title) {
        String name = title.replaceAll("[\\\\/*?:\\[\\]]", " ").trim();
        return name.isEmpty() ? "History" : name.substring(0, Math.min(31, name.length()));
    }
}
