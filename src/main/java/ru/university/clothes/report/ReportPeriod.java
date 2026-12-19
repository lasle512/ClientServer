package ru.university.clothes.report;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;

import ru.university.clothes.model.StockReportType;

public record ReportPeriod(LocalDate from, LocalDate to, LocalDateTime cutoff) {

    public static ReportPeriod forType(StockReportType type, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        return switch (type) {
            case STOCK_LEVELS -> new ReportPeriod(today, today, now);
            case STOCK_MOVEMENT -> {
                LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                yield new ReportPeriod(monday.minusWeeks(1), monday.minusDays(1), monday.atStartOfDay());
            }
            case NO_ISSUES -> new ReportPeriod(today.minusDays(30), today.minusDays(1), today.atStartOfDay());
            // последние 30 дней, включая сегодняшний
            case TOP_PRODUCTS -> new ReportPeriod(today.minusDays(29), today, today.plusDays(1).atStartOfDay());
        };
    }

    // TOP_PRODUCTS
    public static ReportPeriod forType(StockReportType type, LocalDateTime now, LocalDate from, LocalDate to) {
        if (type != StockReportType.TOP_PRODUCTS || (from == null && to == null)) {
            return forType(type, now);
        }
        LocalDate end = to != null ? to : now.toLocalDate();
        LocalDate start = from != null ? from : end.minusDays(29);
        return new ReportPeriod(start, end, end.plusDays(1).atStartOfDay());
    }
}
