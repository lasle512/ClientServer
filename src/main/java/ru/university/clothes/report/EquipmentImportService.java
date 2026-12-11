package ru.university.clothes.report;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.university.clothes.dto.CsvImportResult;
import ru.university.clothes.dto.CsvImportRowError;
import ru.university.clothes.exception.InvalidFileException;

@Slf4j
@Service
@RequiredArgsConstructor
public class EquipmentImportService {
    private final EquipmentRowImporter importer;

    public CsvImportResult importCsv(InputStream inputStream) {
        List<CsvImportRowError> errors = new ArrayList<>();
        int total = 0;
        int imported = 0;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (lineNumber == 1) {
                    if (line.startsWith("\uFEFF")) {
                        line = line.substring(1);
                    }
                    if (line.toLowerCase(Locale.ROOT).startsWith("title,")) {
                        continue;
                    }
                }
                if (line.isBlank()) {
                    continue;
                }
                total++;
                try {
                    String[] parts = line.split(",", -1);
                    if (parts.length != 6) {
                        throw new InvalidFileException("Ожидалось 6 колонок каталога");
                    }
                    if (parts[0].isBlank() || parts[1].isBlank() || parts[2].isBlank() || parts[3].isBlank()) {
                        throw new InvalidFileException("Заполните товар, категорию, поставщика и контакт");
                    }
                    BigDecimal purchasePrice = new BigDecimal(parts[4].trim());
                    int minStockQuantity = Integer.parseInt(parts[5].trim());
                    if (purchasePrice.signum() < 0 || purchasePrice.scale() > 2
                            || purchasePrice.precision() - purchasePrice.scale() > 17 || minStockQuantity < 0) {
                        throw new InvalidFileException("Некорректная закупочная цена или минимальный остаток");
                    }
                    importer.importRow(parts[0].trim(), parts[1].trim(), parts[2].trim(), parts[3].trim(),
                            purchasePrice, minStockQuantity);
                    imported++;
                } catch (Exception rowException) {
                    errors.add(new CsvImportRowError(lineNumber, line, rowException.getMessage()));
                }
            }
        } catch (IOException e) {
            log.warn("Catalog CSV import interrupted: rowsProcessed={} imported={} failed={} errorType={}",
                    total, imported, errors.size(), e.getClass().getSimpleName());
            throw new InvalidFileException("Не удалось прочитать CSV-файл: " + e.getMessage());
        }
        log.info("Catalog CSV import finished: total={} imported={} failed={}", total, imported, errors.size());
        return new CsvImportResult(total, imported, total - imported, errors);
    }
}
