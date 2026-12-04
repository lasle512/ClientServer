package ru.university.clothes.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import ru.university.clothes.model.StockReport.Status;
import ru.university.clothes.model.StockReportType;

public record ReportSummary(String reportId, Status status, StockReportType type, LocalDate periodFrom,
                            LocalDate periodTo, LocalDateTime generatedAt) {}
