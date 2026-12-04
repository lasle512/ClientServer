package ru.university.clothes.controller;

import java.security.Principal;
import java.time.LocalDateTime;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import ru.university.clothes.api.ProductApi.SaleApi;
import ru.university.clothes.dto.SaleRequest;
import ru.university.clothes.dto.SaleResponse;
import ru.university.clothes.service.SaleService;

@RequiredArgsConstructor
@RestController
public class SaleController implements SaleApi {
    private final SaleService service;

    @Override
    public Page<SaleResponse> getAll(Long storeId, LocalDateTime from, LocalDateTime to, Pageable pageable) {
        return service.search(storeId, from, to, pageable);
    }

    @Override
    public SaleResponse get(Long id) {
        return service.findById(id);
    }

    @Override
    public SaleResponse create(SaleRequest request, Principal principal) {
        return service.create(request, principal.getName());
    }

}
