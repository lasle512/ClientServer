package ru.university.clothes.report;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.university.clothes.dto.ReportComplitedEvent;
import ru.university.clothes.dto.ReportRequestedEvent;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReportListener {
    private final ReportStore store;
    private final ApplicationEventPublisher publisher;

    @Async
    @EventListener
    public void onReportRequested(ReportRequestedEvent event) {
        try {
            if (store.generate(event.reportId())) {
                publisher.publishEvent(new ReportComplitedEvent(event.reportId(), "COMPLETED"));
            }
        } catch (Exception e) {
            log.error("Отчёт {} не сформирован", event.reportId(), e);
            if (store.fail(event.reportId())) {
                publisher.publishEvent(new ReportComplitedEvent(event.reportId(), "FAILED"));
            }
        }
    }
}
