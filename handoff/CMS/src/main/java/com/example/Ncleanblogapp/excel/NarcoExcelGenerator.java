package com.example.Ncleanblogapp.excel;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.scheduling.annotation.Async;

import java.util.*;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import com.example.Ncleanblogapp.models.Subscriber;

import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.http.HttpServletResponse;

@Async
public class NarcoExcelGenerator {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private List<Subscriber> narcoEmailClients;
    private XSSFWorkbook workbook;
    private XSSFSheet sheet;

    public NarcoExcelGenerator(List<Subscriber> narcoEmailClients){
        this.narcoEmailClients = narcoEmailClients;
        workbook = new XSSFWorkbook();
    }

    public void writeHeader(){
        sheet = workbook.createSheet("Zainteresowani");
        Row row = sheet.createRow(0);
        CellStyle style = workbook.createCellStyle();
        XSSFFont font = workbook.createFont();
        font.setBold(true);
        font.setFontHeight(16);
        createCell(row,0,"ID",style);
        createCell(row,1,"Imię",style);
        createCell(row,2,"Numer Telefonu",style);
        createCell(row,3,"Adres Email",style);
        createCell(row,4,"Data zgody",style);

    }

    public void createCell(Row row, int columnCount, Object valueOfCell, CellStyle style){
        Cell cell = row.createCell(columnCount);
        if(valueOfCell instanceof Integer){
            cell.setCellValue((Integer) valueOfCell);
        } else if (valueOfCell instanceof Long){
            cell.setCellValue((Long) valueOfCell);
        } else if (valueOfCell instanceof String){
            cell.setCellValue((String) valueOfCell);
        }
        cell.setCellStyle(style);
    }
    

    private void write() {
        int rowCount = 1;
        CellStyle style = workbook.createCellStyle();
        XSSFFont font = workbook.createFont();
        font.setFontHeight(14);
        style.setFont(font);
        for(Subscriber narcoClient : narcoEmailClients){
            Row row = sheet.createRow(rowCount++);
            int columnCount = 0;
            createCell(row, columnCount++, narcoClient.id(), style);
            createCell(row, columnCount++, narcoClient.name(), style);
            createCell(row, columnCount++, narcoClient.telephone(), style);
            createCell(row, columnCount++, narcoClient.email(), style);
            createCell(row, columnCount++, !narcoClient.approved() ? "brak" : narcoClient.since() == null ? "" : narcoClient.since().format(DAY), style);
        }
    }


    public void generateExcelFile(HttpServletResponse response) throws IOException{
        writeHeader();
        write();
        for (int column = 0; column < 5; column++) sheet.autoSizeColumn(column);
        ServletOutputStream outputStream = response.getOutputStream();
        workbook.write(outputStream);
        workbook.close();
        outputStream.close();
    }
}
