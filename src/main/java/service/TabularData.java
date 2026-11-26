package service;

import java.util.ArrayList;
import java.util.List;

/** A simple table snapshot that can be exported without coupling services to Swing. */
public record TabularData(String title, List<String> headers, List<List<Object>> rows) {
    public TabularData {
        headers = List.copyOf(headers);
        List<List<Object>> copiedRows = new ArrayList<>();
        for (List<Object> row : rows) {
            copiedRows.add(List.copyOf(row));
        }
        rows = List.copyOf(copiedRows);
    }
}
