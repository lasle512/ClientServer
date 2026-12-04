package ru.university.clothes.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ProductResponse(
    Long id,
    String title,
    Long categoryId,
    String categoryName,
    Long supplierId,
    String supplierName,
    BigDecimal purchasePrice,
    int stockQuantity,
    int minStockQuantity,
    LocalDate lastRestockedAt,
    String photoUrl
) {
}
