package ru.university.clothes.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.university.clothes.dto.SaleItemResponse;
import ru.university.clothes.dto.SaleRequest;
import ru.university.clothes.dto.SaleResponse;
import ru.university.clothes.dto.StockMovementRequest;
import ru.university.clothes.model.Sale;
import ru.university.clothes.model.SaleItem;
import ru.university.clothes.model.Store;
import ru.university.clothes.model.StockMovementType;
import ru.university.clothes.repository.SaleRepository;
import ru.university.clothes.repository.StoreRepository;
import ru.university.clothes.repository.spec.SaleSpecifications;

@Service
@RequiredArgsConstructor
@Slf4j
public class SaleService {
    private static final Logger logger = LoggerFactory.getLogger(SaleService.class);

    private final SaleRepository repository;
    private final StoreRepository storeRepository;
    private final StockMovementService movements;

    @Transactional(readOnly = true)
    public Page<SaleResponse> search(Long storeId, LocalDateTime from, LocalDateTime to, Pageable pageable) {
        log.debug("Searching sales: storeId={}, from={}, to={}, page={}", storeId, from, to, pageable);
        return repository.findAll(SaleSpecifications.withFilter(storeId, from, to), pageable)
                .map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public SaleResponse findById(Long id) {
        log.debug("Fetching sale: id={}", id);
        return toResponse(repository.findById(id).orElseThrow(
                () -> {
                    log.warn("Sale not found: id={}", id);
                    return new ResponseStatusException(HttpStatus.NOT_FOUND, "Sale not found");
                }));
    }

    /**
     * Регистрирует продажу и списывает остатки. Если какого-то товара не хватает,
     * исключение откатывает всю транзакцию: ни продажа, ни списания не сохраняются.
     */
    @Transactional
    public SaleResponse create(SaleRequest request, String username) {
        log.info("Creating sale: storeId={}, cashier={}, positions={}, user={}",
                request.storeId(), request.cashier(), request.items().size(), username);
        Store store = storeRepository.findById(request.storeId()).orElseThrow(
                () -> {
                    log.warn("Sale rejected: store not found, storeId={}", request.storeId());
                    return new ResponseStatusException(HttpStatus.NOT_FOUND, "Store not found");
                });

        var movement = movements.record(StockMovementType.ISSUE, request.items().stream()
                .map(item -> new StockMovementRequest.Item(item.productId(), item.quantity())).toList(), username);
        Sale sale = Sale.builder()
                .store(store)
                .soldAt(movement.getOccurredAt())
                .cashier(request.cashier())
                .build();

        for (var item : movement.getItems()) {
            sale.addItem(SaleItem.builder()
                    .product(item.getProduct())
                    .quantity(item.getQuantity())
                    .priceAtSaleTime(item.getProduct().getPurchasePrice())
                    .build());
        }
        Sale saved = repository.save(sale);
        log.info("Sale created: id={}, storeId={}, positions={}, cashier={}",
                saved.getId(), store.getId(), saved.getItems().size(), saved.getCashier());
        return toResponse(saved);
    }

    private SaleResponse toResponse(Sale sale) {
        var items = sale.getItems().stream()
                .map(item -> new SaleItemResponse(
                        item.getId(),
                        item.getProduct().getId(),
                        item.getProduct().getTitle(),
                        item.getQuantity(),
                        item.getPriceAtSaleTime()))
                .toList();
        BigDecimal total = sale.getItems().stream()
                .map(item -> item.getPriceAtSaleTime().multiply(BigDecimal.valueOf(item.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new SaleResponse(
                sale.getId(),
                sale.getStore().getId(),
                sale.getStore().getAddress(),
                items,
                total,
                sale.getSoldAt(),
                sale.getCashier()
        );
    }

}
