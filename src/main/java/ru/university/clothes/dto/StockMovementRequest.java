package ru.university.clothes.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import ru.university.clothes.model.StockMovementType;

public record StockMovementRequest(
        @NotNull StockMovementType type,
        @NotEmpty List<@NotNull @Valid Item> items) {
    public record Item(@NotNull @Positive Long productId, @Positive int quantity) {}
}
