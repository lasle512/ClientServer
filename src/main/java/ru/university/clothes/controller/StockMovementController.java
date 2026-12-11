package ru.university.clothes.controller;

import java.security.Principal;
import java.time.LocalDateTime;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.university.clothes.dto.StockMovementRequest;
import ru.university.clothes.dto.StockMovementResponse;
import ru.university.clothes.model.StockMovementType;
import ru.university.clothes.service.StockMovementService;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/stock-movements")
@Slf4j
public class StockMovementController {
    private final StockMovementService service;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StockMovementResponse create(@Valid @RequestBody StockMovementRequest request, Principal principal) {
        log.debug("POST /api/stock-movements: user={}", principal.getName());
        return service.create(request, principal.getName());
    }

    @GetMapping
    public Page<StockMovementResponse> history(
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) StockMovementType type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @ParameterObject @PageableDefault(size = 20, sort = {"occurredAt", "id"}, direction = Sort.Direction.DESC)
            Pageable pageable) {
        log.debug("GET /api/stock-movements: productId={}, type={}, from={}, to={}, page={}",
                productId, type, from, to, pageable);
        return service.history(productId, type, from, to, pageable);
    }
}
