package ru.university.clothes.report;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ru.university.clothes.model.Category;
import ru.university.clothes.model.Product;
import ru.university.clothes.model.Supplier;
import ru.university.clothes.repository.CategoryRepository;
import ru.university.clothes.repository.ProductRepository;
import ru.university.clothes.repository.SupplierRepository;
import ru.university.clothes.service.ProductCatalogCache;

@Component
@RequiredArgsConstructor
public class EquipmentRowImporter {
    private final ProductRepository repository;
    private final CategoryRepository categoryRepository;
    private final SupplierRepository supplierRepository;
    private final ProductCatalogCache productCatalogCache;
    private final Clock clock;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @CacheEvict(cacheNames = "categories", key = "'all'")
    public void importRow(String title, String categoryName, String supplierName, String contactInfo,
                          BigDecimal purchasePrice, int minStockQuantity) {
        Supplier supplier = supplierRepository.findByName(supplierName).orElseGet(
                () -> supplierRepository.save(
                        Supplier.builder().name(supplierName)
                        .contactInfo(contactInfo)
                        .build()));
        Category category = categoryRepository.findByName(categoryName).orElseGet(
                () -> categoryRepository.save(
                        Category.builder().name(categoryName).build()));
        repository.save(Product.builder()
                .title(title).category(category)
                .supplier(supplier).purchasePrice(purchasePrice)
                .minStockQuantity(minStockQuantity)
                .createdAt(LocalDateTime.now(clock))
                .build());
        productCatalogCache.invalidate();
    }
}
