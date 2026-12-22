package com.example.Ncleanblogapp.excel;

import java.util.*;
import java.io.IOException;
import com.example.Ncleanblogapp.models.EmailClients;

import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.scheduling.annotation.Async;

@Async
public class ExcelGenerator {
    
    private List<EmailClients> emailClients;
    private XSSFWorkbook workbook;
    private XSSFSheet sheet;

    public ExcelGenerator(List<EmailClients> emailClients){
        this.emailClients = emailClients;
        workbook = new XSSFWorkbook();
    }

    private void writeHeader(){
        sheet = workbook.createSheet("Klienci");
        Row row = sheet.createRow(0);
        CellStyle style = workbook.createCellStyle();
        XSSFFont font = workbook.createFont();
        font.setBold(true);
        font.setFontHeight(16);
        style.setFont(font);
        createCell(row,0,"ID",style);
        createCell(row,1,"Imię",style);
        createCell(row,2,"Numer telefonu",style);
        createCell(row,3,"Adres email",style);
    }

    private void createCell(Row row,int columnCount, Object valueOfCell,CellStyle style){
        sheet.autoSizeColumn(columnCount);
        Cell cell = row.createCell(columnCount);
        if(valueOfCell instanceof Integer){
            cell.setCellValue((Integer) valueOfCell);
        } else if (valueOfCell instanceof Long){
            cell.setCellValue((Long) valueOfCell);
        } else if (valueOfCell instanceof String){
            cell.setCellValue((String) valueOfCell);
        } else {
            cell.setCellValue((Boolean) valueOfCell);
        }
        cell.setCellStyle(style);
    }

    private void write(){
        int rowCount = 1;
        CellStyle style = workbook.createCellStyle();
        XSSFFont font = workbook.createFont();
        font.setFontHeight(14);
        style.setFont(font);
        for(EmailClients client: emailClients) {
            Row row = sheet.createRow(rowCount++);
            int columnCount = 0;
            createCell(row, columnCount++, client.getId(), style);
            createCell(row, columnCount++, client.getName(), style);
            createCell(row, columnCount++, client.getTelephone(), style);
            createCell(row, columnCount++, client.getEmail(), style);
        }
    }

    public void generateExcelFile(HttpServletResponse response) throws IOException {
        writeHeader();
        write();
        ServletOutputStream outputStream = response.getOutputStream();
        workbook.write(outputStream);
        workbook.close();
        outputStream.close();
    }
}
