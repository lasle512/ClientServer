package ru.university.clothes.controller;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.university.clothes.dto.ReportComplitedEvent;
import ru.university.clothes.report.ReportStore;

@Slf4j
@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
@Tag(name = "Складские отчёты")
@SecurityRequirement(name = "sessionCookie")
public class ReportSseController {
    private final ReportStore store;
    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    @Operation(summary = "Получать уведомления о готовности",
            description = "Долгоживущий SSE-поток. Для проверки одного отчёта используйте GET /api/reports/{id}.")
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(0L);
        emitters.add(emitter);
        log.info("SSE client subscribed to report notifications, subscribers={}", emitters.size());

        emitter.onCompletion(() -> {
            emitters.remove(emitter);
            log.debug("SSE connection completed, subscribers={}", emitters.size());
        });
        emitter.onTimeout(() -> {
            emitters.remove(emitter);
            log.debug("SSE connection timed out, subscribers={}", emitters.size());
        });
        emitter.onError(e -> {
            emitters.remove(emitter);
            log.debug("SSE connection error: {}, subscribers={}", e.toString(), emitters.size());
        });

        try {
            // сразу отправляем событие, чтобы соединение считалось открытым
            emitter.send(SseEmitter.event().name("connected").data("ok"));
        } catch (IOException e) {
            log.warn("Failed to send initial SSE event: {}", e.getMessage());
            emitters.remove(emitter);
        }
        return emitter;
    }

    @EventListener
    public void onReportCompleted(ReportComplitedEvent event) {
        String name;
        Object payload;

        if ("COMPLETED".equals(event.status())) {
            name = "report-ready";
            payload = store.find(Long.parseLong(event.reportId())).orElse(null);
        } else {
            name = "report-failed";
            payload = Map.of("reportId", event.reportId(), "status", event.status());
        }
        if (payload == null) {
            log.warn("Для отчёта {} нет данных в ReportStore", event.reportId());
            return;
        }

        log.info("Report {} finished with status {}: notifying {} SSE subscriber(s)",
                event.reportId(), event.status(), emitters.size());
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().id(event.reportId()).name(name).data(payload));
            } catch (Exception e) {
                log.debug("SSE subscriber unreachable, removing: {}", e.toString());
                emitters.remove(emitter);
            }
        }
    }
}
