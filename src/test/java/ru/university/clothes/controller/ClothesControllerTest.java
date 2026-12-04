package ru.university.clothes.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import ru.university.clothes.dto.ProductRequest;
import ru.university.clothes.exception.ApiExceptionHandler;
import ru.university.clothes.report.EquipmentImportService;
import ru.university.clothes.service.ClothesService;

class ClothesControllerTest {
    private final ClothesService products = mock(ClothesService.class);
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new ClothesController(products, mock(EquipmentImportService.class)))
            .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    @Test
    void passesCatalogFiltersAndPageableToService() throws Exception {
        var pageable = PageRequest.of(1, 2, Sort.by("title").descending());
        when(products.search(eq(1L), eq(2L), eq(true), eq("coat"), eq("/coat.png"), eq(3), any(Pageable.class)))
                .thenReturn(Page.empty(pageable));

        mvc.perform(get("/api/products")
                        .param("categoryId", "1").param("supplierId", "2")
                        .param("lowStock", "true").param("title", "coat").param("photoUrl", "/coat.png")
                        .param("stockQuantity", "3").param("page", "1").param("size", "2").param("sort", "title,desc"))
                .andExpect(status().isOk());

        verify(products).search(1L, 2L, true, "coat", "/coat.png", 3, pageable);
    }

    @Test
    void rejectsInvalidProductBeforeCallingService() throws Exception {
        mvc.perform(post("/api/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"", "categoryId":1, "supplierId":2, "price":120,
                                 "stockQuantity":-1, "lastRestockedAt":"2026-11-01"}
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(products);
    }

    @Test
    void bindsProductIdForUpdateAndDelete() throws Exception {
        mvc.perform(put("/api/products/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Coat", "categoryId":1, "supplierId":2, "price":120,
                                 "stockQuantity":4, "lastRestockedAt":"2026-11-01"}
                                """))
                .andExpect(status().isOk());

        verify(products).update(new ProductRequest("Coat", 1L, 2L, 120, 4, LocalDate.of(2026, 11, 1)), 3L);

        mvc.perform(delete("/api/products/3")).andExpect(status().isNoContent());
        verify(products).delete(3L);
    }
}
