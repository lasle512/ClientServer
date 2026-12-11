package ru.university.clothes.controller;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.university.clothes.api.ProductApi;
import ru.university.clothes.dto.CsvImportResult;
import ru.university.clothes.dto.ProductRequest;
import ru.university.clothes.dto.ProductResponse;
import ru.university.clothes.dto.StockForecastResponse;
import ru.university.clothes.report.EquipmentImportService;
import ru.university.clothes.service.ClothesService;

@RequiredArgsConstructor
@RestController
@Slf4j
public class ClothesController implements ProductApi {
    private final ClothesService service;
    private final EquipmentImportService importService;

    @Override
    public Page<ProductResponse> getAll(Long categoryId, Long supplierId, boolean lowStock, String title,
            String photoUrl, Integer stockQuantity, Pageable pageable) {
        log.debug("GET /api/products: categoryId={}, supplierId={}, lowStock={}, title={}, stockQuantity={}, page={}",
                categoryId, supplierId, lowStock, title, stockQuantity, pageable);
        return service.search(categoryId, supplierId, lowStock, title, photoUrl, stockQuantity, pageable);
    }

    @Override
    public List<ProductResponse> getAllAvailable() {
        log.debug("GET /api/products/available");
        return service.findAvailable();
    }

    @Override
    public ProductResponse get(Long id) {
        log.debug("GET /api/products/{}", id);
        return service.findById(id);
    }

    @Override
    public StockForecastResponse forecast(Long id, int days) {
        log.debug("GET /api/products/{}/stock-forecast?days={}", id, days);
        return service.forecast(id, days);
    }

    @Override
    public ProductResponse create(ProductRequest request) {
        log.debug("POST /api/products");
        return service.create(request);
    }

    @Override
    public ProductResponse update(ProductRequest request, Long id) {
        log.debug("PUT /api/products/{}", id);
        return service.update(request, id);
    }

    @Override
    public ResponseEntity<Void> delete(Long id) {
        log.debug("DELETE /api/products/{}", id);
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @Override
    public String uploadPhoto(Long id, MultipartFile file) {
        log.debug("POST /api/products/{}/photo: file={}, size={} bytes", id, file.getOriginalFilename(), file.getSize());
        return service.uploadPhoto(id, file);
    }

    @Override
    public CsvImportResult importCsv(MultipartFile file) {
        log.info("Importing products from CSV: file={}, size={} bytes", file.getOriginalFilename(), file.getSize());
        try {
            CsvImportResult result = importService.importCsv(file.getInputStream());
            log.info("CSV import finished: file={}", file.getOriginalFilename());
            return result;
        } catch (IOException e) {
            log.error("CSV import failed: cannot read uploaded file {}", file.getOriginalFilename(), e);
            throw new UncheckedIOException(e);
        }
    }
}
