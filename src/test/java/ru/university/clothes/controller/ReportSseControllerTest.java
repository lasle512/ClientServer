package ru.university.clothes.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import ru.university.clothes.dto.ReportComplitedEvent;
import ru.university.clothes.dto.ReportData;
import ru.university.clothes.model.StockReport.Status;
import ru.university.clothes.model.StockReportType;
import ru.university.clothes.report.ReportStore;

class ReportSseControllerTest {
    private final ReportStore store = mock(ReportStore.class);
    private final ReportSseController controller = new ReportSseController(store);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();

    private MockHttpServletResponse subscribe() throws Exception {
        return mvc.perform(get("/api/reports/stream").accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                .andReturn().getResponse();
    }

    private static ReportData completed(String id) {
        return new ReportData(id, Status.COMPLETED, StockReportType.STOCK_LEVELS,
                LocalDate.of(2026, 6, 3), LocalDate.of(2026, 6, 3), null, 0, List.of(), null);
    }

    @Test
    void subscribeOpensEventStreamAndSendsConnectedEvent() throws Exception {
        var response = subscribe();

        assertThat(response.getContentType()).startsWith(MediaType.TEXT_EVENT_STREAM_VALUE);
        assertThat(response.getContentAsString()).contains("event:connected").contains("data:ok");
    }

    @Test
    void sendsReportReadyWithStoredReportToSubscriber() throws Exception {
        var response = subscribe();
        when(store.find(7L)).thenReturn(Optional.of(completed("7")));

        controller.onReportCompleted(new ReportComplitedEvent("7", "COMPLETED"));

        assertThat(response.getContentAsString())
                .contains("event:report-ready")
                .contains("id:7")
                .contains("\"reportId\":\"7\"")
                .contains("\"status\":\"COMPLETED\"");
    }

    @Test
    void sendsReportFailedWithoutTouchingStore() throws Exception {
        var response = subscribe();

        controller.onReportCompleted(new ReportComplitedEvent("8", "FAILED"));

        assertThat(response.getContentAsString())
                .contains("event:report-failed")
                .contains("id:8")
                .contains("\"reportId\":\"8\"")
                .contains("\"status\":\"FAILED\"");
        verifyNoInteractions(store);
    }

    @Test
    void doesNotSendReadyEventWhenStoreHasNoData() throws Exception {
        var response = subscribe();
        when(store.find(9L)).thenReturn(Optional.empty());

        controller.onReportCompleted(new ReportComplitedEvent("9", "COMPLETED"));

        verify(store).find(9L);
        assertThat(response.getContentAsString()).doesNotContain("report-ready").doesNotContain("report-failed");
    }

    @Test
    void broadcastsToEverySubscriber() throws Exception {
        var first = subscribe();
        var second = subscribe();
        when(store.find(7L)).thenReturn(Optional.of(completed("7")));

        controller.onReportCompleted(new ReportComplitedEvent("7", "COMPLETED"));

        assertThat(first.getContentAsString()).contains("event:report-ready");
        assertThat(second.getContentAsString()).contains("event:report-ready");
    }

    @Test
    void worksWithoutSubscribers() {
        when(store.find(7L)).thenReturn(Optional.of(completed("7")));

        assertThatCode(() -> controller.onReportCompleted(new ReportComplitedEvent("7", "COMPLETED")))
                .doesNotThrowAnyException();
        assertThatCode(() -> controller.onReportCompleted(new ReportComplitedEvent("7", "FAILED")))
                .doesNotThrowAnyException();
    }
}
