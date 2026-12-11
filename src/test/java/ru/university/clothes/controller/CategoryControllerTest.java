package ru.university.clothes.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import ru.university.clothes.dto.CategoryRequest;
import ru.university.clothes.dto.CategoryResponse;
import ru.university.clothes.service.CategoryService;

class CategoryControllerTest {
    private final CategoryService service = mock(CategoryService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new CategoryController(service)).build();

    @Test
    void returnsAllCategories() throws Exception {
        when(service.findAll()).thenReturn(List.of(new CategoryResponse(1L, "Coats"), new CategoryResponse(2L, "Boots")));

        mvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].name").value("Coats"))
                .andExpect(jsonPath("$[1].name").value("Boots"));
    }

    @Test
    void returnsCategoryById() throws Exception {
        when(service.findById(5L)).thenReturn(new CategoryResponse(5L, "Scarves"));

        mvc.perform(get("/api/categories/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.name").value("Scarves"));
    }

    @Test
    void rejectsNonNumericId() throws Exception {
        mvc.perform(get("/api/categories/abc")).andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void createsCategory() throws Exception {
        when(service.create(new CategoryRequest("Coats"))).thenReturn(new CategoryResponse(1L, "Coats"));

        mvc.perform(post("/api/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Coats\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Coats"));

        verify(service).create(new CategoryRequest("Coats"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"name\":\"\"}", "{\"name\":\"   \"}", "{}", "{\"name\":null}"})
    void rejectsInvalidCategoryOnCreateAndUpdate(String body) throws Exception {
        mvc.perform(post("/api/categories").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/categories/1").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void rejectsMissingBody() throws Exception {
        mvc.perform(post("/api/categories").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void updatesCategoryUsingIdFromPath() throws Exception {
        when(service.update(new CategoryRequest("Jackets"), 7L)).thenReturn(new CategoryResponse(7L, "Jackets"));

        mvc.perform(put("/api/categories/7")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Jackets\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.name").value("Jackets"));

        verify(service).update(new CategoryRequest("Jackets"), 7L);
    }

    @Test
    void deletesCategoryAndReturnsNoContent() throws Exception {
        mvc.perform(delete("/api/categories/3")).andExpect(status().isNoContent());

        verify(service).delete(3L);
    }
}