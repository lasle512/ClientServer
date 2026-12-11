package ru.university.clothes.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import ru.university.clothes.dto.AbcAnalysisDTOResponse;
import ru.university.clothes.service.AbcAnalysisDTOService;

class AbcAnalysisDTOControllerTest {
    private final AbcAnalysisDTOService service = mock(AbcAnalysisDTOService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new AbcAnalysisDTOController(service)).build();

    @Test
    void returnsAbcAnalysisFromService() throws Exception {
        when(service.analyze()).thenReturn(List.of(
                new AbcAnalysisDTOResponse(1L, "Coat", new BigDecimal("1000.00"), "A"),
                new AbcAnalysisDTOResponse(2L, "Boots", new BigDecimal("150.00"), "B"),
                new AbcAnalysisDTOResponse(3L, "Scarf", new BigDecimal("50.00"), "C")));

        mvc.perform(get("/api/analytics/abc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].productId").value(1))
                .andExpect(jsonPath("$[0].productTitle").value("Coat"))
                .andExpect(jsonPath("$[0].abcClass").value("A"))
                .andExpect(jsonPath("$[1].abcClass").value("B"))
                .andExpect(jsonPath("$[2].abcClass").value("C"));

        verify(service).analyze();
    }

    @Test
    void returnsEmptyArrayWhenThereAreNoSales() throws Exception {
        when(service.analyze()).thenReturn(List.of());

        mvc.perform(get("/api/analytics/abc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void doesNotAllowWritingMethods() throws Exception {
        mvc.perform(post("/api/analytics/abc")).andExpect(status().isMethodNotAllowed());
    }
}