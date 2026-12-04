package ru.university.clothes.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import ru.university.clothes.api.ProductApi.SupplierApi;
import ru.university.clothes.dto.SupplierRequest;
import ru.university.clothes.dto.SupplierResponse;
import ru.university.clothes.service.SupplierService;

@RequiredArgsConstructor
@RestController
public class SupplierController implements SupplierApi {
    private final SupplierService service;

    @Override
    public List<SupplierResponse> getAll() {
        return service.findAll();
    }

    @Override
    public SupplierResponse get(Long id) {
        return service.findById(id);
    }

    @Override
    public SupplierResponse create(SupplierRequest request) {
        return service.create(request);
    }

    @Override
    public SupplierResponse update(SupplierRequest request, Long id) {
        return service.update(request, id);
    }

    @Override
    public ResponseEntity<Void> delete(Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

}
