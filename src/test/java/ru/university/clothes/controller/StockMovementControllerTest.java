package ru.university.clothes.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.security.Principal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import ru.university.clothes.dto.StockMovementRequest;
import ru.university.clothes.dto.StockMovementResponse;
import ru.university.clothes.model.StockMovementType;
import ru.university.clothes.service.StockMovementService;

class StockMovementControllerTest {
    private static final String VALID_BODY = """
            {"type":"ISSUE","items":[{"productId":1,"quantity":3}]}
            """;

    private final StockMovementService service = mock(StockMovementService.class);
    private final Principal principal = () -> "employee1";
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new StockMovementController(service))
            .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
            .build();

    private static StockMovementResponse movement(long id, StockMovementType type) {
        return new StockMovementResponse(id, type, LocalDateTime.of(2026, 6, 1, 12, 0), 5L, "employee1",
                List.of(new StockMovementResponse.Item(1L, "Coat", 3)));
    }

    @Test
    void createsMovementOnBehalfOfAuthenticatedEmployee() throws Exception {
        var request = new StockMovementRequest(StockMovementType.ISSUE, List.of(new StockMovementRequest.Item(1L, 3)));
        when(service.create(request, "employee1")).thenReturn(movement(10L, StockMovementType.ISSUE));

        mvc.perform(post("/api/stock-movements").principal(principal)
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.type").value("ISSUE"))
                .andExpect(jsonPath("$.employee").value("employee1"))
                .andExpect(jsonPath("$.items[0].productTitle").value("Coat"))
                .andExpect(jsonPath("$.items[0].quantity").value(3));

        verify(service).create(request, "employee1");
    }

    @Test
    void acceptsReceipts() throws Exception {
        var request = new StockMovementRequest(StockMovementType.RECEIPT, List.of(new StockMovementRequest.Item(2L, 50)));
        when(service.create(request, "employee1")).thenReturn(movement(11L, StockMovementType.RECEIPT));

        mvc.perform(post("/api/stock-movements").principal(principal)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"RECEIPT\",\"items\":[{\"productId\":2,\"quantity\":50}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("RECEIPT"));

        verify(service).create(request, "employee1");
    }

    @Test
    void propagatesConflictFromService() throws Exception {
        when(service.create(any(StockMovementRequest.class), any(String.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Not enough stock for product 1"));

        mvc.perform(post("/api/stock-movements").principal(principal)
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isConflict());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"items\":[{\"productId\":1,\"quantity\":3}]}",
            "{\"type\":\"ISSUE\"}",
            "{\"type\":\"ISSUE\",\"items\":[]}",
            "{\"type\":\"ISSUE\",\"items\":[null]}",
            "{\"type\":\"ISSUE\",\"items\":[{\"quantity\":3}]}",
            "{\"type\":\"ISSUE\",\"items\":[{\"productId\":0,\"quantity\":3}]}",
            "{\"type\":\"ISSUE\",\"items\":[{\"productId\":-1,\"quantity\":3}]}",
            "{\"type\":\"ISSUE\",\"items\":[{\"productId\":1,\"quantity\":0}]}",
            "{\"type\":\"ISSUE\",\"items\":[{\"productId\":1,\"quantity\":-2}]}",
            "{\"type\":\"SELL\",\"items\":[{\"productId\":1,\"quantity\":3}]}",
            "{not json"})
    void rejectsInvalidMovementBeforeCallingService(String body) throws Exception {
        mvc.perform(post("/api/stock-movements").principal(principal)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void passesHistoryFiltersAndPageableToService() throws Exception {
        var pageable = PageRequest.of(2, 5, Sort.by("id").ascending());
        var from = LocalDateTime.of(2026, 6, 1, 0, 0);
        var to = LocalDateTime.of(2026, 6, 2, 0, 0);
        when(service.history(5L, StockMovementType.ISSUE, from, to, pageable))
                .thenReturn(new PageImpl<>(List.of(movement(10L, StockMovementType.ISSUE)), pageable, 11));

        mvc.perform(get("/api/stock-movements")
                        .param("productId", "5").param("type", "ISSUE")
                        .param("from", "2026-06-01T00:00:00").param("to", "2026-06-02T00:00:00")
                        .param("page", "2").param("size", "5").param("sort", "id,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(11))
                .andExpect(jsonPath("$.content[0].id").value(10))
                .andExpect(jsonPath("$.content[0].type").value("ISSUE"));

        verify(service).history(5L, StockMovementType.ISSUE, from, to, pageable);
    }

    @Test
    void usesDefaultPaginationNewestFirstWhenNothingIsSpecified() throws Exception {
        var expected = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "occurredAt", "id"));
        when(service.history(any(), any(), any(), any(), any(Pageable.class))).thenReturn(Page.empty(expected));

        mvc.perform(get("/api/stock-movements")).andExpect(status().isOk());

        verify(service).history(null, null, null, null, expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"productId=abc", "type=SELL", "from=yesterday", "to=2026-06-01"})
    void rejectsMalformedHistoryFilters(String query) throws Exception {
        String[] pair = query.split("=");
        mvc.perform(get("/api/stock-movements").param(pair[0], pair[1])).andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void propagatesBadRequestForInvalidPeriod() throws Exception {
        when(service.history(any(), any(), any(), any(), any(Pageable.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "from must be before to"));

        mvc.perform(get("/api/stock-movements")
                        .param("from", "2026-06-02T00:00:00").param("to", "2026-06-01T00:00:00"))
                .andExpect(status().isBadRequest());
    }
}
