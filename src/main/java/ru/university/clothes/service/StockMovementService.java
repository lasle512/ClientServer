package ru.university.clothes.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.server.ResponseStatusException;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.university.clothes.dto.StockMovementRequest;
import ru.university.clothes.dto.StockMovementResponse;
import ru.university.clothes.model.Product;
import ru.university.clothes.model.StockMovement;
import ru.university.clothes.model.StockMovementItem;
import ru.university.clothes.model.StockMovementType;
import ru.university.clothes.model.User;
import ru.university.clothes.repository.ProductRepository;
import ru.university.clothes.repository.StockLedgerLock;
import ru.university.clothes.repository.StockMovementRepository;
import ru.university.clothes.repository.UserRepository;

@Service
@Slf4j
@RequiredArgsConstructor
public class StockMovementService {
    private static final Logger logger = LoggerFactory.getLogger(StockMovementService.class);
    private final ProductRepository products;
    private final UserRepository users;
    private final StockMovementRepository movements;
    private final ProductCatalogCache cache;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final StockLedgerLock ledgerLock;

    @Transactional
    public StockMovementResponse create(StockMovementRequest request, String username) {
        log.info("Registering stock movement: type={}, positions={}, user={}",
                request.type(), request.items().size(), username);
        return toResponse(record(request.type(), request.items(), username));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public StockMovement record(StockMovementType type, List<StockMovementRequest.Item> items, String username) {
        User employee = users.findByUsername(username).orElseThrow(
                () -> {
                    log.warn("Stock movement rejected: employee account not found, username={}", username);
                    return new ResponseStatusException(HttpStatus.NOT_FOUND, "Employee account not found");
                });
        Map<Long, Long> quantities = new TreeMap<>();
        for (StockMovementRequest.Item item : items) {
            quantities.merge(item.productId(), (long) item.quantity(), Long::sum);
        }

        ledgerLock.writing();
        List<Product> locked = quantities.keySet().stream().map(id -> products.findByIdForUpdate(id).orElseThrow(
                () -> {
                    log.warn("Stock movement rejected: product not found, productId={}", id);
                    return new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found: " + id);
                })).toList();
        StockMovement movement = new StockMovement(type, LocalDateTime.now(clock), employee);
        for (Product product : locked) {
            long quantity = quantities.get(product.getId());
            int before = product.getStockQuantity();
            boolean receipt = type == StockMovementType.RECEIPT;
            long after = receipt ? before + quantity : before - quantity;
            if (after < 0 || after > Integer.MAX_VALUE) {
                String message = after < 0 ? "Not enough stock for product " : "Stock limit exceeded for product ";
                log.warn("Stock movement rejected: {}{} (type={}, in stock={}, requested={})",
                        message, product.getId(), type, before, quantity);
                throw new ResponseStatusException(HttpStatus.CONFLICT, message + product.getId());
            }

            product.setStockQuantity((int) after);
            log.debug("Product {}: stock {} -> {}", product.getId(), before, after);
            if (receipt) {
                product.setLastRestockedAt(movement.getOccurredAt().toLocalDate());
            } else if (before >= product.getMinStockQuantity() && after < product.getMinStockQuantity()) {
                events.publishEvent(new LowStock(product.getId(), product.getTitle(), (int) after,
                        product.getMinStockQuantity()));
            }
            movement.addItem(product, Math.toIntExact(quantity));
        }

        StockMovement saved = movements.save(movement);
        cache.invalidate();
        log.info("Stock movement saved: id={}, type={}, products={}, employee={}",
                saved.getId(), type, locked.size(), username);
        return saved;
    }

    @Transactional(readOnly = true)
    public Page<StockMovementResponse> history(Long productId, StockMovementType type, LocalDateTime from,
                                               LocalDateTime to, Pageable pageable) {
        log.debug("Fetching stock movement history: productId={}, type={}, from={}, to={}, page={}",
                productId, type, from, to, pageable);
        if (from != null && to != null && !from.isBefore(to)) {
            log.warn("Invalid history period: from={} is not before to={}", from, to);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "from must be before to");
        }
        Specification<StockMovement> match = (root, query, cb) -> {
            Predicate filter = cb.conjunction();
            if (type != null) {
                filter = cb.and(filter, cb.equal(root.get("type"), type));
            }
            if (from != null) {
                filter = cb.and(filter, cb.greaterThanOrEqualTo(root.get("occurredAt"), from));
            }
            if (to != null) {
                filter = cb.and(filter, cb.lessThan(root.get("occurredAt"), to));
            }
            if (productId != null) {
                var matchingItems = query.subquery(Long.class);
                var item = matchingItems.from(StockMovementItem.class);
                matchingItems.select(item.get("id")).where(
                        cb.equal(item.get("movement"), root), cb.equal(item.get("product").get("id"), productId));
                filter = cb.and(filter, cb.exists(matchingItems));
            }
            return filter;
        };
        return movements.findAll(match, pageable).map(this::toResponse);
    }

    private StockMovementResponse toResponse(StockMovement movement) {
        User employee = movement.getEmployee();
        return new StockMovementResponse(movement.getId(), movement.getType(), movement.getOccurredAt(),
                employee == null ? null : employee.getId(), employee == null ? null : employee.getUsername(),
                movement.getItems().stream().map(item -> new StockMovementResponse.Item(
                        item.getProduct().getId(), item.getProduct().getTitle(), item.getQuantity())).toList());
    }

    @TransactionalEventListener
    public void onLowStock(LowStock event) {
        logger.warn("Low stock: product {} '{}' has {} left, threshold {}",
                event.productId(), event.title(), event.quantity(), event.threshold());
    }

    public record LowStock(Long productId, String title, int quantity, int threshold) {
    }
}
