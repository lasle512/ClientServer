package ru.university.clothes.report;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

import ru.university.clothes.dto.ReportData;
import ru.university.clothes.model.StockReportType;

public final class StockReportWorkbook {
    private static final String SHEET_NAMESPACE = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";

    private StockReportWorkbook() {}

    public static byte[] write(ReportData report) {
        var buffer = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(buffer)) {
            entry(zip, "[Content_Types].xml", """
                    <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                      <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                      <Default Extension="xml" ContentType="application/xml"/>
                      <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                      <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                    </Types>
                    """);
            entry(zip, "_rels/.rels", """
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                    </Relationships>
                    """);
            entry(zip, "xl/workbook.xml", """
                    <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                              xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                      <sheets><sheet name="Склад" sheetId="1" r:id="rId1"/></sheets>
                    </workbook>
                    """);
            entry(zip, "xl/_rels/workbook.xml.rels", """
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                    </Relationships>
                    """);
            zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
            XMLStreamWriter sheet = XMLOutputFactory.newFactory().createXMLStreamWriter(zip, "UTF-8");
            sheet.writeStartDocument("UTF-8", "1.0");
            sheet.writeStartElement("worksheet");
            sheet.writeDefaultNamespace(SHEET_NAMESPACE);
            sheet.writeStartElement("sheetData");
            row(sheet, report.type().name(), "С", report.periodFrom().toString(), "По", report.periodTo().toString());
            if (report.type() == StockReportType.TOP_PRODUCTS) {
                row(sheet, "Место", "ID", "Товар", "Категория", "Продано, шт.", "Выручка");
                int place = 1;
                for (var item : report.topProducts()) {
                    row(sheet, place++, item.productId(), item.title(), item.category(),
                            item.unitsSold(), item.revenue());
                }
            } else {
                row(sheet, "ID", "Товар", "Категория", "Начальный остаток", "Поступило", "Выдано",
                        "Конечный остаток", "Порог", "Статус");
                for (var item : report.products()) {
                    row(sheet, item.productId(), item.title(), item.category(), item.openingStock(), item.received(),
                            item.issued(), item.stockQuantity(), item.minStockQuantity(), item.stockStatus().name());
                }
            }
            sheet.writeEndElement();
            sheet.writeEndElement();
            sheet.writeEndDocument();
            sheet.flush();
            zip.closeEntry();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (XMLStreamException e) {
            throw new IllegalStateException("Could not write stock report worksheet", e);
        }
        return buffer.toByteArray();
    }

    private static void entry(ZipOutputStream zip, String path, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static void row(XMLStreamWriter sheet, Object... values) throws XMLStreamException {
        sheet.writeStartElement("row");
        for (Object value : values) {
            sheet.writeStartElement("c");
            if (value instanceof Number) {
                text(sheet, "v", value.toString());
            } else {
                sheet.writeAttribute("t", "inlineStr");
                sheet.writeStartElement("is");
                text(sheet, "t", value.toString().replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", ""));
                sheet.writeEndElement();
            }
            sheet.writeEndElement();
        }
        sheet.writeEndElement();
    }

    private static void text(XMLStreamWriter sheet, String name, String content) throws XMLStreamException {
        sheet.writeStartElement(name);
        sheet.writeCharacters(content);
        sheet.writeEndElement();
    }
}
