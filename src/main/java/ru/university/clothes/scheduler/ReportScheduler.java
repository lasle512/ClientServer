package ru.university.clothes.scheduler;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import ru.university.clothes.dto.ReportRequestedEvent;
import ru.university.clothes.model.StockReportType;
import ru.university.clothes.report.ReportStore;

@Component
@RequiredArgsConstructor
public class ReportScheduler {
    private final ReportStore store;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Value("${clothes.warehouse.close-hour:18}")
    private int closeHour;

    @EventListener(ApplicationReadyEvent.class)
    public void resumePendingReports() {
        store.pendingIds().forEach(this::publish);
    }

    @Scheduled(cron = "0 0 ${clothes.warehouse.close-hour:18} * * MON-FRI", zone = "${clothes.warehouse.zone:Europe/Moscow}")
    public void stockLevels() {
        LocalDate day = LocalDate.now(clock);
        schedule(StockReportType.STOCK_LEVELS, day, day, day.atTime(closeHour, 0));
    }

    @Scheduled(cron = "0 5 0 * * MON", zone = "${clothes.warehouse.zone:Europe/Moscow}")
    public void weeklyMovement() {
        LocalDate monday = LocalDate.now(clock).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        schedule(StockReportType.STOCK_MOVEMENT, monday.minusWeeks(1), monday.minusDays(1), monday.atStartOfDay());
    }

    @Scheduled(cron = "0 10 0 1 * *", zone = "${clothes.warehouse.zone:Europe/Moscow}")
    public void withoutIssues() {
        LocalDate first = LocalDate.now(clock).withDayOfMonth(1);
        schedule(StockReportType.NO_ISSUES, first.minusDays(30), first.minusDays(1), first.atStartOfDay());
    }

    private void schedule(StockReportType type, LocalDate from, LocalDate to, LocalDateTime cutoff) {
        String key = type + ":" + from + ":" + to;
        if (store.isScheduled(key)) {
            return;
        }
        try {
            publish(store.request(type, from, to, cutoff, key).reportId());
        } catch (DataIntegrityViolationException e) {
            if (!store.isScheduled(key)) {
                throw e;
            }
        }
    }

    private void publish(String id) {
        events.publishEvent(new ReportRequestedEvent(id, LocalDateTime.now(clock)));
    }
}
