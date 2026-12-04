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
import ru.university.clothes.api.ProductApi;
import ru.university.clothes.dto.CsvImportResult;
import ru.university.clothes.dto.ProductRequest;
import ru.university.clothes.dto.ProductResponse;
import ru.university.clothes.dto.StockForecastResponse;
import ru.university.clothes.report.EquipmentImportService;
import ru.university.clothes.service.ClothesService;

@RequiredArgsConstructor
@RestController
public class ClothesController implements ProductApi {
    private final ClothesService service;
    private final EquipmentImportService importService;

    @Override
    public Page<ProductResponse> getAll(Long categoryId, Long supplierId, boolean lowStock, String title,
            String photoUrl, Integer stockQuantity, Pageable pageable) {
        return service.search(categoryId, supplierId, lowStock, title, photoUrl, stockQuantity, pageable);
    }

    @Override
    public List<ProductResponse> getAllAvailable() {
        return service.findAvailable();
    }

    @Override
    public ProductResponse get(Long id) {
        return service.findById(id);
    }

    @Override
    public StockForecastResponse forecast(Long id, int days) {
        return service.forecast(id, days);
    }

    @Override
    public ProductResponse create(ProductRequest request) {
        return service.create(request);
    }

    @Override
    public ProductResponse update(ProductRequest request, Long id) {
        return service.update(request, id);
    }

    @Override
    public ResponseEntity<Void> delete(Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @Override
    public String uploadPhoto(Long id, MultipartFile file) {
        return service.uploadPhoto(id, file);
    }

    @Override
    public CsvImportResult importCsv(MultipartFile file) {
        try {
            return importService.importCsv(file.getInputStream());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
