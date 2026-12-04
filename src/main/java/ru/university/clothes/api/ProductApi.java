package ru.university.clothes.api;

import java.time.LocalDateTime;
import java.security.Principal;
import java.util.List;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.multipart.MultipartFile;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import ru.university.clothes.dto.AbcAnalysisDTOResponse;
import ru.university.clothes.dto.CategoryRequest;
import ru.university.clothes.dto.CategoryResponse;
import ru.university.clothes.dto.CsvImportResult;
import ru.university.clothes.dto.ProductRequest;
import ru.university.clothes.dto.ProductResponse;
import ru.university.clothes.dto.SaleRequest;
import ru.university.clothes.dto.SaleResponse;
import ru.university.clothes.dto.StoreRequest;
import ru.university.clothes.dto.StockForecastResponse;
import ru.university.clothes.dto.StoreResponse;
import ru.university.clothes.dto.SupplierRequest;
import ru.university.clothes.dto.SupplierResponse;

@RequestMapping("/api/products")
@Tag(name = "Product Controller")
public interface ProductApi {
    @GetMapping
    Page<ProductResponse> getAll(
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(defaultValue = "false") boolean lowStock,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String photoUrl,
            @RequestParam(required = false) Integer stockQuantity,
            @ParameterObject @PageableDefault(size = 10, sort = "title") Pageable pageable);

    @GetMapping("/available")
    List<ProductResponse> getAllAvailable();

    @GetMapping("/{id}")
    ProductResponse get(@PathVariable Long id);

    @GetMapping("/{id}/stock-forecast")
    StockForecastResponse forecast(@PathVariable Long id, @RequestParam(defaultValue = "30") int days);

    @PostMapping
    ProductResponse create(@Valid @RequestBody ProductRequest request);

    @PutMapping("/{id}")
    ProductResponse update(@Valid @RequestBody ProductRequest request, @PathVariable Long id);

    @PostMapping(value = "/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    String uploadPhoto(@PathVariable Long id, @RequestPart("file") MultipartFile file);

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    CsvImportResult importCsv(@RequestPart("file") MultipartFile file);

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable Long id);

    @RequestMapping("/api/categories")
    @Tag(name = "Category Controller")
    interface CategoryApi {
        @GetMapping
        List<CategoryResponse> getAll();

        @GetMapping("/{id}")
        CategoryResponse get(@PathVariable Long id);

        @PostMapping
        CategoryResponse create(@Valid @RequestBody CategoryRequest request);

        @PutMapping("/{id}")
        CategoryResponse update(@Valid @RequestBody CategoryRequest request, @PathVariable Long id);

        @DeleteMapping("/{id}")
        ResponseEntity<Void> delete(@PathVariable Long id);
    }

    @RequestMapping("/api/suppliers")
    @Tag(name = "Supplier Controller")
    interface SupplierApi {
        @GetMapping
        List<SupplierResponse> getAll();

        @GetMapping("/{id}")
        SupplierResponse get(@PathVariable Long id);

        @PostMapping
        SupplierResponse create(@Valid @RequestBody SupplierRequest request);

        @PutMapping("/{id}")
        SupplierResponse update(@Valid @RequestBody SupplierRequest request, @PathVariable Long id);

        @DeleteMapping("/{id}")
        ResponseEntity<Void> delete(@PathVariable Long id);
    }

    @RequestMapping("/api/stores")
    @Tag(name = "Store Controller")
    interface StoreApi {
        @GetMapping
        List<StoreResponse> getAll();

        @GetMapping("/{id}")
        StoreResponse get(@PathVariable Long id);

        @PostMapping
        StoreResponse create(@Valid @RequestBody StoreRequest request);

        @PutMapping("/{id}")
        StoreResponse update(@Valid @RequestBody StoreRequest request, @PathVariable Long id);

        @DeleteMapping("/{id}")
        ResponseEntity<Void> delete(@PathVariable Long id);
    }

    @RequestMapping("/api/sales")
    @Tag(name = "Sale Controller")
    interface SaleApi {
        @GetMapping
        Page<SaleResponse> getAll(
                @RequestParam(required = false) Long storeId,
                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
                @ParameterObject @PageableDefault(size = 20, sort = "soldAt", direction = Sort.Direction.DESC)
                Pageable pageable);

        @GetMapping("/{id}")
        SaleResponse get(@PathVariable Long id);

        @PostMapping
        @ResponseStatus(HttpStatus.CREATED)
        SaleResponse create(@Valid @RequestBody SaleRequest request, Principal principal);
    }

    @RequestMapping("/api/analytics")
    @Tag(name = "ABC Analysis Controller")
    interface AbcAnalysisDTOApi {
        @GetMapping("/abc")
        List<AbcAnalysisDTOResponse> abc();
    }
}
