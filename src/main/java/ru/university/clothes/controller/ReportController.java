package ru.university.clothes.controller;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.university.clothes.dto.ReportData;
import ru.university.clothes.dto.ReportSummary;
import ru.university.clothes.dto.ReportRequestedEvent;
import ru.university.clothes.model.StockReport.Status;
import ru.university.clothes.model.StockReportType;
import ru.university.clothes.report.ReportPeriod;
import ru.university.clothes.report.ReportStore;
import ru.university.clothes.report.StockReportWorkbook;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
@Tag(name = "Складские отчёты")
@SecurityRequirement(name = "sessionCookie")
@Slf4j
public class ReportController {
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final ApplicationEventPublisher publisher;
    private final ReportStore store;
    private final Clock clock;

    @Operation(summary = "Запустить отчёт вручную", description = """
        STOCK_LEVELS — текущие остатки. STOCK_MOVEMENT — предыдущая календарная неделя.
        NO_ISSUES — последние 30 завершённых дней.
        TOP_PRODUCTS — топ-10 товаров по выручке; период from/to необязателен,
        по умолчанию последние 30 завершённых дней. Проверьте готовность по reportId.
        """)
    @ApiResponse(responseCode = "202", description = "Отчёт поставлен в очередь",
        content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ReportSummary.class)))
    @PostMapping
    public ResponseEntity<ReportSummary> request(
            @RequestParam(defaultValue = "STOCK_LEVELS") StockReportType type,
            @RequestParam(required = false) @DateTimeFormat(pattern = "dd.MM.yyyy") LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(pattern = "dd.MM.yyyy") LocalDate to) {
        log.info("Manual report requested: type={}, from={}, to={}", type, from, to);
        LocalDateTime now = LocalDateTime.now(clock);
        ReportPeriod period = ReportPeriod.forType(type, now, from, to);
        if (period.from().isAfter(period.to())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "from must not be after to");
        }
        ReportSummary report = store.request(type, period.from(), period.to(), period.cutoff(), null);
        publisher.publishEvent(new ReportRequestedEvent(report.reportId(), now));
        log.info("Report queued: reportId={}, type={}, period={}..{}", report.reportId(), type, period.from(), period.to());
        return ResponseEntity.accepted().body(report);
    }

    @Operation(summary = "Найти сохранённые отчёты")
    @GetMapping
    public Page<ReportSummary> list(
            @RequestParam(required = false) StockReportType type,
            @RequestParam(required = false) @DateTimeFormat(pattern = "dd.MM.yyyy") LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(pattern = "dd.MM.yyyy") LocalDate to,
            @ParameterObject @PageableDefault(size = 20, sort = {"periodTo", "id"}, direction = Sort.Direction.DESC)
            Pageable pageable) {
        log.debug("GET /api/reports: type={}, from={}, to={}, page={}", type, from, to, pageable);
        return store.search(type, from, to, pageable);
    }

    @Operation(summary = "Открыть отчёт или проверить готовность")
    @ApiResponse(responseCode = "200", description = "Результат или ошибка формирования",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ReportData.class)))
    @ApiResponse(responseCode = "202", description = "Отчёт ещё формируется",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ReportData.class)))
    @ApiResponse(responseCode = "404", description = "Отчёт с таким ID отсутствует")
    @GetMapping("/{id}")
    public ResponseEntity<ReportData> get(@PathVariable String id) {
        log.debug("GET /api/reports/{}", id);
        ReportData report = find(id);
        log.debug("Report {} status: {}", id, report.status());
        return report.status() == Status.PENDING ? ResponseEntity.accepted().body(report) : ResponseEntity.ok(report);
    }

    @Operation(summary = "Скачать готовый отчёт в Excel")
    @ApiResponse(responseCode = "200", description = "Файл XLSX",
            content = @Content(mediaType = XLSX, schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "409", description = "Отчёт ещё не готов")
    @GetMapping("/{id}/export")
    public ResponseEntity<byte[]> export(@PathVariable String id, @RequestParam(defaultValue = "xlsx") String format) {
        log.debug("GET /api/reports/{}/export?format={}", id, format);
        if (!"xlsx".equalsIgnoreCase(format)) {
            log.warn("Report export rejected: unsupported format '{}', reportId={}", format, id);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Supported report format: xlsx");
        }
        ReportData report = find(id);
        if (report.status() != Status.COMPLETED) {
            log.warn("Report export rejected: report {} is not completed (status={})", id, report.status());
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Report is not completed");
        }
        log.info("Exporting report to Excel: id={}, type={}, periodTo={}", id, report.type(), report.periodTo());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(XLSX))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(report.type() + "-" + report.periodTo() + ".xlsx").build().toString())
                .body(StockReportWorkbook.write(report));
    }

    private ReportData find(String id) {
        try {
            return store.find(Long.parseLong(id)).orElseThrow(
                    () -> {
                        log.warn("Report not found: id={}", id);
                        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Report not found");
                    });
        } catch (NumberFormatException e) {
            log.warn("Invalid report id: '{}'", id);
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Report not found");
        }
    }
}
