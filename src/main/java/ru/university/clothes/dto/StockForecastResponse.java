package ru.university.clothes.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record StockForecastResponse(Long productId, int stockQuantity, int days, long issuedQuantity,
                                    BigDecimal dailyIssueRate, LocalDate estimatedStockoutDate) {}
