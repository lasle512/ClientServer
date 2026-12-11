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

import ru.university.clothes.dto.SupplierRequest;
import ru.university.clothes.dto.SupplierResponse;
import ru.university.clothes.service.SupplierService;

class SupplierControllerTest {
    private static final String VALID_BODY = "{\"name\":\"Acme\",\"contactInfo\":\"acme@example.com\"}";

    private final SupplierService service = mock(SupplierService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new SupplierController(service)).build();

    @Test
    void returnsAllSuppliers() throws Exception {
        when(service.findAll()).thenReturn(List.of(
                new SupplierResponse(1L, "Acme", "acme@example.com"),
                new SupplierResponse(2L, "Globex", "+7 495 000-00-00")));

        mvc.perform(get("/api/suppliers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Acme"))
                .andExpect(jsonPath("$[1].contactInfo").value("+7 495 000-00-00"));
    }

    @Test
    void returnsSupplierById() throws Exception {
        when(service.findById(4L)).thenReturn(new SupplierResponse(4L, "Acme", "acme@example.com"));

        mvc.perform(get("/api/suppliers/4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(4))
                .andExpect(jsonPath("$.contactInfo").value("acme@example.com"));
    }

    @Test
    void rejectsNonNumericId() throws Exception {
        mvc.perform(get("/api/suppliers/abc")).andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void createsSupplier() throws Exception {
        var request = new SupplierRequest("Acme", "acme@example.com");
        when(service.create(request)).thenReturn(new SupplierResponse(1L, "Acme", "acme@example.com"));

        mvc.perform(post("/api/suppliers").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Acme"));

        verify(service).create(request);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"name\":\"\",\"contactInfo\":\"x\"}",
            "{\"name\":\"Acme\",\"contactInfo\":\"\"}",
            "{\"name\":\"  \",\"contactInfo\":\"x\"}",
            "{\"name\":\"Acme\"}",
            "{\"contactInfo\":\"x\"}",
            "{}"})
    void rejectsInvalidSupplierOnCreateAndUpdate(String body) throws Exception {
        mvc.perform(post("/api/suppliers").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/suppliers/1").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void updatesSupplierUsingIdFromPath() throws Exception {
        var request = new SupplierRequest("Acme", "acme@example.com");
        when(service.update(request, 9L)).thenReturn(new SupplierResponse(9L, "Acme", "acme@example.com"));

        mvc.perform(put("/api/suppliers/9").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(9));

        verify(service).update(request, 9L);
    }

    @Test
    void deletesSupplierAndReturnsNoContent() throws Exception {
        mvc.perform(delete("/api/suppliers/6")).andExpect(status().isNoContent());

        verify(service).delete(6L);
    }
}