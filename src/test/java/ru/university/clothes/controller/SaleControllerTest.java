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

import java.math.BigDecimal;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import ru.university.clothes.dto.SaleItemRequest;
import ru.university.clothes.dto.SaleItemResponse;
import ru.university.clothes.dto.SaleRequest;
import ru.university.clothes.dto.SaleResponse;
import ru.university.clothes.service.SaleService;

class SaleControllerTest {
    private static final String VALID_BODY = """
            {"storeId":1,"cashier":"Ivan","items":[{"productId":10,"quantity":2}]}
            """;

    private final SaleService service = mock(SaleService.class);
    private final Principal principal = () -> "cashier1";
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new SaleController(service))
            .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
            .build();

    private static SaleResponse sale(long id) {
        return new SaleResponse(id, 1L, "Tverskaya 1",
                List.of(new SaleItemResponse(100L, 10L, "Coat", 2, new BigDecimal("150.25"))),
                new BigDecimal("300.50"), LocalDateTime.of(2026, 6, 1, 12, 0), "Ivan");
    }

    @Test
    void passesFiltersAndPageableToService() throws Exception {
        var pageable = PageRequest.of(2, 5, Sort.by("id").ascending());
        var from = LocalDateTime.of(2026, 6, 1, 0, 0);
        var to = LocalDateTime.of(2026, 6, 2, 0, 0);
        when(service.search(1L, from, to, pageable)).thenReturn(new PageImpl<>(List.of(sale(7L)), pageable, 11));

        mvc.perform(get("/api/sales")
                        .param("storeId", "1")
                        .param("from", "2026-06-01T00:00:00").param("to", "2026-06-02T00:00:00")
                        .param("page", "2").param("size", "5").param("sort", "id,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(11))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(7))
                .andExpect(jsonPath("$.content[0].storeAddress").value("Tverskaya 1"))
                .andExpect(jsonPath("$.content[0].cashier").value("Ivan"))
                .andExpect(jsonPath("$.content[0].items[0].productTitle").value("Coat"));

        verify(service).search(1L, from, to, pageable);
    }

    @Test
    void usesDefaultPaginationNewestFirstWhenNothingIsSpecified() throws Exception {
        var expected = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "soldAt"));
        when(service.search(any(), any(), any(), any(Pageable.class))).thenReturn(Page.empty(expected));

        mvc.perform(get("/api/sales")).andExpect(status().isOk());

        verify(service).search(null, null, null, expected);
    }

    @Test
    void rejectsMalformedDateFilter() throws Exception {
        mvc.perform(get("/api/sales").param("from", "yesterday")).andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void returnsSaleById() throws Exception {
        when(service.findById(7L)).thenReturn(sale(7L));

        mvc.perform(get("/api/sales/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.storeId").value(1))
                .andExpect(jsonPath("$.items[0].quantity").value(2));
    }

    @Test
    void propagatesNotFoundFromService() throws Exception {
        when(service.findById(99L)).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Sale not found"));

        mvc.perform(get("/api/sales/99")).andExpect(status().isNotFound());
    }

    @Test
    void createsSaleOnBehalfOfAuthenticatedUser() throws Exception {
        var request = new SaleRequest(1L, List.of(new SaleItemRequest(10L, 2)), "Ivan");
        when(service.create(request, "cashier1")).thenReturn(sale(7L));

        mvc.perform(post("/api/sales").principal(principal)
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.cashier").value("Ivan"));

        verify(service).create(request, "cashier1");
    }

    @Test
    void propagatesConflictWhenStockIsInsufficient() throws Exception {
        when(service.create(any(SaleRequest.class), any(String.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Not enough stock for product 10"));

        mvc.perform(post("/api/sales").principal(principal)
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isConflict());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"cashier\":\"Ivan\",\"items\":[{\"productId\":10,\"quantity\":2}]}",
            "{\"storeId\":1,\"cashier\":\"Ivan\",\"items\":[]}",
            "{\"storeId\":1,\"cashier\":\"Ivan\"}",
            "{\"storeId\":1,\"cashier\":\"\",\"items\":[{\"productId\":10,\"quantity\":2}]}",
            "{\"storeId\":1,\"items\":[{\"productId\":10,\"quantity\":2}]}",
            "{\"storeId\":1,\"cashier\":\"Ivan\",\"items\":[{\"productId\":10,\"quantity\":0}]}",
            "{\"storeId\":1,\"cashier\":\"Ivan\",\"items\":[{\"productId\":10}]}",
            "{\"storeId\":1,\"cashier\":\"Ivan\",\"items\":[{\"quantity\":1}]}",
            "{}"})
    void rejectsInvalidSaleBeforeCallingService(String body) throws Exception {
        mvc.perform(post("/api/sales").principal(principal)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void rejectsMalformedJson() throws Exception {
        mvc.perform(post("/api/sales").principal(principal)
                        .contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }
}
