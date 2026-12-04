package ru.university.clothes.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import ru.university.clothes.api.ProductApi.StoreApi;
import ru.university.clothes.dto.StoreRequest;
import ru.university.clothes.dto.StoreResponse;
import ru.university.clothes.service.StoreService;

@RequiredArgsConstructor
@RestController
public class StoreController implements StoreApi {
    private final StoreService service;

    @Override
    public List<StoreResponse> getAll() {
        return service.findAll();
    }

    @Override
    public StoreResponse get(Long id) {
        return service.findById(id);
    }

    @Override
    public StoreResponse create(StoreRequest request) {
        return service.create(request);
    }

    @Override
    public StoreResponse update(StoreRequest request, Long id) {
        return service.update(request, id);
    }

    @Override
    public ResponseEntity<Void> delete(Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

}
