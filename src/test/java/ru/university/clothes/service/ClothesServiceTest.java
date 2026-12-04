package ru.university.clothes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.web.server.ResponseStatusException;

import ru.university.clothes.dto.ProductRequest;
import ru.university.clothes.dto.ProductResponse;
import ru.university.clothes.model.Category;
import ru.university.clothes.model.Product;
import ru.university.clothes.model.Supplier;
import ru.university.clothes.repository.CategoryRepository;
import ru.university.clothes.repository.ProductRepository;
import ru.university.clothes.repository.SupplierRepository;

@ExtendWith(MockitoExtension.class)
class ClothesServiceTest {
    private static final LocalDate RESTOCKED = LocalDate.of(2026, 11, 1);
    private final Category category = Category.builder().id(1L).name("Coats").build();
    private final Supplier supplier = Supplier.builder().id(2L).name("Supplier").build();

    @Mock
    private ProductRepository products;

    @Mock
    private CategoryRepository categories;

    @Mock
    private SupplierRepository suppliers;

    @Mock
    private ProductCatalogCache cache;

    @Spy
    private Clock clock = Clock.fixed(Instant.parse("2026-11-01T10:00:00Z"), ZoneOffset.UTC);

    @InjectMocks
    private ClothesService service;

    @Test
    void searchMapsPageAndPreservesPagination() {
        var pageable = PageRequest.of(1, 1, Sort.by("title"));
        var coat = Product.builder().id(3L).title("Coat").category(category).supplier(supplier)
                .purchasePrice(new BigDecimal("120.00")).stockQuantity(4).minStockQuantity(3)
                .lastRestockedAt(RESTOCKED).photoUrl("/product-photos/coat.png").build();
        when(products.findAll(ArgumentMatchers.<Specification<Product>>any(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(coat), pageable, 3));

        Page<ProductResponse> result = service.search(1L, 2L, false, "Coat", coat.getPhotoUrl(), 4, pageable);

        assertThat(result.getPageable()).isEqualTo(pageable);
        assertThat(result.getTotalElements()).isEqualTo(3);
        assertThat(result.getContent()).containsExactly(new ProductResponse(
                3L, "Coat", 1L, "Coats", 2L, "Supplier", new BigDecimal("120.00"), 4, 3, RESTOCKED, coat.getPhotoUrl()));
    }

    @Test
    void createStoresProductAndInvalidatesAvailableList() {
        when(categories.findById(1L)).thenReturn(Optional.of(category));
        when(suppliers.findById(2L)).thenReturn(Optional.of(supplier));
        when(products.save(any(Product.class))).thenAnswer(invocation -> {
            Product product = invocation.getArgument(0);
            product.setId(3L);
            return product;
        });

        ProductResponse created = service.create(new ProductRequest("Coat", 1L, 2L, new BigDecimal("120.00"), 3));

        assertThat(created).isEqualTo(new ProductResponse(
                3L, "Coat", 1L, "Coats", 2L, "Supplier", new BigDecimal("120.00"), 0, 3, null, null));
        verify(cache).invalidate();
    }

    @Test
    void findByIdReportsMissingProduct() {
        assertThatThrownBy(() -> service.findById(3L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404 NOT_FOUND")
                .hasMessageContaining("Product not found");
    }
}
