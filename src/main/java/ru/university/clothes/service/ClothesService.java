package ru.university.clothes.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.university.clothes.config.StorageProperties;
import ru.university.clothes.dto.ProductRequest;
import ru.university.clothes.dto.ProductResponse;
import ru.university.clothes.dto.StockForecastResponse;
import ru.university.clothes.model.Category;
import ru.university.clothes.model.Product;
import ru.university.clothes.model.Supplier;
import ru.university.clothes.repository.CategoryRepository;
import ru.university.clothes.repository.ProductRepository;
import ru.university.clothes.repository.SupplierRepository;
import ru.university.clothes.repository.StockMovementItemRepository;
import ru.university.clothes.repository.spec.ClothesSpecifications;
import ru.university.clothes.storage.StorageService;

@Service 
@RequiredArgsConstructor
@Slf4j
public class ClothesService {

    private final ProductRepository repository;
    private final CategoryRepository categoryRepository;
    private final SupplierRepository supplierRepository;
    private final StorageService storageService;
    private final ProductCatalogCache productCatalogCache;
    private final StockMovementItemRepository movements;
    private final Clock clock;

    @Transactional (readOnly = true)
    public Page<ProductResponse> search(
        Long categoryId,
        Long supplierId,
        boolean lowStock,
        String title,
        String photoUrl,
        Integer stockQuantity,
        Pageable pageable
    ) {
        log.debug("Searching products: categoryId={}, supplierId={}, lowStock={}, title={}, stockQuantity={}, page={}",
                categoryId, supplierId, lowStock, title, stockQuantity, pageable);
        return repository.findAll(
                ClothesSpecifications.withFilter(categoryId, supplierId, lowStock, stockQuantity, title, photoUrl), pageable)
                .map(this::toResponse);
    }

    @Cacheable(cacheNames = ProductCatalogCache.NAME, sync = true,
            condition = "!T(org.springframework.transaction.support.TransactionSynchronizationManager).isActualTransactionActive()")
    @Transactional(readOnly = true)
    public List<ProductResponse> findAvailable() {
        log.debug("Loading available products from DB (cache miss)");
        return repository.findAll(ClothesSpecifications.inStock(), Sort.by("title")).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional (readOnly = true)
    public ProductResponse findById(Long id) {
        log.debug("Fetching product: id={}", id);
        return toResponse(getEntity(id));
    }

    @Transactional
    public ProductResponse create(ProductRequest request) {
        Product product = Product.builder()
            .title(request.title())
            .category(getCategory(request.categoryId()))
            .supplier(getSupplier(request.supplierId()))
            .purchasePrice(request.purchasePrice())
            .minStockQuantity(request.minStockQuantity())
            .createdAt(LocalDateTime.now(clock))
            .build();

        Product saved = repository.save(product);
        log.info("Product created: id={}, title={}, categoryId={}, supplierId={}",
                saved.getId(), saved.getTitle(), request.categoryId(), request.supplierId());
        productCatalogCache.invalidate();
        return toResponse(saved);
    }

    @Transactional
    public ProductResponse update(ProductRequest request, Long id) {
        Product product = getLockedEntity(id);
        product.setTitle(request.title());
        product.setCategory(getCategory(request.categoryId()));
        product.setSupplier(getSupplier(request.supplierId()));
        product.setPurchasePrice(request.purchasePrice());
        product.setMinStockQuantity(request.minStockQuantity());

        Product saved = repository.save(product);
        log.info("Product updated: id={}, title={}", saved.getId(), saved.getTitle());
        productCatalogCache.invalidate();
        return toResponse(saved);
    }

    @Transactional
    public void delete(Long id) {
        Product product = getLockedEntity(id);
        if (movements.existsByProductId(id)) {
            log.warn("Product deletion rejected: product has stock movement history, id={}", id);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Product has stock movement history");
        }
        repository.delete(product);
        log.info("Product deleted: id={}, title={}", id, product.getTitle());
        productCatalogCache.invalidate();
    }

    @Transactional 
    public String uploadPhoto(Long id, MultipartFile file){
        Product product = getLockedEntity(id);
        String url = storageService.store(StorageProperties.PRODUCT_PHOTOS_DIRECTORY, file);
        product.setPhotoUrl(url);
        log.info("Product photo uploaded: id={}, url={}, size={} bytes", id, url, file.getSize());
        productCatalogCache.invalidate();
        return url;
    }

    @Transactional(readOnly = true)
    public StockForecastResponse forecast(Long id, int days) {
        if (days < 1 || days > 365) {
            log.warn("Stock forecast rejected: days={} is out of range 1..365, productId={}", days, id);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "days must be between 1 and 365");
        }
        Product product = getEntity(id);
        LocalDate today = LocalDate.now(clock);
        long issued = movements.issuedBetween(id, today.minusDays(days).atStartOfDay(), today.atStartOfDay());
        BigDecimal dailyRate = BigDecimal.valueOf(issued).divide(BigDecimal.valueOf(days), 4, RoundingMode.HALF_UP);
        LocalDate stockout = null;
        if (product.getStockQuantity() == 0) {
            stockout = today;
        } else if (issued > 0) {
            long daysUntilStockout = ((long) product.getStockQuantity() * days - 1) / issued + 1;
            stockout = today.plusDays(daysUntilStockout);
        }
        log.debug("Stock forecast: productId={}, stock={}, days={}, issued={}, stockoutDate={}",
                id, product.getStockQuantity(), days, issued, stockout);
        return new StockForecastResponse(id, product.getStockQuantity(), days, issued, dailyRate, stockout);
    }

    private Product getEntity(Long id) {
        return repository.findById(id).orElseThrow(
            () -> {
                log.warn("Product not found: id={}", id);
                return new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found");
            });
    }

    private Product getLockedEntity(Long id) {
        return repository.findByIdForUpdate(id).orElseThrow(
                () -> {
                    log.warn("Product not found: id={}", id);
                    return new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found");
                });
    }

    private Category getCategory(Long id) {
        return categoryRepository.findById(id).orElseThrow(
            () -> {
                log.warn("Category not found: id={}", id);
                return new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found");
            });
    }

    private Supplier getSupplier(Long id) {
        return supplierRepository.findById(id).orElseThrow(
            () -> {
                log.warn("Supplier not found: id={}", id);
                return new ResponseStatusException(HttpStatus.NOT_FOUND, "Supplier not found");
            });
    }

    private ProductResponse toResponse(Product product) {
        return new ProductResponse(
            product.getId(),
            product.getTitle(),
            product.getCategory().getId(),
            product.getCategory().getName(),
            product.getSupplier().getId(),
            product.getSupplier().getName(),
            product.getPurchasePrice(),
            product.getStockQuantity(),
            product.getMinStockQuantity(),
            product.getLastRestockedAt(),
            product.getPhotoUrl()
        );
    }

}
