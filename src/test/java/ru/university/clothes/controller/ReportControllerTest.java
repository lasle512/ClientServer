package ru.university.clothes.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import ru.university.clothes.dto.ReportData;
import ru.university.clothes.dto.ReportRequestedEvent;
import ru.university.clothes.dto.ReportSummary;
import ru.university.clothes.dto.StockReportRow;
import ru.university.clothes.model.StockReport.Status;
import ru.university.clothes.model.StockReportType;
import ru.university.clothes.report.ReportStore;

class ReportControllerTest {
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    // среда, 3 июня 2026, 09:00
    private final Clock clock = Clock.fixed(Instant.parse("2026-06-03T09:00:00Z"), ZoneOffset.UTC);
    private final LocalDateTime now = LocalDateTime.now(clock);
    private final ReportStore store = mock(ReportStore.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new ReportController(publisher, store, clock))
            .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
            .build();

    private static ReportSummary summary(String id, Status status, StockReportType type, LocalDate from, LocalDate to) {
        return new ReportSummary(id, status, type, from, to, null);
    }

    private static ReportData data(String id, Status status, StockReportType type) {
        var row = new StockReportRow(1L, "Coat", "Coats", 0, 5, 2, 3, 1, StockReportRow.StockStatus.IN_STOCK);
        return new ReportData(id, status, type, LocalDate.of(2026, 6, 3), LocalDate.of(2026, 6, 3),
                null, 1, List.of(row), null);
    }

    // ---- POST /api/reports ----

    @Test
    void requestsStockLevelsByDefaultAndPublishesEvent() throws Exception {
        var today = LocalDate.of(2026, 6, 3);
        when(store.request(StockReportType.STOCK_LEVELS, today, today, now, null))
                .thenReturn(summary("42", Status.PENDING, StockReportType.STOCK_LEVELS, today, today));

        mvc.perform(post("/api/reports"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.reportId").value("42"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.type").value("STOCK_LEVELS"));

        verify(publisher).publishEvent(new ReportRequestedEvent("42", now));
    }

