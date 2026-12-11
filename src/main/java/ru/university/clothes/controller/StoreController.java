package ru.university.clothes.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.university.clothes.api.ProductApi.StoreApi;
import ru.university.clothes.dto.StoreRequest;
import ru.university.clothes.dto.StoreResponse;
import ru.university.clothes.service.StoreService;

@RequiredArgsConstructor
@RestController
@Slf4j
public class StoreController implements StoreApi {
    private final StoreService service;

    @Override
    public List<StoreResponse> getAll() {
        log.debug("GET /api/stores");
        return service.findAll();
    }

    @Override
    public StoreResponse get(Long id) {
        log.debug("GET /api/stores/{}", id);
        return service.findById(id);
    }

    @Override
    public StoreResponse create(StoreRequest request) {
        log.debug("POST /api/stores");
        return service.create(request);
    }

    @Override
    public StoreResponse update(StoreRequest request, Long id) {
        log.debug("PUT /api/stores/{}", id);
        return service.update(request, id);
    }

    @Override
    public ResponseEntity<Void> delete(Long id) {
        log.debug("DELETE /api/stores/{}", id);
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

}
