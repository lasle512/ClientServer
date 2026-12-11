package ru.university.clothes.scheduler;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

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
import ru.university.clothes.report.ReportPeriod;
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

    @Scheduled(
        cron = "${clothes.warehouse.stock-levels-cron}",
        zone = "${clothes.warehouse.zone:Europe/Moscow}"
    )
    public void stockLevels() {
        LocalDate day = LocalDate.now(clock);
        schedule(StockReportType.STOCK_LEVELS, day.atTime(closeHour, 0));
    }

    @Scheduled(cron = "0 5 0 * * MON", zone = "${clothes.warehouse.zone:Europe/Moscow}")
    public void weeklyMovement() {
        schedule(StockReportType.STOCK_MOVEMENT, LocalDateTime.now(clock));
    }

    @Scheduled(cron = "0 10 0 1 * *", zone = "${clothes.warehouse.zone:Europe/Moscow}")
    public void withoutIssues() {
        LocalDate first = LocalDate.now(clock).withDayOfMonth(1);
        schedule(StockReportType.NO_ISSUES, first.atStartOfDay());
    }

    private void schedule(StockReportType type, LocalDateTime reference) {
        ReportPeriod period = ReportPeriod.forType(type, reference);
        String key = type + ":" + period.from() + ":" + period.to();
        if (store.isScheduled(key)) {
            return;
        }
        try {
            publish(store.request(type, period.from(), period.to(), period.cutoff(), key).reportId());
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
