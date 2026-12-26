package com.example.Ncleanblogapp.excel;

import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import com.example.Ncleanblogapp.models.EmailClients;
import com.example.Ncleanblogapp.models.Subscriber;

import jakarta.servlet.http.HttpServletResponse;

/** Lista do pobrania z panelu jako arkusz: nagłówki i wiersze. */
public record ExcelSheet(String name, List<String> headers, List<List<Object>> rows) {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    public static ExcelSheet clients(List<EmailClients> clients) {
        return new ExcelSheet("Klienci", List.of("ID", "Imię", "Numer telefonu", "Adres email"), clients.stream()
            .map(client -> row(client.getId(), client.getName(), client.getTelephone(), client.getEmail())).toList());
    }

    public static ExcelSheet subscribers(List<Subscriber> people) {
        return new ExcelSheet("Zainteresowani", List.of("ID", "Imię", "Numer Telefonu", "Adres Email", "Data zgody"), people.stream()
            .map(one -> row(one.id(), one.name(), one.telephone(), one.email(), consent(one))).toList());
    }

    private static String consent(Subscriber one) {
        if (!one.approved()) return "brak";
        return one.since() == null ? "" : one.since().format(DAY);
    }

    /** Puste pole w bazie zostaje pustą komórką. */
    private static List<Object> row(Object... cells) {
        return java.util.Arrays.asList(cells);
    }

    public void write(HttpServletResponse response) throws IOException {
        try (var workbook = new XSSFWorkbook(); var out = response.getOutputStream()) {
            var sheet = workbook.createSheet(name);
            fill(sheet, 0, headers, style(workbook, 16, true));
            var plain = style(workbook, 14, false);
            for (int i = 0; i < rows.size(); i++) fill(sheet, i + 1, rows.get(i), plain);
            for (int column = 0; column < headers.size(); column++) sheet.autoSizeColumn(column);
            workbook.write(out);
        }
    }

    private static CellStyle style(XSSFWorkbook workbook, int size, boolean bold) {
        var font = workbook.createFont();
        font.setFontHeight(size);
        font.setBold(bold);
        var style = workbook.createCellStyle();
        style.setFont(font);
        return style;
    }

    private static void fill(XSSFSheet sheet, int number, List<?> cells, CellStyle style) {
        var row = sheet.createRow(number);
        for (int column = 0; column < cells.size(); column++) {
            var cell = row.createCell(column);
            if (cells.get(column) instanceof Long id) cell.setCellValue(id);
            else if (cells.get(column) instanceof String text) cell.setCellValue(text);
            cell.setCellStyle(style);
        }
    }
}
