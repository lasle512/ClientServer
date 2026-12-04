package ru.university.clothes.dto;

import java.time.LocalDateTime;
import java.util.List;

import ru.university.clothes.model.StockMovementType;

public record StockMovementResponse(Long id, StockMovementType type, LocalDateTime occurredAt,
                                    Long employeeId, String employee, List<Item> items) {
    public record Item(Long productId, String productTitle, int quantity) {}
}
