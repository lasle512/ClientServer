package ru.university.clothes.dto;

import java.math.BigDecimal;

public record TopProductRow(Long productId, String title, String category,
                            long unitsSold, BigDecimal revenue) {}