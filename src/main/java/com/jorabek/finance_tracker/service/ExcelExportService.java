package com.jorabek.finance_tracker.service;

import com.jorabek.finance_tracker.entity.Transaction;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Service
public class ExcelExportService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    public byte[] generateTransactionsXlsx(List<Transaction> transactions, String sheetTitle) throws IOException {
        String safeTitle = (sheetTitle != null && !sheetTitle.isBlank())
                ? sheetTitle.replaceAll("[\\\\/?*\\[\\]:]", "").substring(0, Math.min(sheetTitle.length(), 30))
                : "Tranzaksiyalar";

        StringBuilder sheetRows = new StringBuilder();
        // Header row (style s="1" bold header)
        String[] headers = {"№", "Sana", "Turi", "Kategoriya", "Tavsif", "Summa (so'm)"};
        sheetRows.append("<row r=\"1\">");
        for (int c = 0; c < headers.length; c++) {
            String ref = colLetter(c) + "1";
            sheetRows.append("<c r=\"").append(ref).append("\" t=\"inlineStr\" s=\"1\"><is><t>")
                    .append(xmlEscape(headers[c])).append("</t></is></c>");
        }
        sheetRows.append("</row>");

        double totalIncome = 0.0;
        double totalExpense = 0.0;
        int rowNum = 2;
        for (int i = 0; i < transactions.size(); i++) {
            Transaction t = transactions.get(i);
            boolean isIncome = "Income".equalsIgnoreCase(t.getType());
            double amt = t.getAmount() != null ? t.getAmount() : 0.0;
            if (isIncome) totalIncome += amt; else totalExpense += amt;

            sheetRows.append("<row r=\"").append(rowNum).append("\">");
            appendNumCell(sheetRows, "A" + rowNum, i + 1, 0);
            appendStrCell(sheetRows, "B" + rowNum, t.getDate() != null ? t.getDate().format(DATE_FMT) : "", 0);
            appendStrCell(sheetRows, "C" + rowNum, isIncome ? "Daromad" : "Xarajat", 0);
            appendStrCell(sheetRows, "D" + rowNum, t.getCategory() != null ? t.getCategory() : "", 0);
            appendStrCell(sheetRows, "E" + rowNum, t.getDescription() != null ? t.getDescription() : "", 0);
            appendNumCell(sheetRows, "F" + rowNum, isIncome ? amt : -amt, 2);
            sheetRows.append("</row>");
            rowNum++;
        }

        // Summary rows
        rowNum++;
        sheetRows.append("<row r=\"").append(rowNum).append("\">");
        appendStrCell(sheetRows, "E" + rowNum, "Jami daromad:", 1);
        appendNumCell(sheetRows, "F" + rowNum, totalIncome, 2);
        sheetRows.append("</row>");
        rowNum++;
        sheetRows.append("<row r=\"").append(rowNum).append("\">");
        appendStrCell(sheetRows, "E" + rowNum, "Jami xarajat:", 1);
        appendNumCell(sheetRows, "F" + rowNum, totalExpense, 2);
        sheetRows.append("</row>");
        rowNum++;
        sheetRows.append("<row r=\"").append(rowNum).append("\">");
        appendStrCell(sheetRows, "E" + rowNum, "Sof balans:", 1);
        appendNumCell(sheetRows, "F" + rowNum, totalIncome - totalExpense, 2);
        sheetRows.append("</row>");

        String sheetXml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                + "<cols>"
                + "<col min=\"1\" max=\"1\" width=\"6\" customWidth=\"1\"/>"
                + "<col min=\"2\" max=\"2\" width=\"14\" customWidth=\"1\"/>"
                + "<col min=\"3\" max=\"3\" width=\"13\" customWidth=\"1\"/>"
                + "<col min=\"4\" max=\"4\" width=\"22\" customWidth=\"1\"/>"
                + "<col min=\"5\" max=\"5\" width=\"34\" customWidth=\"1\"/>"
                + "<col min=\"6\" max=\"6\" width=\"18\" customWidth=\"1\"/>"
                + "</cols>"
                + "<sheetData>" + sheetRows + "</sheetData></worksheet>";

        String stylesXml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                + "<fonts count=\"2\">"
                + "<font><sz val=\"11\"/><name val=\"Calibri\"/></font>"
                + "<font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font>"
                + "</fonts>"
                + "<fills count=\"3\">"
                + "<fill><patternFill patternType=\"none\"/></fill>"
                + "<fill><patternFill patternType=\"gray125\"/></fill>"
                + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF0F172A\"/></patternFill></fill>"
                + "</fills>"
                + "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>"
                + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
                + "<cellXfs count=\"3\">"
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
                + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\"/>"
                + "<xf numFmtId=\"3\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/>"
                + "</cellXfs></styleSheet>";

        String workbookXml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
                + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                + "<sheets><sheet name=\"" + xmlEscape(safeTitle) + "\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>";

        String wbRels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
                + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>"
                + "</Relationships>";

        String rootRels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                + "</Relationships>";

        String contentTypes = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                + "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>"
                + "</Types>";

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            writeEntry(zos, "[Content_Types].xml", contentTypes);
            writeEntry(zos, "_rels/.rels", rootRels);
            writeEntry(zos, "xl/workbook.xml", workbookXml);
            writeEntry(zos, "xl/_rels/workbook.xml.rels", wbRels);
            writeEntry(zos, "xl/styles.xml", stylesXml);
            writeEntry(zos, "xl/worksheets/sheet1.xml", sheetXml);
        }
        return baos.toByteArray();
    }

    private void writeEntry(ZipOutputStream zos, String name, String content) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private void appendStrCell(StringBuilder sb, String ref, String val, int style) {
        sb.append("<c r=\"").append(ref).append("\" t=\"inlineStr\"");
        if (style > 0) sb.append(" s=\"").append(style).append("\"");
        sb.append("><is><t>").append(xmlEscape(val)).append("</t></is></c>");
    }

    private void appendNumCell(StringBuilder sb, String ref, double val, int style) {
        sb.append("<c r=\"").append(ref).append("\"");
        if (style > 0) sb.append(" s=\"").append(style).append("\"");
        sb.append("><v>").append(val).append("</v></c>");
    }

    private String colLetter(int idx) {
        return String.valueOf((char) ('A' + idx));
    }

    private String xmlEscape(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
