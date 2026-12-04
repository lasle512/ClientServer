package ru.university.clothes.scheduler;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import ru.university.clothes.dto.ReportRequestedEvent;
import ru.university.clothes.dto.ReportSummary;
import ru.university.clothes.model.StockReport.Status;
import ru.university.clothes.model.StockReportType;
import ru.university.clothes.report.ReportStore;

class ReportSchedulerTest {
    private final Clock clock = Clock.fixed(Instant.parse("2026-06-01T15:00:00Z"), ZoneId.of("Europe/Moscow"));
    private final LocalDate today = LocalDate.now(clock);
    private final ReportStore store = mock(ReportStore.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final ReportScheduler scheduler = new ReportScheduler(store, events, clock);

    @Test
    void schedulesDailyWeeklyAndMonthlyPeriodsInWarehouseTime() {
        ReflectionTestUtils.setField(scheduler, "closeHour", 18);
        expectReport(StockReportType.STOCK_LEVELS, today, today, today.atTime(18, 0), "daily");
        expectReport(StockReportType.STOCK_MOVEMENT, today.minusWeeks(1), today.minusDays(1), today.atStartOfDay(), "weekly");
        expectReport(StockReportType.NO_ISSUES, today.minusDays(30), today.minusDays(1), today.atStartOfDay(), "monthly");

        scheduler.stockLevels();
        scheduler.weeklyMovement();
        scheduler.withoutIssues();
        scheduler.weeklyMovement();

        for (String id : new String[]{"daily", "weekly", "monthly"}) {
            verify(events, times(1)).publishEvent(new ReportRequestedEvent(id, LocalDateTime.now(clock)));
        }
    }

    private void expectReport(StockReportType type, LocalDate from, LocalDate to, LocalDateTime cutoff, String id) {
        String key = type + ":" + from + ":" + to;
        when(store.isScheduled(key)).thenReturn(false, true);
        when(store.request(type, from, to, cutoff, key)).thenReturn(
                new ReportSummary(id, Status.PENDING, type, from, to, null));
    }
}
