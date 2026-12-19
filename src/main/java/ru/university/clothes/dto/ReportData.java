package ru.university.clothes.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import ru.university.clothes.model.StockReport.Status;
import ru.university.clothes.model.StockReportType;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ReportData(String reportId, Status status, StockReportType type, LocalDate periodFrom,
                         LocalDate periodTo, LocalDateTime generatedAt, int total,
                         List<StockReportRow> products, List<TopProductRow> topProducts) {}                        
