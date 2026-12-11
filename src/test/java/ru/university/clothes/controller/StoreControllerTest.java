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

import ru.university.clothes.dto.StoreRequest;
import ru.university.clothes.dto.StoreResponse;
import ru.university.clothes.service.StoreService;

class StoreControllerTest {
    private final StoreService service = mock(StoreService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new StoreController(service)).build();

    @Test
    void returnsAllStores() throws Exception {
        when(service.findAll()).thenReturn(List.of(
                new StoreResponse(1L, "Tverskaya 1"), new StoreResponse(2L, "Arbat 10")));

        mvc.perform(get("/api/stores"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].address").value("Tverskaya 1"))
                .andExpect(jsonPath("$[1].id").value(2));
    }

    @Test
    void returnsStoreById() throws Exception {
        when(service.findById(2L)).thenReturn(new StoreResponse(2L, "Arbat 10"));

        mvc.perform(get("/api/stores/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(2))
                .andExpect(jsonPath("$.address").value("Arbat 10"));
    }

    @Test
    void rejectsNonNumericId() throws Exception {
        mvc.perform(get("/api/stores/abc")).andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void createsStore() throws Exception {
        when(service.create(new StoreRequest("Arbat 10"))).thenReturn(new StoreResponse(2L, "Arbat 10"));

        mvc.perform(post("/api/stores")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"address\":\"Arbat 10\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(2))
                .andExpect(jsonPath("$.address").value("Arbat 10"));

        verify(service).create(new StoreRequest("Arbat 10"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"address\":\"\"}", "{\"address\":\"   \"}", "{}", "{\"address\":null}"})
    void rejectsInvalidStoreOnCreateAndUpdate(String body) throws Exception {
        mvc.perform(post("/api/stores").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/stores/1").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void updatesStoreUsingIdFromPath() throws Exception {
        when(service.update(new StoreRequest("Novy Arbat 5"), 8L)).thenReturn(new StoreResponse(8L, "Novy Arbat 5"));

        mvc.perform(put("/api/stores/8")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"address\":\"Novy Arbat 5\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(8))
                .andExpect(jsonPath("$.address").value("Novy Arbat 5"));

        verify(service).update(new StoreRequest("Novy Arbat 5"), 8L);
    }

    @Test
    void deletesStoreAndReturnsNoContent() throws Exception {
        mvc.perform(delete("/api/stores/5")).andExpect(status().isNoContent());

        verify(service).delete(5L);
    }
}
