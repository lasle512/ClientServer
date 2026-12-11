package ru.university.clothes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ru.university.clothes.dto.CsvImportResult;
import ru.university.clothes.dto.CsvImportRowError;
import ru.university.clothes.exception.InvalidFileException;
import ru.university.clothes.report.EquipmentImportService;
import ru.university.clothes.report.EquipmentRowImporter;

@ExtendWith(MockitoExtension.class)
class EquipmentImportServiceTest {
    private static final String HEADER = "title,categoryName,supplierName,contactInfo,purchasePrice,minStockQuantity";

    @Mock
    private EquipmentRowImporter importer;

    @InjectMocks
    private EquipmentImportService service;

    private static InputStream csv(String... lines) {
        return new ByteArrayInputStream(String.join("\n", lines).getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void importsValidRowsSkippingHeaderAndTrimmingValues() {
        CsvImportResult result = service.importCsv(csv(
                HEADER,
                "Coat,Coats,Acme,acme@x.com,120.50,3",
                " Boots , Footwear , Acme , acme@x.com , 80 , 1 "));

        assertThat(result).isEqualTo(new CsvImportResult(2, 2, 0, java.util.List.of()));
        InOrder order = inOrder(importer);
        order.verify(importer).importRow("Coat", "Coats", "Acme", "acme@x.com", new BigDecimal("120.50"), 3);
        order.verify(importer).importRow("Boots", "Footwear", "Acme", "acme@x.com", new BigDecimal("80"), 1);
        verifyNoMoreInteractions(importer);
    }

    @Test
    void skipsHeaderWithByteOrderMarkRegardlessOfCase() {
        CsvImportResult result = service.importCsv(csv(
                "\uFEFFTitle,categoryName,supplierName,contactInfo,purchasePrice,minStockQuantity",
                "Coat,Coats,Acme,acme@x.com,120.50,3"));

        assertThat(result.totalRows()).isEqualTo(1);
        verify(importer).importRow("Coat", "Coats", "Acme", "acme@x.com", new BigDecimal("120.50"), 3);
    }

    @Test
    void treatsFirstLineAsDataWhenThereIsNoHeader() {
        CsvImportResult result = service.importCsv(csv("Coat,Coats,Acme,acme@x.com,120.50,3"));

        assertThat(result).isEqualTo(new CsvImportResult(1, 1, 0, java.util.List.of()));
        verify(importer).importRow("Coat", "Coats", "Acme", "acme@x.com", new BigDecimal("120.50"), 3);
    }

    @Test
    void readsWindowsLineEndingsAndCyrillicText() {
        var input = new ByteArrayInputStream((HEADER + "\r\nПальто,Верхняя одежда,Поставщик,контакт,100,2\r\n")
                .getBytes(StandardCharsets.UTF_8));

        CsvImportResult result = service.importCsv(input);

        assertThat(result.imported()).isEqualTo(1);
        verify(importer).importRow("Пальто", "Верхняя одежда", "Поставщик", "контакт", new BigDecimal("100"), 2);
    }

    @Test
    void emptyFileProducesEmptyResult() {
        assertThat(service.importCsv(csv())).isEqualTo(new CsvImportResult(0, 0, 0, java.util.List.of()));
        verifyNoInteractions(importer);
    }

    @Test
    void headerOnlyFileProducesEmptyResult() {
        assertThat(service.importCsv(csv(HEADER))).isEqualTo(new CsvImportResult(0, 0, 0, java.util.List.of()));
        verifyNoInteractions(importer);
    }

    @Test
    void blankLinesAreIgnoredButStillCountedInLineNumbers() {
        CsvImportResult result = service.importCsv(csv(
                HEADER,
                "",
                "Coat,Coats,Acme,acme@x.com,120.50,3",
                "   ",
                "broken"));

        assertThat(result.totalRows()).isEqualTo(2);
        assertThat(result.imported()).isEqualTo(1);
        assertThat(result.failed()).isEqualTo(1);
        assertThat(result.errors()).singleElement().satisfies(error -> {
            assertThat(error.lineNumber()).isEqualTo(5);
            assertThat(error.rawLine()).isEqualTo("broken");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Coat,Coats,Acme",
            "Coat,Coats,Acme,acme@x.com,120.50",
            "Coat,Coats,Acme,acme@x.com,120.50,3,extra"})
    void rejectsRowsWithWrongNumberOfColumns(String line) {
        CsvImportResult result = service.importCsv(csv(HEADER, line));

        assertThat(result.failed()).isEqualTo(1);
        assertThat(result.errors()).singleElement().satisfies(error -> {
            assertThat(error.lineNumber()).isEqualTo(2);
            assertThat(error.rawLine()).isEqualTo(line);
            assertThat(error.message()).contains("Ожидалось 6 колонок каталога");
        });
        verifyNoInteractions(importer);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            ",Coats,Acme,acme@x.com,10,1",
            "Coat,,Acme,acme@x.com,10,1",
            "Coat,Coats,,acme@x.com,10,1",
            "Coat,Coats,Acme,,10,1",
            "  ,Coats,Acme,acme@x.com,10,1"})
    void rejectsRowsWithBlankRequiredFields(String line) {
        CsvImportResult result = service.importCsv(csv(line));

        assertThat(result.failed()).isEqualTo(1);
        assertThat(result.errors()).singleElement()
                .satisfies(error -> assertThat(error.message()).contains("Заполните товар, категорию, поставщика и контакт"));
        verifyNoInteractions(importer);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Coat,Coats,Acme,c,abc,1",
            "Coat,Coats,Acme,c,,1",
            "Coat,Coats,Acme,c,10,x",
            "Coat,Coats,Acme,c,10,1.5",
            "Coat,Coats,Acme,c,-1,1",
            "Coat,Coats,Acme,c,10.999,1",
            "Coat,Coats,Acme,c,123456789012345678,1",
            "Coat,Coats,Acme,c,10,-1"})
    void rejectsInvalidPriceOrMinimumStock(String line) {
        CsvImportResult result = service.importCsv(csv(line));

        assertThat(result).extracting(CsvImportResult::totalRows, CsvImportResult::imported, CsvImportResult::failed)
                .containsExactly(1, 0, 1);
        assertThat(result.errors()).singleElement().extracting(CsvImportRowError::lineNumber).isEqualTo(1);
        verifyNoInteractions(importer);
    }

    @Test
    void acceptsBoundaryValuesOfPriceAndMinimumStock() {
        CsvImportResult result = service.importCsv(csv(
                "Max,Coats,Acme,c,99999999999999999.99,0",
                "Free,Coats,Acme,c,0,0"));

        assertThat(result.imported()).isEqualTo(2);
        verify(importer).importRow("Max", "Coats", "Acme", "c", new BigDecimal("99999999999999999.99"), 0);
        verify(importer).importRow("Free", "Coats", "Acme", "c", new BigDecimal("0"), 0);
    }

    @Test
    void failedRowFromImporterIsReportedAndImportContinues() {
        doAnswer(invocation -> {
    if ("Bad".equals(invocation.getArgument(0, String.class))) {
        throw new IllegalStateException("db down");
    }
    return null;
    }).when(importer).importRow(
            anyString(), anyString(), anyString(), anyString(),
            any(BigDecimal.class), anyInt());

        CsvImportResult result = service.importCsv(csv(
                "Good,Coats,Acme,c,10,1",
                "Bad,Coats,Acme,c,10,1",
                "Also good,Coats,Acme,c,20,2"));

        assertThat(result.totalRows()).isEqualTo(3);
        assertThat(result.imported()).isEqualTo(2);
        assertThat(result.failed()).isEqualTo(1);
        assertThat(result.errors()).containsExactly(new CsvImportRowError(2, "Bad,Coats,Acme,c,10,1", "db down"));
        verify(importer).importRow("Good", "Coats", "Acme", "c", new BigDecimal("10"), 1);
        verify(importer).importRow("Also good", "Coats", "Acme", "c", new BigDecimal("20"), 2);
    }

    @Test
    void unreadableStreamIsReportedAsInvalidFile() {
        InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("boom");
            }
        };

        assertThatThrownBy(() -> service.importCsv(broken))
                .isInstanceOf(InvalidFileException.class)
                .hasMessageContaining("boom");
        verifyNoInteractions(importer);
    }
}
