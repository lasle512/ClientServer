package ru.university.clothes.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import ru.university.clothes.model.StockReport.Status;
import ru.university.clothes.model.StockReportType;

public record ReportData(String reportId, Status status, StockReportType type, LocalDate periodFrom,
                         LocalDate periodTo, LocalDateTime generatedAt, int total, List<StockReportRow> products) {}