    @Test
    void requestsPreviousCalendarWeekForStockMovement() throws Exception {
        var from = LocalDate.of(2026, 5, 25);
        var to = LocalDate.of(2026, 5, 31);
        var cutoff = LocalDateTime.of(2026, 6, 1, 0, 0);
        when(store.request(StockReportType.STOCK_MOVEMENT, from, to, cutoff, null))
                .thenReturn(summary("43", Status.PENDING, StockReportType.STOCK_MOVEMENT, from, to));

        mvc.perform(post("/api/reports").param("type", "STOCK_MOVEMENT"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.reportId").value("43"))
                .andExpect(jsonPath("$.type").value("STOCK_MOVEMENT"));

        verify(store).request(StockReportType.STOCK_MOVEMENT, from, to, cutoff, null);
        verify(publisher).publishEvent(new ReportRequestedEvent("43", now));
    }

    @Test
    void requestsLastThirtyCompletedDaysForNoIssues() throws Exception {
        var from = LocalDate.of(2026, 5, 4);
        var to = LocalDate.of(2026, 6, 2);
        var cutoff = LocalDateTime.of(2026, 6, 3, 0, 0);
        when(store.request(StockReportType.NO_ISSUES, from, to, cutoff, null))
                .thenReturn(summary("44", Status.PENDING, StockReportType.NO_ISSUES, from, to));

        mvc.perform(post("/api/reports").param("type", "NO_ISSUES"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.reportId").value("44"));

        verify(store).request(StockReportType.NO_ISSUES, from, to, cutoff, null);
        verify(publisher).publishEvent(new ReportRequestedEvent("44", now));
    }

    @Test
    void rejectsUnknownReportTypeWithoutSideEffects() throws Exception {
        mvc.perform(post("/api/reports").param("type", "UNKNOWN")).andExpect(status().isBadRequest());

        verifyNoInteractions(store, publisher);
    }

    // ---- GET /api/reports ----

    @Test
    void searchPassesFiltersAndPageableToStore() throws Exception {
        var pageable = PageRequest.of(1, 5, Sort.by("id").ascending());
        var from = LocalDate.of(2026, 5, 1);
        var to = LocalDate.of(2026, 5, 31);
        when(store.search(StockReportType.NO_ISSUES, from, to, pageable)).thenReturn(new PageImpl<>(
                List.of(summary("7", Status.COMPLETED, StockReportType.NO_ISSUES, from, to)), pageable, 6));

        mvc.perform(get("/api/reports")
                        .param("type", "NO_ISSUES").param("from", "2026-05-01").param("to", "2026-05-31")
                        .param("page", "1").param("size", "5").param("sort", "id,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.content[0].reportId").value("7"))
                .andExpect(jsonPath("$.content[0].status").value("COMPLETED"));

        verify(store).search(StockReportType.NO_ISSUES, from, to, pageable);
    }

    @Test
    void searchUsesDefaultPaginationNewestPeriodFirst() throws Exception {
        var expected = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "periodTo", "id"));
        when(store.search(any(), any(), any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(), expected, 0));

        mvc.perform(get("/api/reports")).andExpect(status().isOk());

        verify(store).search(null, null, null, expected);
    }

    @Test
    void searchRejectsMalformedFilters() throws Exception {
        mvc.perform(get("/api/reports").param("from", "01.05.2026")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/reports").param("type", "UNKNOWN")).andExpect(status().isBadRequest());

        verifyNoInteractions(store);
    }

    // ---- GET /api/reports/{id} ----

    @Test
    void returnsAcceptedWhileReportIsPending() throws Exception {
        when(store.find(5L)).thenReturn(Optional.of(data("5", Status.PENDING, StockReportType.STOCK_LEVELS)));

        mvc.perform(get("/api/reports/5"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.reportId").value("5"))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void returnsOkWithRowsWhenReportIsCompleted() throws Exception {
        when(store.find(5L)).thenReturn(Optional.of(data("5", Status.COMPLETED, StockReportType.STOCK_LEVELS)));

        mvc.perform(get("/api/reports/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.products[0].title").value("Coat"))
                .andExpect(jsonPath("$.products[0].stockStatus").value("IN_STOCK"));
    }

    @Test
    void returnsOkWhenReportFailed() throws Exception {
        when(store.find(5L)).thenReturn(Optional.of(data("5", Status.FAILED, StockReportType.STOCK_LEVELS)));

        mvc.perform(get("/api/reports/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));
    }

    @Test
    void returnsNotFoundForUnknownReport() throws Exception {
        when(store.find(404L)).thenReturn(Optional.empty());

        mvc.perform(get("/api/reports/404")).andExpect(status().isNotFound());
    }

    @Test
    void returnsNotFoundForNonNumericIdWithoutHittingStore() throws Exception {
        mvc.perform(get("/api/reports/abc")).andExpect(status().isNotFound());

        verifyNoInteractions(store);
    }

    // ---- GET /api/reports/{id}/export ----

    @Test
    void exportsCompletedReportAsXlsxAttachment() throws Exception {
        when(store.find(5L)).thenReturn(Optional.of(data("5", Status.COMPLETED, StockReportType.STOCK_LEVELS)));

        var response = mvc.perform(get("/api/reports/5/export"))
                .andExpect(status().isOk())
                .andReturn().getResponse();

        assertThat(response.getContentType()).isEqualTo(XLSX);
        assertThat(response.getHeader(HttpHeaders.CONTENT_DISPOSITION))
                .startsWith("attachment")
                .contains("STOCK_LEVELS-2026-06-03.xlsx");
        assertThat(sheetXml(response.getContentAsByteArray())).contains("Coat", "Coats");
    }

    @Test
    void formatParameterIsCaseInsensitive() throws Exception {
        when(store.find(5L)).thenReturn(Optional.of(data("5", Status.COMPLETED, StockReportType.STOCK_LEVELS)));

        mvc.perform(get("/api/reports/5/export").param("format", "XLSX")).andExpect(status().isOk());
    }

    @Test
    void rejectsUnsupportedFormatBeforeLookingUpReport() throws Exception {
        mvc.perform(get("/api/reports/5/export").param("format", "csv")).andExpect(status().isBadRequest());

        verifyNoInteractions(store);
    }

    @Test
    void refusesToExportPendingOrFailedReports() throws Exception {
        when(store.find(5L)).thenReturn(Optional.of(data("5", Status.PENDING, StockReportType.STOCK_LEVELS)));
        when(store.find(6L)).thenReturn(Optional.of(data("6", Status.FAILED, StockReportType.STOCK_LEVELS)));

        mvc.perform(get("/api/reports/5/export")).andExpect(status().isConflict());
        mvc.perform(get("/api/reports/6/export")).andExpect(status().isConflict());
    }

    @Test
    void exportReturnsNotFoundForUnknownOrNonNumericId() throws Exception {
        when(store.find(404L)).thenReturn(Optional.empty());

        mvc.perform(get("/api/reports/404/export")).andExpect(status().isNotFound());
        mvc.perform(get("/api/reports/abc/export")).andExpect(status().isNotFound());
    }

    private static String sheetXml(byte[] workbook) throws IOException {
        try (var zip = new ZipInputStream(new ByteArrayInputStream(workbook))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (entry.getName().equals("xl/worksheets/sheet1.xml")) {
                    return new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        throw new AssertionError("XLSX worksheet missing");
    }
}
