package ru.university.clothes.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ProductRequest(
    @NotBlank(message = "Title cannot be blank") String title,
    @NotNull(message = "CategoryId cannot be null") Long categoryId,
    @NotNull(message = "SupplierId cannot be null") Long supplierId,
    @NotNull @DecimalMin("0.00") @Digits(integer = 17, fraction = 2) BigDecimal purchasePrice,
    @NotNull @Min(0) Integer minStockQuantity
) {
}
