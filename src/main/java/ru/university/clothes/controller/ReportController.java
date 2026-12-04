package ru.university.clothes.controller;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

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

import lombok.RequiredArgsConstructor;
import ru.university.clothes.dto.ReportData;
import ru.university.clothes.dto.ReportSummary;
import ru.university.clothes.dto.ReportRequestedEvent;
import ru.university.clothes.model.StockReport.Status;
import ru.university.clothes.model.StockReportType;
import ru.university.clothes.report.ReportStore;
import ru.university.clothes.report.StockReportWorkbook;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {
    private final ApplicationEventPublisher publisher;
    private final ReportStore store;
    private final Clock clock;

    @PostMapping
    public ResponseEntity<ReportSummary> request() {
        LocalDateTime now = LocalDateTime.now(clock);
        ReportSummary report = store.request(StockReportType.STOCK_LEVELS, now.toLocalDate(), now.toLocalDate(), now, null);
        publisher.publishEvent(new ReportRequestedEvent(report.reportId(), now));
        return ResponseEntity.accepted().body(report);
    }

    @GetMapping
    public Page<ReportSummary> list(
            @RequestParam(required = false) StockReportType type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @PageableDefault(size = 20, sort = {"periodTo", "id"}, direction = Sort.Direction.DESC) Pageable pageable) {
        return store.search(type, from, to, pageable);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ReportData> get(@PathVariable String id) {
        ReportData report = find(id);
        return report.status() == Status.PENDING ? ResponseEntity.accepted().body(report) : ResponseEntity.ok(report);
    }

    @GetMapping("/{id}/export")
    public ResponseEntity<byte[]> export(@PathVariable String id, @RequestParam(defaultValue = "xlsx") String format) {
        if (!"xlsx".equalsIgnoreCase(format)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Supported report format: xlsx");
        }
        ReportData report = find(id);
        if (report.status() != Status.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Report is not completed");
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(report.type() + "-" + report.periodTo() + ".xlsx").build().toString())
                .body(StockReportWorkbook.write(report));
    }

    private ReportData find(String id) {
        try {
            return store.find(Long.parseLong(id)).orElseThrow(
                    () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Report not found"));
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Report not found");
        }
    }
}
