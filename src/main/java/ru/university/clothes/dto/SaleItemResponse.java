package ru.university.clothes.dto;

import java.math.BigDecimal;

public record SaleItemResponse(
        Long id,
        Long productId,
        String productTitle,
        int quantity,
        BigDecimal priceAtSaleTime
) {
}
