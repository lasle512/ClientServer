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
        };
    }
}
