package ru.university.clothes.repository;

import java.math.BigDecimal;

public interface TopProduct {
    Long getProductId();
    String getTitle();
    String getCategory();
    Long getUnitsSold();
    BigDecimal getRevenue();
}