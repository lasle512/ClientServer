package ru.university.clothes.dto;

public record StockReportRow(Long productId, String title, String category, long openingStock,
                             long received, long issued, long stockQuantity, int minStockQuantity,
                             StockStatus stockStatus) {
    public enum StockStatus {
        IN_STOCK, LOW, OUT_OF_STOCK
    }
}
