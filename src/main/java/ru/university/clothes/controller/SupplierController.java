package ru.university.clothes.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.university.clothes.api.ProductApi.SupplierApi;
import ru.university.clothes.dto.SupplierRequest;
import ru.university.clothes.dto.SupplierResponse;
import ru.university.clothes.service.SupplierService;

@RequiredArgsConstructor
@RestController
@Slf4j
public class SupplierController implements SupplierApi {
    private final SupplierService service;

    @Override
    public List<SupplierResponse> getAll() {
        log.debug("GET /api/suppliers");
        return service.findAll();
    }

    @Override
    public SupplierResponse get(Long id) {
        log.debug("GET /api/suppliers/{}", id);
        return service.findById(id);
    }

    @Override
    public SupplierResponse create(SupplierRequest request) {
        log.debug("POST /api/suppliers");
        return service.create(request);
    }

    @Override
    public SupplierResponse update(SupplierRequest request, Long id) {
        log.debug("PUT /api/suppliers/{}", id);
        return service.update(request, id);
    }

    @Override
    public ResponseEntity<Void> delete(Long id) {
        log.debug("DELETE /api/suppliers/{}", id);
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

}
